package com.nijika21.yourmoney.domain.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Arrays
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** PBKDF2-HMAC-SHA256 PIN verifier (120k iterations, 32-byte salt, constant-time compare). */
object PinCrypto {

    const val PIN_LENGTH = 6
    const val ITERATIONS = 120_000
    private const val SALT_BYTES = 32
    private const val KEY_BITS = 256
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"

    private val random = SecureRandom()

    fun generateSalt(): ByteArray = ByteArray(SALT_BYTES).also(random::nextBytes)

    fun deriveVerifier(pin: String, salt: ByteArray, iterations: Int = ITERATIONS): ByteArray {
        val chars = pin.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            Arrays.fill(chars, '\u0000')
        }
    }

    fun verify(pin: String, salt: ByteArray, expectedVerifier: ByteArray, iterations: Int = ITERATIONS): Boolean {
        val candidate = deriveVerifier(pin, salt, iterations)
        return try {
            MessageDigest.isEqual(candidate, expectedVerifier)
        } finally {
            Arrays.fill(candidate, 0.toByte())
        }
    }

    /** Flags trivially guessable 6-digit PINs (all-same digits, ascending/descending runs, common pairs). */
    fun isWeakPin(pin: String): Boolean {
        if (pin.length != PIN_LENGTH || !pin.all(Char::isDigit)) return true
        if (pin.toSet().size <= 1) return true
        if (pin in COMMON_WEAK_PINS) return true
        val ascending = (1 until pin.length).all { pin[it] - pin[it - 1] == 1 }
        val descending = (1 until pin.length).all { pin[it - 1] - pin[it] == 1 }
        return ascending || descending
    }

    private val COMMON_WEAK_PINS = setOf(
        "123123", "112233", "121212", "010203", "102030", "654321", "123456",
    )
}
