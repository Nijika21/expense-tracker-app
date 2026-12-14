package com.nijika21.yourmoney.data.db

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Supplies the 256-bit SQLCipher passphrase, wrapped by an Android Keystore AES-GCM key. */
class DatabaseKeyProvider(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Thrown when a wrapped passphrase exists on disk but cannot be unwrapped by the Keystore. */
    class KeyLost(cause: Throwable?) : IllegalStateException(
        "The database key is missing from the Keystore but a wrapped passphrase " +
            "exists. The ledger cannot be opened on this device.",
        cause,
    )

    /** Returns the raw passphrase bytes, creating and wrapping them on first run. */
    fun passphrase(): ByteArray {
        prefs.getString(KEY_WRAPPED, null)?.let { stored ->
            // Existing wrapped blob means not first run; never mint a replacement key.
            val key = existingKeyOrNull() ?: throw KeyLost(null)
            return try {
                unwrap(stored, key)
            } catch (failure: Exception) {
                throw KeyLost(failure)
            }
        }
        val fresh = ByteArray(PASSPHRASE_BYTES).also { java.security.SecureRandom().nextBytes(it) }
        prefs.edit().putString(KEY_WRAPPED, wrap(fresh)).commit()
        return fresh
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
        require(blob.size > 1) { "Corrupt wrapped passphrase blob" }
        val ivLen = blob[0].toInt() and 0xFF
        require(ivLen > 0 && 1 + ivLen < blob.size) { "Invalid IV length in wrapped passphrase" }
        val iv = blob.copyOfRange(1, 1 + ivLen)
        val ct = blob.copyOfRange(1 + ivLen, blob.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ct)
    }

    /** Looks up the existing Keystore key without creating one. */
    private fun existingKeyOrNull(): SecretKey? {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }

    /** Creates the non-extractable AES-256-GCM wrapping key on first run. */
    private fun createKey(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "yourmoney_db_key"
        const val PREFS = "yourmoney_db"
        const val KEY_WRAPPED = "wrapped_passphrase"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val PASSPHRASE_BYTES = 32
    }
}
