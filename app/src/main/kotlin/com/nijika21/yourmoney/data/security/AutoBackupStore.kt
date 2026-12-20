package com.nijika21.yourmoney.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.nijika21.yourmoney.domain.backup.BackupCrypto
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

enum class AutoBackupFrequency(val intervalDays: Long, val label: String) {
    DAILY(1L, "Harian"),
    WEEKLY(7L, "Mingguan"),
}

data class AutoBackupConfig(
    val enabled: Boolean = false,
    val treeUri: String? = null,
    val folderLabel: String? = null,
    val frequency: AutoBackupFrequency = AutoBackupFrequency.WEEKLY,
    val hasPassphrase: Boolean = false,
    val lastRunAtMillis: Long = 0L,
    val lastError: String? = null,
)

/**
 * Stores SAF auto-backup configuration and wraps the dedicated backup passphrase
 * using an Android Keystore AES-256-GCM key without user-auth gating so
 * background WorkManager jobs can export while the app is locked.
 */
@Singleton
class AutoBackupStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    private val _config = MutableStateFlow(synchronized(lock) { loadConfigLocked() })
    val config: StateFlow<AutoBackupConfig> = _config.asStateFlow()

    fun setEnabled(enabled: Boolean) = synchronized(lock) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).commit()
        _config.value = loadConfigLocked()
    }

    fun setFolder(treeUri: String, folderLabel: String) = synchronized(lock) {
        prefs.edit()
            .putString(KEY_TREE_URI, treeUri)
            .putString(KEY_FOLDER_LABEL, folderLabel)
            .commit()
        _config.value = loadConfigLocked()
    }

    fun setFrequency(frequency: AutoBackupFrequency) = synchronized(lock) {
        prefs.edit().putString(KEY_FREQUENCY, frequency.name).commit()
        _config.value = loadConfigLocked()
    }

    fun setPassphrase(passphrase: String) {
        require(passphrase.length >= BackupCrypto.MIN_PASSPHRASE_LENGTH) {
            "Kata sandi minimal ${BackupCrypto.MIN_PASSPHRASE_LENGTH} karakter."
        }
        val plain = passphrase.encodeToByteArray()
        try {
            synchronized(lock) {
                val blob = wrap(plain)
                prefs.edit().putString(KEY_PASSPHRASE_BLOB, blob).commit()
                _config.value = loadConfigLocked()
            }
        } finally {
            Arrays.fill(plain, 0)
        }
    }

    /** Decrypts and returns the stored passphrase, or `null` if unset or unreadable. */
    fun readPassphrase(): String? = synchronized(lock) {
        val stored = prefs.getString(KEY_PASSPHRASE_BLOB, null)?.takeIf { it.isNotBlank() } ?: return null
        val key = runCatching { existingKeyOrNull() }.getOrNull() ?: return null
        val plain = runCatching { unwrap(stored, key) }.getOrNull() ?: return null
        try {
            plain.decodeToString()
        } finally {
            Arrays.fill(plain, 0)
        }
    }

    fun recordRunResult(atMillis: Long, error: String?) = synchronized(lock) {
        val editor = prefs.edit().putLong(KEY_LAST_RUN_AT, atMillis)
        if (error.isNullOrBlank()) {
            editor.remove(KEY_LAST_ERROR)
        } else {
            editor.putString(KEY_LAST_ERROR, error)
        }
        editor.commit()
        _config.value = loadConfigLocked()
    }

    fun clearAll() = synchronized(lock) {
        prefs.edit().clear().commit()
        _config.value = AutoBackupConfig()
        runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (ks.containsAlias(KEY_ALIAS)) ks.deleteEntry(KEY_ALIAS)
        }
    }

    private fun loadConfigLocked(): AutoBackupConfig = AutoBackupConfig(
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        treeUri = prefs.getString(KEY_TREE_URI, null)?.takeIf { it.isNotBlank() },
        folderLabel = prefs.getString(KEY_FOLDER_LABEL, null)?.takeIf { it.isNotBlank() },
        frequency = prefs.getString(KEY_FREQUENCY, null)
            ?.let { stored -> AutoBackupFrequency.entries.firstOrNull { it.name == stored } }
            ?: AutoBackupFrequency.WEEKLY,
        hasPassphrase = !prefs.getString(KEY_PASSPHRASE_BLOB, null).isNullOrBlank(),
        lastRunAtMillis = prefs.getLong(KEY_LAST_RUN_AT, 0L),
        lastError = prefs.getString(KEY_LAST_ERROR, null)?.takeIf { it.isNotBlank() },
    )

    private fun wrap(plain: ByteArray): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, existingKeyOrNull() ?: createKey())
        val iv = cipher.iv
        require(iv.size == GCM_IV_BYTES)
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
        require(ivLen == GCM_IV_BYTES && 1 + ivLen < blob.size)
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
        const val KEY_ALIAS = "yourmoney_autobackup_key_v1"
        const val PREFS_NAME = "yourmoney_autobackup"
        const val KEY_ENABLED = "enabled"
        const val KEY_TREE_URI = "tree_uri"
        const val KEY_FOLDER_LABEL = "folder_label"
        const val KEY_FREQUENCY = "frequency"
        const val KEY_PASSPHRASE_BLOB = "passphrase_blob"
        const val KEY_LAST_RUN_AT = "last_run_at"
        const val KEY_LAST_ERROR = "last_error"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_IV_BYTES = 12
        const val GCM_TAG_BITS = 128
    }
}
