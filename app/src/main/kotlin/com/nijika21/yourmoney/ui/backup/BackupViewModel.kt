package com.nijika21.yourmoney.ui.backup

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.repository.BackupPreview
import com.nijika21.yourmoney.data.repository.BackupRepository
import com.nijika21.yourmoney.domain.backup.BackupCrypto
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.ui.format.formatDateTime
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

enum class BackupSheetMode { CLOSED, EXPORT, RESTORE }

data class BackupUiState(
    val mode: BackupSheetMode = BackupSheetMode.CLOSED,
    val passphrase: String = "",
    val confirmPassphrase: String = "",
    val selectedRestoreUri: Uri? = null,
    val selectedFileName: String? = null,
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

    /** Clears passphrase and decrypted ledger preview when the app locks. */
    fun clearSensitiveState() {
        _uiState.value = BackupUiState()
    }

    fun setPassphrase(value: String) {
        _uiState.update {
            it.copy(
                passphrase = value,
                preview = null,
                previewSummary = null,
                errorText = null,
            )
        }
    }

    fun setConfirmPassphrase(value: String) {
        _uiState.update { it.copy(confirmPassphrase = value, errorText = null) }
    }

    fun onExportUriPicked(uri: Uri, onBackupSaved: () -> Unit) {
        val state = _uiState.value
        if (!state.canPickExportDestination) return
        val pass = state.passphrase
        _uiState.update { it.copy(busy = true, errorText = null, successText = null) }
        viewModelScope.launch {
            try {
                // Mode "wt" truncates existing target files so shorter overwrites never leave trailing bytes.
                val stats = withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                        backupRepository.exportEncrypted(out, pass)
                    } ?: error("Gagal membuka lokasi penyimpanan.")
                }
                _uiState.update {
                    it.copy(
                        busy = false,
                        passphrase = "",
                        confirmPassphrase = "",
                        successText = "Backup tersimpan (${stats.walletCount} dompet, ${stats.transactionCount} transaksi).",
                    )
                }
                onBackupSaved()
            } catch (e: CancellationException) {
                throw e
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        busy = false,
                        errorText = err.message ?: "Gagal menyimpan backup.",
                    )
                }
            }
        }
    }

    fun onRestoreUriPicked(uri: Uri) {
        val fileName = resolveFileName(uri)
        _uiState.update {
            it.copy(
                selectedRestoreUri = uri,
                selectedFileName = fileName,
                preview = null,
                previewSummary = null,
                errorText = null,
                successText = null,
            )
        }
    }

    private fun resolveFileName(uri: Uri): String {
        if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            c.getString(idx)?.takeIf { it.isNotBlank() }?.let { return it }
                        }
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "backup.ymbackup"
    }

    fun decryptAndPreview() {
        val state = _uiState.value
        val uri = state.selectedRestoreUri ?: return
        if (!state.canDecryptRestore) return
        val pass = state.passphrase
        _uiState.update { it.copy(busy = true, errorText = null) }
        viewModelScope.launch {
            try {
                val preview = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        backupRepository.inspectEncrypted(input, pass)
                    } ?: error("Gagal membaca file backup.")
                }
                val dateStr = formatDateTime(preview.exportedAtMillis, time.zone())
                _uiState.update {
                    it.copy(
                        busy = false,
                        preview = preview,
                        previewSummary = "${preview.walletCount} dompet · ${preview.liveTransactionCount} transaksi · $dateStr",
                        errorText = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        busy = false,
                        preview = null,
                        previewSummary = null,
                        errorText = err.message ?: "Kata sandi salah atau file backup tidak valid.",
                    )
                }
            }
        }
    }

    fun confirmRestore(onRestored: () -> Unit) {
        val preview = _uiState.value.preview ?: return
        if (_uiState.value.busy) return
        _uiState.update { it.copy(busy = true, errorText = null) }
        viewModelScope.launch {
            try {
                backupRepository.restoreFromPayload(preview.payload)
                _uiState.update {
                    it.copy(
                        busy = false,
                        passphrase = "",
                        preview = null,
                        previewSummary = null,
                        successText = "Data berhasil dipulihkan (${preview.walletCount} dompet, ${preview.liveTransactionCount} transaksi).",
                    )
                }
                onRestored()
            } catch (e: CancellationException) {
                throw e
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        busy = false,
                        errorText = err.message ?: "Gagal memulihkan data.",
                    )
                }
            }
        }
    }

    fun defaultBackupFileName(): String = "your-money-${time.today()}.ymbackup"
}
