package com.nijika21.yourmoney.domain.reminder

import com.nijika21.yourmoney.domain.model.CashDayStatus
import com.nijika21.yourmoney.domain.model.DailyCashStatus
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Pure daily rollover logic for `daily_cash_status` (TDD §3.7).
 *
 * Rules:
 * - Any `MENUNGGU` day older than [MAX_PENDING_DAYS] days is auto-closed to `TIDAK_TERCATAT`.
 * - Any `MENUNGGU` day that now has a cash transaction transitions to `TERCATAT`.
 * - Missing days between the last known day (clamped to 7 days back) and [today] are
 *   backfilled as `MENUNGGU` (or `TERCATAT` if cash was already logged on that day).
 * - On a brand-new install with no existing rows, only [today] is seeded so the user
 *   never inherits 7 phantom overdue days from before installation.
 */
object DayRoller {

    const val MAX_PENDING_DAYS: Long = 7L

    fun computeUpdates(
        today: LocalDate,
        nowMillis: Long,
        existing: List<DailyCashStatus>,
        cashDaysWithTx: Set<LocalDate>,
        includeToday: Boolean = true,
    ): List<DailyCashStatus> {
        val byDate = existing.associateBy { LocalDate.parse(it.date) }
        val updates = mutableListOf<DailyCashStatus>()

        // 1. Settle existing MENUNGGU rows that expired (> 7 days) or got cash logged.
        for ((date, row) in byDate) {
            if (row.status != CashDayStatus.MENUNGGU) continue
            val ageDays = ChronoUnit.DAYS.between(date, today)
            when {
                date in cashDaysWithTx -> updates += row.copy(
                    status = CashDayStatus.TERCATAT,
                    answeredAt = nowMillis,
                )
                ageDays > MAX_PENDING_DAYS -> updates += row.copy(
                    status = CashDayStatus.TIDAK_TERCATAT,
                    answeredAt = nowMillis,
                )
            }
        }

        // 2. Backfill any missing dates from the latest recorded day through `endDate`.
        val endDate = if (includeToday) today else today.minusDays(1)
        val latestKnown = byDate.keys.maxOrNull()
        val earliestAllowed = today.minusDays(MAX_PENDING_DAYS - 1)
        val startDate = when {
            latestKnown == null -> if (includeToday) today else return updates
            latestKnown.isBefore(earliestAllowed) -> earliestAllowed
            else -> latestKnown.plusDays(1)
        }

        var cursor = startDate
        while (!cursor.isAfter(endDate)) {
            if (cursor !in byDate) {
                val hasCash = cursor in cashDaysWithTx
                updates += DailyCashStatus(
                    date = cursor.toString(),
                    status = if (hasCash) CashDayStatus.TERCATAT else CashDayStatus.MENUNGGU,
                    answeredAt = if (hasCash) nowMillis else null,
                )
            }
            cursor = cursor.plusDays(1)
        }

        return updates
    }
}
