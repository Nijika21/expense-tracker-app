package com.nijika21.yourmoney.data.security

import android.content.Context
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.nijika21.yourmoney.domain.security.PinCrypto
import com.nijika21.yourmoney.domain.security.RecoveryMatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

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

    @Synchronized
    fun read(): SecurityRecord {
        val raw = prefs.getString(KEY_BLOB, null) ?: return SecurityRecord()
        return runCatching {
            val decrypted = unwrap(raw)
            json.decodeFromString<SecurityRecord>(decrypted.decodeToString())
        }.getOrDefault(SecurityRecord())
    }

    @Synchronized
    private fun write(record: SecurityRecord) {
        val plain = json.encodeToString(record).encodeToByteArray()
        prefs.edit().putString(KEY_BLOB, wrap(plain)).commit()
    }

    @Synchronized
    fun setPin(pin: String) {
        val salt = PinCrypto.generateSalt()
        val verifier = PinCrypto.deriveVerifier(pin, salt)
        val current = read()
        write(
            current.copy(
                pinSaltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP),
                pinVerifierBase64 = Base64.encodeToString(verifier, Base64.NO_WRAP),
                pinIterations = PinCrypto.ITERATIONS,
                pinFailedAttempts = 0,
                pinLockoutUntilElapsedMs = 0L,
                pinLockoutDurationMs = 0L,
                pinLockoutSavedElapsedMs = 0L,
            ),
        )
    }

    @Synchronized
    fun setRecoveryPairs(pairs: List<RecoveryPair>) {
        require(pairs.size == 3) { "Exactly 3 recovery questions are required" }
        val normalized = pairs.map { RecoveryPair(it.question.trim(), RecoveryMatcher.normalize(it.answer)) }
        write(
            read().copy(
                recoveryPairs = normalized,
                recoveryFailedAttempts = 0,
                recoveryLockoutUntilElapsedMs = 0L,
                recoveryLockoutDurationMs = 0L,
                recoveryLockoutSavedElapsedMs = 0L,
            ),
        )
    }

    @Synchronized
    fun setSetupCompleted(completed: Boolean) {
        write(read().copy(setupCompleted = completed))
    }

    @Synchronized
    fun setBiometricEnabled(enabled: Boolean) {
        write(read().copy(biometricEnabled = enabled))
    }

    @Synchronized
    fun setAutoLockSeconds(seconds: Int) {
        write(read().copy(autoLockSeconds = seconds.coerceAtLeast(0)))
    }

    @Synchronized
    fun setLastBackupAtMillis(millis: Long) {
        write(read().copy(lastBackupAtMillis = millis))
    }

    /** Returns remaining PIN lockout seconds, resisting reboot/clock tampering. */
    @Synchronized
    fun pinLockoutRemainingSeconds(): Long {
        val rec = read()
        val remainingMs = computeRemainingLockoutMs(
            untilElapsed = rec.pinLockoutUntilElapsedMs,
            savedElapsed = rec.pinLockoutSavedElapsedMs,
            durationMs = rec.pinLockoutDurationMs,
        ) { newUntil, newSaved ->
            write(rec.copy(pinLockoutUntilElapsedMs = newUntil, pinLockoutSavedElapsedMs = newSaved))
        }
        return (remainingMs + 999L) / 1000L
    }

    @Synchronized
    fun verifyPin(pin: String): VerifyPinResult {
        val remSec = pinLockoutRemainingSeconds()
        if (remSec > 0L) return VerifyPinResult.LockedOut(remSec)

        val rec = read()
        if (!rec.hasPin) return VerifyPinResult.Wrong(0)
        val salt = Base64.decode(rec.pinSaltBase64, Base64.NO_WRAP)
        val verifier = Base64.decode(rec.pinVerifierBase64, Base64.NO_WRAP)

        if (PinCrypto.verify(pin, salt, verifier, rec.pinIterations)) {
            write(
                rec.copy(
                    pinFailedAttempts = 0,
                    pinLockoutUntilElapsedMs = 0L,
                    pinLockoutDurationMs = 0L,
                    pinLockoutSavedElapsedMs = 0L,
                ),
            )
            return VerifyPinResult.Success
        }

        val failed = rec.pinFailedAttempts + 1
        val cooldownMs = pinCooldownMillis(failed)
        val nowElapsed = SystemClock.elapsedRealtime()
        if (cooldownMs > 0L) {
            write(
                rec.copy(
                    pinFailedAttempts = failed,
                    pinLockoutUntilElapsedMs = nowElapsed + cooldownMs,
                    pinLockoutDurationMs = cooldownMs,
                    pinLockoutSavedElapsedMs = nowElapsed,
                ),
            )
            return VerifyPinResult.LockedOut(cooldownMs / 1000L)
        }

        write(rec.copy(pinFailedAttempts = failed))
        return VerifyPinResult.Wrong((5 - failed).coerceAtLeast(1))
    }

    @Synchronized
    fun recoveryLockoutRemainingSeconds(): Long {
        val rec = read()
        val remainingMs = computeRemainingLockoutMs(
            untilElapsed = rec.recoveryLockoutUntilElapsedMs,
            savedElapsed = rec.recoveryLockoutSavedElapsedMs,
            durationMs = rec.recoveryLockoutDurationMs,
        ) { newUntil, newSaved ->
            write(rec.copy(recoveryLockoutUntilElapsedMs = newUntil, recoveryLockoutSavedElapsedMs = newSaved))
        }
        return (remainingMs + 999L) / 1000L
    }

    @Synchronized
    fun verifyRecoveryAnswers(answers: List<String>): VerifyRecoveryResult {
        val remSec = recoveryLockoutRemainingSeconds()
        if (remSec > 0L) return VerifyRecoveryResult.Wrong(remSec)

        val rec = read()
        val expected = rec.recoveryPairs.map { it.answer }
        if (RecoveryMatcher.matchesAll(answers, expected)) {
            write(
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
            write(
                rec.copy(
                    recoveryFailedAttempts = failed,
                    recoveryLockoutUntilElapsedMs = nowElapsed + cooldownMs,
                    recoveryLockoutDurationMs = cooldownMs,
                    recoveryLockoutSavedElapsedMs = nowElapsed,
                ),
            )
            return VerifyRecoveryResult.Wrong(cooldownMs / 1000L)
        }
        write(rec.copy(recoveryFailedAttempts = failed))
        return VerifyRecoveryResult.Wrong(0L)
    }

    /** Clears all security preferences and deletes the security Keystore alias (used in emergency wipe). */
    @Synchronized
    fun wipeAll() {
        prefs.edit().clear().commit()
        runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (ks.containsAlias(KEY_ALIAS)) ks.deleteEntry(KEY_ALIAS)
        }
    }

    private fun computeRemainingLockoutMs(
        untilElapsed: Long,
        savedElapsed: Long,
        durationMs: Long,
        onRebootRebase: (newUntil: Long, newSaved: Long) -> Unit,
    ): Long {
        if (durationMs <= 0L || untilElapsed <= 0L) return 0L
        val nowElapsed = SystemClock.elapsedRealtime()
        // Reboot detected: monotonic clock reset below saved timestamp, so enforce full duration.
        if (nowElapsed < savedElapsed) {
            val rebasedUntil = nowElapsed + durationMs
            onRebootRebase(rebasedUntil, nowElapsed)
            return durationMs
        }
        return (untilElapsed - nowElapsed).coerceAtLeast(0L)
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
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain)
        val out = ByteArray(1 + iv.size + ct.size)
        out[0] = iv.size.toByte()
        iv.copyInto(out, 1)
        ct.copyInto(out, 1 + iv.size)
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    private fun unwrap(stored: String): ByteArray {
        val blob = Base64.decode(stored, Base64.NO_WRAP)
        require(blob.size > 1)
        val ivLen = blob[0].toInt() and 0xFF
        require(ivLen > 0 && 1 + ivLen < blob.size)
        val iv = blob.copyOfRange(1, 1 + ivLen)
        val ct = blob.copyOfRange(1 + ivLen, blob.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ct)
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey?.let { return it }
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
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
    }
}
