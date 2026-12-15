package com.nijika21.yourmoney.ui.dompet

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.db.entity.CaptureGapEntity
import com.nijika21.yourmoney.data.db.entity.CaptureGapReason
import com.nijika21.yourmoney.data.repository.CaptureHealthRepository
import com.nijika21.yourmoney.data.repository.CaptureRepository
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.data.repository.ParsingRepository
import com.nijika21.yourmoney.domain.capture.SourceRegistry
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletCatalog
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.model.WalletJenis
import com.nijika21.yourmoney.domain.model.WalletPreset
import com.nijika21.yourmoney.domain.model.WalletWithBalance
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.domain.parser.GenericFallbackExtractor
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.platform.apps.InstalledWalletDetector
import com.nijika21.yourmoney.platform.apps.LaunchableApp
import com.nijika21.yourmoney.ui.components.WalletRowUi
import com.nijika21.yourmoney.ui.format.formatClock
import com.nijika21.yourmoney.ui.format.formatHero
import com.nijika21.yourmoney.ui.review.ReviewNotificationUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CaptureGapUi(
    val id: String,
    val title: String,
    val detail: String,
)

data class DompetUiState(
    val wallets: List<WalletRowUi> = emptyList(),
    val activeGap: CaptureGapUi? = null,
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
    val availablePresets: List<WalletPreset> = emptyList(),
    val detectedPresetIds: Set<String> = emptySet(),
    val launchableApps: List<LaunchableApp> = emptyList(),
)

data class WalletSheetState(
    val walletId: String? = null,
    val walletNama: String = "",
    val saldoSaatIni: String = "",
    val saldoAwalInput: String = "",
    val reportedBalanceHint: String? = null,
    val belumTerbaca: Int = 0,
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
    val reportedBalanceValue: Long? = null,
    val reportedBalanceLabel: String? = null,
    val menyimpan: Boolean = false,
    val hasilCocok: String? = null,
)

data class WalletChoiceUi(val id: String, val nama: String)

@HiltViewModel
class DompetViewModel @Inject constructor(
    private val ledger: LedgerRepository,
    private val capture: CaptureRepository,
    private val captureHealth: CaptureHealthRepository,
    private val parsing: ParsingRepository,
    private val installedWalletDetector: InstalledWalletDetector,
    private val time: TimeProvider,
) : ViewModel() {

    private val wallets: StateFlow<List<WalletWithBalance>> = ledger.observeWallets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val allWallets: StateFlow<List<WalletWithBalance>> = ledger.observeAllWallets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val detectedIds = MutableStateFlow<Set<String>>(emptySet())
    private val launchableApps = MutableStateFlow<List<LaunchableApp>>(emptyList())
    private val manageOpen = MutableStateFlow(false)
    private val latestBelumTerbaca = MutableStateFlow<Map<String, Int>>(emptyMap())

    private val _activeReview = MutableStateFlow<ReviewNotificationUi?>(null)
    val activeReview: StateFlow<ReviewNotificationUi?> = _activeReview.asStateFlow()

    val manageSheet: StateFlow<ManageWalletsSheetState> = combine(
        manageOpen,
        allWallets,
        detectedIds,
        launchableApps,
    ) { open, entries, detected, apps ->
        if (!open) return@combine ManageWalletsSheetState()
        val existingIds = entries.mapTo(HashSet()) { it.wallet.id }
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
            availablePresets = WalletCatalog.presets.filter { it.id !in existingIds },
            detectedPresetIds = detected,
            launchableApps = apps,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ManageWalletsSheetState(),
    )

    val uiState: StateFlow<DompetUiState> = combine(
        wallets,
        capture.observeBelumTerbacaPerWallet(),
        captureHealth.latestActiveGap,
    ) { entries, belumTerbaca, gap ->
        latestBelumTerbaca.value = belumTerbaca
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
            activeGap = gap?.toUi(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DompetUiState(),
    )

    private fun CaptureGapEntity.toUi(): CaptureGapUi {
        val detail = when (reason) {
            CaptureGapReason.ACCESS_REVOKED.name ->
                "Akses notifikasi sempat dicabut. Periksa saldo agar tetap sesuai."
            CaptureGapReason.HEARTBEAT_STALE.name ->
                "Layanan pencatatan sempat berhenti lebih dari 3 jam. Periksa saldo agar tetap sesuai."
            else ->
                "Layanan notifikasi sempat terputus. Periksa saldo jika ada transaksi terlewat."
        }
        return CaptureGapUi(
            id = id,
            title = "Pencatatan otomatis sempat terputus",
            detail = detail,
        )
    }

    fun dismissCaptureGap(id: String) {
        viewModelScope.launch {
            runCatching { captureHealth.dismissGap(id) }
        }
    }

    private val _sheet = MutableStateFlow(WalletSheetState())
    val sheet: StateFlow<WalletSheetState> = _sheet.asStateFlow()

    private val _events = Channel<String>(Channel.BUFFERED)
    val events: Flow<String> = _events.receiveAsFlow()

    fun openWallet(id: String) {
        val entry = wallets.value.firstOrNull { it.wallet.id == id } ?: return
        val reported = freshReportedBalance(entry)
        _sheet.value = WalletSheetState(
            walletId = id,
            walletNama = entry.wallet.nama,
            saldoSaatIni = formatHero(entry.saldo),
            saldoAwalInput = entry.wallet.saldoAwal.toString(),
            reportedBalanceHint = reported?.let { "Saldo di notifikasi: ${formatHero(it)}" },
            belumTerbaca = latestBelumTerbaca.value[id] ?: 0,
        )
    }

    fun openReviewForWallet(walletId: String) {
        val entry = wallets.value.firstOrNull { it.wallet.id == walletId } ?: return
        val pkgHint = entry.wallet.packageHint?.trim()?.takeIf { it.isNotEmpty() }
        viewModelScope.launch {
            val list = runCatching { capture.observeUnrecognized(50).first() }.getOrDefault(emptyList())
            val match = list.firstOrNull { raw ->
                SourceRegistry.walletFor(raw.packageName) == walletId ||
                    (pkgHint != null && raw.packageName == pkgHint)
            } ?: return@launch
            val zone = time.zone()
            _sheet.value = WalletSheetState()
            val rawBody = match.bigText?.takeIf { it.isNotBlank() } ?: match.text.orEmpty()
            _activeReview.value = ReviewNotificationUi(
                id = match.id,
                raw = match,
                walletId = walletId,
                walletName = entry.wallet.nama,
                timeLabel = formatClock(match.postTime, zone),
                snippet = rawBody.ifBlank { match.title.orEmpty() }.take(80),
                draft = GenericFallbackExtractor.extract(match, entry.wallet.nama),
            )
        }
    }

    fun dismissReview() {
        _activeReview.value = null
    }

    fun confirmReview(
        raw: RawNotification,
        walletId: String,
        jenis: Jenis,
        nominal: Long,
        keterangan: String,
        rememberPattern: Boolean,
    ) {
        viewModelScope.launch {
            runCatching {
                parsing.confirmReviewNotification(
                    raw = raw,
                    walletId = walletId,
                    jenis = jenis,
                    nominal = nominal,
                    keterangan = keterangan,
                    rememberPattern = rememberPattern,
                )
            }
        }
    }

    fun ignoreReview(raw: RawNotification, rememberIgnore: Boolean) {
        viewModelScope.launch {
            runCatching { parsing.ignoreReviewNotification(raw, rememberIgnore) }
        }
    }

    private fun freshReportedBalance(entry: WalletWithBalance): Long? {
        val reported = entry.wallet.reportedBalance ?: return null
        val reportedAt = entry.wallet.reportedBalanceAt ?: return null
        if (reported == entry.saldo) return null
        if ((time.nowMillis() - reportedAt) > REPORTED_BALANCE_MAX_AGE_MILLIS) return null
        return reported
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
            if (launchableApps.value.isEmpty()) {
                launchableApps.value = runCatching {
                    installedWalletDetector.loadLaunchableApps()
                }.getOrDefault(emptyList())
            }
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

    fun activatePresetWallet(presetId: String) {
        viewModelScope.launch {
            runCatching { ledger.activatePresetWallet(presetId) }
                .onSuccess { _events.trySend("Dompet ${it.nama} ditambahkan.") }
                .onFailure { _events.trySend("Gagal menambahkan dompet.") }
        }
    }

    fun addCustomWallet(
        nama: String,
        jenis: WalletJenis,
        linkedPackageName: String? = null,
    ): String? {
        val cleaned = nama.trim().take(24)
        if (cleaned.isEmpty()) return "Nama dompet wajib diisi."
        val duplicateActive = allWallets.value.firstOrNull {
            it.wallet.nama.equals(cleaned, ignoreCase = true) && it.wallet.aktif
        }
        if (duplicateActive != null) return "Dompet \"$cleaned\" sudah aktif."
        viewModelScope.launch {
            runCatching { ledger.addCustomWallet(cleaned, jenis, linkedPackageName) }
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
        val reported = freshReportedBalance(entry)
        _reconcile.value = _reconcile.value.copy(
            pilihDompet = false,
            walletId = id,
            walletNama = entry.wallet.nama,
            saldoPrediksi = formatHero(entry.saldo),
            saldoAsliInput = "",
            reportedBalanceValue = reported,
            reportedBalanceLabel = reported?.let { formatHero(it) },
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
        const val REPORTED_BALANCE_MAX_AGE_MILLIS = 24 * 3_600_000L
    }
}
