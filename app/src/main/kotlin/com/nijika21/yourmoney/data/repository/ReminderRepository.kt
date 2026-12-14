package com.nijika21.yourmoney.data.repository

import com.nijika21.yourmoney.data.db.dao.DailyCashStatusDao
import com.nijika21.yourmoney.data.db.dao.TransactionDao
import com.nijika21.yourmoney.data.db.entity.TransactionEntity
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderRepository @Inject constructor(
    private val dailyCashStatusDao: DailyCashStatusDao,
    private val transactionDao: TransactionDao,
    private val time: TimeProvider,
) {
    private val rollGate = Mutex()

    fun observePendingDays(): Flow<List<DailyCashStatus>> =
        dailyCashStatusDao.observeByStatus(CashDayStatus.MENUNGGU.name)
            .map { rows -> rows.map { it.toDomain() }.sortedByDescending { it.date } }

    fun observeRecentDays(limit: Int = 10): Flow<List<DailyCashStatus>> =
        dailyCashStatusDao.observeRecent(limit)
            .map { rows -> rows.map { it.toDomain() } }

    suspend fun pendingDays(): List<DailyCashStatus> = observePendingDays().first()

    /** Rolls daily cash status up to today, auto-closes >7d pending rows, and syncs cash expenses. */
    suspend fun rollAndSync(includeToday: Boolean = true): List<DailyCashStatus> = rollGate.withLock {
        val today = time.today()
        val zone = time.zone()
        val now = time.nowMillis()
        val recent = dailyCashStatusDao.observeRecent(30).first().map { it.toDomain() }
        val allPending = dailyCashStatusDao.byStatus(CashDayStatus.MENUNGGU.name).map { it.toDomain() }
        val existing = (recent + allPending).distinctBy { it.date }

        val windowStart = today.minusDays(DayRoller.MAX_PENDING_DAYS + 1)
            .atStartOfDay(zone).toInstant().toEpochMilli()
        val windowEndExclusive = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val cashDays = cashKeluarBetween(windowStart, windowEndExclusive - 1L, zone)
            .map { it.first }
            .toSet()

        val updates = DayRoller.computeUpdates(
            today = today,
            nowMillis = now,
            existing = existing,
            cashDaysWithTx = cashDays,
            includeToday = includeToday,
        )
        if (updates.isNotEmpty()) {
            dailyCashStatusDao.upsertAll(updates.map { it.toEntity() })
        }
        pendingDays()
    }

    suspend fun markNol(date: LocalDate) = markStatus(date, CashDayStatus.NOL)

    suspend fun markTercatat(date: LocalDate) = markStatus(date, CashDayStatus.TERCATAT)

    private suspend fun markStatus(date: LocalDate, status: CashDayStatus) {
        dailyCashStatusDao.upsert(
            DailyCashStatus(
                date = date.toString(),
                status = status,
                answeredAt = time.nowMillis(),
            ).toEntity(),
        )
    }

    suspend fun cashKeluarOn(date: LocalDate): Long {
        val zone = time.zone()
        val from = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val until = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val todayEnd = time.today().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val searchUntil = maxOf(until, todayEnd) - 1L
        return cashKeluarBetween(from, searchUntil, zone)
            .filter { (txDate, _) -> txDate == date }
            .sumOf { (_, tx) -> tx.nominal }
    }

    private suspend fun cashKeluarBetween(
        from: Long,
        untilInclusive: Long,
        zone: ZoneId,
    ): Sequence<Pair<LocalDate, TransactionEntity>> =
        transactionDao.liveBetween(from, untilInclusive)
            .asSequence()
            .filter { it.walletId == WalletIds.TUNAI && it.jenis == Jenis.KELUAR.name }
            .map { tx ->
                val txDate = tx.tanggalTransaksi?.let { LocalDate.ofEpochDay(it) }
                    ?: LocalDate.ofInstant(Instant.ofEpochMilli(tx.waktu), zone)
                txDate to tx
            }
}
