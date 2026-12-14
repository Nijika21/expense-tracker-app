package com.nijika21.yourmoney.ui.setup

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.data.security.AppLockManager
import com.nijika21.yourmoney.data.security.RecoveryPair
import com.nijika21.yourmoney.data.security.SecurityStore
import com.nijika21.yourmoney.domain.model.WalletWithBalance
import com.nijika21.yourmoney.platform.alarm.ReminderScheduler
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
import javax.inject.Inject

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
    val wallets: List<WalletWithBalance> = emptyList(),
    val saldoInputs: Map<String, String> = emptyMap(),
    val finishing: Boolean = false,
    val errorText: String? = null,
) {
    val hasAnyOpeningBalance: Boolean
        get() = saldoInputs.values.any { (it.toLongOrNull() ?: 0L) > 0L }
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
) : ViewModel() {

    private val _uiState = MutableStateFlow(SetupWizardUiState())
    val uiState: StateFlow<SetupWizardUiState> = _uiState.asStateFlow()

    private var draftPin: String = ""
    private var draftRecovery: List<RecoveryPair> = emptyList()
    private var refreshJob: Job? = null

    init {
        viewModelScope.launch {
            runCatching { ledger.seedWalletsIfEmpty() }
            val wallets = runCatching { ledger.observeWallets().first() }.getOrDefault(emptyList())
            _uiState.update {
                it.copy(
                    wallets = wallets,
                    saldoInputs = wallets.associate { w -> w.wallet.id to "" },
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
        _uiState.update { it.copy(pageIndex = index.coerceIn(0, PAGE_COUNT - 1), errorText = null) }
    }

    fun setDraftPinWithRecovery(pin: String, pairs: List<RecoveryPair>) {
        draftPin = pin
        draftRecovery = pairs
        _uiState.update {
            it.copy(
                draftPinSet = true,
                readiness = it.readiness.copy(pinConfigured = true),
                pageIndex = 3,
                errorText = null,
            )
        }
    }

    fun clearDraftPin() {
        draftPin = ""
        draftRecovery = emptyList()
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
            _uiState.update {
                it.copy(
                    restoredFromBackup = true,
                    wallets = wallets,
                    pageIndex = 1,
                )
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
                val restored = _uiState.value.restoredFromBackup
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
                if (!restored) {
                    for ((walletId, digits) in _uiState.value.saldoInputs) {
                        val amount = digits.toLongOrNull() ?: 0L
                        if (amount > 0L) {
                            runCatching { ledger.setSaldoAwal(walletId, amount) }
                        }
                    }
                }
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

    companion object {
        const val PAGE_COUNT = 4
    }
}
