package com.nijika21.yourmoney.ui.dompet

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.repository.CaptureRepository
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.model.WalletJenis
import com.nijika21.yourmoney.domain.model.WalletWithBalance
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.platform.apps.InstalledWalletDetector
import com.nijika21.yourmoney.ui.components.WalletRowUi
import com.nijika21.yourmoney.ui.format.formatHero
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DompetUiState(
    val wallets: List<WalletRowUi> = emptyList(),
) {
    val hasNonCashWallets: Boolean
        get() = wallets.any { it.jenis != WalletJenis.CASH }
}

data class ManageWalletItemUi(
    val id: String,
    val nama: String,
    val jenis: WalletJenis,
    val terhubung: Boolean,
    val aktif: Boolean,
    val detected: Boolean = false,
)

data class ManageWalletsSheetState(
    val terbuka: Boolean = false,
    val automatedWallets: List<ManageWalletItemUi> = emptyList(),
    val customWallets: List<ManageWalletItemUi> = emptyList(),
)

data class WalletSheetState(
    val walletId: String? = null,
    val walletNama: String = "",
    val saldoSaatIni: String = "",
    val saldoAwalInput: String = "",
    val menyimpan: Boolean = false,
) {
    val terbuka: Boolean get() = walletId != null
}

data class ReconcileSheetState(
    val terbuka: Boolean = false,
    val pilihDompet: Boolean = true,
    val wallets: List<WalletChoiceUi> = emptyList(),
    val walletId: String? = null,
    val walletNama: String = "",
    val saldoPrediksi: String = "",
    val saldoAsliInput: String = "",
    val menyimpan: Boolean = false,
    val hasilCocok: String? = null,
)

data class WalletChoiceUi(val id: String, val nama: String)

@HiltViewModel
class DompetViewModel @Inject constructor(
    private val ledger: LedgerRepository,
    private val capture: CaptureRepository,
    private val installedWalletDetector: InstalledWalletDetector,
) : ViewModel() {

    private val wallets: StateFlow<List<WalletWithBalance>> = ledger.observeWallets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val allWallets: StateFlow<List<WalletWithBalance>> = ledger.observeAllWallets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val detectedIds = MutableStateFlow<Set<String>>(emptySet())
    private val manageOpen = MutableStateFlow(false)

    val manageSheet: StateFlow<ManageWalletsSheetState> = combine(
        manageOpen,
        allWallets,
        detectedIds,
    ) { open, entries, detected ->
        if (!open) return@combine ManageWalletsSheetState()
        val automated = entries
            .filter { it.wallet.terhubung && it.wallet.jenis != WalletJenis.CASH }
            .map {
                ManageWalletItemUi(
                    id = it.wallet.id,
                    nama = it.wallet.nama,
                    jenis = it.wallet.jenis,
                    terhubung = true,
                    aktif = it.wallet.aktif,
                    detected = it.wallet.id in detected,
                )
            }
        val custom = entries
            .filter { !it.wallet.terhubung && it.wallet.jenis != WalletJenis.CASH }
            .map {
                ManageWalletItemUi(
                    id = it.wallet.id,
                    nama = it.wallet.nama,
                    jenis = it.wallet.jenis,
                    terhubung = false,
                    aktif = it.wallet.aktif,
                )
            }
        ManageWalletsSheetState(
            terbuka = true,
            automatedWallets = automated,
            customWallets = custom,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ManageWalletsSheetState(),
    )

    val uiState: StateFlow<DompetUiState> = combine(
        wallets,
        capture.observeBelumTerbacaPerWallet(),
    ) { entries, belumTerbaca ->
        DompetUiState(
            wallets = entries.map { entry ->
                WalletRowUi(
                    id = entry.wallet.id,
                    nama = entry.wallet.nama,
                    saldo = formatHero(entry.saldo),
                    saldoRaw = entry.saldo,
                    terhubung = entry.wallet.terhubung,
                    jenis = entry.wallet.jenis,
                    pernahOtomatis = entry.pernahOtomatis,
                    belumTerbaca = belumTerbaca[entry.wallet.id] ?: 0,
                )
            },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DompetUiState(),
    )

    private val _sheet = MutableStateFlow(WalletSheetState())
    val sheet: StateFlow<WalletSheetState> = _sheet.asStateFlow()

    private val _events = Channel<String>(Channel.BUFFERED)
    val events: Flow<String> = _events.receiveAsFlow()

    fun openWallet(id: String) {
        val entry = wallets.value.firstOrNull { it.wallet.id == id } ?: return
        _sheet.value = WalletSheetState(
            walletId = id,
            walletNama = entry.wallet.nama,
            saldoSaatIni = formatHero(entry.saldo),
            saldoAwalInput = entry.wallet.saldoAwal.toString(),
        )
    }

    fun dismissWallet() {
        _sheet.value = WalletSheetState()
    }

    fun setSaldoAwalInput(text: String) {
        _sheet.value = _sheet.value.copy(
            saldoAwalInput = sanitizeSaldoDigits(text),
        )
    }

    fun simpanSaldoAwal() {
        val state = _sheet.value
        if (state.menyimpan) return
        val walletId = state.walletId ?: return
        val amount = state.saldoAwalInput.toLongOrNull() ?: return
        _sheet.value = state.copy(menyimpan = true)
        viewModelScope.launch {
            val result = runCatching { ledger.setSaldoAwal(walletId, amount) }
            if (_sheet.value.walletId != walletId) return@launch
            if (result.isSuccess) {
                _sheet.value = WalletSheetState()
                _events.trySend("Saldo awal disimpan.")
            } else {
                _sheet.value = _sheet.value.copy(menyimpan = false)
                _events.trySend("Gagal menyimpan saldo awal.")
            }
        }
    }

    private val _reconcile = MutableStateFlow(ReconcileSheetState())
    val reconcile: StateFlow<ReconcileSheetState> = _reconcile.asStateFlow()

    fun openManageWallets() {
        manageOpen.value = true
        viewModelScope.launch {
            detectedIds.value = runCatching {
                installedWalletDetector.detectInstalledWalletIds()
            }.getOrDefault(emptySet())
        }
    }

    fun dismissManageWallets() {
        manageOpen.value = false
    }

    fun toggleWalletAktif(walletId: String, aktif: Boolean) {
        if (walletId == WalletIds.TUNAI && !aktif) return
        viewModelScope.launch {
            runCatching { ledger.setWalletAktif(walletId, aktif) }
                .onFailure { _events.trySend("Gagal memperbarui dompet.") }
        }
    }

    fun addCustomWallet(nama: String, jenis: WalletJenis): String? {
        val cleaned = nama.trim().take(24)
        if (cleaned.isEmpty()) return "Nama dompet wajib diisi."
        val duplicateActive = allWallets.value.firstOrNull {
            it.wallet.nama.equals(cleaned, ignoreCase = true) && it.wallet.aktif
        }
        if (duplicateActive != null) return "Dompet \"$cleaned\" sudah aktif."
        viewModelScope.launch {
            runCatching { ledger.addCustomWallet(cleaned, jenis) }
                .onSuccess { _events.trySend("Dompet ${it.nama} ditambahkan.") }
                .onFailure { _events.trySend(it.message ?: "Gagal menambahkan dompet.") }
        }
        return null
    }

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
            saldoPrediksi = formatHero(entry.saldo),
            saldoAsliInput = "",
            hasilCocok = null,
        )
    }

    fun kembaliPilihDompet() {
        _reconcile.value = _reconcile.value.copy(pilihDompet = true, hasilCocok = null)
    }

    fun setSaldoAsliInputReconcile(text: String) {
        _reconcile.value = _reconcile.value.copy(
            saldoAsliInput = sanitizeSaldoDigits(text),
            hasilCocok = null,
        )
    }

    fun cocokkanSaldo() {
        val state = _reconcile.value
        if (state.menyimpan) return
        val walletId = state.walletId ?: return
        val entry = wallets.value.firstOrNull { it.wallet.id == walletId } ?: return
        val saldoAsli = state.saldoAsliInput.toLongOrNull() ?: return
        val saldoPrediksi = entry.saldo
        _reconcile.value = state.copy(menyimpan = true)
        viewModelScope.launch {
            val result = runCatching { ledger.reconcile(walletId, saldoPrediksi, saldoAsli) }
            if (!_reconcile.value.terbuka || _reconcile.value.walletId != walletId) return@launch
            result.onSuccess { koreksi ->
                val hasil = if (koreksi == null) {
                    "Saldo sudah sesuai."
                } else {
                    "Saldo disesuaikan ${Rupiah.signed(saldoAsli - saldoPrediksi)}."
                }
                _reconcile.value = _reconcile.value.copy(
                    saldoAsliInput = "",
                    saldoPrediksi = formatHero(saldoAsli),
                    hasilCocok = hasil,
                )
            }.onFailure {
                _events.trySend("Gagal menyamakan saldo.")
            }
            _reconcile.value = _reconcile.value.copy(menyimpan = false)
        }
    }

    private fun sanitizeSaldoDigits(text: String): String {
        val digits = text.filter(Char::isDigit).take(MAX_DIGITS)
        return if (digits.length > 1) digits.trimStart('0').ifEmpty { "0" } else digits
    }

    private companion object {
        const val MAX_DIGITS = 12
    }
}
