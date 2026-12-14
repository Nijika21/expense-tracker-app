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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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
    val step: Int = 1,
    val readiness: ReadinessStatus = ReadinessStatus(),
    val wallets: List<WalletWithBalance> = emptyList(),
    val saldoInputs: Map<String, String> = emptyMap(),
    val finishing: Boolean = false,
)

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

    init {
        viewModelScope.launch {
            runCatching { ledger.seedWalletsIfEmpty() }
            val wallets = ledger.observeWallets().first()
            _uiState.value = _uiState.value.copy(
                wallets = wallets,
                saldoInputs = wallets.associate { it.wallet.id to "" },
            )
            refreshReadiness()
        }
    }

    fun refreshReadiness() {
        val postNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val rec = securityStore.read()
        _uiState.value = _uiState.value.copy(
            readiness = ReadinessStatus(
                dbEncrypted = true,
                pinConfigured = rec.hasPin || draftPin.length == 6,
                notificationListenerGranted = TxNotificationListenerService.isEnabled(context),
                postNotificationsGranted = postNotif,
                exactAlarmGranted = scheduler.canScheduleExactAlarms(),
                usageAccessGranted = foregroundMonitor.hasUsageAccess(),
                batteryUnrestricted = batteryHelper.isIgnoringBatteryOptimizations(),
                oemTip = batteryHelper.oemBatteryTip(),
            ),
        )
    }

    fun nextStep() {
        _uiState.value = _uiState.value.copy(step = (_uiState.value.step + 1).coerceAtMost(TOTAL_STEPS))
        refreshReadiness()
    }

    fun prevStep() {
        _uiState.value = _uiState.value.copy(step = (_uiState.value.step - 1).coerceAtLeast(1))
    }

    fun setDraftPin(pin: String) {
        draftPin = pin
        nextStep()
    }

    fun setDraftRecovery(pairs: List<RecoveryPair>) {
        draftRecovery = pairs
        nextStep()
    }

    fun updateSaldoInput(walletId: String, raw: String) {
        val clean = raw.filter(Char::isDigit).trimStart('0').take(12)
        _uiState.value = _uiState.value.copy(
            saldoInputs = _uiState.value.saldoInputs + (walletId to clean),
        )
    }

    fun finishSetup() {
        if (_uiState.value.finishing) return
        _uiState.value = _uiState.value.copy(finishing = true)
        viewModelScope.launch {
            withContext(Dispatchers.Default) {
                if (draftPin.length == 6) securityStore.setPin(draftPin)
                if (draftRecovery.size == 3) securityStore.setRecoveryPairs(draftRecovery)
                securityStore.setSetupCompleted(true)
            }
            for ((walletId, digits) in _uiState.value.saldoInputs) {
                val amount = digits.toLongOrNull() ?: 0L
                if (amount > 0L) {
                    runCatching { ledger.setSaldoAwal(walletId, amount) }
                }
            }
            lockManager.markUnlocked()
        }
    }

    companion object {
        const val TOTAL_STEPS = 7
    }
}
