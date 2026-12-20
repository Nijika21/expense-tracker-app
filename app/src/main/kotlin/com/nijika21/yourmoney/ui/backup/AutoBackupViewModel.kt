package com.nijika21.yourmoney.ui.backup

import androidx.lifecycle.ViewModel
import com.nijika21.yourmoney.data.security.AutoBackupConfig
import com.nijika21.yourmoney.data.security.AutoBackupFrequency
import com.nijika21.yourmoney.data.security.AutoBackupStore
import com.nijika21.yourmoney.domain.backup.BackupCrypto
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.platform.backup.AutoBackupScheduler
import com.nijika21.yourmoney.ui.format.formatDateTime
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject

@HiltViewModel
class AutoBackupViewModel @Inject constructor(
    private val store: AutoBackupStore,
    private val scheduler: AutoBackupScheduler,
    private val time: TimeProvider,
) : ViewModel() {

    val config: StateFlow<AutoBackupConfig> = store.config

    private val _events = Channel<String>(Channel.BUFFERED)
    val events: Flow<String> = _events.receiveAsFlow()

    fun setEnabled(enabled: Boolean) {
        store.setEnabled(enabled)
        scheduler.syncSchedule()
    }

    fun setFolder(treeUri: String, label: String) {
        store.setFolder(treeUri, label)
        scheduler.syncSchedule()
        _events.trySend("Folder backup disimpan.")
    }

    fun setFrequency(frequency: AutoBackupFrequency) {
        store.setFrequency(frequency)
        scheduler.syncSchedule()
    }

    fun setPassphrase(passphrase: String): String? {
        if (passphrase.length < BackupCrypto.MIN_PASSPHRASE_LENGTH) {
            return "Kata sandi minimal ${BackupCrypto.MIN_PASSPHRASE_LENGTH} karakter."
        }
        return runCatching {
            store.setPassphrase(passphrase)
            scheduler.syncSchedule()
        }.fold(
            onSuccess = {
                _events.trySend("Kata sandi backup disimpan.")
                null
            },
            onFailure = { error ->
                error.message ?: "Gagal menyimpan kata sandi backup."
            },
        )
    }

    fun runBackupNow() {
        val current = config.value
        if (current.treeUri.isNullOrBlank() || !current.hasPassphrase) return
        scheduler.runNow()
        _events.trySend("Backup otomatis dijalankan.")
    }

    fun formatLastRun(atMillis: Long): String = formatDateTime(atMillis, time.zone())
}
