package com.nijika21.yourmoney.ui.budget

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.repository.BudgetRepository
import com.nijika21.yourmoney.data.repository.CategoryRepository
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.data.repository.RecurringRepository
import com.nijika21.yourmoney.domain.ledger.BudgetCalculator
import com.nijika21.yourmoney.domain.ledger.BudgetHealth
import com.nijika21.yourmoney.domain.ledger.MonthlyBudgetSummary
import com.nijika21.yourmoney.domain.model.RecurringSchedule
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.domain.time.monthWindow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt

data class CategoryBudgetItemUi(
    val categoryId: String,
    val categoryName: String,
    val limitAmount: Long?,
    val spentAmount: Long,
    val remainingAmount: Long,
    val usedPercent: Int,
    val health: BudgetHealth,
)

data class BudgetUiState(
    val monthLabel: String = "",
    val summary: MonthlyBudgetSummary = MonthlyBudgetSummary(
        globalLimit = null,
        spentMonth = 0L,
        remainingBudget = 0L,
        recurringCommitments = 0L,
        remainingDays = 1,
        safeToSpendPerDay = null,
        usedPercent = 0,
        health = BudgetHealth.HEALTHY,
        categoryProgress = emptyList(),
    ),
    val categories: List<CategoryBudgetItemUi> = emptyList(),
    val unpaidRecurringCount: Int = 0,
)

@HiltViewModel
class BudgetViewModel @Inject constructor(
    ledger: LedgerRepository,
    private val budgetRepository: BudgetRepository,
    categoryRepository: CategoryRepository,
    recurringRepository: RecurringRepository,
    private val time: TimeProvider,
) : ViewModel() {

    private val initialToday = time.today()
    private val yearMonth = YearMonth.from(initialToday)
    private val monthWindow = time.monthWindow(initialToday)
    private val monthLabel = yearMonth.format(MONTH_FORMATTER)

    private val _events = Channel<String>(Channel.BUFFERED)
    val events: Flow<String> = _events.receiveAsFlow()

    val uiState: StateFlow<BudgetUiState> = combine(
        ledger.observeBetween(monthWindow.from, monthWindow.until),
        budgetRepository.observeBudgets(),
        categoryRepository.observeCategories(),
        recurringRepository.observeAll(),
    ) { transactions, budgets, categories, bills ->
        val unpaidCommitments = RecurringSchedule.unpaidCommitmentsForMonth(bills, yearMonth)
        val unpaidRecurringCount = bills.count { it.aktif && !RecurringSchedule.isPaidForMonth(it, yearMonth) }
        val summary = BudgetCalculator.calculate(
            yearMonth = yearMonth,
            today = time.today(),
            monthTransactions = transactions,
            budgets = budgets,
            recurringCommitments = unpaidCommitments,
        )
        val live = transactions.filterNot { it.isDeleted }
        val spentByCategory = HashMap<String, Long>()
        for (tx in live) {
            if (tx.jenis.countsAsKeluar && tx.talanganState == null) {
                val categoryId = tx.categoryId ?: continue
                spentByCategory[categoryId] = (spentByCategory[categoryId] ?: 0L) + tx.nominal + tx.biayaAdmin
            }
        }
        val limitByCategory = budgets.mapNotNull { budget ->
            val categoryId = budget.categoryId
            if (categoryId != null && budget.limitAmount > 0L) categoryId to budget.limitAmount else null
        }.toMap()

        val categoryItems = categories.map { category ->
            val spent = spentByCategory[category.id] ?: 0L
            val limit = limitByCategory[category.id]
            val remaining = (limit ?: 0L) - spent
            val usedPercent = limit?.let {
                ((spent * 100.0) / it).roundToInt().coerceAtLeast(0)
            } ?: 0
            val health = when {
                limit == null -> BudgetHealth.HEALTHY
                remaining < 0L -> BudgetHealth.OVER
                spent * 100L >= limit * 80L -> BudgetHealth.CAUTION
                else -> BudgetHealth.HEALTHY
            }
            CategoryBudgetItemUi(
                categoryId = category.id,
                categoryName = category.nama,
                limitAmount = limit,
                spentAmount = spent,
                remainingAmount = remaining,
                usedPercent = usedPercent,
                health = health,
            )
        }

        BudgetUiState(
            monthLabel = monthLabel,
            summary = summary,
            categories = categoryItems,
            unpaidRecurringCount = unpaidRecurringCount,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BudgetUiState(monthLabel = monthLabel),
    )

    fun setGlobalBudget(limit: Long) {
        val normalized = limit.coerceAtLeast(0L)
        viewModelScope.launch {
            runCatching { budgetRepository.setGlobalBudget(normalized) }
                .onSuccess {
                    _events.trySend(
                        if (normalized > 0L) "Budget bulanan disimpan." else "Budget bulanan dihapus.",
                    )
                }
                .onFailure { _events.trySend(it.message ?: "Gagal menyimpan budget.") }
        }
    }

    fun setCategoryBudget(categoryId: String, limit: Long) {
        val normalized = limit.coerceAtLeast(0L)
        viewModelScope.launch {
            runCatching { budgetRepository.setCategoryBudget(categoryId, normalized) }
                .onSuccess {
                    _events.trySend(
                        if (normalized > 0L) "Batas kategori disimpan." else "Batas kategori dihapus.",
                    )
                }
                .onFailure { _events.trySend(it.message ?: "Gagal menyimpan batas kategori.") }
        }
    }

    private companion object {
        val INDONESIAN: Locale = Locale.forLanguageTag("id-ID")
        val MONTH_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", INDONESIAN)
    }
}
