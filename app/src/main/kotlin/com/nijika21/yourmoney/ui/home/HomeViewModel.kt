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

data class DuplicateRowUi(
    val id: String,
    val keterangan: String,
    val amount: String,
    val meta: String,
)

data class HomeUiState(
    val hariLabel: String = "",
    val totalSaldo: String = formatHero(0),
    val totalSaldoRaw: Long = 0L,
    val keluarHariIni: String = Rupiah.grouped(0),
    val keluarHariIniRaw: Long = 0L,
    val masukHariIni: String = Rupiah.grouped(0),
    val masukHariIniRaw: Long = 0L,
    val koreksiHariIni: String? = null,
    val nonTunaiOtomatis: List<TxRowUi> = emptyList(),
    val nonTunaiManual: List<TxRowUi> = emptyList(),
    val tunaiManual: List<TxRowUi> = emptyList(),
    val tunaiOtomatis: List<TxRowUi> = emptyList(),
    val duplicateQuestions: List<DuplicateRowUi> = emptyList(),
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

    /** Resolves today's window lazily on each subscription so overnight returns stay fresh. */
    private val homeTransactions: Flow<List<Transaction>> = flow {
        val window = time.dayWindow()
        emitAll(ledger.observeHome(window.from, window.until))
    }

    val uiState: StateFlow<HomeUiState> = combine(
        ledger.observeAllWallets(),
        homeTransactions,
        ledger.observeDuplicateQuestions(),
        ledger.observeUnmatched(),
    ) { allWallets, transaksi, duplicates, unmatched ->
        val wallets = allWallets.filter { it.wallet.aktif }
        val zone = time.zone()
        val today = time.today()
        val now = time.nowMillis()
        fun dayOf(tx: Transaction): LocalDate =
            tx.tanggalTransaksi?.let { LocalDate.ofEpochDay(it) }
                ?: LocalDate.ofInstant(Instant.ofEpochMilli(tx.waktu), zone)

        val totals = PeriodTotals.of(transaksi.filter { !dayOf(it).isAfter(today) })
        val homeIds = transaksi.mapTo(HashSet()) { it.id }
        val walletNames = allWallets.associate { it.wallet.id to it.wallet.nama }
        fun walletName(walletId: String) = walletNames[walletId] ?: walletId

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
            manual = false,
            diedit = tx.editedAt != null,
            dateBadge = dayBadge(tx.tanggalTransaksi, tx.waktu, today, zone)
                ?: waktuLagi(tx.tanggalTransaksi, tx.waktu, now, today, zone),
            biayaBadge = if (includeBiaya) {
                tx.biayaAdmin.takeIf { it > 0L }?.let { "Biaya ${Rupiah.grouped(it)}" }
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
                if (tx.sumber == Sumber.OTOMATIS) tunaiOtomatis += row else tunaiManual += row
            } else {
                val row = txRow(tx)
                if (tx.sumber == Sumber.OTOMATIS) nonTunaiOtomatis += row else nonTunaiManual += row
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

    fun answerDuplicate(id: String, sameTransaction: Boolean) {
        viewModelScope.launch { parsing.answerDuplicateQuestion(id, sameTransaction) }
    }
}
