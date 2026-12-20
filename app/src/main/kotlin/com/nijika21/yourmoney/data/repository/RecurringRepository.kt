package com.nijika21.yourmoney.data.repository

import androidx.room.withTransaction
import com.nijika21.yourmoney.data.db.YourMoneyDatabase
import com.nijika21.yourmoney.data.db.dao.RecurringBillDao
import com.nijika21.yourmoney.data.db.dao.WalletDao
import com.nijika21.yourmoney.data.db.entity.toDomain
import com.nijika21.yourmoney.data.db.entity.toEntity
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RecurringBill
import com.nijika21.yourmoney.domain.model.Transaction
import com.nijika21.yourmoney.domain.money.CurrencyFormat
import com.nijika21.yourmoney.domain.time.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.YearMonth
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Read/write gateway for monthly recurring bills and one-tap payment recording. */
@Singleton
class RecurringRepository {
    private val recurringBillDao: RecurringBillDao
    private val ledger: LedgerRepository
    private val walletDao: WalletDao
    private val db: YourMoneyDatabase?
    private val time: TimeProvider

    @Inject
    constructor(
        recurringBillDao: RecurringBillDao,
        ledger: LedgerRepository,
        walletDao: WalletDao,
        db: YourMoneyDatabase,
        time: TimeProvider,
    ) {
        this.recurringBillDao = recurringBillDao
        this.ledger = ledger
        this.walletDao = walletDao
        this.db = db
        this.time = time
    }

    constructor(
        recurringBillDao: RecurringBillDao,
        ledger: LedgerRepository,
        walletDao: WalletDao,
        time: TimeProvider,
    ) {
        this.recurringBillDao = recurringBillDao
        this.ledger = ledger
        this.walletDao = walletDao
        this.db = null
        this.time = time
    }

    private suspend inline fun <T> inTransaction(crossinline block: suspend () -> T): T =
        if (db != null) db.withTransaction { block() } else block()

    fun observeAll(): Flow<List<RecurringBill>> =
        recurringBillDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    suspend fun allOnce(): List<RecurringBill> =
        recurringBillDao.all().map { it.toDomain() }

    /** Creates or updates a recurring bill, preserving payment history and creation timestamp on edit. */
    suspend fun save(
        id: String? = null,
        nama: String,
        nominal: Long,
        walletId: String,
        categoryId: String?,
        dueDayOfMonth: Int,
        aktif: Boolean = true,
        reminderEnabled: Boolean = true,
    ): RecurringBill {
        val cleaned = nama.trim().take(MAX_BILL_NAME_LEN)
        require(cleaned.isNotEmpty()) { "Nama tagihan wajib diisi." }
        require(nominal > 0L) { "Nominal tagihan harus lebih dari 0." }
        require(dueDayOfMonth in 1..31) { "Tanggal jatuh tempo harus antara 1 sampai 31." }

        val existing = id?.takeIf { it.isNotBlank() }?.let { recurringBillDao.byId(it) }
        val bill = RecurringBill(
            id = existing?.id ?: id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),
            nama = cleaned,
            nominal = nominal,
            walletId = walletId,
            categoryId = categoryId?.takeIf { it.isNotBlank() },
            dueDayOfMonth = dueDayOfMonth,
            aktif = aktif,
            lastPaidYearMonth = existing?.lastPaidYearMonth,
            reminderEnabled = reminderEnabled,
            createdAt = existing?.createdAt ?: time.nowMillis(),
        )
        recurringBillDao.upsert(bill.toEntity())
        return bill
    }

    suspend fun setAktif(id: String, aktif: Boolean) {
        recurringBillDao.setAktif(id, aktif)
    }

    suspend fun delete(id: String) {
        recurringBillDao.deleteById(id)
    }

    /** Records this month's expense for [billId] and marks it paid; returns null if skipped. */
    suspend fun markPaid(billId: String): Transaction? = inTransaction {
        val bill = recurringBillDao.byId(billId) ?: return@inTransaction null
        if (!bill.aktif) return@inTransaction null
        val currentMonth = YearMonth.from(time.today()).toString()
        if (bill.lastPaidYearMonth == currentMonth) return@inTransaction null

        val foreignWallet = walletDao.byId(bill.walletId)?.takeIf { CurrencyFormat.isForeign(it.currencyCode) }
        val originalAmount: Long?
        val rateSnapshot: Long?
        if (foreignWallet != null) {
            val rate = foreignWallet.exchangeRateToIdr.coerceAtLeast(1L)
            originalAmount = CurrencyFormat.fromIdrToMinor(bill.nominal, foreignWallet.currencyCode, rate)
            rateSnapshot = rate
        } else {
            originalAmount = null
            rateSnapshot = null
        }

        val tx = ledger.catat(
            jenis = Jenis.KELUAR,
            nominal = bill.nominal,
            walletId = bill.walletId,
            keterangan = bill.nama,
            waktu = time.nowMillis(),
            categoryId = bill.categoryId,
            originalAmount = originalAmount,
            rateSnapshot = rateSnapshot,
        )
        recurringBillDao.markPaid(bill.id, currentMonth)
        tx
    }

    suspend fun unmarkPaid(billId: String) {
        recurringBillDao.markPaid(billId, null)
    }

    private companion object {
        const val MAX_BILL_NAME_LEN = 40
    }
}
