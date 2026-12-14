package com.nijika21.yourmoney.ui.security

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.security.AppGateState
import com.nijika21.yourmoney.data.security.AppLockManager
import com.nijika21.yourmoney.data.security.RecoveryPair
import com.nijika21.yourmoney.data.security.SecurityStore
import com.nijika21.yourmoney.data.security.SecurityStoreCorruptException
import com.nijika21.yourmoney.data.security.VerifyPinResult
import com.nijika21.yourmoney.data.security.VerifyRecoveryResult
import com.nijika21.yourmoney.domain.security.PinCrypto
import com.nijika21.yourmoney.domain.security.RecoveryMatcher
import com.nijika21.yourmoney.platform.biometric.HardwareBiometricAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class PinGateUiState(
    val ready: Boolean = false,
    val enteredDigits: String = "",
    val verifying: Boolean = false,
    val errorText: String? = null,
    val shakeTick: Int = 0,
    val lockoutRemainingSeconds: Long = 0L,
    val biometricEnabled: Boolean = false,
    val biometricAvailable: Boolean = false,
)

data class SecuritySettingsUiState(
    val hasPin: Boolean = false,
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
    val tutorialPending: StateFlow<Boolean> = securityStore.tutorialPending

    private val _pinGate = MutableStateFlow(PinGateUiState())
    val pinGate: StateFlow<PinGateUiState> = _pinGate.asStateFlow()

    private val _settings = MutableStateFlow(SecuritySettingsUiState())
    val settings: StateFlow<SecuritySettingsUiState> = _settings.asStateFlow()

    private val _recovery = MutableStateFlow(RecoveryVerifyUiState())
    val recovery: StateFlow<RecoveryVerifyUiState> = _recovery.asStateFlow()

    private var pinLockUntilMs: Long = 0L
    private var recLockUntilMs: Long = 0L
    private var tickerJob: Job? = null
    private var mutationInFlight: Boolean = false

    init {
        refreshAll()
    }

    fun refreshAll() {
        viewModelScope.launch {
            val bioAvail = biometricAuth.isStrongBiometricAvailable()
            val snap = try {
                withContext(Dispatchers.IO) { securityStore.readSnapshot() }
            } catch (_: SecurityStoreCorruptException) {
                _pinGate.update {
                    it.copy(
                        ready = true,
                        biometricAvailable = false,
                        biometricEnabled = false,
                        errorText = "Data keamanan tidak dapat dibaca. Hapus semua data melalui Lupa PIN.",
                    )
                }
                return@launch
            }

            pinLockUntilMs = snap.pinLockoutUntilElapsedMs
            recLockUntilMs = snap.recoveryLockoutUntilElapsedMs
            val rec = snap.record

            _pinGate.update {
                it.copy(
                    ready = true,
                    lockoutRemainingSeconds = snap.pinLockoutRemainingSeconds,
                    biometricAvailable = bioAvail,
                    biometricEnabled = rec.biometricEnabled && bioAvail,
                )
            }
            _settings.value = SecuritySettingsUiState(
                hasPin = rec.hasPin,
                biometricAvailable = bioAvail,
                biometricEnabled = rec.biometricEnabled && bioAvail,
                autoLockSeconds = rec.autoLockSeconds,
                lastBackupAtMillis = rec.lastBackupAtMillis,
                recoveryQuestions = rec.recoveryPairs.map { it.question },
            )
            _recovery.update {
                it.copy(
                    questions = rec.recoveryPairs.map { p -> p.question },
                    lockoutRemainingSeconds = snap.recoveryLockoutRemainingSeconds,
                )
            }
            ensureTickerRunning()
        }
    }

    fun appendPinDigit(digit: Char) {
        val cur = _pinGate.value
        if (cur.verifying || cur.lockoutRemainingSeconds > 0L) return
        if (cur.enteredDigits.length >= PinCrypto.PIN_LENGTH) return
        val next = cur.enteredDigits + digit
        _pinGate.update { it.copy(enteredDigits = next, errorText = null) }
        if (next.length == PinCrypto.PIN_LENGTH) {
            verifyEnteredPin(next)
        }
    }

    fun backspacePin() {
        val cur = _pinGate.value
        if (cur.verifying || cur.enteredDigits.isEmpty()) return
        _pinGate.update { it.copy(enteredDigits = it.enteredDigits.dropLast(1), errorText = null) }
    }

    fun onBiometricSuccess() {
        viewModelScope.launch {
            val allowed = try {
                withContext(Dispatchers.IO) { securityStore.resetPinFailuresOnBiometricUnlock() }
            } catch (_: SecurityStoreCorruptException) {
                false
            }
            if (!allowed) {
                refreshAll()
                return@launch
            }
            pinLockUntilMs = 0L
            _pinGate.update {
                it.copy(enteredDigits = "", errorText = null, lockoutRemainingSeconds = 0L)
            }
            lockManager.markUnlocked()
        }
    }

    private fun verifyEnteredPin(pin: String) {
        _pinGate.update { it.copy(verifying = true) }
        viewModelScope.launch {
            val result = try {
                withContext(Dispatchers.Default) { securityStore.verifyPin(pin) }
            } catch (_: SecurityStoreCorruptException) {
                _pinGate.update {
                    it.copy(
                        enteredDigits = "",
                        verifying = false,
                        errorText = "Data keamanan tidak dapat dibaca.",
                    )
                }
                return@launch
            }
            when (result) {
                VerifyPinResult.Success -> {
                    pinLockUntilMs = 0L
                    _pinGate.update {
                        it.copy(
                            enteredDigits = "",
                            verifying = false,
                            errorText = null,
                            lockoutRemainingSeconds = 0L,
                        )
                    }
                    lockManager.markUnlocked()
                }

                is VerifyPinResult.Wrong -> {
                    _pinGate.update {
                        it.copy(
                            enteredDigits = "",
                            verifying = false,
                            errorText = "PIN salah. Tersisa ${result.attemptsRemainingBeforeLockout} percobaan.",
                            shakeTick = it.shakeTick + 1,
                        )
                    }
                }

                is VerifyPinResult.LockedOut -> {
                    pinLockUntilMs = SystemClock.elapsedRealtime() + result.remainingSeconds * 1000L
                    _pinGate.update {
                        it.copy(
                            enteredDigits = "",
                            verifying = false,
                            errorText = null,
                            lockoutRemainingSeconds = result.remainingSeconds,
                            shakeTick = it.shakeTick + 1,
                        )
                    }
                    ensureTickerRunning()
                }
            }
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { securityStore.setBiometricEnabled(enabled) } }
            refreshAll()
        }
    }

    fun setAutoLockSeconds(seconds: Int) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { securityStore.setAutoLockSeconds(seconds) } }
            refreshAll()
        }
    }

    suspend fun verifyCurrentPin(pin: String): VerifyPinResult = try {
        val result = withContext(Dispatchers.Default) { securityStore.verifyPin(pin) }
        if (result is VerifyPinResult.LockedOut) {
            pinLockUntilMs = SystemClock.elapsedRealtime() + result.remainingSeconds * 1000L
            _pinGate.update { it.copy(lockoutRemainingSeconds = result.remainingSeconds) }
            ensureTickerRunning()
        }
        result
    } catch (_: SecurityStoreCorruptException) {
        VerifyPinResult.Wrong(0)
    }

    fun saveNewPin(pin: String, onDone: () -> Unit) {
        if (mutationInFlight) return
        mutationInFlight = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.Default) { securityStore.setPin(pin) }
                refreshAll()
                onDone()
            } finally {
                mutationInFlight = false
            }
        }
    }

    fun saveRecoveryPairs(pairs: List<RecoveryPair>, onDone: () -> Unit) {
        if (mutationInFlight) return
        mutationInFlight = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { securityStore.setRecoveryPairs(pairs) }
                refreshAll()
                onDone()
            } finally {
                mutationInFlight = false
            }
        }
    }

    fun completeQuickPinMigration(pin: String, pairs: List<RecoveryPair>) {
        if (mutationInFlight) return
        mutationInFlight = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.Default) {
                    securityStore.setPinWithRecovery(pin, pairs)
                    securityStore.setSetupCompleted(true)
                }
                refreshAll()
                lockManager.markUnlocked()
            } finally {
                mutationInFlight = false
            }
        }
    }

    fun skipQuickPinMigration() {
        if (mutationInFlight) return
        mutationInFlight = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { securityStore.setSetupCompleted(true) }
                refreshAll()
                lockManager.markUnlocked()
            } finally {
                mutationInFlight = false
            }
        }
    }

    fun setupPinWithRecovery(pin: String, pairs: List<RecoveryPair>, onDone: () -> Unit) {
        if (mutationInFlight) return
        mutationInFlight = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.Default) { securityStore.setPinWithRecovery(pin, pairs) }
                refreshAll()
                onDone()
            } finally {
                mutationInFlight = false
            }
        }
    }

    fun disablePin(onDone: () -> Unit) {
        if (mutationInFlight) return
        mutationInFlight = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { securityStore.clearPinAndRecovery() }
                refreshAll()
                onDone()
            } finally {
                mutationInFlight = false
            }
        }
    }

    fun markTutorialDone() {
        securityStore.setTutorialPending(false)
    }

    fun replayTutorial() {
        securityStore.setTutorialPending(true)
    }

    fun resetPinFromRecovery(newPin: String, onDone: () -> Unit) {
        if (mutationInFlight) return
        mutationInFlight = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.Default) { securityStore.setPin(newPin) }
                refreshAll()
                lockManager.markUnlocked()
                onDone()
            } finally {
                mutationInFlight = false
            }
        }
    }

    fun updateRecoveryAnswer(index: Int, value: String) {
        _recovery.update { cur ->
            if (index !in cur.answers.indices) return@update cur
            val updated = cur.answers.toMutableList()
            updated[index] = value
            cur.copy(answers = updated, errorText = null)
        }
    }

    fun submitRecoveryAnswers(onVerified: () -> Unit) {
        val snapshot = _recovery.value
        if (snapshot.verifying || snapshot.lockoutRemainingSeconds > 0L) return
        if (snapshot.answers.any { RecoveryMatcher.normalize(it).isEmpty() }) {
            _recovery.update { it.copy(errorText = "Lengkapi ketiga jawaban terlebih dahulu.") }
            return
        }
        _recovery.update { it.copy(verifying = true, errorText = null) }
        viewModelScope.launch {
            val result = try {
                withContext(Dispatchers.IO) { securityStore.verifyRecoveryAnswers(snapshot.answers) }
            } catch (_: SecurityStoreCorruptException) {
                _recovery.update {
                    it.copy(verifying = false, errorText = "Data keamanan tidak dapat dibaca. Gunakan opsi Hapus semua data.")
                }
                return@launch
            }
            when (result) {
                VerifyRecoveryResult.Success -> {
                    recLockUntilMs = 0L
                    _recovery.update {
                        it.copy(
                            answers = listOf("", "", ""),
                            verifying = false,
                            errorText = null,
                            lockoutRemainingSeconds = 0L,
                        )
                    }
                    onVerified()
                }

                is VerifyRecoveryResult.Wrong -> {
                    if (result.remainingSecondsIfLocked > 0L) {
                        recLockUntilMs = SystemClock.elapsedRealtime() + result.remainingSecondsIfLocked * 1000L
                    }
                    _recovery.update {
                        it.copy(
                            verifying = false,
                            lockoutRemainingSeconds = result.remainingSecondsIfLocked,
                            errorText = if (result.remainingSecondsIfLocked > 0L) null else "Satu atau lebih jawaban tidak sesuai.",
                        )
                    }
                    ensureTickerRunning()
                }
            }
        }
    }

    fun emergencyWipe(onRestartApp: () -> Unit) {
        if (_recovery.value.wiping) return
        _recovery.update { it.copy(wiping = true) }
        viewModelScope.launch {
            lockManager.emergencyWipeAllData()
            onRestartApp()
        }
    }

    /** Counts down active lockouts locally from elapsedRealtime without hitting Keystore every second. */
    private fun ensureTickerRunning() {
        if (pinLockUntilMs <= 0L && recLockUntilMs <= 0L) {
            tickerJob?.cancel()
            tickerJob = null
            return
        }
        if (tickerJob?.isActive == true) return
        tickerJob = viewModelScope.launch {
            while (pinLockUntilMs > 0L || recLockUntilMs > 0L) {
                delay(1000L)
                val now = SystemClock.elapsedRealtime()
                val pinRem = if (pinLockUntilMs > 0L) ((pinLockUntilMs - now).coerceAtLeast(0L) + 999L) / 1000L else 0L
                val recRem = if (recLockUntilMs > 0L) ((recLockUntilMs - now).coerceAtLeast(0L) + 999L) / 1000L else 0L
                if (pinRem == 0L) pinLockUntilMs = 0L
                if (recRem == 0L) recLockUntilMs = 0L
                _pinGate.update { it.copy(lockoutRemainingSeconds = pinRem) }
                _recovery.update { it.copy(lockoutRemainingSeconds = recRem) }
            }
            // Clear expired lockout timestamps once on boundary.
            runCatching { withContext(Dispatchers.IO) { securityStore.readSnapshot() } }
            tickerJob = null
        }
    }
}
