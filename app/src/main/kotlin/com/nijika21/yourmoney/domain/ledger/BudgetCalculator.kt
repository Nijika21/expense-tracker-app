package com.nijika21.yourmoney.domain.ledger

import com.nijika21.yourmoney.domain.model.MonthlyBudget
import com.nijika21.yourmoney.domain.model.Transaction
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

enum class BudgetHealth { HEALTHY, CAUTION, OVER }

data class CategoryBudgetProgress(
    val categoryId: String,
    val limitAmount: Long,
    val spentAmount: Long,
    val remainingAmount: Long,
    val usedPercent: Int,
    val health: BudgetHealth,
)

data class MonthlyBudgetSummary(
    val globalLimit: Long?,
    val spentMonth: Long,
    val remainingBudget: Long,
    val recurringCommitments: Long,
    val remainingDays: Int,
    val safeToSpendPerDay: Long?,
    val usedPercent: Int,
    val health: BudgetHealth,
    val categoryProgress: List<CategoryBudgetProgress>,
)

/** Computes monthly global and per-category budget progress while excluding Talangan principal. */
object BudgetCalculator {

    fun calculate(
        yearMonth: YearMonth,
        today: LocalDate,
        monthTransactions: List<Transaction>,
        budgets: List<MonthlyBudget>,
        recurringCommitments: Long = 0L,
    ): MonthlyBudgetSummary {
        val live = monthTransactions.filterNot { it.isDeleted }
        val spentMonth = PeriodTotals.of(live).keluar
        val remainingDays = if (YearMonth.from(today) == yearMonth) {
            (yearMonth.lengthOfMonth() - today.dayOfMonth + 1).coerceAtLeast(1)
        } else {
            yearMonth.lengthOfMonth()
        }

        val globalLimit = budgets.firstOrNull { it.categoryId == null && it.limitAmount > 0L }?.limitAmount
        val remainingBudget = (globalLimit ?: 0L) - spentMonth
        val safeToSpendPerDay = globalLimit?.let { (remainingBudget - recurringCommitments) / remainingDays }
        val usedPercent = globalLimit?.let {
            ((spentMonth * 100.0) / it).roundToInt().coerceAtLeast(0)
        } ?: 0
        val health = when {
            globalLimit == null -> BudgetHealth.HEALTHY
            remainingBudget < 0L || (safeToSpendPerDay ?: 0L) < 0L -> BudgetHealth.OVER
            spentMonth * 100L >= globalLimit * 80L -> BudgetHealth.CAUTION
            else -> BudgetHealth.HEALTHY
        }

        val spentByCategory = HashMap<String, Long>()
        for (tx in live) {
            if (tx.jenis.countsAsKeluar && tx.talanganState == null) {
                val categoryId = tx.categoryId ?: continue
                spentByCategory[categoryId] = (spentByCategory[categoryId] ?: 0L) + tx.nominal + tx.biayaAdmin
            }
        }

        val categoryProgress = budgets
            .mapNotNull { budget ->
                val categoryId = budget.categoryId ?: return@mapNotNull null
                if (budget.limitAmount <= 0L) return@mapNotNull null
                val spent = spentByCategory[categoryId] ?: 0L
                val remaining = budget.limitAmount - spent
                val catUsedPercent = ((spent * 100.0) / budget.limitAmount).roundToInt().coerceAtLeast(0)
                val catHealth = when {
                    remaining < 0L -> BudgetHealth.OVER
                    spent * 100L >= budget.limitAmount * 80L -> BudgetHealth.CAUTION
                    else -> BudgetHealth.HEALTHY
                }
                CategoryBudgetProgress(
                    categoryId = categoryId,
                    limitAmount = budget.limitAmount,
                    spentAmount = spent,
                    remainingAmount = remaining,
                    usedPercent = catUsedPercent,
                    health = catHealth,
                )
            }
            .sortedWith(
                compareByDescending<CategoryBudgetProgress> { it.usedPercent }
                    .thenByDescending { it.limitAmount },
            )

        return MonthlyBudgetSummary(
            globalLimit = globalLimit,
            spentMonth = spentMonth,
            remainingBudget = remainingBudget,
            recurringCommitments = recurringCommitments,
            remainingDays = remainingDays,
            safeToSpendPerDay = safeToSpendPerDay,
            usedPercent = usedPercent,
            health = health,
            categoryProgress = categoryProgress,
        )
    }
}
