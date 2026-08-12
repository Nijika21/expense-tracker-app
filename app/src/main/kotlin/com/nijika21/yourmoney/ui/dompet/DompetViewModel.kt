package com.nijika21.yourmoney.ui.dompet

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.repository.CaptureRepository
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.domain.model.WalletWithBalance
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.ui.components.WalletRowUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The wallet summary Home used to show inline (§6 item 11) — moved here
 * verbatim once Dompet became a real nav destination, so the two screens
 * stopped repeating each other.
 */
data class DompetUiState(
    val wallets: List<WalletRowUi> = emptyList(),
)

/**
 * A wallet's saldo-awal sheet, opened by tapping its row. Reconcile ("Cocokkan
 * saldo") used to live here too (M5's first pass, no design bundle yet at the
 * time) — the redesign moved it out into [ReconcileSheetState], a global
 * two-step sheet reached from Dompet's "Samakan saldo sekarang" button
 * instead of per-row, so this one trims back to the one thing it's still for.
 */
data class WalletSheetState(
    val walletId: String? = null,
    val walletNama: String = "",
    /** Computed balance right now, formatted — read-only context for the action below. */
    val saldoSaatIni: String = "",
    val saldoAwalInput: String = "",
    val menyimpan: Boolean = false,
) {
    val terbuka: Boolean get() = walletId != null
}

private enum class ReconcileStep { PILIH_DOMPET, COCOKKAN }

/**
 * The global "Samakan saldo sekarang" sheet — step 1 picks which wallet, step
 * 2 is the same compare-and-correct UI [WalletSheetState]'s old Cocokkan
 * section had, just reached from one shared entry point instead of a row tap.
 */
data class ReconcileSheetState(
    val terbuka: Boolean = false,
    val pilihDompet: Boolean = true,
    val wallets: List<WalletChoiceUi> = emptyList(),
    val walletId: String? = null,
    val walletNama: String = "",
    val saldoPrediksi: String = "",
    val saldoAsliInput: String = "",
    val menyimpan: Boolean = false,
    /** What the last "Cocokkan" actually did, shown until a new wallet is picked or the sheet closes. */
    val hasilCocok: String? = null,
)

data class WalletChoiceUi(val id: String, val nama: String)

@HiltViewModel
class DompetViewModel @Inject constructor(
    private val ledger: LedgerRepository,
    private val capture: CaptureRepository,
) : ViewModel() {

    private val wallets: StateFlow<List<WalletWithBalance>> = ledger.observeWallets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val uiState: StateFlow<DompetUiState> = combine(
        wallets,
        capture.observeBelumTerbacaPerWallet(),
    ) { entries, belumTerbaca ->
            DompetUiState(
                wallets = entries.map { entry ->
                    WalletRowUi(
                        id = entry.wallet.id,
                        nama = entry.wallet.nama,
                        saldo = Rupiah.approx(entry.saldo),
                        terhubung = entry.wallet.terhubung,
                        jenis = entry.wallet.jenis,
                        pernahOtomatis = entry.pernahOtomatis,
                        belumTerbaca = belumTerbaca[entry.wallet.id] ?: 0,
                    )
                },
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DompetUiState(),
        )

    private val _sheet = MutableStateFlow(WalletSheetState())
    val sheet: StateFlow<WalletSheetState> = _sheet.asStateFlow()

    fun openWallet(id: String) {
        val entry = wallets.value.firstOrNull { it.wallet.id == id } ?: return
        _sheet.value = WalletSheetState(
            walletId = id,
            walletNama = entry.wallet.nama,
            saldoSaatIni = Rupiah.approx(entry.saldo),
            saldoAwalInput = entry.wallet.saldoAwal.toString(),
        )
    }

    fun dismissWallet() {
        _sheet.value = WalletSheetState()
    }

    fun setSaldoAwalInput(text: String) {
        _sheet.value = _sheet.value.copy(saldoAwalInput = text.filter(Char::isDigit))
    }

    fun simpanSaldoAwal() {
        val state = _sheet.value
        val walletId = state.walletId ?: return
        val entry = wallets.value.firstOrNull { it.wallet.id == walletId } ?: return
        val amount = state.saldoAwalInput.toLongOrNull() ?: return
        _sheet.value = state.copy(menyimpan = true)
        viewModelScope.launch {
            runCatching { ledger.setSaldoAwal(walletId, amount) }
            // Computed locally rather than waited for the wallets Flow to
            // re-emit, which is not guaranteed to have landed by the time this
            // coroutine resumes. saldoAwal moves the balance by exactly its own
            // delta — everything else about it is untouched.
            val newSaldo = entry.saldo - entry.wallet.saldoAwal + amount
            _sheet.value = _sheet.value.copy(
                menyimpan = false,
                saldoSaatIni = Rupiah.approx(newSaldo),
            )
        }
    }

    private val _reconcile = MutableStateFlow(ReconcileSheetState())
    val reconcile: StateFlow<ReconcileSheetState> = _reconcile.asStateFlow()

    /** "Samakan saldo sekarang" — opens on step 1, the wallet picker. */
    fun openReconcile() {
        _reconcile.value = ReconcileSheetState(
            terbuka = true,
            wallets = wallets.value.map { WalletChoiceUi(it.wallet.id, it.wallet.nama) },
        )
    }

    fun dismissReconcile() {
        _reconcile.value = ReconcileSheetState()
    }

    fun pilihWalletReconcile(id: String) {
        val entry = wallets.value.firstOrNull { it.wallet.id == id } ?: return
        _reconcile.value = _reconcile.value.copy(
            pilihDompet = false,
            walletId = id,
            walletNama = entry.wallet.nama,
            saldoPrediksi = Rupiah.approx(entry.saldo),
            saldoAsliInput = "",
            hasilCocok = null,
        )
    }

    /** Back to step 1, to reconcile a different wallet without closing the sheet. */
    fun kembaliPilihDompet() {
        _reconcile.value = _reconcile.value.copy(pilihDompet = true, hasilCocok = null)
    }

    fun setSaldoAsliInputReconcile(text: String) {
        _reconcile.value = _reconcile.value.copy(saldoAsliInput = text.filter(Char::isDigit), hasilCocok = null)
    }

    /** M5's reconcile wizard (06) — compares [ReconcileSheetState.saldoAsliInput] against what the app computed. */
    fun cocokkanSaldo() {
        val state = _reconcile.value
        val walletId = state.walletId ?: return
        val entry = wallets.value.firstOrNull { it.wallet.id == walletId } ?: return
        val saldoAsli = state.saldoAsliInput.toLongOrNull() ?: return
        val saldoPrediksi = entry.saldo
        _reconcile.value = state.copy(menyimpan = true)
        viewModelScope.launch {
            runCatching { ledger.reconcile(walletId, saldoPrediksi, saldoAsli) }
                .onSuccess { koreksi ->
                    val hasil = if (koreksi == null) {
                        "Sudah pas, tidak ada penyesuaian."
                    } else {
                        "Disesuaikan ${Rupiah.signed(saldoAsli - saldoPrediksi)}"
                    }
                    _reconcile.value = _reconcile.value.copy(
                        saldoAsliInput = "",
                        saldoPrediksi = Rupiah.approx(saldoAsli),
                        hasilCocok = hasil,
                    )
                }
            _reconcile.value = _reconcile.value.copy(menyimpan = false)
        }
    }
}
