package com.nijika21.yourmoney.platform.backup

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nijika21.yourmoney.data.repository.BackupRepository
import com.nijika21.yourmoney.data.security.AutoBackupStore
import com.nijika21.yourmoney.data.security.SecurityStore
import com.nijika21.yourmoney.domain.backup.BackupCrypto
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AutoBackupWorkerEntryPoint {
    fun autoBackupStore(): AutoBackupStore
    fun backupRepository(): BackupRepository
    fun securityStore(): SecurityStore
}

/** Exports a passphrase-encrypted `.ymbackup` into the user-chosen SAF folder and rotates old files. */
class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            AutoBackupWorkerEntryPoint::class.java,
        )
        val store = entryPoint.autoBackupStore()
        val backupRepo = entryPoint.backupRepository()
        val securityStore = entryPoint.securityStore()

        val cfg = store.config.value
        if (!cfg.enabled || cfg.treeUri.isNullOrBlank()) {
            return@withContext Result.success()
        }

        val passphrase = store.readPassphrase()
        if (passphrase.isNullOrBlank() || passphrase.length < BackupCrypto.MIN_PASSPHRASE_LENGTH) {
            store.recordRunResult(System.currentTimeMillis(), ERROR_NO_PASSPHRASE)
            return@withContext Result.failure()
        }

        val cr = applicationContext.contentResolver
        val treeUri = runCatching { Uri.parse(cfg.treeUri) }.getOrNull()
        if (treeUri == null) {
            store.recordRunResult(System.currentTimeMillis(), ERROR_PERMISSION_REVOKED)
            return@withContext Result.failure()
        }

        val hasWritePermission = cr.persistedUriPermissions.any { perm ->
            perm.uri == treeUri && perm.isWritePermission
        }
        if (!hasWritePermission) {
            store.recordRunResult(System.currentTimeMillis(), ERROR_PERMISSION_REVOKED)
            return@withContext Result.failure()
        }

        try {
            val (encrypted, stats) = backupRepo.buildEncryptedBytes(passphrase)
            val now = stats.exportedAtMillis
            val stamp = Instant.ofEpochMilli(now)
                .atZone(ZoneId.systemDefault())
                .format(FILE_TIMESTAMP_FORMAT)
            val fileName = "$FILE_PREFIX$stamp$FILE_SUFFIX"

            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
            val docUri = DocumentsContract.createDocument(
                cr,
                parentDocUri,
                BACKUP_MIME_TYPE,
                fileName,
            ) ?: throw IOException("Gagal membuat file backup di folder tujuan.")

            try {
                val outStream = cr.openOutputStream(docUri, "wt")
                    ?: throw IOException("Gagal membuka file backup untuk ditulis.")
                outStream.use { out ->
                    out.write(encrypted)
                    out.flush()
                }
            } catch (e: Exception) {
                runCatching { DocumentsContract.deleteDocument(cr, docUri) }
                throw e
            }

            rotateOldBackups(cr, treeUri, treeDocId)
            securityStore.setLastBackupAtMillis(now)
            store.recordRunResult(now, null)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: SecurityException) {
            store.recordRunResult(System.currentTimeMillis(), ERROR_PERMISSION_REVOKED)
            Result.failure()
        } catch (_: Exception) {
            store.recordRunResult(System.currentTimeMillis(), ERROR_GENERIC)
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    private fun rotateOldBackups(cr: ContentResolver, treeUri: Uri, treeDocId: String) {
        runCatching {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            )
            val files = mutableListOf<Pair<String, String>>()
            cr.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                if (idCol >= 0 && nameCol >= 0) {
                    while (cursor.moveToNext()) {
                        val docId = cursor.getString(idCol) ?: continue
                        val name = cursor.getString(nameCol) ?: continue
                        if (name.startsWith(FILE_PREFIX) && name.endsWith(FILE_SUFFIX)) {
                            files.add(docId to name)
                        }
                    }
                }
            }
            files
                .sortedByDescending { it.second }
                .drop(AutoBackupScheduler.MAX_KEEP_FILES)
                .forEach { (docId, _) ->
                    runCatching {
                        val targetUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        DocumentsContract.deleteDocument(cr, targetUri)
                    }
                }
        }
    }

    private companion object {
        const val FILE_PREFIX = "your-money-auto-"
        const val FILE_SUFFIX = ".ymbackup"
        const val BACKUP_MIME_TYPE = "application/octet-stream"
        const val ERROR_NO_PASSPHRASE = "Kata sandi backup otomatis belum diatur."
        const val ERROR_PERMISSION_REVOKED = "Izin folder dicabut. Pilih ulang folder tujuan."
        const val ERROR_GENERIC = "Gagal membuat backup otomatis."
        val FILE_TIMESTAMP_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT)
    }
}
