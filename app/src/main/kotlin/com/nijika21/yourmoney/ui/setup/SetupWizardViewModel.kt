package com.nijika21.yourmoney.ui.setup

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.repository.CustomWalletSpec
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.data.security.AppLockManager
import com.nijika21.yourmoney.data.security.RecoveryPair
import com.nijika21.yourmoney.data.security.SecurityStore
import com.nijika21.yourmoney.domain.model.WalletCatalog
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.model.WalletJenis
import com.nijika21.yourmoney.domain.model.WalletWithBalance
import com.nijika21.yourmoney.platform.alarm.ReminderScheduler
import com.nijika21.yourmoney.platform.apps.InstalledWalletDetector
import com.nijika21.yourmoney.platform.apps.LaunchableApp
import com.nijika21.yourmoney.platform.notification.TxNotificationListenerService
import com.nijika21.yourmoney.platform.oem.BatteryOptimizationHelper
import com.nijika21.yourmoney.platform.usage.ForegroundAppMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

enum class SetupPage {
    WELCOME,
    WALLETS,
    AUTO_CAPTURE,
    PIN,
    BALANCES,
}

data class BuiltInWalletOption(
    val id: String,
    val nama: String,
    val jenis: WalletJenis,
    val detected: Boolean = false,
)

data class CustomWalletDraft(
    val id: String,
    val nama: String,
    val jenis: WalletJenis,
    val linkedPackageName: String? = null,
)

data class OpeningBalanceWalletItem(
    val id: String,
    val nama: String,
)

data class ReadinessStatus(
    val dbEncrypted: Boolean = true,
    val pinConfigured: Boolean = false,
    val notificationListenerGranted: Boolean = false,
    val postNotificationsGranted: Boolean = true,
    val exactAlarmGranted: Boolean = true,
    val usageAccessGranted: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    val oemTip: String = "",
)

data class SetupWizardUiState(
    val pageIndex: Int = 0,
    val readiness: ReadinessStatus = ReadinessStatus(),
    val draftPinSet: Boolean = false,
    val restoredFromBackup: Boolean = false,
    val restoredWallets: List<WalletWithBalance> = emptyList(),
    val builtInOptions: List<BuiltInWalletOption> = defaultBuiltInOptions,
    val selectedBuiltInIds: Set<String> = emptySet(),
    val customWallets: List<CustomWalletDraft> = emptyList(),
    val searchQuery: String = "",
    val launchableApps: List<LaunchableApp> = emptyList(),
    val saldoInputs: Map<String, String> = emptyMap(),
    val finishing: Boolean = false,
    val errorText: String? = null,
) {
    val hasAutomatedWallet: Boolean
        get() = if (restoredFromBackup) {
            restoredWallets.any { it.wallet.terhubung && it.wallet.aktif }
        } else {
            selectedBuiltInIds.isNotEmpty() || customWallets.any { it.linkedPackageName != null }
        }

    val firstSelectedAutomatedId: String?
        get() = builtInOptions.firstOrNull { it.id in selectedBuiltInIds }?.id
            ?: restoredWallets.firstOrNull { it.wallet.terhubung && it.wallet.aktif }?.wallet?.id

    val pages: List<SetupPage>
        get() = buildList {
            add(SetupPage.WELCOME)
            if (!restoredFromBackup) add(SetupPage.WALLETS)
            if (hasAutomatedWallet) add(SetupPage.AUTO_CAPTURE)
            add(SetupPage.PIN)
            add(SetupPage.BALANCES)
        }

    /** Wallets displayed on the Opening Balances step: strictly user-selected wallets + Tunai. */
    val activeBalanceWallets: List<OpeningBalanceWalletItem>
        get() = buildList {
            for (opt in builtInOptions) {
                if (opt.id in selectedBuiltInIds) {
                    add(OpeningBalanceWalletItem(opt.id, opt.nama))
                }
            }
            for (custom in customWallets) {
                add(OpeningBalanceWalletItem(custom.id, custom.nama))
            }
            add(OpeningBalanceWalletItem(WalletIds.TUNAI, "Tunai"))
        }

    val hasAnyOpeningBalance: Boolean
        get() = activeBalanceWallets.any { (saldoInputs[it.id]?.toLongOrNull() ?: 0L) > 0L }

    companion object {
        val defaultBuiltInOptions: List<BuiltInWalletOption> = WalletCatalog.presets.map { preset ->
            BuiltInWalletOption(preset.id, preset.nama, preset.jenis)
        }
    }
}

@HiltViewModel
class SetupWizardViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val ledger: LedgerRepository,
    private val securityStore: SecurityStore,
    private val lockManager: AppLockManager,
    private val scheduler: ReminderScheduler,
    private val foregroundMonitor: ForegroundAppMonitor,
    private val batteryHelper: BatteryOptimizationHelper,
    private val installedWalletDetector: InstalledWalletDetector,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private var draftPin: String = savedStateHandle.get<String>(KEY_DRAFT_PIN).orEmpty()
    private var draftRecovery: List<RecoveryPair> = readDraftRecovery()

    private val _uiState = MutableStateFlow(
        SetupWizardUiState(
            draftPinSet = draftPin.length == 6,
            readiness = ReadinessStatus(pinConfigured = draftPin.length == 6),
        ),
    )
    val uiState: StateFlow<SetupWizardUiState> = _uiState.asStateFlow()

    private var refreshJob: Job? = null
    private var userModifiedSelection = false

    init {
        viewModelScope.launch {
            runCatching { ledger.seedWalletsIfEmpty() }
            val detected = runCatching {
                installedWalletDetector.detectInstalledWalletIds()
            }.getOrDefault(emptySet())
            val apps = runCatching {
                installedWalletDetector.loadLaunchableApps()
            }.getOrDefault(emptyList())
            _uiState.update { state ->
                val updatedOptions = state.builtInOptions
                    .map { opt -> opt.copy(detected = opt.id in detected) }
                    .sortedWith(compareByDescending<BuiltInWalletOption> { it.detected })
                state.copy(
                    builtInOptions = updatedOptions,
                    launchableApps = apps,
                    selectedBuiltInIds = if (userModifiedSelection) {
                        state.selectedBuiltInIds
                    } else {
                        detected
                    },
                )
            }
        }
        refreshReadiness()
    }

    fun refreshReadiness() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val status = withContext(Dispatchers.IO) {
                val postNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                        PackageManager.PERMISSION_GRANTED
                } else {
                    true
                }
                val hasPin = runCatching { securityStore.read().hasPin }.getOrDefault(false)
                ReadinessStatus(
                    dbEncrypted = true,
                    pinConfigured = hasPin || draftPin.length == 6,
                    notificationListenerGranted = TxNotificationListenerService.isEnabled(context),
                    postNotificationsGranted = postNotif,
                    exactAlarmGranted = scheduler.canScheduleExactAlarms(),
                    usageAccessGranted = foregroundMonitor.hasUsageAccess(),
                    batteryUnrestricted = batteryHelper.isIgnoringBatteryOptimizations(),
                    oemTip = batteryHelper.oemBatteryTip(),
                )
            }
            _uiState.update { it.copy(readiness = status) }
        }
    }

    fun setPage(index: Int) {
        val current = _uiState.value
        val previousPage = current.pages.getOrNull(current.pageIndex)
        val clamped = index.coerceIn(0, current.pages.lastIndex)
        val nextPage = current.pages.getOrNull(clamped)
        _uiState.update { it.copy(pageIndex = clamped, errorText = null) }
        if (previousPage == SetupPage.WALLETS && nextPage != SetupPage.WELCOME && nextPage != SetupPage.WALLETS) {
            persistWalletSelectionAsync()
        }
    }

    fun toggleBuiltInWallet(walletId: String) {
        userModifiedSelection = true
        _uiState.update { state ->
            val next = if (walletId in state.selectedBuiltInIds) {
                state.selectedBuiltInIds - walletId
            } else {
                state.selectedBuiltInIds + walletId
            }
            state.copy(selectedBuiltInIds = next, errorText = null)
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query.take(40)) }
    }

    fun addCustomWallet(
        nama: String,
        jenis: WalletJenis,
        linkedPackageName: String? = null,
    ): String? {
        val cleaned = nama.trim().take(24)
        if (cleaned.isEmpty()) return "Nama dompet wajib diisi."
        val state = _uiState.value
        val reservedNames = buildList {
            add("Tunai")
            addAll(state.builtInOptions.map { it.nama })
            addAll(state.customWallets.map { it.nama })
        }
        if (reservedNames.any { it.equals(cleaned, ignoreCase = true) }) {
            return "Dompet \"$cleaned\" sudah ada."
        }
        userModifiedSelection = true
        val draft = CustomWalletDraft(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            nama = cleaned,
            jenis = jenis,
            linkedPackageName = linkedPackageName?.trim()?.takeIf { it.isNotEmpty() },
        )
        _uiState.update { it.copy(customWallets = it.customWallets + draft, errorText = null) }
        return null
    }

    fun removeCustomWallet(id: String) {
        userModifiedSelection = true
        _uiState.update { state ->
            state.copy(
                customWallets = state.customWallets.filterNot { it.id == id },
                saldoInputs = state.saldoInputs - id,
            )
        }
    }

    fun confirmWalletSelectionAndAdvance() {
        persistWalletSelectionAsync()
        _uiState.update { state ->
            val currentIdx = state.pages.indexOf(SetupPage.WALLETS).coerceAtLeast(0)
            state.copy(
                pageIndex = (currentIdx + 1).coerceAtMost(state.pages.lastIndex),
                errorText = null,
            )
        }
    }

    fun chooseCashOnly() {
        userModifiedSelection = true
        _uiState.update { state ->
            val cleared = state.copy(
                selectedBuiltInIds = emptySet(),
                customWallets = emptyList(),
                saldoInputs = state.saldoInputs.filterKeys { it == WalletIds.TUNAI },
                errorText = null,
            )
            val pinIdx = cleared.pages.indexOf(SetupPage.PIN).coerceAtLeast(0)
            cleared.copy(pageIndex = pinIdx)
        }
        persistWalletSelectionAsync()
    }

    private fun persistWalletSelectionAsync() {
        val snapshot = _uiState.value
        if (snapshot.restoredFromBackup) return
        val builtIns = snapshot.selectedBuiltInIds
        val customs = snapshot.customWallets.map {
            CustomWalletSpec(it.id, it.nama, it.jenis, it.linkedPackageName)
        }
        viewModelScope.launch {
            runCatching {
                ledger.applyOnboardingSelection(
                    selectedBuiltInIds = builtIns,
                    customWallets = customs,
                )
            }
        }
    }

    fun setDraftPinWithRecovery(pin: String, pairs: List<RecoveryPair>) {
        draftPin = pin
        draftRecovery = pairs
        savedStateHandle[KEY_DRAFT_PIN] = pin
        savedStateHandle[KEY_DRAFT_REC_QUESTIONS] = ArrayList(pairs.map { it.question })
        savedStateHandle[KEY_DRAFT_REC_ANSWERS] = ArrayList(pairs.map { it.answer })
        _uiState.update { state ->
            val balanceIdx = state.pages.indexOf(SetupPage.BALANCES).coerceAtLeast(0)
            state.copy(
                draftPinSet = true,
                readiness = state.readiness.copy(pinConfigured = true),
                pageIndex = balanceIdx,
                errorText = null,
            )
        }
    }

    fun clearDraftPin() {
        draftPin = ""
        draftRecovery = emptyList()
        clearPersistedDraftPin()
        _uiState.update {
            it.copy(
                draftPinSet = false,
                readiness = it.readiness.copy(pinConfigured = false),
            )
        }
    }

    fun markRestoredFromBackup() {
        viewModelScope.launch {
            val wallets = runCatching { ledger.observeWallets().first() }.getOrDefault(emptyList())
            _uiState.update { state ->
                val updated = state.copy(
                    restoredFromBackup = true,
                    restoredWallets = wallets,
                )
                val nextIdx = updated.pages.indexOfFirst { it != SetupPage.WELCOME }.coerceAtLeast(0)
                updated.copy(pageIndex = nextIdx)
            }
        }
    }

    fun updateSaldoInput(walletId: String, raw: String) {
        val clean = raw.filter(Char::isDigit).trimStart('0').take(12)
        _uiState.update { it.copy(saldoInputs = it.saldoInputs + (walletId to clean)) }
    }

    fun finishSetup() {
        if (_uiState.value.finishing) return
        _uiState.update { it.copy(finishing = true, errorText = null) }
        viewModelScope.launch {
            try {
                val snapshot = _uiState.value
                val restored = snapshot.restoredFromBackup
                if (!restored) {
                    val activeIds = snapshot.activeBalanceWallets.mapTo(HashSet()) { it.id }
                    val saldoMap = snapshot.saldoInputs
                        .filterKeys { it in activeIds }
                        .mapValues { (_, digits) -> digits.toLongOrNull() ?: 0L }
                    ledger.applyOnboardingSelection(
                        selectedBuiltInIds = snapshot.selectedBuiltInIds,
                        customWallets = snapshot.customWallets.map {
                            CustomWalletSpec(it.id, it.nama, it.jenis, it.linkedPackageName)
                        },
                        saldoAwalById = saldoMap,
                    )
                }
                withContext(Dispatchers.Default) {
                    if (draftPin.length == 6) {
                        require(draftRecovery.size == 3) {
                            "Pertanyaan pemulihan wajib diisi saat memasang PIN."
                        }
                        securityStore.setPinWithRecovery(draftPin, draftRecovery)
                    }
                    securityStore.setSetupCompleted(true)
                    securityStore.setTutorialPending(!restored)
                }
                draftPin = ""
                draftRecovery = emptyList()
                clearPersistedDraftPin()
                lockManager.markUnlocked()
            } catch (e: CancellationException) {
                throw e
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        finishing = false,
                        errorText = err.message ?: "Gagal menyimpan pengaturan awal.",
                    )
                }
            }
        }
    }

    private fun readDraftRecovery(): List<RecoveryPair> {
        val questions = savedStateHandle.get<ArrayList<String>>(KEY_DRAFT_REC_QUESTIONS) ?: return emptyList()
        val answers = savedStateHandle.get<ArrayList<String>>(KEY_DRAFT_REC_ANSWERS) ?: return emptyList()
        if (questions.size != answers.size) return emptyList()
        return questions.zip(answers) { q, a -> RecoveryPair(question = q, answer = a) }
    }

    private fun clearPersistedDraftPin() {
        savedStateHandle.remove<String>(KEY_DRAFT_PIN)
        savedStateHandle.remove<ArrayList<String>>(KEY_DRAFT_REC_QUESTIONS)
        savedStateHandle.remove<ArrayList<String>>(KEY_DRAFT_REC_ANSWERS)
    }

    private companion object {
        const val KEY_DRAFT_PIN = "draft_pin"
        const val KEY_DRAFT_REC_QUESTIONS = "draft_rec_questions"
        const val KEY_DRAFT_REC_ANSWERS = "draft_rec_answers"
    }
}
