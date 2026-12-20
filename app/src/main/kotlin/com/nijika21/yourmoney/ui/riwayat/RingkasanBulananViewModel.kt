package com.nijika21.yourmoney.ui.riwayat

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.db.dao.MonthlySummaryDao
import com.nijika21.yourmoney.data.db.entity.MonthlySummaryEntity
import com.nijika21.yourmoney.data.repository.CategoryRepository
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.domain.ledger.MonthlySummaryCalculator
import com.nijika21.yourmoney.domain.ledger.PeriodTotals
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.platform.pdf.MonthlyPdfGenerator
import com.nijika21.yourmoney.ui.format.formatDate
import com.nijika21.yourmoney.ui.format.formatHero
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

data class CategoryBreakdownUi(
    val name: String,
    val amount: String,
    val sharePercent: Int,
    val countLabel: String,
)

data class RingkasanBulananUiState(
    val yearMonthIso: String = "",
    val monthTitle: String = "",
    val canGoNext: Boolean = false,
    val totalKeluar: String = formatHero(0),
    val totalMasuk: String = formatHero(0),
    val deltaText: String? = null,
    val deltaHemat: Boolean = true,
    val rataRataPerHari: String = Rupiah.grouped(0),
    val jumlahTransaksi: String = "0",
    val hariPalingBorosLabel: String? = null,
    val hariPalingBorosAmount: String? = null,
    val terbesarLabel: String? = null,
    val terbesarAmount: String? = null,
    val biayaAdminLabel: String? = null,
    val biayaAdminAmount: String? = null,
    val keluarNonTunai: String = Rupiah.grouped(0),
    val keluarTunai: String = Rupiah.grouped(0),
    val categoryBreakdown: List<CategoryBreakdownUi> = emptyList(),
    val savedPdfUri: Uri? = null,
    val pdfOutdated: Boolean = false,
    val pdfDisplayPath: String = "",
    val generatingPdf: Boolean = false,
    val pdfError: String? = null,
    val loading: Boolean = true,
)

@HiltViewModel
class RingkasanBulananViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val ledger: LedgerRepository,
    private val categoryRepository: CategoryRepository,
    private val summaryDao: MonthlySummaryDao,
    private val pdfGenerator: MonthlyPdfGenerator,
    private val time: TimeProvider,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private var activeMonth: YearMonth = run {
        val currentMonth = YearMonth.from(time.today())
        val parsed = savedState.get<String>("yearMonth")
            ?.let { runCatching { YearMonth.parse(it) }.getOrNull() }
            ?: currentMonth
        if (parsed.isAfter(currentMonth)) currentMonth else parsed
    }

    private var cachedWalletNames: Map<String, String> = emptyMap()
    private var cachedCategoryNames: Map<String, String> = emptyMap()
    private var loadJob: Job? = null

    private val _uiState = MutableStateFlow(RingkasanBulananUiState())
    val uiState: StateFlow<RingkasanBulananUiState> = _uiState.asStateFlow()

    init {
        loadMonth(activeMonth)
    }

    fun refresh() {
        loadMonth(activeMonth)
    }

    fun stepMonth(delta: Int) {
        val currentMonth = YearMonth.from(time.today())
        val next = activeMonth.plusMonths(delta.toLong())
        if (next.isAfter(currentMonth)) return
        activeMonth = next
        savedState["yearMonth"] = next.toString()
        loadMonth(next)
    }

    fun exportPdf() {
        val targetYm = activeMonth
        if (_uiState.value.generatingPdf) return
        _uiState.update { it.copy(generatingPdf = true, pdfError = null) }
        viewModelScope.launch {
            try {
                val zone = time.zone()
                val today = time.today()
                val from = targetYm.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
                val until = targetYm.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
                val prevFrom = targetYm.minusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()

                // Recompute summary from the same fresh transaction snapshot written to the PDF.
                val txs = ledger.betweenOnce(from, until)
                val prevKeluar = PeriodTotals.of(ledger.betweenOnce(prevFrom, from)).keluar
                val freshSummary = MonthlySummaryCalculator.calculate(targetYm, txs, prevKeluar, zone, today)
                val uri = withContext(Dispatchers.IO) {
                    pdfGenerator.generateAndSave(
                        freshSummary,
                        txs,
                        cachedWalletNames,
                        zone,
                        categoryNames = cachedCategoryNames,
                    )
                }
                summaryDao.upsert(
                    MonthlySummaryEntity(
                        yearMonth = targetYm.toString(),
                        payloadJson = """{"masuk":${freshSummary.totalMasuk},"keluar":${freshSummary.totalKeluar},"count":${freshSummary.jumlahTransaksi}}""",
                        pdfUri = uri.toString(),
                        generatedAt = time.nowMillis(),
                    ),
                )
                if (activeMonth == targetYm) {
                    _uiState.update {
                        it.copy(
                            generatingPdf = false,
                            savedPdfUri = uri,
                            pdfOutdated = false,
                            pdfError = null,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (err: Exception) {
                if (activeMonth == targetYm) {
                    _uiState.update {
                        it.copy(
                            generatingPdf = false,
                            pdfError = err.message ?: "Gagal membuat file PDF.",
                        )
                    }
                }
            }
        }
    }

    private fun loadMonth(ym: YearMonth) {
        loadJob?.cancel()
        _uiState.update { it.copy(loading = true, pdfError = null) }
        loadJob = viewModelScope.launch {
            val zone = time.zone()
            val today = time.today()
            val from = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val until = ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val prevYm = ym.minusMonths(1)
            val prevFrom = prevYm.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()

            val txs = ledger.betweenOnce(from, until)
            val prevTxs = ledger.betweenOnce(prevFrom, from)
            val wallets = ledger.observeAllWallets().first()
            val walletNames = wallets.associate { it.wallet.id to it.wallet.nama }
            cachedWalletNames = walletNames
            val categories = categoryRepository.observeCategories().first()
            val categoryNames = categories.associate { it.id to it.nama }
            cachedCategoryNames = categoryNames

            val prevKeluar = PeriodTotals.of(prevTxs).keluar
            val summary = MonthlySummaryCalculator.calculate(ym, txs, prevKeluar, zone, today)
            val categoryBreakdownUi = summary.categoryBreakdown.map { item ->
                CategoryBreakdownUi(
                    name = item.categoryId?.let { categoryNames[it] } ?: "Tanpa kategori",
                    amount = Rupiah.format(item.total),
                    sharePercent = item.sharePercent,
                    countLabel = "${item.count} transaksi",
                )
            }

            val savedRow = summaryDao.byYearMonth(ym.toString())
            val validatedPdfUri = savedRow?.pdfUri?.let(Uri::parse)?.takeIf { uri ->
                withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
                    }.getOrDefault(false)
                }
            }
            val expectedPayloadJson =
                """{"masuk":${summary.totalMasuk},"keluar":${summary.totalKeluar},"count":${summary.jumlahTransaksi}}"""
            val pdfOutdated = if (validatedPdfUri != null) {
                val latestMut = ledger.latestMutationBetween(from, until)
                (latestMut != null && latestMut > savedRow.generatedAt) || savedRow.payloadJson != expectedPayloadJson
            } else {
                false
            }

            val prevName = prevYm.format(MONTH_ONLY).replaceFirstChar { it.uppercase(ID_LOCALE) }
            val delta = summary.deltaPersenVsBulanLalu
            val deltaText = when {
                delta == null -> null
                delta < 0 -> "${-delta}% lebih rendah dari $prevName"
                delta > 0 -> "$delta% lebih tinggi dari $prevName"
                else -> "Sama dengan $prevName"
            }

            _uiState.value = RingkasanBulananUiState(
                yearMonthIso = ym.toString(),
                monthTitle = ym.format(MONTH_YEAR).replaceFirstChar { it.uppercase(ID_LOCALE) },
                canGoNext = ym.isBefore(YearMonth.from(today)),
                totalKeluar = formatHero(summary.totalKeluar),
                totalMasuk = formatHero(summary.totalMasuk),
                deltaText = deltaText,
                deltaHemat = (delta ?: 0) <= 0,
                rataRataPerHari = Rupiah.grouped(summary.rataRataPerHari),
                jumlahTransaksi = summary.jumlahTransaksi.toString(),
                hariPalingBorosLabel = summary.hariPalingBoros?.let { formatDate(it.date) },
                hariPalingBorosAmount = summary.hariPalingBoros?.let { "${Rupiah.MINUS}${Rupiah.grouped(it.totalKeluar)}" },
                terbesarLabel = summary.pengeluaranTerbesar?.let { tx ->
                    val w = walletNames[tx.walletId] ?: tx.walletId
                    "${tx.keterangan.ifBlank { "Keluar" }} · $w"
                },
                terbesarAmount = summary.pengeluaranTerbesar?.let { "${Rupiah.MINUS}${Rupiah.grouped(it.nominal)}" },
                biayaAdminLabel = summary.totalBiayaAdmin.takeIf { it > 0L }?.let {
                    "${summary.jumlahTransaksiBiaya} transaksi"
                },
                biayaAdminAmount = summary.totalBiayaAdmin.takeIf { it > 0L }?.let {
                    "${Rupiah.MINUS}${Rupiah.grouped(it)}"
                },
                keluarNonTunai = Rupiah.grouped(summary.keluarNonTunai),
                keluarTunai = Rupiah.grouped(summary.keluarTunai),
                categoryBreakdown = categoryBreakdownUi,
                savedPdfUri = validatedPdfUri,
                pdfOutdated = pdfOutdated,
                pdfDisplayPath = "Documents/Your Money/Riwayat/$ym.pdf",
                generatingPdf = false,
                pdfError = null,
                loading = false,
            )
        }
    }

    private companion object {
        val ID_LOCALE: Locale = Locale.forLanguageTag("id-ID")
        val MONTH_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", ID_LOCALE)
        val MONTH_ONLY: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM", ID_LOCALE)
    }
}
