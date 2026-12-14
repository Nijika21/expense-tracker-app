package com.nijika21.yourmoney.data.repository

import com.nijika21.yourmoney.data.db.dao.DailyCashStatusDao
import com.nijika21.yourmoney.data.db.dao.TransactionDao
import com.nijika21.yourmoney.data.db.entity.toDomain
import com.nijika21.yourmoney.data.db.entity.toEntity
import com.nijika21.yourmoney.domain.model.CashDayStatus
import com.nijika21.yourmoney.domain.model.DailyCashStatus
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.reminder.DayRoller
import com.nijika21.yourmoney.domain.time.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderRepository @Inject constructor(
    private val dailyCashStatusDao: DailyCashStatusDao,
    private val transactionDao: TransactionDao,
    private val time: TimeProvider,
) {
    fun observePendingDays(): Flow<List<DailyCashStatus>> =
        dailyCashStatusDao.observeByStatus(CashDayStatus.MENUNGGU.name)
            .map { rows -> rows.map { it.toDomain() }.sortedByDescending { it.date } }

    fun observeRecentDays(limit: Int = 10): Flow<List<DailyCashStatus>> =
        dailyCashStatusDao.observeRecent(limit)
            .map { rows -> rows.map { it.toDomain() } }

    suspend fun pendingDays(): List<DailyCashStatus> = observePendingDays().first()

    /**
     * Rolls `daily_cash_status` up to today, auto-closes rows older than 7 days,
     * and marks any day that already has a cash expense as `TERCATAT`.
     * Returns all remaining `MENUNGGU` days (newest first).
     */
    suspend fun rollAndSync(includeToday: Boolean = true): List<DailyCashStatus> {
        val today = time.today()
        val zone = time.zone()
        val now = time.nowMillis()
        val existing = dailyCashStatusDao.observeRecent(30).first().map { it.toDomain() }

        val windowStart = today.minusDays(DayRoller.MAX_PENDING_DAYS + 1)
            .atStartOfDay(zone).toInstant().toEpochMilli()
        val windowEnd = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val cashDays = transactionDao.liveBetween(windowStart, windowEnd)
            .asSequence()
            .filter { it.walletId == WalletIds.TUNAI && it.jenis == Jenis.KELUAR.name }
            .map { tx ->
                tx.tanggalTransaksi?.let { LocalDate.ofEpochDay(it) }
                    ?: LocalDate.ofInstant(Instant.ofEpochMilli(tx.waktu), zone)
            }
            .toSet()

        val updates = DayRoller.computeUpdates(
            today = today,
            nowMillis = now,
            existing = existing,
            cashDaysWithTx = cashDays,
            includeToday = includeToday,
        )
        for (row in updates) {
            dailyCashStatusDao.upsert(row.toEntity())
        }
        return pendingDays()
    }

    suspend fun markNol(date: LocalDate) {
        dailyCashStatusDao.upsert(
            DailyCashStatus(
                date = date.toString(),
                status = CashDayStatus.NOL,
                answeredAt = time.nowMillis(),
            ).toEntity(),
        )
    }

    suspend fun markTercatat(date: LocalDate) {
        dailyCashStatusDao.upsert(
            DailyCashStatus(
                date = date.toString(),
                status = CashDayStatus.TERCATAT,
                answeredAt = time.nowMillis(),
            ).toEntity(),
        )
    }

    suspend fun cashKeluarOn(date: LocalDate): Long {
        val zone = time.zone()
        val from = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val until = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val epochDay = date.toEpochDay()
        // Include both direct `waktu` on that day and back-dated rows pointing to `epochDay`.
        val todayEnd = time.today().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val searchUntil = maxOf(until, todayEnd)
        return transactionDao.liveBetween(from, searchUntil)
            .asSequence()
            .filter { it.walletId == WalletIds.TUNAI && it.jenis == Jenis.KELUAR.name }
            .filter { tx ->
                val txDay = tx.tanggalTransaksi
                    ?: LocalDate.ofInstant(Instant.ofEpochMilli(tx.waktu), zone).toEpochDay()
                txDay == epochDay
            }
            .sumOf { it.nominal }
    }
}
