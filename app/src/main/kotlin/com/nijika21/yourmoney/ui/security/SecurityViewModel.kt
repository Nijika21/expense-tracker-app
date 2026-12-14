package com.nijika21.yourmoney.ui.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.security.AppGateState
import com.nijika21.yourmoney.data.security.AppLockManager
import com.nijika21.yourmoney.data.security.RecoveryPair
import com.nijika21.yourmoney.data.security.SecurityStore
import com.nijika21.yourmoney.data.security.VerifyPinResult
import com.nijika21.yourmoney.data.security.VerifyRecoveryResult
import com.nijika21.yourmoney.domain.security.PinCrypto
import com.nijika21.yourmoney.domain.security.RecoveryMatcher
import com.nijika21.yourmoney.platform.biometric.HardwareBiometricAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class PinGateUiState(
    val enteredDigits: String = "",
    val verifying: Boolean = false,
    val errorText: String? = null,
    val shakeTick: Int = 0,
    val lockoutRemainingSeconds: Long = 0L,
    val biometricEnabled: Boolean = false,
    val biometricAvailable: Boolean = false,
)

data class SecuritySettingsUiState(
    val biometricAvailable: Boolean = false,
    val biometricEnabled: Boolean = false,
    val autoLockSeconds: Int = 30,
    val lastBackupAtMillis: Long = 0L,
    val recoveryQuestions: List<String> = emptyList(),
)

data class RecoveryVerifyUiState(
    val questions: List<String> = emptyList(),
    val answers: List<String> = listOf("", "", ""),
    val errorText: String? = null,
    val lockoutRemainingSeconds: Long = 0L,
    val verifying: Boolean = false,
    val wiping: Boolean = false,
)

@HiltViewModel
class SecurityViewModel @Inject constructor(
    private val securityStore: SecurityStore,
    private val lockManager: AppLockManager,
    val biometricAuth: HardwareBiometricAuth,
) : ViewModel() {

    val gateState: StateFlow<AppGateState> = lockManager.gateState

    private val _pinGate = MutableStateFlow(PinGateUiState())
    val pinGate: StateFlow<PinGateUiState> = _pinGate.asStateFlow()

    private val _settings = MutableStateFlow(SecuritySettingsUiState())
    val settings: StateFlow<SecuritySettingsUiState> = _settings.asStateFlow()

    private val _recovery = MutableStateFlow(RecoveryVerifyUiState())
    val recovery: StateFlow<RecoveryVerifyUiState> = _recovery.asStateFlow()

    init {
        refreshAll()
        startLockoutTicker()
    }

    fun refreshAll() {
        viewModelScope.launch {
            val rec = withContext(Dispatchers.IO) { securityStore.read() }
            val bioAvail = biometricAuth.isStrongBiometricAvailable()
            val pinLock = withContext(Dispatchers.IO) { securityStore.pinLockoutRemainingSeconds() }
            val recLock = withContext(Dispatchers.IO) { securityStore.recoveryLockoutRemainingSeconds() }

            _pinGate.value = _pinGate.value.copy(
                lockoutRemainingSeconds = pinLock,
                biometricAvailable = bioAvail,
                biometricEnabled = rec.biometricEnabled && bioAvail,
            )
            _settings.value = SecuritySettingsUiState(
                biometricAvailable = bioAvail,
                biometricEnabled = rec.biometricEnabled && bioAvail,
                autoLockSeconds = rec.autoLockSeconds,
                lastBackupAtMillis = rec.lastBackupAtMillis,
                recoveryQuestions = rec.recoveryPairs.map { it.question },
            )
            _recovery.value = _recovery.value.copy(
                questions = rec.recoveryPairs.map { it.question },
                lockoutRemainingSeconds = recLock,
            )
        }
    }

    fun appendPinDigit(digit: Char) {
        val cur = _pinGate.value
        if (cur.verifying || cur.lockoutRemainingSeconds > 0L) return
        if (cur.enteredDigits.length >= PinCrypto.PIN_LENGTH) return
        val next = cur.enteredDigits + digit
        _pinGate.value = cur.copy(enteredDigits = next, errorText = null)
        if (next.length == PinCrypto.PIN_LENGTH) {
            verifyEnteredPin(next)
        }
    }

    fun backspacePin() {
        val cur = _pinGate.value
        if (cur.verifying || cur.enteredDigits.isEmpty()) return
        _pinGate.value = cur.copy(enteredDigits = cur.enteredDigits.dropLast(1), errorText = null)
    }

    fun onBiometricSuccess() {
        _pinGate.value = _pinGate.value.copy(enteredDigits = "", errorText = null)
        lockManager.markUnlocked()
    }

    private fun verifyEnteredPin(pin: String) {
        _pinGate.value = _pinGate.value.copy(verifying = true)
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) { securityStore.verifyPin(pin) }
            when (result) {
                VerifyPinResult.Success -> {
                    _pinGate.value = _pinGate.value.copy(
                        enteredDigits = "",
                        verifying = false,
                        errorText = null,
                        lockoutRemainingSeconds = 0L,
                    )
                    lockManager.markUnlocked()
                }

                is VerifyPinResult.Wrong -> {
                    _pinGate.value = _pinGate.value.copy(
                        enteredDigits = "",
                        verifying = false,
                        errorText = "PIN salah · sisa ${result.attemptsRemainingBeforeLockout} percobaan",
                        shakeTick = _pinGate.value.shakeTick + 1,
                    )
                }

                is VerifyPinResult.LockedOut -> {
                    _pinGate.value = _pinGate.value.copy(
                        enteredDigits = "",
                        verifying = false,
                        errorText = null,
                        lockoutRemainingSeconds = result.remainingSeconds,
                        shakeTick = _pinGate.value.shakeTick + 1,
                    )
                }
            }
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { securityStore.setBiometricEnabled(enabled) }
            refreshAll()
        }
    }

    fun setAutoLockSeconds(seconds: Int) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { securityStore.setAutoLockSeconds(seconds) }
            refreshAll()
        }
    }

    suspend fun verifyCurrentPin(pin: String): VerifyPinResult =
        withContext(Dispatchers.Default) { securityStore.verifyPin(pin) }

    fun saveNewPin(pin: String, onDone: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.Default) { securityStore.setPin(pin) }
            refreshAll()
            onDone()
        }
    }

    fun saveRecoveryPairs(pairs: List<RecoveryPair>, onDone: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { securityStore.setRecoveryPairs(pairs) }
            refreshAll()
            onDone()
        }
    }

    fun completeQuickPinMigration(pin: String, pairs: List<RecoveryPair>) {
        viewModelScope.launch {
            withContext(Dispatchers.Default) {
                securityStore.setPin(pin)
                securityStore.setRecoveryPairs(pairs)
                securityStore.setSetupCompleted(true)
            }
            refreshAll()
            lockManager.markUnlocked()
        }
    }

    fun resetPinFromRecovery(newPin: String, onDone: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.Default) { securityStore.setPin(newPin) }
            refreshAll()
            lockManager.markUnlocked()
            onDone()
        }
    }

    fun updateRecoveryAnswer(index: Int, value: String) {
        val updated = _recovery.value.answers.toMutableList()
        if (index in updated.indices) {
            updated[index] = value
            _recovery.value = _recovery.value.copy(answers = updated, errorText = null)
        }
    }

    fun submitRecoveryAnswers(onVerified: () -> Unit) {
        val cur = _recovery.value
        if (cur.verifying || cur.lockoutRemainingSeconds > 0L) return
        if (cur.answers.any { RecoveryMatcher.normalize(it).isEmpty() }) {
            _recovery.value = cur.copy(errorText = "Isi ketiga jawaban terlebih dahulu.")
            return
        }
        _recovery.value = cur.copy(verifying = true, errorText = null)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { securityStore.verifyRecoveryAnswers(cur.answers) }
            when (result) {
                VerifyRecoveryResult.Success -> {
                    _recovery.value = cur.copy(
                        answers = listOf("", "", ""),
                        verifying = false,
                        errorText = null,
                    )
                    onVerified()
                }

                is VerifyRecoveryResult.Wrong -> {
                    _recovery.value = cur.copy(
                        verifying = false,
                        lockoutRemainingSeconds = result.remainingSecondsIfLocked,
                        errorText = if (result.remainingSecondsIfLocked > 0L) null else "Ada jawaban yang belum cocok.",
                    )
                }
            }
        }
    }

    fun emergencyWipe(onDone: () -> Unit) {
        if (_recovery.value.wiping) return
        _recovery.value = _recovery.value.copy(wiping = true)
        viewModelScope.launch {
            lockManager.emergencyWipeAllData()
            _recovery.value = RecoveryVerifyUiState()
            refreshAll()
            onDone()
        }
    }

    private fun startLockoutTicker() {
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                val pinRem = _pinGate.value.lockoutRemainingSeconds
                if (pinRem > 0L) {
                    val fresh = withContext(Dispatchers.IO) { securityStore.pinLockoutRemainingSeconds() }
                    _pinGate.value = _pinGate.value.copy(lockoutRemainingSeconds = fresh)
                }
                val recRem = _recovery.value.lockoutRemainingSeconds
                if (recRem > 0L) {
                    val fresh = withContext(Dispatchers.IO) { securityStore.recoveryLockoutRemainingSeconds() }
                    _recovery.value = _recovery.value.copy(lockoutRemainingSeconds = fresh)
                }
            }
        }
    }
}
