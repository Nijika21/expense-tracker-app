package com.nijika21.yourmoney.ui.recurring

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.repository.CategoryRepository
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.data.repository.RecurringRepository
import com.nijika21.yourmoney.domain.model.Category
import com.nijika21.yourmoney.domain.model.RecurringBill
import com.nijika21.yourmoney.domain.model.RecurringSchedule
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.ui.cashentry.WalletChoice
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

enum class RecurringStatusKind { OVERDUE, DUE_TODAY, DUE_TOMORROW, UPCOMING, PAID, INACTIVE }

data class RecurringBillUi(
    val id: String,
    val nama: String,
    val nominal: Long,
    val nominalLabel: String,
    val walletId: String,
    val walletName: String,
    val categoryId: String?,
    val categoryName: String?,
    val dueDayOfMonth: Int,
    val dueLabel: String,
    val statusKind: RecurringStatusKind,
    val statusLabel: String,
    val aktif: Boolean,
    val reminderEnabled: Boolean,
    val paidThisMonth: Boolean,
)

data class RecurringUiState(
    val monthLabel: String = "",
    val totalMonthly: String = Rupiah.format(0),
    val unpaidMonthly: String = Rupiah.format(0),
    val unpaidCount: Int = 0,
    val dueOrOverdue: List<RecurringBillUi> = emptyList(),
    val upcoming: List<RecurringBillUi> = emptyList(),
    val paid: List<RecurringBillUi> = emptyList(),
    val inactive: List<RecurringBillUi> = emptyList(),
    val wallets: List<WalletChoice> = emptyList(),
    val categories: List<Category> = emptyList(),
    val loading: Boolean = true,
)

/** Manages monthly recurring bills, commitment totals, and one-tap payment recording. */
@HiltViewModel
class RecurringViewModel @Inject constructor(
    private val recurringRepository: RecurringRepository,
    ledger: LedgerRepository,
    categoryRepository: CategoryRepository,
    private val time: TimeProvider,
) : ViewModel() {

    private val _events = Channel<String>(Channel.BUFFERED)
    val events: Flow<String> = _events.receiveAsFlow()

    private val initialMonthLabel = YearMonth.from(time.today()).format(MONTH_FORMATTER)

    val uiState: StateFlow<RecurringUiState> = combine(
        recurringRepository.observeAll(),
        ledger.observeAllWallets(),
        categoryRepository.observeCategories(),
    ) { bills, allWallets, categories ->
        val today = time.today()
        val yearMonth = YearMonth.from(today)
        val monthLabel = yearMonth.format(MONTH_FORMATTER)

        val walletNames = allWallets.associate { it.wallet.id to it.wallet.nama }
        val activeWalletChoices = allWallets
            .filter { it.wallet.aktif }
            .map { WalletChoice(it.wallet.id, it.wallet.nama) }
        val categoryNames = categories.associate { it.id to it.nama }

        val activeBills = bills.filter { it.aktif }
        val totalMonthlyAmount = activeBills.sumOf { it.nominal }
        val unpaidMonthlyAmount = RecurringSchedule.unpaidCommitmentsForMonth(bills, yearMonth)
        val unpaidCount = activeBills.count { !RecurringSchedule.isPaidForMonth(it, yearMonth) }

        val dueOrOverduePairs = mutableListOf<Pair<Long, RecurringBillUi>>()
        val upcomingList = mutableListOf<RecurringBillUi>()
        val paidList = mutableListOf<RecurringBillUi>()
        val inactiveList = mutableListOf<RecurringBillUi>()

        for (bill in bills) {
            val paidThisMonth = RecurringSchedule.isPaidForMonth(bill, yearMonth)
            val daysUntil = RecurringSchedule.daysUntilDue(bill, today)
            val (statusKind, statusLabel) = resolveStatus(bill, paidThisMonth, daysUntil)

            val ui = RecurringBillUi(
                id = bill.id,
                nama = bill.nama,
                nominal = bill.nominal,
                nominalLabel = Rupiah.format(bill.nominal),
                walletId = bill.walletId,
                walletName = walletNames[bill.walletId] ?: "Dompet",
                categoryId = bill.categoryId,
                categoryName = bill.categoryId?.let { categoryNames[it] },
                dueDayOfMonth = bill.dueDayOfMonth,
                dueLabel = "Tgl ${bill.dueDayOfMonth}",
                statusKind = statusKind,
                statusLabel = statusLabel,
                aktif = bill.aktif,
                reminderEnabled = bill.reminderEnabled,
                paidThisMonth = paidThisMonth,
            )

            when (statusKind) {
                RecurringStatusKind.OVERDUE,
                RecurringStatusKind.DUE_TODAY,
                RecurringStatusKind.DUE_TOMORROW,
                -> dueOrOverduePairs += daysUntil to ui

                RecurringStatusKind.UPCOMING -> upcomingList += ui
                RecurringStatusKind.PAID -> paidList += ui
                RecurringStatusKind.INACTIVE -> inactiveList += ui
            }
        }

        val nameComparator = compareBy<RecurringBillUi>({ it.dueDayOfMonth }, { it.nama.lowercase(INDONESIAN) })

        RecurringUiState(
            monthLabel = monthLabel,
            totalMonthly = Rupiah.format(totalMonthlyAmount),
            unpaidMonthly = Rupiah.format(unpaidMonthlyAmount),
            unpaidCount = unpaidCount,
            dueOrOverdue = dueOrOverduePairs
                .sortedWith(compareBy<Pair<Long, RecurringBillUi>>({ it.first }, { it.second.nama.lowercase(INDONESIAN) }))
                .map { it.second },
            upcoming = upcomingList.sortedWith(nameComparator),
            paid = paidList.sortedWith(nameComparator),
            inactive = inactiveList.sortedWith(nameComparator),
            wallets = activeWalletChoices,
            categories = categories,
            loading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RecurringUiState(monthLabel = initialMonthLabel),
    )

    fun saveBill(
        id: String?,
        nama: String,
        nominal: Long,
        walletId: String,
        categoryId: String?,
        dueDayOfMonth: Int,
        aktif: Boolean,
        reminderEnabled: Boolean,
    ) {
        viewModelScope.launch {
            runCatching {
                recurringRepository.save(
                    id = id,
                    nama = nama,
                    nominal = nominal,
                    walletId = walletId,
                    categoryId = categoryId,
                    dueDayOfMonth = dueDayOfMonth,
                    aktif = aktif,
                    reminderEnabled = reminderEnabled,
                )
            }.onSuccess {
                _events.trySend("Tagihan rutin disimpan.")
            }.onFailure { err ->
                _events.trySend(err.message ?: "Gagal menyimpan tagihan rutin.")
            }
        }
    }

    fun markPaid(billId: String) {
        viewModelScope.launch {
            runCatching { recurringRepository.markPaid(billId) }
                .onSuccess { tx ->
                    _events.trySend(
                        if (tx != null) "Ditandai lunas dan dicatat." else "Sudah dibayar bulan ini.",
                    )
                }
                .onFailure { err ->
                    _events.trySend(err.message ?: "Gagal menandai lunas.")
                }
        }
    }

    fun unmarkPaid(billId: String) {
        viewModelScope.launch {
            runCatching { recurringRepository.unmarkPaid(billId) }
                .onSuccess { _events.trySend("Status lunas dibatalkan.") }
                .onFailure { err -> _events.trySend(err.message ?: "Gagal membatalkan status lunas.") }
        }
    }

    fun setAktif(billId: String, aktif: Boolean) {
        viewModelScope.launch {
            runCatching { recurringRepository.setAktif(billId, aktif) }
                .onSuccess {
                    _events.trySend(if (aktif) "Tagihan diaktifkan." else "Tagihan dinonaktifkan.")
                }
                .onFailure { err ->
                    _events.trySend(err.message ?: "Gagal memperbarui status tagihan.")
                }
        }
    }

    fun deleteBill(billId: String) {
        viewModelScope.launch {
            runCatching { recurringRepository.delete(billId) }
                .onSuccess { _events.trySend("Tagihan rutin dihapus.") }
                .onFailure { err -> _events.trySend(err.message ?: "Gagal menghapus tagihan rutin.") }
        }
    }

    private fun resolveStatus(
        bill: RecurringBill,
        paidThisMonth: Boolean,
        daysUntil: Long,
    ): Pair<RecurringStatusKind, String> = when {
        !bill.aktif -> RecurringStatusKind.INACTIVE to "Nonaktif"
        paidThisMonth -> RecurringStatusKind.PAID to "Lunas"
        daysUntil < 0L -> RecurringStatusKind.OVERDUE to "Terlambat ${-daysUntil} hari"
        daysUntil == 0L -> RecurringStatusKind.DUE_TODAY to "Hari ini"
        daysUntil == 1L -> RecurringStatusKind.DUE_TOMORROW to "Besok"
        else -> RecurringStatusKind.UPCOMING to "$daysUntil hari lagi"
    }

    private companion object {
        val INDONESIAN: Locale = Locale.forLanguageTag("id-ID")
        val MONTH_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", INDONESIAN)
    }
}
