package com.nijika21.yourmoney.ui.riwayat

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.db.dao.MonthlySummaryDao
import com.nijika21.yourmoney.data.db.entity.MonthlySummaryEntity
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.domain.ledger.MonthlySummaryCalculator
import com.nijika21.yourmoney.domain.ledger.MonthlySummaryData
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.platform.pdf.MonthlyPdfGenerator
import com.nijika21.yourmoney.ui.format.formatDate
import com.nijika21.yourmoney.ui.format.formatHero
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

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
    val savedPdfUri: Uri? = null,
    val pdfDisplayPath: String = "",
    val generatingPdf: Boolean = false,
    val pdfError: String? = null,
    val loading: Boolean = true,
)

@HiltViewModel
class RingkasanBulananViewModel @Inject constructor(
    private val ledger: LedgerRepository,
    private val summaryDao: MonthlySummaryDao,
    private val pdfGenerator: MonthlyPdfGenerator,
    private val time: TimeProvider,
    savedState: SavedStateHandle,
) : ViewModel() {

    private var activeMonth: YearMonth = savedState.get<String>("yearMonth")
        ?.let { runCatching { YearMonth.parse(it) }.getOrNull() }
        ?: YearMonth.from(time.today())

    private var cachedSummary: MonthlySummaryData? = null
    private var cachedWalletNames: Map<String, String> = emptyMap()

    private val _uiState = MutableStateFlow(RingkasanBulananUiState())
    val uiState: StateFlow<RingkasanBulananUiState> = _uiState.asStateFlow()

    init {
        loadMonth(activeMonth)
    }

    fun stepMonth(delta: Int) {
        val currentMonth = YearMonth.from(time.today())
        val next = activeMonth.plusMonths(delta.toLong())
        if (next.isAfter(currentMonth)) return
        activeMonth = next
        loadMonth(next)
    }

    fun exportPdf() {
        val summary = cachedSummary ?: return
        if (_uiState.value.generatingPdf) return
        _uiState.value = _uiState.value.copy(generatingPdf = true, pdfError = null)
        viewModelScope.launch {
            val result = runCatching {
                val zone = time.zone()
                val from = summary.yearMonth.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
                val until = summary.yearMonth.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
                val txs = ledger.betweenOnce(from, until)
                val uri = withContext(Dispatchers.IO) {
                    pdfGenerator.generateAndSave(summary, txs, cachedWalletNames, zone)
                }
                summaryDao.upsert(
                    MonthlySummaryEntity(
                        yearMonth = summary.yearMonth.toString(),
                        payloadJson = """{"masuk":${summary.totalMasuk},"keluar":${summary.totalKeluar},"count":${summary.jumlahTransaksi}}""",
                        pdfUri = uri.toString(),
                        generatedAt = time.nowMillis(),
                    ),
                )
                uri
            }
            result.onSuccess { uri ->
                _uiState.value = _uiState.value.copy(
                    generatingPdf = false,
                    savedPdfUri = uri,
                    pdfError = null,
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    generatingPdf = false,
                    pdfError = err.message ?: "Gagal membuat PDF",
                )
            }
        }
    }

    private fun loadMonth(ym: YearMonth) {
        _uiState.value = _uiState.value.copy(loading = true, pdfError = null)
        viewModelScope.launch {
            val zone = time.zone()
            val today = time.today()
            val from = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val until = ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val prevYm = ym.minusMonths(1)
            val prevFrom = prevYm.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()

            val txs = ledger.betweenOnce(from, until)
            val prevTxs = ledger.betweenOnce(prevFrom, from)
            val wallets = ledger.observeWallets().first()
            val walletNames = wallets.associate { it.wallet.id to it.wallet.nama }
            cachedWalletNames = walletNames

            val prevKeluar = MonthlySummaryCalculator.calculate(prevYm, prevTxs, 0L, zone, today).totalKeluar
            val summary = MonthlySummaryCalculator.calculate(ym, txs, prevKeluar, zone, today)
            cachedSummary = summary

            val savedRow = summaryDao.byYearMonth(ym.toString())
            val prevName = prevYm.format(MONTH_ONLY).replaceFirstChar { it.uppercase(ID_LOCALE) }
            val delta = summary.deltaPersenVsBulanLalu
            val deltaText = when {
                delta == null -> null
                delta < 0 -> "${-delta}% lebih hemat dari $prevName"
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
                savedPdfUri = savedRow?.pdfUri?.let(Uri::parse),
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
