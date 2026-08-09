package com.nijika21.yourmoney.ui.dompet

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.domain.model.WalletWithBalance
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.ui.components.WalletRowUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    val totalSaldo: String = Rupiah.approx(0),
    /** Same caveat as it carried on Home: every wallet still opens at zero. */
    val saldoAwalKosong: Boolean = false,
)

/**
 * A wallet's setup sheet (M5, Dompet-07 + Reconcile-06). No design bundle
 * exists for either yet (§6 item 2) — both flows are built to the simplest
 * shape that is correct and comfortable (rule 0), on the assumption they get
 * a proper pass in the later Home/Catat/Dompet redesign session anyway.
 */
data class WalletSheetState(
    val walletId: String? = null,
    val walletNama: String = "",
    /** Computed balance right now, formatted — read-only context for both actions below. */
    val saldoSaatIni: String = "",
    val saldoAwalInput: String = "",
    val saldoAsliInput: String = "",
    val menyimpan: Boolean = false,
    /** What the last "Cocokkan" actually did, shown until the sheet closes or runs again. */
    val hasilCocok: String? = null,
) {
    val terbuka: Boolean get() = walletId != null
}

@HiltViewModel
class DompetViewModel @Inject constructor(
    private val ledger: LedgerRepository,
) : ViewModel() {

    private val wallets: StateFlow<List<WalletWithBalance>> = ledger.observeWallets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val uiState: StateFlow<DompetUiState> = wallets
        .map { entries ->
            DompetUiState(
                wallets = entries.map { entry ->
                    WalletRowUi(
                        id = entry.wallet.id,
                        nama = entry.wallet.nama,
                        saldo = Rupiah.approx(entry.saldo),
                        terhubung = entry.wallet.terhubung,
                    )
                },
                totalSaldo = Rupiah.approx(entries.sumOf { it.saldo }),
                saldoAwalKosong = entries.isNotEmpty() && entries.all { it.wallet.saldoAwal == 0L },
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
        _sheet.value = _sheet.value.copy(saldoAwalInput = text.filter(Char::isDigit), hasilCocok = null)
    }

    fun setSaldoAsliInput(text: String) {
        _sheet.value = _sheet.value.copy(saldoAsliInput = text.filter(Char::isDigit), hasilCocok = null)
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

    /** M5's reconcile wizard (06) — compares [WalletSheetState.saldoAsliInput] against what the app computed. */
    fun cocokkanSaldo() {
        val state = _sheet.value
        val walletId = state.walletId ?: return
        val entry = wallets.value.firstOrNull { it.wallet.id == walletId } ?: return
        val saldoAsli = state.saldoAsliInput.toLongOrNull() ?: return
        val saldoPrediksi = entry.saldo
        _sheet.value = state.copy(menyimpan = true)
        viewModelScope.launch {
            runCatching { ledger.reconcile(walletId, saldoPrediksi, saldoAsli) }
                .onSuccess { koreksi ->
                    val hasil = if (koreksi == null) {
                        "Sudah pas, tidak ada penyesuaian."
                    } else {
                        "Disesuaikan ${Rupiah.signed(saldoAsli - saldoPrediksi)}"
                    }
                    _sheet.value = _sheet.value.copy(
                        saldoAsliInput = "",
                        saldoSaatIni = Rupiah.approx(saldoAsli),
                        hasilCocok = hasil,
                    )
                }
            _sheet.value = _sheet.value.copy(menyimpan = false)
        }
    }
}
