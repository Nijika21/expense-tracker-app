package com.nijika21.yourmoney.ui.riwayat

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.insertSeparators
import androidx.paging.map
import com.nijika21.yourmoney.data.repository.CategoryRepository
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.data.security.SecurityStore
import com.nijika21.yourmoney.domain.export.CsvExporter
import com.nijika21.yourmoney.domain.ledger.PeriodTotals
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.Transaction
import com.nijika21.yourmoney.domain.model.TransactionSort
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.ui.cashentry.WalletChoice
import com.nijika21.yourmoney.ui.components.TxRowUi
import com.nijika21.yourmoney.ui.format.dayBadge
import com.nijika21.yourmoney.ui.format.displayKeterangan
import com.nijika21.yourmoney.ui.format.formatClock
import com.nijika21.yourmoney.ui.format.formatDay
import com.nijika21.yourmoney.ui.format.formatRowAmount
import com.nijika21.yourmoney.ui.format.formatSignedBare
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import javax.inject.Inject

enum class RiwayatPeriod(val label: String) {
    HARI("Hari"),
    MINGGU("Minggu"),
    BULAN("Bulan"),
}

enum class RiwayatJenisFilter(val label: String, val queryValue: String) {
    KELUAR("Keluar", "KELUAR"),
    MASUK("Masuk", "MASUK"),
    PINDAH("Pindah", "PINDAH_DOMPET"),
    KOREKSI("Koreksi", "KOREKSI"),
}

sealed interface RiwayatListItem {
    data class DayHeader(val key: String, val label: String) : RiwayatListItem
    data class Row(val tx: TxRowUi, val dayKey: String) : RiwayatListItem
}

data class RiwayatUiState(
    val period: RiwayatPeriod = RiwayatPeriod.BULAN,
    val periodLabel: String = "",
    val canGoNext: Boolean = false,
    val activeYearMonth: String = "",
    val previousMonthBannerLabel: String? = null,
    val previousMonthIso: String = "",
    val query: String = "",
    val selectedWalletId: String? = null,
    val selectedJenis: RiwayatJenisFilter? = null,
    val sort: TransactionSort = TransactionSort.TERBARU,
    val wallets: List<WalletChoice> = emptyList(),
    val masuk: String = Rupiah.grouped(0),
    val keluar: String = Rupiah.grouped(0),
    val selisih: String = "0",
    val selisihPositive: Boolean = true,
    val keluarNonTunai: String = Rupiah.grouped(0),
    val keluarTunai: String = Rupiah.grouped(0),
) {
    val hasActiveFilterOrSort: Boolean
        get() = selectedWalletId != null || selectedJenis != null || sort != TransactionSort.TERBARU
}

private data class RiwayatQuery(
    val period: RiwayatPeriod,
    val offset: Int,
    val walletId: String?,
    val jenis: RiwayatJenisFilter?,
    val sort: TransactionSort,
    val query: String,
)

@HiltViewModel
class RiwayatViewModel @Inject constructor(
    private val ledger: LedgerRepository,
    private val categoryRepository: CategoryRepository,
    private val securityStore: SecurityStore,
    private val time: TimeProvider,
) : ViewModel() {

    private val _events = Channel<String>(Channel.BUFFERED)
    val events: Flow<String> = _events.receiveAsFlow()

    private val period = MutableStateFlow(RiwayatPeriod.BULAN)
    private val periodOffset = MutableStateFlow(0)
    private val selectedWalletId = MutableStateFlow<String?>(null)
    private val selectedJenis = MutableStateFlow<RiwayatJenisFilter?>(null)
    private val sort = MutableStateFlow(TransactionSort.TERBARU)
    private val searchQuery = MutableStateFlow("")
    private val dayRefresh = MutableStateFlow(0)

    private val todayFlow: Flow<LocalDate> = flow {
        while (true) {
            val today = time.today()
            val zone = time.zone()
            emit(today)
            val nextMidnightMillis = today.plusDays(1)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()
            val waitMillis = (nextMidnightMillis - time.nowMillis() + 50L).coerceAtLeast(1_000L)
            delay(waitMillis)
        }
    }

    private val activeToday: Flow<LocalDate> = combine(todayFlow, dayRefresh) { _, _ ->
        time.today()
    }.distinctUntilChanged()

    @OptIn(FlowPreview::class)
    private val debouncedQuery = searchQuery.debounce(180)

    private val baseFilterFlow: Flow<RiwayatQuery> = combine(
        period,
        periodOffset,
        selectedWalletId,
        selectedJenis,
        sort,
    ) { p, off, w, j, s -> RiwayatQuery(p, off, w, j, s, "") }

    private val filterFlow: Flow<RiwayatQuery> = combine(
        baseFilterFlow,
        debouncedQuery,
    ) { base, q -> base.copy(query = q) }

    private val uiFilterFlow: Flow<RiwayatQuery> = combine(
        baseFilterFlow,
        searchQuery,
    ) { base, q -> base.copy(query = q) }

    private val walletsFlow = ledger.observeAllWallets()

    // Distinct wallet name map so transaction writes never tear down and recreate the active Pager.
    private val walletNamesFlow: Flow<Map<String, String>> = walletsFlow
        .map { ws -> ws.associate { it.wallet.id to it.wallet.nama } }
        .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val periodTransactions: Flow<List<Transaction>> = combine(
        period,
        periodOffset,
        activeToday,
    ) { p, off, today ->
        resolveBounds(p, off, today, time.zone())
    }.flatMapLatest { bounds ->
        ledger.observeBetween(bounds.fromMillis, bounds.untilMillis)
    }

    val uiState: StateFlow<RiwayatUiState> = combine(
        uiFilterFlow,
        walletsFlow,
        periodTransactions,
        securityStore.dismissedBannerMonth,
        activeToday,
    ) { filter, wallets, txs, dismissedMonth, today ->
        val zone = time.zone()
        val bounds = resolveBounds(filter.period, filter.offset, today, zone)

        val filtered = filterTransactions(txs, filter.walletId, filter.jenis, filter.query)
        val totals = PeriodTotals.of(filtered)
        val net = totals.masuk - totals.keluar + totals.koreksi

        var nonTunai = 0L
        var tunai = 0L
        for (tx in filtered) {
            if (tx.isDeleted) continue
            val feeApplies = !tx.jenis.isKoreksi &&
                tx.biayaAdmin > 0L &&
                (filter.walletId == null || tx.walletId == filter.walletId)
            if (tx.jenis.countsAsKeluar) {
                val spend = tx.nominal + if (feeApplies) tx.biayaAdmin else 0L
                if (tx.walletId == WalletIds.TUNAI) tunai += spend
                else nonTunai += spend
            } else if (feeApplies) {
                if (tx.walletId == WalletIds.TUNAI) tunai += tx.biayaAdmin
                else nonTunai += tx.biayaAdmin
            }
        }

        val prevMonth = YearMonth.from(today).minusMonths(1)
        val prevIso = prevMonth.toString()
        val showBanner = today.dayOfMonth <= 7 && dismissedMonth != prevIso
        val prevLabel = if (showBanner) {
            val name = prevMonth.format(MONTH_ONLY).replaceFirstChar { it.uppercase(ID_LOCALE) }
            "Ringkasan $name tersedia"
        } else {
            null
        }

        val txWalletIds = buildSet {
            for (tx in txs) {
                add(tx.walletId)
                tx.walletTujuanId?.let(::add)
            }
        }
        val visibleWallets = wallets
            .filter { it.wallet.aktif || it.wallet.id in txWalletIds || it.wallet.id == filter.walletId }
            .map { WalletChoice(it.wallet.id, it.wallet.nama) }

        RiwayatUiState(
            period = filter.period,
            periodLabel = bounds.label,
            canGoNext = filter.offset < 0,
            activeYearMonth = bounds.yearMonth.toString(),
            previousMonthBannerLabel = prevLabel,
            previousMonthIso = prevIso,
            query = filter.query,
            selectedWalletId = filter.walletId,
            selectedJenis = filter.jenis,
            sort = filter.sort,
            wallets = visibleWallets,
            masuk = Rupiah.grouped(totals.masuk),
            keluar = Rupiah.grouped(totals.keluar),
            selisih = formatSignedBare(net),
            selisihPositive = net >= 0L,
            keluarNonTunai = Rupiah.grouped(nonTunai),
            keluarTunai = Rupiah.grouped(tunai),
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RiwayatUiState(),
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val pagedItems: Flow<PagingData<RiwayatListItem>> = combine(
        filterFlow,
        walletNamesFlow,
        activeToday,
    ) { filter, walletNames, today ->
        Triple(filter, walletNames, today)
    }.flatMapLatest { (filter, walletNames, today) ->
        val zone = time.zone()
        val bounds = resolveBounds(filter.period, filter.offset, today, zone)
        val byDate = filter.sort == TransactionSort.TERBARU || filter.sort == TransactionSort.TERLAMA

        ledger.observePagedFiltered(
            from = bounds.fromMillis,
            until = bounds.untilMillis,
            walletId = filter.walletId,
            jenisFilter = filter.jenis?.queryValue,
            query = filter.query,
            sort = filter.sort,
        ).map { pagingData ->
            val mapped = pagingData.map { tx ->
                val txDate = LocalDate.ofInstant(Instant.ofEpochMilli(tx.waktu), zone)
                val wLabel = if (tx.jenis == Jenis.PINDAH_DOMPET && tx.walletTujuanId != null) {
                    "${walletNames[tx.walletId] ?: tx.walletId} \u2192 ${walletNames[tx.walletTujuanId] ?: tx.walletTujuanId}"
                } else {
                    walletNames[tx.walletId] ?: tx.walletId
                }
                val timePart = if (byDate) {
                    formatClock(tx.waktu, zone)
                } else {
                    "${txDate.format(DAY_NUM)}, ${formatClock(tx.waktu, zone)}"
                }
                RiwayatListItem.Row(
                    tx = TxRowUi(
                        id = tx.id,
                        keterangan = displayKeterangan(tx.keterangan, tx.jenis),
                        walletAndTime = "$wLabel · $timePart",
                        catatan = tx.catatan,
                        amount = formatRowAmount(tx.jenis, tx.nominal),
                        jenis = tx.jenis,
                        diedit = tx.editedAt != null,
                        dateBadge = dayBadge(tx.tanggalTransaksi, tx.waktu, today, zone),
                        biayaBadge = tx.biayaAdmin.takeIf { it > 0L }?.let { "Biaya ${Rupiah.grouped(it)}" },
                    ),
                    dayKey = txDate.toString(),
                )
            }
            // Day headers are only inserted for chronological sorts to prevent duplicate LazyColumn keys.
            if (byDate) {
                mapped.insertSeparators { before, after ->
                    if (after == null) return@insertSeparators null
                    if (before == null || before.dayKey != after.dayKey) {
                        val date = LocalDate.parse(after.dayKey)
                        val millis = date.atStartOfDay(zone).toInstant().toEpochMilli()
                        val label = formatDay(millis, zone).replaceFirstChar { it.uppercase(ID_LOCALE) }
                        RiwayatListItem.DayHeader(key = "hdr_${after.dayKey}", label = label)
                    } else {
                        null
                    }
                }
            } else {
                mapped.map<RiwayatListItem.Row, RiwayatListItem> { it }
            }
        }
    }.cachedIn(viewModelScope)

    fun setPeriod(newPeriod: RiwayatPeriod) {
        if (period.value == newPeriod) return
        period.value = newPeriod
        periodOffset.value = 0
    }

    fun stepPeriod(delta: Int) {
        val next = (periodOffset.value + delta).coerceAtMost(0)
        periodOffset.value = next
    }

    fun setQuery(value: String) {
        searchQuery.value = value
    }

    fun selectWallet(walletId: String?) {
        selectedWalletId.value = if (walletId != null && selectedWalletId.value == walletId) null else walletId
    }

    fun selectJenis(jenis: RiwayatJenisFilter?) {
        selectedJenis.value = if (jenis != null && selectedJenis.value == jenis) null else jenis
    }

    fun refreshOnResume() {
        dayRefresh.update { it + 1 }
    }

    fun setSort(newSort: TransactionSort) {
        sort.value = newSort
    }

    fun resetFilters(clearQuery: Boolean = false) {
        selectedWalletId.value = null
        selectedJenis.value = null
        sort.value = TransactionSort.TERBARU
        if (clearQuery) searchQuery.value = ""
    }

    fun dismissMonthlyBanner(yearMonthIso: String) {
        securityStore.dismissBannerMonth(yearMonthIso)
    }

    fun defaultCsvFileName(): String {
        val today = time.today()
        val zone = time.zone()
        val currentPeriod = period.value
        val currentOffset = periodOffset.value
        val bounds = resolveBounds(currentPeriod, currentOffset, today, zone)
        val suffix = when (currentPeriod) {
            RiwayatPeriod.HARI -> today.plusDays(currentOffset.toLong()).toString()
            RiwayatPeriod.MINGGU -> {
                val start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    .plusWeeks(currentOffset.toLong())
                val end = start.plusDays(6)
                "${start}_${end}"
            }
            RiwayatPeriod.BULAN -> bounds.yearMonth.toString()
        }
        return "your-money-riwayat-$suffix.csv"
    }

    fun exportFilteredCsv(context: Context, uri: Uri) {
        val resolver = context.applicationContext.contentResolver
        val currentPeriod = period.value
        val currentOffset = periodOffset.value
        val currentWalletId = selectedWalletId.value
        val currentJenis = selectedJenis.value
        val currentQuery = searchQuery.value
        val currentSort = sort.value
        val today = time.today()
        val zone = time.zone()
        val bounds = resolveBounds(currentPeriod, currentOffset, today, zone)

        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val txs = ledger.betweenOnce(bounds.fromMillis, bounds.untilMillis)
                val filtered = filterTransactions(txs, currentWalletId, currentJenis, currentQuery)
                val rows = sortTransactions(filtered, currentSort)
                if (rows.isEmpty()) {
                    _events.trySend("Tidak ada transaksi untuk diekspor.")
                    return@launch
                }

                val wallets = ledger.observeAllWallets().first()
                val walletNames = wallets.associate { it.wallet.id to it.wallet.nama }
                val walletCurrencies = wallets.associate { it.wallet.id to it.wallet.currencyCode }
                val categoryNames = categoryRepository.observeCategories().first()
                    .associate { it.id to it.nama }

                val csv = CsvExporter.export(rows, walletNames, walletCurrencies, categoryNames, zone)
                val out = resolver.openOutputStream(uri) ?: error("Output stream tidak tersedia.")
                out.use { stream ->
                    stream.write(UTF8_BOM)
                    stream.write(csv.encodeToByteArray())
                    stream.flush()
                }
                _events.trySend("${rows.size} transaksi diekspor ke CSV.")
            }.onFailure {
                _events.trySend("Gagal mengekspor CSV.")
            }
        }
    }

    private fun filterTransactions(
        txs: List<Transaction>,
        walletId: String?,
        jenis: RiwayatJenisFilter?,
        rawQuery: String,
    ): List<Transaction> {
        val q = rawQuery.trim()
        return txs.filter { tx ->
            val jenisMatches = when (jenis) {
                null -> true
                RiwayatJenisFilter.KELUAR -> tx.jenis == Jenis.KELUAR
                RiwayatJenisFilter.MASUK -> tx.jenis == Jenis.MASUK
                RiwayatJenisFilter.PINDAH -> tx.jenis == Jenis.PINDAH_DOMPET
                RiwayatJenisFilter.KOREKSI -> tx.jenis == Jenis.KOREKSI_NAIK || tx.jenis == Jenis.KOREKSI_TURUN
            }
            (walletId == null || tx.walletId == walletId || tx.walletTujuanId == walletId) &&
                jenisMatches &&
                (q.isEmpty() || tx.keterangan.contains(q, ignoreCase = true) ||
                    tx.catatan?.contains(q, ignoreCase = true) == true)
        }
    }

    private fun sortTransactions(
        txs: List<Transaction>,
        sortOrder: TransactionSort,
    ): List<Transaction> = when (sortOrder) {
        TransactionSort.TERBARU -> txs.sortedWith(
            compareByDescending<Transaction> { it.waktu }.thenBy { it.id },
        )
        TransactionSort.TERLAMA -> txs.sortedWith(
            compareBy<Transaction> { it.waktu }.thenBy { it.id },
        )
        TransactionSort.TERBESAR -> txs.sortedWith(
            compareByDescending<Transaction> { it.nominal }
                .thenByDescending { it.waktu }
                .thenBy { it.id },
        )
        TransactionSort.TERKECIL -> txs.sortedWith(
            compareBy<Transaction> { it.nominal }
                .thenByDescending { it.waktu }
                .thenBy { it.id },
        )
    }

    private data class PeriodBounds(
        val fromMillis: Long,
        val untilMillis: Long,
        val label: String,
        val yearMonth: YearMonth,
    )

    private fun resolveBounds(
        p: RiwayatPeriod,
        offset: Int,
        today: LocalDate,
        zone: ZoneId,
    ): PeriodBounds = when (p) {
        RiwayatPeriod.HARI -> {
            val day = today.plusDays(offset.toLong())
            val from = day.atStartOfDay(zone).toInstant().toEpochMilli()
            val until = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val lbl = if (day == today) "Hari ini" else day.format(DAY_SHORT)
            PeriodBounds(from, until, lbl, YearMonth.from(day))
        }

        RiwayatPeriod.MINGGU -> {
            val start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                .plusWeeks(offset.toLong())
            val end = start.plusDays(6)
            val from = start.atStartOfDay(zone).toInstant().toEpochMilli()
            val until = start.plusDays(7).atStartOfDay(zone).toInstant().toEpochMilli()
            val lbl = "${start.format(DAY_NUM)} – ${end.format(DAY_SHORT)}"
            PeriodBounds(from, until, lbl, YearMonth.from(end))
        }

        RiwayatPeriod.BULAN -> {
            val ym = YearMonth.from(today).plusMonths(offset.toLong())
            val from = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val until = ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val lbl = ym.format(MONTH_YEAR).replaceFirstChar { it.uppercase(ID_LOCALE) }
            PeriodBounds(from, until, lbl, ym)
        }
    }

    private companion object {
        val ID_LOCALE: Locale = Locale.forLanguageTag("id-ID")
        val MONTH_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", ID_LOCALE)
        val MONTH_ONLY: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM", ID_LOCALE)
        val DAY_SHORT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", ID_LOCALE)
        val DAY_NUM: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", ID_LOCALE)
        val UTF8_BOM: ByteArray = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
    }
}
