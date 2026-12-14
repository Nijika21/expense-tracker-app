package com.nijika21.yourmoney.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.data.repository.ParsingRepository
import com.nijika21.yourmoney.domain.ledger.PeriodTotals
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.Sumber
import com.nijika21.yourmoney.domain.model.Transaction
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.domain.time.dayWindow
import com.nijika21.yourmoney.ui.components.TxRowUi
import com.nijika21.yourmoney.ui.components.WalletRowUi
import com.nijika21.yourmoney.ui.format.dayBadge
import com.nijika21.yourmoney.ui.format.displayKeterangan
import com.nijika21.yourmoney.ui.format.formatClock
import com.nijika21.yourmoney.ui.format.formatDay
import com.nijika21.yourmoney.ui.format.formatHero
import com.nijika21.yourmoney.ui.format.formatRowAmount
import com.nijika21.yourmoney.ui.format.formatSignedBare
import com.nijika21.yourmoney.ui.format.waktuLagi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/**
 * One "mungkin transaksi ganda" row (§3.6), formatted for [HomeScreen]. Its
 * two-answer shape doesn't fit [TxRowUi]'s single `onClick`, so it gets its
 * own type rather than stretching that one to cover both.
 */
data class DuplicateRowUi(
    val id: String,
    val keterangan: String,
    val amount: String,
    val meta: String,
)

/**
 * Home's state. Money and dates arrive already formatted (§4) — a composable that
 * formats its own currency is how the `≈`, the U+2212 and the tabular figures
 * drift apart between screens.
 */
data class HomeUiState(
    val hariLabel: String = "",
    val totalSaldo: String = formatHero(0),
    val totalSaldoRaw: Long = 0L,
    val keluarHariIni: String = Rupiah.grouped(0),
    val keluarHariIniRaw: Long = 0L,
    val masukHariIni: String = Rupiah.grouped(0),
    val masukHariIniRaw: Long = 0L,
    val koreksiHariIni: String? = null,
    val wallets: List<WalletRowUi> = emptyList(),
    /**
     * Every wallet still opens at zero, so the total is only the sum of what has
     * been recorded since install — which goes negative on the first expense and
     * looks alarming until you know why. The caption says why.
     */
    val saldoAwalKosong: Boolean = false,
    /** Automatic notification rows for non-cash wallets (BCA/GoPay/OVO/ShopeePay). */
    val nonTunaiOtomatis: List<TxRowUi> = emptyList(),
    /** Hand-logged rows for non-cash wallets, shown under the `manual` sub-label. */
    val nonTunaiManual: List<TxRowUi> = emptyList(),
    /** Hand-logged cash rows (Tunai wallet). */
    val tunaiManual: List<TxRowUi> = emptyList(),
    /** Automatic cash movements (e.g., BCA setor/tarik tunai), under `otomatis` sub-label. */
    val tunaiOtomatis: List<TxRowUi> = emptyList(),
    /** Still waiting on a "same transaction twice?" answer (§3.6). Fully counted meanwhile. */
    val duplicateQuestions: List<DuplicateRowUi> = emptyList(),
    /**
     * Rows whose transfer window closed with no counterpart (§3.5) — already an
     * ordinary MASUK/KELUAR, already counted correctly on their own side. Tapping
     * one nudges into Catat to hand-log the missing leg as a single Pindah entry.
     */
    val unmatched: List<TxRowUi> = emptyList(),
    val loading: Boolean = true,
) {
    val hariKosong: Boolean
        get() = nonTunaiOtomatis.isEmpty() &&
            nonTunaiManual.isEmpty() &&
            tunaiManual.isEmpty() &&
            tunaiOtomatis.isEmpty()
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val ledger: LedgerRepository,
    private val parsing: ParsingRepository,
    private val time: TimeProvider,
) : ViewModel() {

    /**
     * The window is resolved when collection starts, not when the ViewModel is
     * built — `flow { emitAll(…) }` is what defers it. Because the state is
     * `WhileSubscribed`, every return to the foreground recomputes "hari ini",
     * so a phone left overnight does not keep showing yesterday.
     *
     * A rollover *while the screen is open* is not handled here on purpose: that
     * is the day-roller in M4, which has to fire whether or not Home is visible.
     *
     * §8.3: the window also reaches future-dated MANUAL rows (see
     * `observeHome`), so a scheduled entry badges itself down until its day
     * arrives and slides into the window on its own.
     */
    private val homeTransactions: Flow<List<Transaction>> = flow {
        val window = time.dayWindow()
        emitAll(ledger.observeHome(window.from, window.until))
    }

    val uiState: StateFlow<HomeUiState> = combine(
        ledger.observeWallets(),
        homeTransactions,
        ledger.observeDuplicateQuestions(),
        ledger.observeUnmatched(),
    ) { wallets, transaksi, duplicates, unmatched ->
        val zone = time.zone()
        val today = time.today()
        val now = time.nowMillis()
        // The day a row counts towards. Hand-logged past entries kept `waktu` =
        // today (§8.3) and carry the real day in `tanggalTransaksi`; everything
        // else marks its own day with `waktu`.
        fun dayOf(tx: Transaction): LocalDate =
            tx.tanggalTransaksi?.let { LocalDate.ofEpochDay(it) }
                ?: LocalDate.ofInstant(Instant.ofEpochMilli(tx.waktu), zone)

        // Figures (§8.3 decision): past-dated entries count in **today's**
        // Masuk/Keluar (their `waktu` already is today); future entries count in
        // their own day's — never today's, though they are visible here.
        val totals = PeriodTotals.of(transaksi.filter { !dayOf(it).isAfter(today) })

        // Unmatched and duplicate questions are unscoped DAO reads (§6 item 29),
        // so old corpus rows leak onto a fresh day's Home unless trimmed here.
        // Filtering by today's row ids is correct by construction: an unresolved
        // row is a live transaction, and if it is not in the window Home reached
        // it has no business on today's Home. Diagnostics keeps the all-time reads.
        val homeIds = transaksi.map { it.id }.toSet()

        fun walletName(walletId: String) =
            wallets.firstOrNull { it.wallet.id == walletId }?.wallet?.nama ?: walletId

        fun txRow(
            tx: Transaction,
            displayJenis: Jenis = tx.jenis,
            walletLabel: String = if (tx.jenis == Jenis.PINDAH_DOMPET && tx.walletTujuanId != null) {
                "${walletName(tx.walletId)} \u2192 ${walletName(tx.walletTujuanId)}"
            } else {
                walletName(tx.walletId)
            },
            includeBiaya: Boolean = true,
        ) = TxRowUi(
            id = tx.id,
            keterangan = displayKeterangan(tx.keterangan, tx.jenis),
            walletAndTime = "$walletLabel · ${formatClock(tx.waktu, zone)}",
            catatan = tx.catatan,
            amount = formatRowAmount(displayJenis, tx.nominal),
            jenis = displayJenis,
            // Manual/otomatis is now carried by dedicated sub-section labels,
            // so individual rows no longer repeat a redundant `manual` chip.
            manual = false,
            diedit = tx.editedAt != null,
            dateBadge = dayBadge(tx.tanggalTransaksi, tx.waktu, today, zone)
                ?: waktuLagi(tx.tanggalTransaksi, tx.waktu, now, today, zone),
            biayaBadge = if (includeBiaya) {
                tx.biayaAdmin.takeIf { it > 0L }?.let { "biaya ${Rupiah.grouped(it)}" }
            } else {
                null
            },
        )

        val nonTunaiOtomatis = mutableListOf<TxRowUi>()
        val nonTunaiManual = mutableListOf<TxRowUi>()
        val tunaiManual = mutableListOf<TxRowUi>()
        val tunaiOtomatis = mutableListOf<TxRowUi>()

        for (tx in transaksi) {
            val isCashTransfer = tx.jenis == Jenis.PINDAH_DOMPET &&
                (tx.walletId == WalletIds.TUNAI || tx.walletTujuanId == WalletIds.TUNAI)

            if (isCashTransfer) {
                // Cash ↔ Bank/E-wallet transfer (e.g., BCA setor/tarik tunai):
                // project onto BOTH sections so the non-cash movement appears in
                // Non Tunai and the cash leg appears in Tunai (under `otomatis`
                // when captured from a bank notification).
                val nonCashWalletId = if (tx.walletId == WalletIds.TUNAI) {
                    tx.walletTujuanId ?: tx.walletId
                } else {
                    tx.walletId
                }
                val nonCashJenis = if (tx.walletTujuanId == nonCashWalletId) Jenis.MASUK else Jenis.KELUAR
                val cashJenis = if (tx.walletTujuanId == WalletIds.TUNAI) Jenis.MASUK else Jenis.KELUAR

                val nonCashRow = txRow(
                    tx = tx,
                    displayJenis = nonCashJenis,
                    walletLabel = walletName(nonCashWalletId),
                    includeBiaya = true,
                )
                val cashRow = txRow(
                    tx = tx,
                    displayJenis = cashJenis,
                    walletLabel = walletName(WalletIds.TUNAI),
                    includeBiaya = false,
                )
                if (tx.sumber == Sumber.OTOMATIS) {
                    nonTunaiOtomatis += nonCashRow
                    tunaiOtomatis += cashRow
                } else {
                    nonTunaiManual += nonCashRow
                    tunaiManual += cashRow
                }
            } else if (tx.walletId == WalletIds.TUNAI) {
                val row = txRow(tx)
                if (tx.sumber == Sumber.OTOMATIS) {
                    tunaiOtomatis += row
                } else {
                    tunaiManual += row
                }
            } else {
                val row = txRow(tx)
                if (tx.sumber == Sumber.OTOMATIS) {
                    nonTunaiOtomatis += row
                } else {
                    nonTunaiManual += row
                }
            }
        }

        val totalRaw = wallets.sumOf { it.saldo }
        HomeUiState(
            hariLabel = formatDay(now, zone).replaceFirstChar { it.uppercase() },
            totalSaldo = formatHero(totalRaw),
            totalSaldoRaw = totalRaw,
            keluarHariIni = Rupiah.grouped(totals.keluar),
            keluarHariIniRaw = totals.keluar,
            masukHariIni = Rupiah.grouped(totals.masuk),
            masukHariIniRaw = totals.masuk,
            koreksiHariIni = totals.koreksi.takeIf { it != 0L }?.let { formatSignedBare(it) },
            wallets = wallets.map { entry ->
                WalletRowUi(
                    id = entry.wallet.id,
                    nama = entry.wallet.nama,
                    saldo = Rupiah.approx(entry.saldo),
                    terhubung = entry.wallet.terhubung,
                )
            },
            saldoAwalKosong = wallets.isNotEmpty() && wallets.all { it.wallet.saldoAwal == 0L },
            nonTunaiOtomatis = nonTunaiOtomatis,
            nonTunaiManual = nonTunaiManual,
            tunaiManual = tunaiManual,
            tunaiOtomatis = tunaiOtomatis,
            duplicateQuestions = duplicates.asSequence()
                .filter { it.id in homeIds }
                .map { row ->
                    DuplicateRowUi(
                        id = row.id,
                        keterangan = displayKeterangan(row.keterangan, row.jenis),
                        amount = formatRowAmount(row.jenis, row.nominal),
                        meta = "${walletName(row.walletId)} · ${formatClock(row.waktu, zone)}",
                    )
                }
                .toList(),
            unmatched = unmatched.filter { it.id in homeIds }.map { row ->
                val label = when (row.jenis) {
                    Jenis.KELUAR -> "${walletName(row.walletId)} \u2192 ?"
                    Jenis.MASUK -> "? \u2192 ${walletName(row.walletId)}"
                    else -> displayKeterangan(row.keterangan, row.jenis)
                }
                TxRowUi(
                    id = row.id,
                    keterangan = label,
                    walletAndTime = formatClock(row.waktu, zone),
                    catatan = null,
                    amount = formatRowAmount(row.jenis, row.nominal),
                    jenis = row.jenis,
                )
            },
            loading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
    )

    /** Answers a "same transaction twice?" question (§3.6) — real UI now, not the Diagnostics dev toggle. */
    fun answerDuplicate(id: String, sameTransaction: Boolean) {
        viewModelScope.launch { parsing.answerDuplicateQuestion(id, sameTransaction) }
    }
}
