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
    /**
     * Overall wallet balance, hero of the redesigned Home. No `≈` here — that
     * mark is Dompet's alone, where it sits beside the per-wallet breakdown
     * the caveat is actually about. Home just shows the number.
     */
    val totalSaldo: String = formatHero(0),
    val keluarHariIni: String = Rupiah.grouped(0),
    /** Always shown now, as a peer of [keluarHariIni] — the redesign no longer hides a Rp0 day. */
    val masukHariIni: String = Rupiah.grouped(0),
    val koreksiHariIni: String? = null,
    val wallets: List<WalletRowUi> = emptyList(),
    /**
     * Every wallet still opens at zero, so the total is only the sum of what has
     * been recorded since install — which goes negative on the first expense and
     * looks alarming until you know why. The caption says why.
     */
    val saldoAwalKosong: Boolean = false,
    /**
     * Non-Tunai rows (BCA/GoPay/OVO/ShopeePay) — from a real notification or
     * hand-logged; the latter badge themselves `manual` (§8.3).
     */
    val nonTunai: List<TxRowUi> = emptyList(),
    /** Tunai-wallet rows — always hand-logged. */
    val tunai: List<TxRowUi> = emptyList(),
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
    val hariKosong: Boolean get() = nonTunai.isEmpty() && tunai.isEmpty()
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

        fun txRow(tx: Transaction) = TxRowUi(
            id = tx.id,
            keterangan = displayKeterangan(tx.keterangan, tx.jenis),
            walletAndTime = "${walletName(tx.walletId)} · ${formatClock(tx.waktu, zone)}",
            catatan = tx.catatan,
            amount = formatRowAmount(tx.jenis, tx.nominal),
            jenis = tx.jenis,
            manual = tx.sumber == Sumber.MANUAL && tx.walletId != WalletIds.TUNAI,
            diedit = tx.editedAt != null,
            // §Package G: a same-day-upcoming row has no day badge of its own
            // (dayBadge is null exactly when its day is today), so the slot is
            // free for the time countdown instead — never both at once.
            dateBadge = dayBadge(tx.tanggalTransaksi, tx.waktu, today, zone)
                ?: waktuLagi(tx.tanggalTransaksi, tx.waktu, now, today, zone),
            biayaBadge = tx.biayaAdmin.takeIf { it > 0L }?.let { "biaya ${Rupiah.format(it)}" },
        )
        // §8.3: sections split by wallet type, not sumber. Every bank/e-wallet
        // row lives under "Non Tunai" even when hand-logged; only the Tunai
        // wallet rows live under "Tunai".
        val (tunai, nonTunai) = transaksi.partition { it.walletId == WalletIds.TUNAI }

        HomeUiState(
            totalSaldo = formatHero(wallets.sumOf { it.saldo }),
            keluarHariIni = Rupiah.grouped(totals.keluar),
            masukHariIni = Rupiah.grouped(totals.masuk),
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
            nonTunai = nonTunai.map(::txRow),
            tunai = tunai.map(::txRow),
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
                    Jenis.KELUAR -> "Keluar dari ${walletName(row.walletId)}, belum ketahuan ke mana"
                    Jenis.MASUK -> "Masuk ke ${walletName(row.walletId)}, belum ketahuan dari mana"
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
