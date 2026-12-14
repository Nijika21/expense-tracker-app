package com.nijika21.yourmoney.data.security

import android.content.Context
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.nijika21.yourmoney.domain.security.PinCrypto
import com.nijika21.yourmoney.domain.security.RecoveryMatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

class SecurityStoreCorruptException(message: String, cause: Throwable? = null) :
    IllegalStateException(message, cause)

@Serializable
data class RecoveryPair(
    val question: String,
    val answer: String,
)

@Serializable
data class SecurityRecord(
    val pinSaltBase64: String = "",
    val pinVerifierBase64: String = "",
    val pinIterations: Int = PinCrypto.ITERATIONS,
    val recoveryPairs: List<RecoveryPair> = emptyList(),
    val biometricEnabled: Boolean = false,
    val autoLockSeconds: Int = DEFAULT_AUTO_LOCK_SECONDS,
    val pinFailedAttempts: Int = 0,
    val pinLockoutUntilElapsedMs: Long = 0L,
    val pinLockoutDurationMs: Long = 0L,
    val pinLockoutSavedElapsedMs: Long = 0L,
    val recoveryFailedAttempts: Int = 0,
    val recoveryLockoutUntilElapsedMs: Long = 0L,
    val recoveryLockoutDurationMs: Long = 0L,
    val recoveryLockoutSavedElapsedMs: Long = 0L,
    val setupCompleted: Boolean = false,
    val lastBackupAtMillis: Long = 0L,
) {
    val hasPin: Boolean
        get() = pinSaltBase64.isNotEmpty() && pinVerifierBase64.isNotEmpty()

    companion object {
        const val DEFAULT_AUTO_LOCK_SECONDS = 30
    }
}

data class SecuritySnapshot(
    val record: SecurityRecord,
    val pinLockoutRemainingSeconds: Long,
    val recoveryLockoutRemainingSeconds: Long,
    val pinLockoutUntilElapsedMs: Long,
    val recoveryLockoutUntilElapsedMs: Long,
)

sealed interface VerifyPinResult {
    data object Success : VerifyPinResult
    data class Wrong(val attemptsRemainingBeforeLockout: Int) : VerifyPinResult
    data class LockedOut(val remainingSeconds: Long) : VerifyPinResult
}

sealed interface VerifyRecoveryResult {
    data object Success : VerifyRecoveryResult
    data class Wrong(val remainingSecondsIfLocked: Long) : VerifyRecoveryResult
}

/** Keystore AES-256-GCM encrypted store for PIN verifier, recovery answers, lockout, and security prefs. */
@Singleton
class SecurityStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Any()

    // Lock-free volatile cache so MainActivity.onStart() never blocks on Keystore IPC.
    @Volatile
    private var cachedHasPin: Boolean? = null

    @Volatile
    private var cachedAutoLockSeconds: Int = SecurityRecord.DEFAULT_AUTO_LOCK_SECONDS

    private val _dismissedBannerMonth = MutableStateFlow(prefs.getString(KEY_DISMISSED_BANNER_YM, null))
    val dismissedBannerMonth: StateFlow<String?> = _dismissedBannerMonth.asStateFlow()

    private val _tutorialPending = MutableStateFlow(prefs.getBoolean(KEY_TUTORIAL_PENDING, false))
    val tutorialPending: StateFlow<Boolean> = _tutorialPending.asStateFlow()

    fun dismissBannerMonth(yearMonth: String) {
        prefs.edit().putString(KEY_DISMISSED_BANNER_YM, yearMonth).apply()
        _dismissedBannerMonth.value = yearMonth
    }

    fun setTutorialPending(pending: Boolean) {
        prefs.edit().putBoolean(KEY_TUTORIAL_PENDING, pending).apply()
        _tutorialPending.value = pending
    }

    fun hasPinCached(): Boolean = cachedHasPin ?: prefs.getBoolean(KEY_HAS_PIN_HINT, false)

    fun autoLockSecondsCached(): Int = cachedAutoLockSeconds

    fun read(): SecurityRecord = synchronized(lock) { readLocked() }

    /** Single Keystore decryption returning record + resolved lockout timers. */
    fun readSnapshot(): SecuritySnapshot = synchronized(lock) {
        var rec = readLocked()
        var pinUntil = rec.pinLockoutUntilElapsedMs
        val pinRemMs = computeRemainingLockoutMs(
            untilElapsed = rec.pinLockoutUntilElapsedMs,
            savedElapsed = rec.pinLockoutSavedElapsedMs,
            durationMs = rec.pinLockoutDurationMs,
            onRebootRebase = { newUntil, newSaved ->
                pinUntil = newUntil
                rec = rec.copy(pinLockoutUntilElapsedMs = newUntil, pinLockoutSavedElapsedMs = newSaved)
                writeLocked(rec)
            },
            onExpired = {
                pinUntil = 0L
                rec = rec.copy(
                    pinLockoutUntilElapsedMs = 0L,
                    pinLockoutDurationMs = 0L,
                    pinLockoutSavedElapsedMs = 0L,
                )
                writeLocked(rec)
            },
        )
        var recUntil = rec.recoveryLockoutUntilElapsedMs
        val recRemMs = computeRemainingLockoutMs(
            untilElapsed = rec.recoveryLockoutUntilElapsedMs,
            savedElapsed = rec.recoveryLockoutSavedElapsedMs,
            durationMs = rec.recoveryLockoutDurationMs,
            onRebootRebase = { newUntil, newSaved ->
                recUntil = newUntil
                rec = rec.copy(recoveryLockoutUntilElapsedMs = newUntil, recoveryLockoutSavedElapsedMs = newSaved)
                writeLocked(rec)
            },
            onExpired = {
                recUntil = 0L
                rec = rec.copy(
                    recoveryLockoutUntilElapsedMs = 0L,
                    recoveryLockoutDurationMs = 0L,
                    recoveryLockoutSavedElapsedMs = 0L,
                )
                writeLocked(rec)
            },
        )
        SecuritySnapshot(
            record = rec,
            pinLockoutRemainingSeconds = (pinRemMs + 999L) / 1000L,
            recoveryLockoutRemainingSeconds = (recRemMs + 999L) / 1000L,
            pinLockoutUntilElapsedMs = if (pinRemMs > 0L) pinUntil else 0L,
            recoveryLockoutUntilElapsedMs = if (recRemMs > 0L) recUntil else 0L,
        )
    }

    fun setPin(pin: String) {
        // Run PBKDF2 off-lock so foreground lifecycle checks never contend with 120k iterations.
        val salt = PinCrypto.generateSalt()
        val verifier = PinCrypto.deriveVerifier(pin, salt)
        try {
            val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
            val verifierB64 = Base64.encodeToString(verifier, Base64.NO_WRAP)
            synchronized(lock) {
                val current = readLocked()
                writeLocked(
                    current.copy(
                        pinSaltBase64 = saltB64,
                        pinVerifierBase64 = verifierB64,
                        pinIterations = PinCrypto.ITERATIONS,
                        pinFailedAttempts = 0,
                        pinLockoutUntilElapsedMs = 0L,
                        pinLockoutDurationMs = 0L,
                        pinLockoutSavedElapsedMs = 0L,
                    ),
                )
            }
        } finally {
            Arrays.fill(salt, 0)
            Arrays.fill(verifier, 0)
        }
    }

    fun setRecoveryPairs(pairs: List<RecoveryPair>) = synchronized(lock) {
        require(pairs.size == 3) { "Exactly 3 recovery questions are required" }
        val normalized = pairs.map { RecoveryPair(it.question.trim(), RecoveryMatcher.normalize(it.answer)) }
        writeLocked(
            readLocked().copy(
                recoveryPairs = normalized,
                recoveryFailedAttempts = 0,
                recoveryLockoutUntilElapsedMs = 0L,
                recoveryLockoutDurationMs = 0L,
                recoveryLockoutSavedElapsedMs = 0L,
            ),
        )
    }

    /** Atomically stores PIN verifier and 3 normalized recovery questions in one write. */
    fun setPinWithRecovery(pin: String, pairs: List<RecoveryPair>) {
        require(pairs.size == 3) { "Exactly 3 recovery questions are required" }
        val normalized = pairs.map { RecoveryPair(it.question.trim(), RecoveryMatcher.normalize(it.answer)) }
        val salt = PinCrypto.generateSalt()
        val verifier = PinCrypto.deriveVerifier(pin, salt)
        try {
            val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
            val verifierB64 = Base64.encodeToString(verifier, Base64.NO_WRAP)
            synchronized(lock) {
                val current = readLocked()
                writeLocked(
                    current.copy(
                        pinSaltBase64 = saltB64,
                        pinVerifierBase64 = verifierB64,
                        pinIterations = PinCrypto.ITERATIONS,
                        recoveryPairs = normalized,
                        pinFailedAttempts = 0,
                        pinLockoutUntilElapsedMs = 0L,
                        pinLockoutDurationMs = 0L,
                        pinLockoutSavedElapsedMs = 0L,
                        recoveryFailedAttempts = 0,
                        recoveryLockoutUntilElapsedMs = 0L,
                        recoveryLockoutDurationMs = 0L,
                        recoveryLockoutSavedElapsedMs = 0L,
                    ),
                )
            }
        } finally {
            Arrays.fill(salt, 0)
            Arrays.fill(verifier, 0)
        }
    }

    /** Removes PIN, recovery pairs, and biometric toggle when disabling PIN lock. */
    fun clearPinAndRecovery() = synchronized(lock) {
        writeLocked(
            readLocked().copy(
                pinSaltBase64 = "",
                pinVerifierBase64 = "",
                recoveryPairs = emptyList(),
                biometricEnabled = false,
                pinFailedAttempts = 0,
                pinLockoutUntilElapsedMs = 0L,
                pinLockoutDurationMs = 0L,
                pinLockoutSavedElapsedMs = 0L,
                recoveryFailedAttempts = 0,
                recoveryLockoutUntilElapsedMs = 0L,
                recoveryLockoutDurationMs = 0L,
                recoveryLockoutSavedElapsedMs = 0L,
            ),
        )
    }

    fun setSetupCompleted(completed: Boolean) = synchronized(lock) {
        writeLocked(readLocked().copy(setupCompleted = completed))
    }

    fun setBiometricEnabled(enabled: Boolean) = synchronized(lock) {
        writeLocked(readLocked().copy(biometricEnabled = enabled))
    }

    fun setAutoLockSeconds(seconds: Int) = synchronized(lock) {
        writeLocked(readLocked().copy(autoLockSeconds = seconds.coerceAtLeast(0)))
    }

    fun setLastBackupAtMillis(millis: Long) = synchronized(lock) {
        writeLocked(readLocked().copy(lastBackupAtMillis = millis))
    }

    /** Clears PIN failed attempt counter after a verified strong biometric unlock. */
    fun resetPinFailuresOnBiometricUnlock(): Boolean = synchronized(lock) {
        val snap = readSnapshot()
        if (snap.pinLockoutRemainingSeconds > 0L) return false
        val rec = snap.record
        if (rec.pinFailedAttempts > 0 || rec.pinLockoutUntilElapsedMs > 0L) {
            writeLocked(
                rec.copy(
                    pinFailedAttempts = 0,
                    pinLockoutUntilElapsedMs = 0L,
                    pinLockoutDurationMs = 0L,
                    pinLockoutSavedElapsedMs = 0L,
                ),
            )
        }
        true
    }

    /** Returns remaining PIN lockout seconds, resisting reboot/clock tampering. */
    fun pinLockoutRemainingSeconds(): Long = readSnapshot().pinLockoutRemainingSeconds

    fun verifyPin(pin: String): VerifyPinResult {
        val snap = readSnapshot()
        if (snap.pinLockoutRemainingSeconds > 0L) {
            return VerifyPinResult.LockedOut(snap.pinLockoutRemainingSeconds)
        }
        val rec = snap.record
        if (!rec.hasPin) return VerifyPinResult.Wrong(0)

        val salt = Base64.decode(rec.pinSaltBase64, Base64.NO_WRAP)
        val verifier = Base64.decode(rec.pinVerifierBase64, Base64.NO_WRAP)
        val matched = try {
            PinCrypto.verify(pin, salt, verifier, rec.pinIterations)
        } finally {
            Arrays.fill(salt, 0)
            Arrays.fill(verifier, 0)
        }

        if (matched && rec.pinFailedAttempts == 0 && rec.pinLockoutUntilElapsedMs == 0L) {
            return VerifyPinResult.Success
        }

        return synchronized(lock) {
            val latest = readLocked()
            if (matched) {
                writeLocked(
                    latest.copy(
                        pinFailedAttempts = 0,
                        pinLockoutUntilElapsedMs = 0L,
                        pinLockoutDurationMs = 0L,
                        pinLockoutSavedElapsedMs = 0L,
                    ),
                )
                VerifyPinResult.Success
            } else {
                val failed = latest.pinFailedAttempts + 1
                val cooldownMs = pinCooldownMillis(failed)
                val nowElapsed = SystemClock.elapsedRealtime()
                if (cooldownMs > 0L) {
                    writeLocked(
                        latest.copy(
                            pinFailedAttempts = failed,
                            pinLockoutUntilElapsedMs = nowElapsed + cooldownMs,
                            pinLockoutDurationMs = cooldownMs,
                            pinLockoutSavedElapsedMs = nowElapsed,
                        ),
                    )
                    VerifyPinResult.LockedOut(cooldownMs / 1000L)
                } else {
                    writeLocked(latest.copy(pinFailedAttempts = failed))
                    VerifyPinResult.Wrong((5 - failed).coerceAtLeast(1))
                }
            }
        }
    }

    fun recoveryLockoutRemainingSeconds(): Long = readSnapshot().recoveryLockoutRemainingSeconds

    fun verifyRecoveryAnswers(answers: List<String>): VerifyRecoveryResult = synchronized(lock) {
        val snap = readSnapshot()
        if (snap.recoveryLockoutRemainingSeconds > 0L) {
            return VerifyRecoveryResult.Wrong(snap.recoveryLockoutRemainingSeconds)
        }

        val rec = snap.record
        val expected = rec.recoveryPairs.map { it.answer }
        if (RecoveryMatcher.matchesAll(answers, expected)) {
            writeLocked(
                rec.copy(
                    recoveryFailedAttempts = 0,
                    recoveryLockoutUntilElapsedMs = 0L,
                    recoveryLockoutDurationMs = 0L,
                    recoveryLockoutSavedElapsedMs = 0L,
                ),
            )
            return VerifyRecoveryResult.Success
        }

        val failed = rec.recoveryFailedAttempts + 1
        val cooldownMs = when {
            failed >= 5 -> 15 * 60_000L
            failed >= 3 -> 5 * 60_000L
            else -> 0L
        }
        val nowElapsed = SystemClock.elapsedRealtime()
        if (cooldownMs > 0L) {
            writeLocked(
                rec.copy(
                    recoveryFailedAttempts = failed,
                    recoveryLockoutUntilElapsedMs = nowElapsed + cooldownMs,
                    recoveryLockoutDurationMs = cooldownMs,
                    recoveryLockoutSavedElapsedMs = nowElapsed,
                ),
            )
            return VerifyRecoveryResult.Wrong(cooldownMs / 1000L)
        }
        writeLocked(rec.copy(recoveryFailedAttempts = failed))
        return VerifyRecoveryResult.Wrong(0L)
    }

    /** Clears all security preferences and deletes the security Keystore alias (used in emergency wipe). */
    fun wipeAll() = synchronized(lock) {
        prefs.edit().clear().commit()
        cachedHasPin = false
        cachedAutoLockSeconds = SecurityRecord.DEFAULT_AUTO_LOCK_SECONDS
        _dismissedBannerMonth.value = null
        _tutorialPending.value = false
        runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (ks.containsAlias(KEY_ALIAS)) ks.deleteEntry(KEY_ALIAS)
        }
    }

    private fun readLocked(): SecurityRecord {
        val raw = prefs.getString(KEY_BLOB, null)
        if (raw == null) {
            cachedHasPin = false
            cachedAutoLockSeconds = SecurityRecord.DEFAULT_AUTO_LOCK_SECONDS
            return SecurityRecord()
        }
        val key = existingKeyOrNull()
            ?: throw SecurityStoreCorruptException("Kunci keamanan tidak tersedia di Keystore.")
        val decrypted = try {
            unwrap(raw, key)
        } catch (e: Exception) {
            throw SecurityStoreCorruptException("Gagal membuka data keamanan.", e)
        }
        val rec = try {
            json.decodeFromString<SecurityRecord>(decrypted.decodeToString())
        } catch (e: Exception) {
            throw SecurityStoreCorruptException("Format data keamanan rusak.", e)
        } finally {
            Arrays.fill(decrypted, 0)
        }
        cachedHasPin = rec.hasPin
        cachedAutoLockSeconds = rec.autoLockSeconds
        return rec
    }

    private fun writeLocked(record: SecurityRecord) {
        val plain = json.encodeToString(record).encodeToByteArray()
        try {
            prefs.edit()
                .putString(KEY_BLOB, wrap(plain))
                .putBoolean(KEY_HAS_PIN_HINT, record.hasPin)
                .commit()
            cachedHasPin = record.hasPin
            cachedAutoLockSeconds = record.autoLockSeconds
        } finally {
            Arrays.fill(plain, 0)
        }
    }

    private fun computeRemainingLockoutMs(
        untilElapsed: Long,
        savedElapsed: Long,
        durationMs: Long,
        onRebootRebase: (newUntil: Long, newSaved: Long) -> Unit,
        onExpired: () -> Unit,
    ): Long {
        if (durationMs <= 0L || untilElapsed <= 0L) return 0L
        val nowElapsed = SystemClock.elapsedRealtime()
        // Reboot detected: monotonic clock reset below saved timestamp, so enforce full duration.
        if (nowElapsed < savedElapsed) {
            val rebasedUntil = nowElapsed + durationMs
            onRebootRebase(rebasedUntil, nowElapsed)
            return durationMs
        }
        val remaining = untilElapsed - nowElapsed
        if (remaining <= 0L) {
            onExpired()
            return 0L
        }
        return remaining
    }

    private fun pinCooldownMillis(failedAttempts: Int): Long = when {
        failedAttempts < 5 -> 0L
        failedAttempts == 5 -> 30_000L
        failedAttempts == 6 -> 2 * 60_000L
        failedAttempts == 7 -> 5 * 60_000L
        failedAttempts == 8 -> 15 * 60_000L
        else -> 30 * 60_000L
    }

    private fun wrap(plain: ByteArray): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, existingKeyOrNull() ?: createKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain)
        val out = ByteArray(1 + iv.size + ct.size)
        out[0] = iv.size.toByte()
        iv.copyInto(out, 1)
        ct.copyInto(out, 1 + iv.size)
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    private fun unwrap(stored: String, key: SecretKey): ByteArray {
        val blob = Base64.decode(stored, Base64.NO_WRAP)
        require(blob.size > 1)
        val ivLen = blob[0].toInt() and 0xFF
        require(ivLen > 0 && 1 + ivLen < blob.size)
        val iv = blob.copyOfRange(1, 1 + ivLen)
        val ct = blob.copyOfRange(1 + ivLen, blob.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ct)
    }

    private fun existingKeyOrNull(): SecretKey? {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }

    private fun createKey(): SecretKey {
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return gen.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "yourmoney_sec_key"
        const val PREFS_NAME = "yourmoney_sec"
        const val KEY_BLOB = "sec_record"
        const val KEY_HAS_PIN_HINT = "has_pin_hint"
        const val KEY_DISMISSED_BANNER_YM = "dismissed_monthly_banner_ym"
        const val KEY_TUTORIAL_PENDING = "tutorial_pending"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
    }
}
