package com.nijika21.yourmoney.domain.model

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class RecurringBill(
    val id: String,
    val nama: String,
    val nominal: Long,
    val walletId: String,
    val categoryId: String? = null,
    val dueDayOfMonth: Int,
    val aktif: Boolean = true,
    val lastPaidYearMonth: String? = null,
    val reminderEnabled: Boolean = true,
    val createdAt: Long,
)

object RecurringSchedule {

    fun effectiveDueDate(bill: RecurringBill, yearMonth: YearMonth): LocalDate =
        yearMonth.atDay(bill.dueDayOfMonth.coerceIn(1, yearMonth.lengthOfMonth()))

    fun isPaidForMonth(bill: RecurringBill, yearMonth: YearMonth): Boolean =
        bill.lastPaidYearMonth == yearMonth.toString()

    fun daysUntilDue(bill: RecurringBill, today: LocalDate): Long =
        ChronoUnit.DAYS.between(today, effectiveDueDate(bill, YearMonth.from(today)))

    fun unpaidCommitmentsForMonth(bills: List<RecurringBill>, yearMonth: YearMonth): Long =
        bills
            .filter { it.aktif && !isPaidForMonth(it, yearMonth) }
            .sumOf { it.nominal }

    fun dueSoonBills(bills: List<RecurringBill>, today: LocalDate): List<RecurringBill> {
        val currentMonth = YearMonth.from(today)
        return bills.filter { bill ->
            bill.aktif &&
                bill.reminderEnabled &&
                !isPaidForMonth(bill, currentMonth) &&
                daysUntilDue(bill, today) in 0L..1L
        }
    }

    fun overdueBills(bills: List<RecurringBill>, today: LocalDate): List<RecurringBill> {
        val currentMonth = YearMonth.from(today)
        return bills.filter { bill ->
            bill.aktif &&
                !isPaidForMonth(bill, currentMonth) &&
                daysUntilDue(bill, today) < 0L
        }
    }
}
