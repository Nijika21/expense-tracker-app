package com.nijika21.yourmoney.domain.backup

import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Passphrase-encrypted `.ymbackup` binary container:
 * `[4B magic "YMBK"][1B formatVersion=1][4B iterations][32B salt][12B iv][ciphertext+16B GCM tag]`
 * with the full 53-byte header bound as GCM AAD.
 */
object BackupCrypto {

    const val MIN_PASSPHRASE_LENGTH = 8
    val MAGIC: ByteArray = byteArrayOf('Y'.code.toByte(), 'M'.code.toByte(), 'B'.code.toByte(), 'K'.code.toByte())
    private const val FORMAT_VERSION: Byte = 1
    private const val ITERATIONS = 120_000
    private const val SALT_BYTES = 32
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val KEY_BITS = 256
    private const val KDF_ALGO = "PBKDF2WithHmacSHA256"
    private const val CIPHER_ALGO = "AES/GCM/NoPadding"

    private val random = SecureRandom()

    class BackupDecryptException(message: String, cause: Throwable? = null) : Exception(message, cause)

    fun encrypt(plainBytes: ByteArray, passphrase: String): ByteArray {
        require(passphrase.length >= MIN_PASSPHRASE_LENGTH) { "Passphrase terlalu pendek" }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val headerSize = MAGIC.size + 1 + 4 + SALT_BYTES + IV_BYTES
        val header = ByteBuffer.allocate(headerSize)
            .put(MAGIC)
            .put(FORMAT_VERSION)
            .putInt(ITERATIONS)
            .put(salt)
            .put(iv)
            .array()
        val keyBytes = deriveKey(passphrase, salt, ITERATIONS)
        return try {
            val cipher = Cipher.getInstance(CIPHER_ALGO)
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(header)
            val ciphertext = cipher.doFinal(plainBytes)
            ByteArray(header.size + ciphertext.size).also { out ->
                header.copyInto(out, 0)
                ciphertext.copyInto(out, header.size)
            }
        } finally {
            Arrays.fill(keyBytes, 0.toByte())
        }
    }

    fun decrypt(blob: ByteArray, passphrase: String): ByteArray {
        val headerSize = MAGIC.size + 1 + 4 + SALT_BYTES + IV_BYTES
        if (blob.size <= headerSize + 16) {
            throw BackupDecryptException("File backup tidak valid atau rusak.")
        }
        val header = blob.copyOfRange(0, headerSize)
        val buf = ByteBuffer.wrap(header)
        val magic = ByteArray(MAGIC.size).also { buf.get(it) }
        if (!magic.contentEquals(MAGIC)) {
            throw BackupDecryptException("Bukan file backup Your Money.")
        }
        val version = buf.get()
        if (version != FORMAT_VERSION) {
            throw BackupDecryptException("Versi backup tidak didukung ($version).")
        }
        val iterations = buf.int
        if (iterations !in 10_000..1_000_000) {
            throw BackupDecryptException("Header backup tidak valid.")
        }
        val salt = ByteArray(SALT_BYTES).also { buf.get(it) }
        val iv = ByteArray(IV_BYTES).also { buf.get(it) }
        val ciphertext = blob.copyOfRange(headerSize, blob.size)

        val keyBytes = deriveKey(passphrase, salt, iterations)
        return try {
            val cipher = Cipher.getInstance(CIPHER_ALGO)
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(header)
            cipher.doFinal(ciphertext)
        } catch (err: GeneralSecurityException) {
            throw BackupDecryptException("Sandi backup salah atau file rusak.", err)
        } finally {
            Arrays.fill(keyBytes, 0.toByte())
        }
    }

    private fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): ByteArray {
        val chars = passphrase.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(KDF_ALGO).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            Arrays.fill(chars, '\u0000')
        }
    }
}
