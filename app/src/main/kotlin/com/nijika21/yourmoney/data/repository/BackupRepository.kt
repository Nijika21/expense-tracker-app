package com.nijika21.yourmoney.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.nijika21.yourmoney.data.db.YourMoneyDatabase
import com.nijika21.yourmoney.data.db.dao.BudgetDao
import com.nijika21.yourmoney.data.db.dao.CaptureGapDao
import com.nijika21.yourmoney.data.db.dao.CategoryDao
import com.nijika21.yourmoney.data.db.dao.CustomParserRuleDao
import com.nijika21.yourmoney.data.db.dao.DailyCashStatusDao
import com.nijika21.yourmoney.data.db.dao.DiscoveredSourceDao
import com.nijika21.yourmoney.data.db.dao.MonthlySummaryDao
import com.nijika21.yourmoney.data.db.dao.RawNotificationDao
import com.nijika21.yourmoney.data.db.dao.ReconcileDao
import com.nijika21.yourmoney.data.db.dao.RecurringBillDao
import com.nijika21.yourmoney.data.db.dao.TransactionDao
import com.nijika21.yourmoney.data.db.dao.WalletDao
import com.nijika21.yourmoney.data.db.entity.CategoryEntity
import com.nijika21.yourmoney.data.db.entity.CustomParserRuleEntity
import com.nijika21.yourmoney.data.db.entity.DailyCashStatusEntity
import com.nijika21.yourmoney.data.db.entity.MerchantCategoryRuleEntity
import com.nijika21.yourmoney.data.db.entity.MonthlyBudgetEntity
import com.nijika21.yourmoney.data.db.entity.MonthlySummaryEntity
import com.nijika21.yourmoney.data.db.entity.ReconcileEventEntity
import com.nijika21.yourmoney.data.db.entity.RecurringBillEntity
import com.nijika21.yourmoney.data.db.entity.TransactionEntity
import com.nijika21.yourmoney.data.db.entity.WalletEntity
import com.nijika21.yourmoney.data.db.entity.toEntity
import com.nijika21.yourmoney.data.security.SecurityStore
import com.nijika21.yourmoney.domain.backup.BackupBudgetDto
import com.nijika21.yourmoney.domain.backup.BackupCashStatusDto
import com.nijika21.yourmoney.domain.backup.BackupCategoryDto
import com.nijika21.yourmoney.domain.backup.BackupCrypto
import com.nijika21.yourmoney.domain.backup.BackupMerchantCategoryRuleDto
import com.nijika21.yourmoney.domain.backup.BackupMonthlySummaryDto
import com.nijika21.yourmoney.domain.backup.BackupParserRuleDto
import com.nijika21.yourmoney.domain.backup.BackupPayload
import com.nijika21.yourmoney.domain.backup.BackupReconcileDto
import com.nijika21.yourmoney.domain.backup.BackupRecurringBillDto
import com.nijika21.yourmoney.domain.backup.BackupReminderSettingsDto
import com.nijika21.yourmoney.domain.backup.BackupTransactionDto
import com.nijika21.yourmoney.domain.backup.BackupWalletDto
import com.nijika21.yourmoney.domain.model.CashDayStatus
import com.nijika21.yourmoney.domain.model.CategoryCatalog
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.Sumber
import com.nijika21.yourmoney.domain.model.WalletJenis
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.platform.alarm.ReminderScheduler
import com.nijika21.yourmoney.platform.notification.ReminderForegroundService
import com.nijika21.yourmoney.platform.notification.ReminderNotifier
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.Arrays
import javax.inject.Inject
import javax.inject.Singleton

data class BackupStats(
    val walletCount: Int,
    val transactionCount: Int,
    val exportedAtMillis: Long,
)

data class BackupPreview(
    val payload: BackupPayload,
    val walletCount: Int,
    val liveTransactionCount: Int,
    val exportedAtMillis: Long,
)

/** Handles passphrase-encrypted `.ymbackup` export, inspection, and atomic Room restore. */
@Singleton
class BackupRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val db: YourMoneyDatabase,
    private val walletDao: WalletDao,
    private val transactionDao: TransactionDao,
    private val dailyCashStatusDao: DailyCashStatusDao,
    private val reconcileDao: ReconcileDao,
    private val monthlySummaryDao: MonthlySummaryDao,
    private val rawNotificationDao: RawNotificationDao,
    private val discoveredSourceDao: DiscoveredSourceDao,
    private val customParserRuleDao: CustomParserRuleDao,
    private val captureGapDao: CaptureGapDao,
    private val categoryDao: CategoryDao,
    private val budgetDao: BudgetDao,
    private val recurringBillDao: RecurringBillDao,
    private val reminderSettingsRepository: ReminderSettingsRepository,
    private val reminderScheduler: ReminderScheduler,
    private val reminderNotifier: ReminderNotifier,
    private val securityStore: SecurityStore,
    private val time: TimeProvider,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** Builds an encrypted `.ymbackup` byte blob without updating the last-backup timestamp. */
    suspend fun buildEncryptedBytes(passphrase: String): Pair<ByteArray, BackupStats> =
        withContext(Dispatchers.IO) {
            val now = time.nowMillis()
            val reminder = reminderSettingsRepository.current()
            val payload = db.withTransaction {
                BackupPayload(
                    schemaVersion = 8,
                    exportedAtMillis = now,
                    wallets = walletDao.all().map {
                        BackupWalletDto(
                            id = it.id,
                            nama = it.nama,
                            jenis = it.jenis,
                            terhubung = it.terhubung,
                            saldoAwal = it.saldoAwal,
                            urutan = it.urutan,
                            packageHint = it.packageHint,
                            aktif = it.aktif,
                            currencyCode = it.currencyCode,
                            exchangeRateToIdr = it.exchangeRateToIdr,
                            parentWalletId = it.parentWalletId,
                        )
                    },
                    transactions = transactionDao.all().map {
                        BackupTransactionDto(
                            id = it.id,
                            jenis = it.jenis,
                            nominal = it.nominal,
                            biayaAdmin = it.biayaAdmin,
                            waktu = it.waktu,
                            walletId = it.walletId,
                            walletTujuanId = it.walletTujuanId,
                            keterangan = it.keterangan,
                            catatan = it.catatan,
                            sumber = it.sumber,
                            parserId = it.parserId,
                            parserVersion = it.parserVersion,
                            rawNotificationId = it.rawNotificationId,
                            matchState = it.matchState,
                            dupState = it.dupState,
                            groupId = it.groupId,
                            categoryId = it.categoryId,
                            talanganState = it.talanganState,
                            talanganRefId = it.talanganRefId,
                            tanggalTransaksi = it.tanggalTransaksi,
                            originalAmount = it.originalAmount,
                            rateSnapshot = it.rateSnapshot,
                            createdAt = it.createdAt,
                            editedAt = it.editedAt,
                            deletedAt = it.deletedAt,
                        )
                    },
                    dailyCashStatuses = dailyCashStatusDao.all().map {
                        BackupCashStatusDto(it.date, it.status, it.answeredAt)
                    },
                    reconcileEvents = reconcileDao.all().map {
                        BackupReconcileDto(
                            id = it.id,
                            walletId = it.walletId,
                            waktu = it.waktu,
                            saldoPrediksi = it.saldoPrediksi,
                            saldoAsli = it.saldoAsli,
                            selisih = it.selisih,
                            transactionId = it.transactionId,
                        )
                    },
                    monthlySummaries = monthlySummaryDao.all().map {
                        BackupMonthlySummaryDto(it.yearMonth, it.payloadJson, null, it.generatedAt)
                    },
                    reminderSettings = BackupReminderSettingsDto(
                        hour = reminder.hour,
                        minute = reminder.minute,
                        vibrateMaxMinutes = reminder.vibrateMaxMinutes,
                        repeatIntervalMinutes = reminder.repeatIntervalMinutes,
                        snoozePresetsMinutes = reminder.snoozePresetsMinutes,
                        blacklistedPackages = reminder.blacklistedPackages.sorted(),
                        enabled = reminder.enabled,
                    ),
                    customParserRules = customParserRuleDao.all().map {
                        BackupParserRuleDto(
                            id = it.id,
                            walletId = it.walletId,
                            packageName = it.packageName,
                            titleContains = it.titleContains,
                            templatePattern = it.templatePattern,
                            action = it.action,
                            createdAt = it.createdAt,
                        )
                    },
                    categories = categoryDao.allCategories().map {
                        BackupCategoryDto(
                            id = it.id,
                            nama = it.nama,
                            urutan = it.urutan,
                            isBuiltIn = it.isBuiltIn,
                        )
                    },
                    merchantCategoryRules = categoryDao.allRules().map {
                        BackupMerchantCategoryRuleDto(
                            id = it.id,
                            keyword = it.keyword,
                            categoryId = it.categoryId,
                            isBuiltIn = it.isBuiltIn,
                            createdAt = it.createdAt,
                        )
                    },
                    budgets = budgetDao.all().map {
                        BackupBudgetDto(
                            id = it.id,
                            categoryId = it.categoryId,
                            limitAmount = it.limitAmount,
                            updatedAt = it.updatedAt,
                        )
                    },
                    recurringBills = recurringBillDao.all().map {
                        BackupRecurringBillDto(
                            id = it.id,
                            nama = it.nama,
                            nominal = it.nominal,
                            walletId = it.walletId,
                            categoryId = it.categoryId,
                            dueDayOfMonth = it.dueDayOfMonth,
                            aktif = it.aktif,
                            lastPaidYearMonth = it.lastPaidYearMonth,
                            reminderEnabled = it.reminderEnabled,
                            createdAt = it.createdAt,
                        )
                    },
                )
            }

            val plain = json.encodeToString(payload).encodeToByteArray()
            val encrypted = try {
                BackupCrypto.encrypt(plain, passphrase)
            } finally {
                Arrays.fill(plain, 0)
            }
            val stats = BackupStats(
                walletCount = payload.wallets.size,
                transactionCount = payload.transactions.count { it.deletedAt == null },
                exportedAtMillis = now,
            )
            encrypted to stats
        }

    suspend fun exportEncrypted(output: OutputStream, passphrase: String): BackupStats =
        withContext(Dispatchers.IO) {
            val (encrypted, stats) = buildEncryptedBytes(passphrase)
            output.write(encrypted)
            output.flush()
            securityStore.setLastBackupAtMillis(stats.exportedAtMillis)
            stats
        }

    /** Decrypts and strictly validates a backup file without touching the live database. */
    suspend fun inspectEncrypted(input: InputStream, passphrase: String): BackupPreview =
        withContext(Dispatchers.IO) {
            val blob = readBoundedBackupBytes(input)
            val plain = BackupCrypto.decrypt(blob, passphrase)
            val payload = try {
                runCatching {
                    json.decodeFromString<BackupPayload>(plain.decodeToString())
                }.getOrElse {
                    throw BackupCrypto.BackupDecryptException("Isi file backup tidak valid atau rusak.", it)
                }
            } finally {
                Arrays.fill(plain, 0)
            }
            validatePayload(payload)
            BackupPreview(
                payload = payload,
                walletCount = payload.wallets.size,
                liveTransactionCount = payload.transactions.count { it.deletedAt == null },
                exportedAtMillis = payload.exportedAtMillis,
            )
        }

    /** Atomically replaces ledger tables and reminder settings from a validated [BackupPayload]. */
    suspend fun restoreFromPayload(payload: BackupPayload) = withContext(Dispatchers.IO) {
        validatePayload(payload)
        db.withTransaction {
            // Clear dependent tables first for clean FK ordering; wipe transient notification buffers too.
            reconcileDao.deleteAll()
            transactionDao.deleteAll()
            rawNotificationDao.deleteAll()
            discoveredSourceDao.clear()
            customParserRuleDao.deleteAll()
            captureGapDao.deleteAll()
            dailyCashStatusDao.deleteAll()
            monthlySummaryDao.deleteAll()
            budgetDao.deleteAll()
            recurringBillDao.deleteAll()
            categoryDao.deleteAllRules()
            categoryDao.deleteAllCategories()
            walletDao.deleteAll()

            walletDao.insertAll(
                payload.wallets.map {
                    WalletEntity(
                        id = it.id,
                        nama = it.nama,
                        jenis = it.jenis,
                        terhubung = it.terhubung,
                        saldoAwal = it.saldoAwal,
                        urutan = it.urutan,
                        packageHint = it.packageHint,
                        aktif = it.aktif,
                        currencyCode = it.currencyCode,
                        exchangeRateToIdr = it.exchangeRateToIdr,
                        parentWalletId = it.parentWalletId,
                    )
                },
            )
            // Seed built-in categories when restoring legacy backups that predate schema v7.
            val categoriesToInsert = if (payload.categories.isEmpty()) {
                CategoryCatalog.builtInCategories.map { it.toEntity() }
            } else {
                payload.categories.map {
                    CategoryEntity(
                        id = it.id,
                        nama = it.nama,
                        urutan = it.urutan,
                        isBuiltIn = it.isBuiltIn,
                    )
                }
            }
            categoryDao.insertCategoriesIgnore(categoriesToInsert)
            if (payload.merchantCategoryRules.isNotEmpty()) {
                categoryDao.insertRules(
                    payload.merchantCategoryRules.map {
                        MerchantCategoryRuleEntity(
                            id = it.id,
                            keyword = it.keyword,
                            categoryId = it.categoryId,
                            isBuiltIn = it.isBuiltIn,
                            createdAt = it.createdAt,
                        )
                    },
                )
            }
            if (payload.budgets.isNotEmpty()) {
                budgetDao.insertAll(
                    payload.budgets.map {
                        MonthlyBudgetEntity(
                            id = it.id,
                            categoryId = it.categoryId,
                            limitAmount = it.limitAmount,
                            updatedAt = it.updatedAt,
                        )
                    },
                )
            }
            if (payload.recurringBills.isNotEmpty()) {
                recurringBillDao.insertAll(
                    payload.recurringBills.map {
                        RecurringBillEntity(
                            id = it.id,
                            nama = it.nama,
                            nominal = it.nominal,
                            walletId = it.walletId,
                            categoryId = it.categoryId,
                            dueDayOfMonth = it.dueDayOfMonth,
                            aktif = it.aktif,
                            lastPaidYearMonth = it.lastPaidYearMonth,
                            reminderEnabled = it.reminderEnabled,
                            createdAt = it.createdAt,
                        )
                    },
                )
            }
            transactionDao.insertAll(
                payload.transactions.map {
                    TransactionEntity(
                        id = it.id,
                        jenis = it.jenis,
                        nominal = it.nominal,
                        biayaAdmin = it.biayaAdmin,
                        waktu = it.waktu,
                        walletId = it.walletId,
                        walletTujuanId = it.walletTujuanId,
                        keterangan = it.keterangan,
                        catatan = it.catatan,
                        sumber = it.sumber,
                        parserId = it.parserId,
                        parserVersion = it.parserVersion,
                        rawNotificationId = it.rawNotificationId,
                        matchState = it.matchState,
                        dupState = it.dupState,
                        groupId = it.groupId,
                        categoryId = it.categoryId,
                        talanganState = it.talanganState,
                        talanganRefId = it.talanganRefId,
                        tanggalTransaksi = it.tanggalTransaksi,
                        originalAmount = it.originalAmount,
                        rateSnapshot = it.rateSnapshot,
                        createdAt = it.createdAt,
                        editedAt = it.editedAt,
                        deletedAt = it.deletedAt,
                    )
                },
            )
            dailyCashStatusDao.upsertAll(
                payload.dailyCashStatuses.map { DailyCashStatusEntity(it.date, it.status, it.answeredAt) },
            )
            reconcileDao.insertAll(
                payload.reconcileEvents.map {
                    ReconcileEventEntity(
                        id = it.id,
                        walletId = it.walletId,
                        waktu = it.waktu,
                        saldoPrediksi = it.saldoPrediksi,
                        saldoAsli = it.saldoAsli,
                        selisih = it.selisih,
                        transactionId = it.transactionId,
                    )
                },
            )
            // Never restore device-local MediaStore pdfUri across devices.
            monthlySummaryDao.upsertAll(
                payload.monthlySummaries.map {
                    MonthlySummaryEntity(it.yearMonth, it.payloadJson, null, it.generatedAt)
                },
            )
            if (payload.customParserRules.isNotEmpty()) {
                customParserRuleDao.insertAll(
                    payload.customParserRules.map {
                        CustomParserRuleEntity(
                            id = it.id,
                            walletId = it.walletId,
                            packageName = it.packageName,
                            titleContains = it.titleContains,
                            templatePattern = it.templatePattern,
                            action = it.action,
                            createdAt = it.createdAt,
                        )
                    },
                )
            }
        }

        val r = payload.reminderSettings
        ReminderForegroundService.stop(context)
        reminderNotifier.cancel()
        reminderSettingsRepository.replaceAll(
            hour = r.hour,
            minute = r.minute,
            vibrateMaxMinutes = r.vibrateMaxMinutes,
            repeatIntervalMinutes = r.repeatIntervalMinutes,
            snoozePresetsMinutes = r.snoozePresetsMinutes,
            blacklistedPackages = r.blacklistedPackages.toSet(),
            enabled = r.enabled,
        )
        if (r.enabled) {
            reminderScheduler.cancelSnoozeAndRepeat()
            reminderScheduler.scheduleNextDaily(r.hour, r.minute)
        } else {
            reminderScheduler.cancelAll()
        }
    }

    private fun readBoundedBackupBytes(input: InputStream): ByteArray {
        val magic = ByteArray(BackupCrypto.MAGIC.size)
        var readMagic = 0
        while (readMagic < magic.size) {
            val n = input.read(magic, readMagic, magic.size - readMagic)
            if (n <= 0) throw BackupCrypto.BackupDecryptException("File backup tidak valid atau kosong.")
            readMagic += n
        }
        if (!magic.contentEquals(BackupCrypto.MAGIC)) {
            throw BackupCrypto.BackupDecryptException("Bukan file backup Your Money.")
        }

        val out = ByteArrayOutputStream()
        out.write(magic)
        val buf = ByteArray(16 * 1024)
        var total = magic.size
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            if (total > MAX_BACKUP_BYTES) {
                throw BackupCrypto.BackupDecryptException("Ukuran file backup terlalu besar.")
            }
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun validatePayload(payload: BackupPayload) {
        if (payload.formatVersion != BackupPayload.CURRENT_FORMAT_VERSION) {
            throw BackupCrypto.BackupDecryptException("Versi format backup tidak didukung.")
        }
        if (payload.wallets.isEmpty()) {
            throw BackupCrypto.BackupDecryptException("Backup tidak memiliki dompet.")
        }
        val validWalletJenis = WalletJenis.entries.map { it.name }.toSet()
        val validJenis = Jenis.entries.map { it.name }.toSet()
        val validSumber = Sumber.entries.map { it.name }.toSet()
        val validCashStatus = CashDayStatus.entries.map { it.name }.toSet()

        val walletIds = HashSet<String>(payload.wallets.size)
        for (w in payload.wallets) {
            if (w.id.isBlank() || !walletIds.add(w.id)) {
                throw BackupCrypto.BackupDecryptException("Data dompet dalam backup duplikat atau kosong.")
            }
            if (w.jenis !in validWalletJenis) {
                throw BackupCrypto.BackupDecryptException("Jenis dompet dalam backup tidak dikenal.")
            }
            if (w.currencyCode.isBlank()) {
                throw BackupCrypto.BackupDecryptException("Kode mata uang dompet dalam backup tidak valid.")
            }
            if (w.exchangeRateToIdr < 1L) {
                throw BackupCrypto.BackupDecryptException("Kurs dompet dalam backup tidak valid.")
            }
        }
        for (w in payload.wallets) {
            if (w.parentWalletId != null && (w.parentWalletId == w.id || w.parentWalletId !in walletIds)) {
                throw BackupCrypto.BackupDecryptException("Induk dompet dalam backup tidak valid.")
            }
        }

        val seenRawIds = HashSet<String>()
        for (tx in payload.transactions) {
            if (tx.jenis !in validJenis || tx.sumber !in validSumber) {
                throw BackupCrypto.BackupDecryptException("Jenis transaksi dalam backup tidak dikenali.")
            }
            if (tx.walletId !in walletIds) {
                throw BackupCrypto.BackupDecryptException("Transaksi merujuk ke dompet yang tidak ditemukan.")
            }
            if (tx.walletTujuanId != null && tx.walletTujuanId !in walletIds) {
                throw BackupCrypto.BackupDecryptException("Transaksi merujuk ke dompet tujuan yang tidak ditemukan.")
            }
            if (tx.rawNotificationId != null && !seenRawIds.add(tx.rawNotificationId)) {
                throw BackupCrypto.BackupDecryptException("Terdapat ID notifikasi duplikat dalam backup.")
            }
            if (tx.talanganState != null && tx.talanganState != "OPEN" && tx.talanganState != "SETTLED") {
                throw BackupCrypto.BackupDecryptException("Status talangan dalam backup tidak dikenali.")
            }
            if (tx.originalAmount != null && tx.originalAmount < 0L) {
                throw BackupCrypto.BackupDecryptException("Nominal asli transaksi dalam backup tidak valid.")
            }
            if (tx.rateSnapshot != null && tx.rateSnapshot < 1L) {
                throw BackupCrypto.BackupDecryptException("Snapshot kurs transaksi dalam backup tidak valid.")
            }
        }

        val seenCategoryIds = HashSet<String>(payload.categories.size)
        for (cat in payload.categories) {
            if (cat.id.isBlank() || cat.nama.isBlank() || !seenCategoryIds.add(cat.id)) {
                throw BackupCrypto.BackupDecryptException("Data kategori dalam backup tidak valid atau duplikat.")
            }
        }

        val seenRuleIds = HashSet<String>(payload.merchantCategoryRules.size)
        for (rule in payload.merchantCategoryRules) {
            if (
                rule.id.isBlank() ||
                rule.keyword.isBlank() ||
                rule.categoryId.isBlank() ||
                !seenRuleIds.add(rule.id)
            ) {
                throw BackupCrypto.BackupDecryptException("Aturan kategori dalam backup tidak valid atau duplikat.")
            }
        }

        val seenBudgetIds = HashSet<String>(payload.budgets.size)
        for (budget in payload.budgets) {
            if (budget.id.isBlank() || budget.limitAmount < 0L || !seenBudgetIds.add(budget.id)) {
                throw BackupCrypto.BackupDecryptException("Data anggaran dalam backup tidak valid atau duplikat.")
            }
        }

        val seenBillIds = HashSet<String>(payload.recurringBills.size)
        for (bill in payload.recurringBills) {
            if (
                bill.id.isBlank() ||
                bill.nama.isBlank() ||
                bill.nominal < 0L ||
                bill.dueDayOfMonth !in 1..31 ||
                bill.walletId !in walletIds ||
                !seenBillIds.add(bill.id)
            ) {
                throw BackupCrypto.BackupDecryptException("Data tagihan rutin dalam backup tidak valid atau duplikat.")
            }
        }

        for (day in payload.dailyCashStatuses) {
            if (day.status !in validCashStatus) {
                throw BackupCrypto.BackupDecryptException("Status tunai harian dalam backup tidak dikenali.")
            }
        }
    }

    private companion object {
        const val MAX_BACKUP_BYTES = 32 * 1024 * 1024
    }
}
