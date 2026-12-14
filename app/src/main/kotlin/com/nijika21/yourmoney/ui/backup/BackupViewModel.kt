package com.nijika21.yourmoney.ui.backup

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.repository.BackupPreview
import com.nijika21.yourmoney.data.repository.BackupRepository
import com.nijika21.yourmoney.domain.backup.BackupCrypto
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.ui.format.formatDateTime
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class BackupSheetMode { CLOSED, EXPORT, RESTORE }

data class BackupUiState(
    val mode: BackupSheetMode = BackupSheetMode.CLOSED,
    val passphrase: String = "",
    val confirmPassphrase: String = "",
    val selectedRestoreUri: Uri? = null,
    val preview: BackupPreview? = null,
    val previewSummary: String? = null,
    val busy: Boolean = false,
    val errorText: String? = null,
    val successText: String? = null,
) {
    val canPickExportDestination: Boolean
        get() = !busy &&
            passphrase.length >= BackupCrypto.MIN_PASSPHRASE_LENGTH &&
            passphrase == confirmPassphrase

    val canDecryptRestore: Boolean
        get() = !busy && selectedRestoreUri != null && passphrase.isNotEmpty()
}

@HiltViewModel
class BackupViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val backupRepository: BackupRepository,
    private val time: TimeProvider,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BackupUiState())
    val uiState: StateFlow<BackupUiState> = _uiState.asStateFlow()

    fun openExport() {
        _uiState.value = BackupUiState(mode = BackupSheetMode.EXPORT)
    }

    fun openRestore() {
        _uiState.value = BackupUiState(mode = BackupSheetMode.RESTORE)
    }

    fun dismiss() {
        if (_uiState.value.busy) return
        _uiState.value = BackupUiState()
    }

    fun setPassphrase(value: String) {
        _uiState.value = _uiState.value.copy(passphrase = value, errorText = null)
    }

    fun setConfirmPassphrase(value: String) {
        _uiState.value = _uiState.value.copy(confirmPassphrase = value, errorText = null)
    }

    fun onExportUriPicked(uri: Uri, onBackupSaved: () -> Unit) {
        val state = _uiState.value
        if (!state.canPickExportDestination) return
        _uiState.value = state.copy(busy = true, errorText = null, successText = null)
        viewModelScope.launch {
            val result = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    backupRepository.exportEncrypted(out, state.passphrase)
                } ?: error("Gagal membuka tujuan file backup.")
            }
            result.onSuccess { stats ->
                _uiState.value = _uiState.value.copy(
                    busy = false,
                    passphrase = "",
                    confirmPassphrase = "",
                    successText = "Backup tersimpan (${stats.walletCount} dompet · ${stats.transactionCount} transaksi).",
                )
                onBackupSaved()
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    busy = false,
                    errorText = err.message ?: "Gagal menyimpan backup.",
                )
            }
        }
    }

    fun onRestoreUriPicked(uri: Uri) {
        _uiState.value = _uiState.value.copy(
            selectedRestoreUri = uri,
            preview = null,
            previewSummary = null,
            errorText = null,
            successText = null,
        )
    }

    fun decryptAndPreview() {
        val state = _uiState.value
        val uri = state.selectedRestoreUri ?: return
        if (!state.canDecryptRestore) return
        _uiState.value = state.copy(busy = true, errorText = null)
        viewModelScope.launch {
            val result = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    backupRepository.inspectEncrypted(input, state.passphrase)
                } ?: error("Gagal membaca file backup.")
            }
            result.onSuccess { preview ->
                val dateStr = formatDateTime(preview.exportedAtMillis, time.zone())
                _uiState.value = _uiState.value.copy(
                    busy = false,
                    preview = preview,
                    previewSummary = "${preview.walletCount} dompet · ${preview.liveTransactionCount} transaksi · $dateStr",
                    errorText = null,
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    busy = false,
                    preview = null,
                    previewSummary = null,
                    errorText = err.message ?: "Sandi salah atau file backup tidak valid.",
                )
            }
        }
    }

    fun confirmRestore(onRestored: () -> Unit) {
        val preview = _uiState.value.preview ?: return
        if (_uiState.value.busy) return
        _uiState.value = _uiState.value.copy(busy = true, errorText = null)
        viewModelScope.launch {
            val result = runCatching { backupRepository.restoreFromPayload(preview.payload) }
            result.onSuccess {
                _uiState.value = _uiState.value.copy(
                    busy = false,
                    passphrase = "",
                    preview = null,
                    previewSummary = null,
                    successText = "Data berhasil dipulihkan (${preview.walletCount} dompet · ${preview.liveTransactionCount} transaksi).",
                )
                onRestored()
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    busy = false,
                    errorText = err.message ?: "Gagal memulihkan data.",
                )
            }
        }
    }

    fun defaultBackupFileName(): String = "your-money-${time.today()}.ymbackup"
}
