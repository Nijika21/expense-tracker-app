package com.nijika21.yourmoney.ui.dompet

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.db.entity.CaptureGapEntity
import com.nijika21.yourmoney.data.db.entity.CaptureGapReason
import com.nijika21.yourmoney.data.repository.AllowlistCache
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
import com.nijika21.yourmoney.domain.money.CurrencyFormat
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.domain.parser.GenericFallbackExtractor
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.platform.apps.InstalledWalletDetector
import com.nijika21.yourmoney.platform.apps.LaunchableApp
import com.nijika21.yourmoney.ui.cashentry.WalletChoice
import com.nijika21.yourmoney.ui.components.WalletRowUi
import com.nijika21.yourmoney.ui.format.formatClock
import com.nijika21.yourmoney.ui.format.formatHero
import com.nijika21.yourmoney.ui.review.ReviewNotificationUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
    val packageHint: String? = null,
    val linkedAppLabel: String? = null,
    val canHardDelete: Boolean = false,
    val currencyCode: String = "IDR",
    val exchangeRateToIdr: Long = 1L,
    val parentWalletId: String? = null,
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
    val initialSaldoAwal: String = "",
    val reportedBalanceHint: String? = null,
    val belumTerbaca: Int = 0,
    val menyimpan: Boolean = false,
    val currencyCode: String = "IDR",
    val exchangeRateToIdr: Long = 1L,
    val rateInput: String = "",
    val initialRateInput: String = "",
    val parentWalletId: String? = null,
    val parentWalletName: String? = null,
    val isCash: Boolean = false,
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
    val saldoPrediksiRaw: Long? = null,
    val saldoAsliInput: String = "",
    val reportedBalanceValue: Long? = null,
    val reportedBalanceLabel: String? = null,
    val menyimpan: Boolean = false,
    val hasilCocok: String? = null,
    val currencyCode: String = "IDR",
)

data class WalletChoiceUi(val id: String, val nama: String)

@HiltViewModel
class DompetViewModel @Inject constructor(
    private val ledger: LedgerRepository,
    private val capture: CaptureRepository,
    private val captureHealth: CaptureHealthRepository,
    private val parsing: ParsingRepository,
    private val installedWalletDetector: InstalledWalletDetector,
    private val allowlistCache: AllowlistCache,
    private val time: TimeProvider,
) : ViewModel() {

    private val wallets: StateFlow<List<WalletWithBalance>> = ledger.observeWallets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeWalletChoices: StateFlow<List<WalletChoice>> = wallets
        .map { list ->
            list.map {
                WalletChoice(
                    id = it.wallet.id,
                    nama = it.wallet.nama,
                    currencyCode = it.wallet.currencyCode,
                    exchangeRateToIdr = it.wallet.exchangeRateToIdr,
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val allWallets: StateFlow<List<WalletWithBalance>> = ledger.observeAllWallets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val detectedIds = MutableStateFlow<Set<String>>(emptySet())
    private val launchableApps = MutableStateFlow<List<LaunchableApp>>(emptyList())
    private val manageOpen = MutableStateFlow(false)
    private val hardDeletableIds = MutableStateFlow<Set<String>>(emptySet())
    private val latestBelumTerbaca = MutableStateFlow<Map<String, Int>>(emptyMap())
    private var reviewQueueWalletId: String? = null

    private val _activeReview = MutableStateFlow<ReviewNotificationUi?>(null)
    val activeReview: StateFlow<ReviewNotificationUi?> = _activeReview.asStateFlow()

    init {
        viewModelScope.launch {
            allWallets.collect { entries ->
                if (manageOpen.value) {
                    refreshHardDeletableIds(entries)
                }
            }
        }
    }

    val manageSheet: StateFlow<ManageWalletsSheetState> = combine(
        manageOpen,
        allWallets,
        detectedIds,
        launchableApps,
        hardDeletableIds,
    ) { open, entries, detected, apps, deletableIds ->
        if (!open) return@combine ManageWalletsSheetState()
        val existingIds = entries.mapTo(HashSet()) { it.wallet.id }
        val appLabels = apps.associate { it.packageName to it.label }
        val automated = entries
            .filter { WalletCatalog.byId(it.wallet.id) != null }
            .map {
                ManageWalletItemUi(
                    id = it.wallet.id,
                    nama = it.wallet.nama,
                    jenis = it.wallet.jenis,
                    terhubung = it.wallet.terhubung,
                    aktif = it.wallet.aktif,
                    detected = it.wallet.id in detected,
                    currencyCode = it.wallet.currencyCode,
                    exchangeRateToIdr = it.wallet.exchangeRateToIdr,
                    parentWalletId = it.wallet.parentWalletId,
                )
            }
        val custom = entries
            .filter { WalletCatalog.byId(it.wallet.id) == null && it.wallet.jenis != WalletJenis.CASH }
            .map {
                val pkg = it.wallet.packageHint?.trim()?.takeIf { p -> p.isNotEmpty() }
                ManageWalletItemUi(
                    id = it.wallet.id,
                    nama = it.wallet.nama,
                    jenis = it.wallet.jenis,
                    terhubung = it.wallet.terhubung,
                    aktif = it.wallet.aktif,
                    packageHint = pkg,
                    linkedAppLabel = pkg?.let { p -> appLabels[p] },
                    canHardDelete = it.wallet.id in deletableIds,
                    currencyCode = it.wallet.currencyCode,
                    exchangeRateToIdr = it.wallet.exchangeRateToIdr,
                    parentWalletId = it.wallet.parentWalletId,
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
            wallets = buildWalletRows(entries, belumTerbaca),
            activeGap = gap?.toUi(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DompetUiState(),
    )

    private fun buildWalletRows(
        entries: List<WalletWithBalance>,
        belumTerbaca: Map<String, Int>,
    ): List<WalletRowUi> {
        val activeIds = entries.mapTo(HashSet()) { it.wallet.id }
        val childrenByParent = entries
            .filter { it.wallet.parentWalletId != null && it.wallet.parentWalletId in activeIds }
            .groupBy { it.wallet.parentWalletId!! }
        val topLevelOrOrphan = entries.filter {
            it.wallet.parentWalletId == null || it.wallet.parentWalletId !in activeIds
        }

        val rows = ArrayList<WalletRowUi>(entries.size)
        for (entry in topLevelOrOrphan) {
            val children = childrenByParent[entry.wallet.id].orEmpty()
            val isOrphanChild = entry.wallet.parentWalletId != null
            val parentSubtitle = when {
                children.isNotEmpty() -> {
                    val aggregatedIdr = entry.saldo + children.sumOf { it.saldo }
                    "Total ${entry.wallet.nama}: ${Rupiah.format(aggregatedIdr)}"
                }
                isOrphanChild -> if (entry.wallet.terhubung) "Kantong · Otomatis" else "Kantong · Manual"
                else -> null
            }
            rows += entry.toRowUi(
                belumTerbaca = belumTerbaca[entry.wallet.id] ?: 0,
                subWalletIndent = false,
                subtitleOverride = parentSubtitle,
            )
            for (child in children) {
                rows += child.toRowUi(
                    belumTerbaca = belumTerbaca[child.wallet.id] ?: 0,
                    subWalletIndent = true,
                    subtitleOverride = if (child.wallet.terhubung) "Kantong · Otomatis" else "Kantong · Manual",
                )
            }
        }
        return rows
    }

    private fun WalletWithBalance.toRowUi(
        belumTerbaca: Int,
        subWalletIndent: Boolean,
        subtitleOverride: String?,
    ): WalletRowUi {
        val isForeign = wallet.isForeignCurrency
        return WalletRowUi(
            id = wallet.id,
            nama = wallet.nama,
            saldo = formatHero(saldo),
            saldoRaw = saldo,
            terhubung = wallet.terhubung,
            jenis = wallet.jenis,
            pernahOtomatis = pernahOtomatis,
            belumTerbaca = belumTerbaca,
            currencyCode = wallet.currencyCode,
            nativeSaldoRaw = nativeSaldo,
            nativeSaldoLabel = if (isForeign) {
                CurrencyFormat.formatMinor(nativeSaldo, wallet.currencyCode)
            } else {
                null
            },
            subWalletIndent = subWalletIndent,
            subtitleOverride = subtitleOverride,
        )
    }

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
        val code = CurrencyFormat.byCode(entry.wallet.currencyCode).code
        val isForeign = CurrencyFormat.isForeign(code)
        val initialSaldo = if (isForeign) {
            CurrencyFormat.formatMinorBare(entry.wallet.saldoAwal, code, grouped = false)
        } else {
            entry.wallet.saldoAwal.toString()
        }
        val rate = entry.wallet.exchangeRateToIdr.coerceAtLeast(1L)
        val rateStr = rate.toString()
        val parentName = entry.wallet.parentWalletId?.let { parentId ->
            allWallets.value.firstOrNull { it.wallet.id == parentId }?.wallet?.nama
                ?: wallets.value.firstOrNull { it.wallet.id == parentId }?.wallet?.nama
        }
        _sheet.value = WalletSheetState(
            walletId = id,
            walletNama = entry.wallet.nama,
            saldoSaatIni = if (isForeign) {
                "${CurrencyFormat.formatMinor(entry.nativeSaldo, code)} (≈ ${formatHero(entry.saldo)})"
            } else {
                formatHero(entry.saldo)
            },
            saldoAwalInput = initialSaldo,
            initialSaldoAwal = initialSaldo,
            reportedBalanceHint = reported?.let {
                val label = if (isForeign) CurrencyFormat.formatMinor(it, code) else formatHero(it)
                "Saldo di notifikasi: $label"
            },
            belumTerbaca = latestBelumTerbaca.value[id] ?: 0,
            currencyCode = code,
            exchangeRateToIdr = rate,
            rateInput = rateStr,
            initialRateInput = rateStr,
            parentWalletId = entry.wallet.parentWalletId,
            parentWalletName = parentName,
            isCash = entry.wallet.jenis == WalletJenis.CASH,
        )
    }

    private suspend fun loadNextReviewForWallet(
        walletId: String,
        excludeRawId: String? = null,
    ): ReviewNotificationUi? {
        val entry = wallets.value.firstOrNull { it.wallet.id == walletId }
            ?: ledger.observeWallets().first().firstOrNull { it.wallet.id == walletId }
            ?: return null
        val pkgHint = entry.wallet.packageHint?.trim()?.takeIf { it.isNotEmpty() }
        val list = runCatching { capture.observeUnrecognized(50).first() }.getOrDefault(emptyList())
        val match = list.firstOrNull { raw ->
            raw.id != excludeRawId && (
                SourceRegistry.walletFor(raw.packageName) == walletId ||
                    (pkgHint != null && raw.packageName == pkgHint) ||
                    allowlistCache.activeWalletIdFor(raw.packageName) == walletId
                )
        } ?: return null
        val zone = time.zone()
        val rawBody = match.bigText?.takeIf { it.isNotBlank() } ?: match.text.orEmpty()
        return ReviewNotificationUi(
            id = match.id,
            raw = match,
            walletId = walletId,
            walletName = entry.wallet.nama,
            timeLabel = formatClock(match.postTime, zone),
            snippet = rawBody.ifBlank { match.title.orEmpty() }.take(80),
            draft = GenericFallbackExtractor.extract(match, entry.wallet.nama),
        )
    }

    fun openReviewForWallet(walletId: String) {
        viewModelScope.launch {
            reviewQueueWalletId = walletId
            val next = loadNextReviewForWallet(walletId)
            if (next != null) {
                _sheet.value = WalletSheetState()
                _activeReview.value = next
            } else {
                reviewQueueWalletId = null
            }
        }
    }

    fun dismissReview() {
        reviewQueueWalletId = null
        _activeReview.value = null
    }

    fun confirmReview(
        raw: RawNotification,
        walletId: String,
        jenis: Jenis,
        walletTujuanId: String?,
        nominal: Long,
        biayaAdmin: Long,
        keterangan: String,
        rememberPattern: Boolean,
    ) {
        viewModelScope.launch {
            val result = runCatching {
                parsing.confirmReviewNotification(
                    raw = raw,
                    walletId = walletId,
                    jenis = jenis,
                    nominal = nominal,
                    keterangan = keterangan,
                    rememberPattern = rememberPattern,
                    walletTujuanId = walletTujuanId,
                    biayaAdmin = biayaAdmin,
                )
            }
            if (result.isFailure) {
                _events.trySend(result.exceptionOrNull()?.message ?: "Gagal menyimpan transaksi.")
                return@launch
            }
            val queueId = reviewQueueWalletId
            if (queueId != null) {
                val next = loadNextReviewForWallet(queueId, excludeRawId = raw.id)
                _activeReview.value = next
                if (next == null) reviewQueueWalletId = null
            }
        }
    }

    fun ignoreReview(raw: RawNotification, rememberIgnore: Boolean) {
        viewModelScope.launch {
            val result = runCatching { parsing.ignoreReviewNotification(raw, rememberIgnore) }
            if (result.isFailure) {
                _events.trySend(result.exceptionOrNull()?.message ?: "Gagal mengabaikan notifikasi.")
                return@launch
            }
            val queueId = reviewQueueWalletId
            if (queueId != null) {
                val next = loadNextReviewForWallet(queueId, excludeRawId = raw.id)
                _activeReview.value = next
                if (next == null) reviewQueueWalletId = null
            }
        }
    }

    private fun freshReportedBalance(entry: WalletWithBalance): Long? {
        val reported = entry.wallet.reportedBalance ?: return null
        val reportedAt = entry.wallet.reportedBalanceAt ?: return null
        val current = if (entry.wallet.isForeignCurrency) entry.nativeSaldo else entry.saldo
        if (reported == current) return null
        if ((time.nowMillis() - reportedAt) > REPORTED_BALANCE_MAX_AGE_MILLIS) return null
        return reported
    }

    fun dismissWallet() {
        _sheet.value = WalletSheetState()
    }

    fun setSaldoAwalInput(text: String) {
        _sheet.value = _sheet.value.copy(
            saldoAwalInput = sanitizeAmountInput(text, _sheet.value.currencyCode),
        )
    }

    fun setRateInput(text: String) {
        val digits = text.filter(Char::isDigit).take(MAX_RATE_DIGITS)
        val cleaned = if (digits.length > 1) digits.trimStart('0').ifEmpty { "0" } else digits
        _sheet.value = _sheet.value.copy(rateInput = cleaned)
    }

    fun simpanSaldoAwal() {
        val state = _sheet.value
        if (state.menyimpan) return
        val walletId = state.walletId ?: return
        val amount = if (CurrencyFormat.isForeign(state.currencyCode)) {
            CurrencyFormat.parseDecimalInputToMinor(state.saldoAwalInput, state.currencyCode)
        } else {
            state.saldoAwalInput.toLongOrNull()
        } ?: return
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

    fun simpanKurs() {
        val state = _sheet.value
        if (state.menyimpan) return
        val walletId = state.walletId ?: return
        if (!CurrencyFormat.isForeign(state.currencyCode)) return
        val rate = state.rateInput.toLongOrNull() ?: return
        if (rate < 1L) return
        _sheet.value = state.copy(menyimpan = true)
        viewModelScope.launch {
            val result = runCatching { ledger.setWalletCurrency(walletId, state.currencyCode, rate) }
            if (_sheet.value.walletId != walletId) return@launch
            if (result.isSuccess) {
                val entry = wallets.value.firstOrNull { it.wallet.id == walletId }
                    ?: runCatching {
                        ledger.observeWallets().first().firstOrNull { it.wallet.id == walletId }
                    }.getOrNull()
                val updatedSaldo = if (entry != null) {
                    val idr = CurrencyFormat.toIdr(entry.nativeSaldo, state.currencyCode, rate)
                    "${CurrencyFormat.formatMinor(entry.nativeSaldo, state.currencyCode)} (≈ ${formatHero(idr)})"
                } else {
                    state.saldoSaatIni
                }
                val rateStr = rate.toString()
                _sheet.value = _sheet.value.copy(
                    exchangeRateToIdr = rate,
                    rateInput = rateStr,
                    initialRateInput = rateStr,
                    saldoSaatIni = updatedSaldo,
                    menyimpan = false,
                )
                _events.trySend("Kurs diperbarui.")
            } else {
                _sheet.value = _sheet.value.copy(menyimpan = false)
                _events.trySend(result.exceptionOrNull()?.message ?: "Gagal memperbarui kurs.")
            }
        }
    }

    fun setWalletCurrency(walletId: String, currencyCode: String, exchangeRateToIdr: Long) {
        val code = CurrencyFormat.byCode(currencyCode).code
        val isForeign = CurrencyFormat.isForeign(code)
        if (isForeign && exchangeRateToIdr < 1L) {
            _events.trySend("Kurs harus minimal Rp1.")
            return
        }
        val rate = if (isForeign) exchangeRateToIdr else 1L
        viewModelScope.launch {
            runCatching { ledger.setWalletCurrency(walletId, code, rate) }
                .onSuccess { _events.trySend("Mata uang diperbarui.") }
                .onFailure { _events.trySend(it.message ?: "Gagal memperbarui mata uang.") }
        }
    }

    fun addSubWallet(parentWalletId: String, nama: String): String? {
        val cleaned = nama.trim().take(24)
        if (cleaned.isEmpty()) return "Nama kantong wajib diisi."
        val duplicate = allWallets.value.firstOrNull {
            it.wallet.nama.equals(cleaned, ignoreCase = true)
        }
        if (duplicate != null) return "Dompet atau kantong \"$cleaned\" sudah ada."
        viewModelScope.launch {
            runCatching { ledger.addSubWallet(parentWalletId, cleaned) }
                .onSuccess {
                    refreshHardDeletableIds()
                    _sheet.value = WalletSheetState()
                    _events.trySend("Kantong $cleaned ditambahkan.")
                }
                .onFailure { _events.trySend(it.message ?: "Gagal menambahkan kantong.") }
        }
        return null
    }

    private val _reconcile = MutableStateFlow(ReconcileSheetState())
    val reconcile: StateFlow<ReconcileSheetState> = _reconcile.asStateFlow()

    fun openManageWallets() {
        manageOpen.value = true
        refreshHardDeletableIds()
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

    private fun refreshHardDeletableIds(entries: List<WalletWithBalance> = allWallets.value) {
        viewModelScope.launch {
            val ids = entries
                .filter { WalletCatalog.byId(it.wallet.id) == null && it.wallet.jenis != WalletJenis.CASH }
                .mapNotNull { entry ->
                    val deletable = runCatching { ledger.canHardDeleteWallet(entry.wallet.id) }
                        .getOrDefault(false)
                    entry.wallet.id.takeIf { deletable }
                }
                .toSet()
            hardDeletableIds.value = ids
        }
    }

    fun dismissManageWallets() {
        manageOpen.value = false
    }

    fun toggleWalletAktif(walletId: String, aktif: Boolean) {
        if (walletId == WalletIds.TUNAI && !aktif) return
        viewModelScope.launch {
            runCatching { ledger.setWalletAktif(walletId, aktif) }
                .onSuccess { refreshHardDeletableIds() }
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
        currencyCode: String = "IDR",
        exchangeRateToIdr: Long = 1L,
    ): String? {
        val cleaned = nama.trim().take(24)
        if (cleaned.isEmpty()) return "Nama dompet wajib diisi."
        val duplicateActive = allWallets.value.firstOrNull {
            it.wallet.nama.equals(cleaned, ignoreCase = true) && it.wallet.aktif
        }
        if (duplicateActive != null) return "Dompet \"$cleaned\" sudah aktif."
        val code = CurrencyFormat.byCode(currencyCode).code
        val isForeign = CurrencyFormat.isForeign(code)
        if (isForeign && exchangeRateToIdr < 1L) return "Kurs harus minimal Rp1."
        val rate = if (isForeign) exchangeRateToIdr else 1L
        viewModelScope.launch {
            runCatching {
                ledger.addCustomWallet(
                    nama = cleaned,
                    jenis = jenis,
                    linkedPackageName = linkedPackageName,
                    currencyCode = code,
                    exchangeRateToIdr = rate,
                )
            }
                .onSuccess {
                    refreshHardDeletableIds()
                    _events.trySend("Dompet ${it.nama} ditambahkan.")
                }
                .onFailure { _events.trySend(it.message ?: "Gagal menambahkan dompet.") }
        }
        return null
    }

    fun updateCustomWallet(
        id: String,
        nama: String,
        jenis: WalletJenis,
        linkedPackageName: String?,
        currencyCode: String = "IDR",
        exchangeRateToIdr: Long = 1L,
    ): String? {
        val trimmed = nama.trim().take(24)
        if (trimmed.isEmpty()) return "Nama dompet wajib diisi."
        val duplicate = allWallets.value.firstOrNull {
            it.wallet.id != id && it.wallet.nama.equals(trimmed, ignoreCase = true)
        }
        if (duplicate != null) return "Dompet \"$trimmed\" sudah ada."
        val code = CurrencyFormat.byCode(currencyCode).code
        val isForeign = CurrencyFormat.isForeign(code)
        if (isForeign && exchangeRateToIdr < 1L) return "Kurs harus minimal Rp1."
        val rate = if (isForeign) exchangeRateToIdr else 1L
        viewModelScope.launch {
            runCatching {
                ledger.updateCustomWallet(
                    walletId = id,
                    nama = trimmed,
                    jenis = jenis,
                    linkedPackageName = linkedPackageName,
                    currencyCode = code,
                    exchangeRateToIdr = rate,
                )
            }
                .onSuccess {
                    refreshHardDeletableIds()
                    _events.trySend("Dompet diperbarui.")
                }
                .onFailure { _events.trySend(it.message ?: "Gagal memperbarui dompet.") }
        }
        return null
    }

    fun deleteCustomWalletPermanently(id: String) {
        viewModelScope.launch {
            runCatching { ledger.deleteCustomWalletPermanently(id) }
                .onSuccess { deleted ->
                    refreshHardDeletableIds()
                    if (deleted) {
                        _events.trySend("Dompet dihapus.")
                    } else {
                        _events.trySend("Dompet sudah memiliki transaksi.")
                    }
                }
                .onFailure { _events.trySend(it.message ?: "Gagal menghapus dompet.") }
        }
    }

    private fun buildReconcileForEntry(
        entry: WalletWithBalance,
        choices: List<WalletChoiceUi>,
    ): ReconcileSheetState {
        val code = CurrencyFormat.byCode(entry.wallet.currencyCode).code
        val isForeign = CurrencyFormat.isForeign(code)
        val predictedRaw = if (isForeign) entry.nativeSaldo else entry.saldo
        val reported = freshReportedBalance(entry)
        return ReconcileSheetState(
            terbuka = true,
            pilihDompet = false,
            wallets = choices,
            walletId = entry.wallet.id,
            walletNama = entry.wallet.nama,
            saldoPrediksi = if (isForeign) {
                CurrencyFormat.formatMinor(predictedRaw, code)
            } else {
                formatHero(predictedRaw)
            },
            saldoPrediksiRaw = predictedRaw,
            reportedBalanceValue = reported,
            reportedBalanceLabel = reported?.let {
                if (isForeign) CurrencyFormat.formatMinor(it, code) else formatHero(it)
            },
            currencyCode = code,
        )
    }

    fun openReconcile() {
        val current = wallets.value
        val choices = current.map { WalletChoiceUi(it.wallet.id, it.wallet.nama) }
        if (current.size == 1) {
            _reconcile.value = buildReconcileForEntry(current.first(), choices)
        } else {
            _reconcile.value = ReconcileSheetState(
                terbuka = true,
                wallets = choices,
            )
        }
    }

    fun openReconcileForWallet(walletId: String) {
        viewModelScope.launch {
            var list = runCatching { ledger.observeWallets().first() }.getOrDefault(emptyList())
            var target = list.firstOrNull { it.wallet.id == walletId }
            if (target == null) {
                delay(100L)
                list = runCatching { ledger.observeWallets().first() }.getOrDefault(emptyList())
                target = list.firstOrNull { it.wallet.id == walletId }
            }
            target ?: return@launch
            _reconcile.value = buildReconcileForEntry(
                entry = target,
                choices = list.map { WalletChoiceUi(it.wallet.id, it.wallet.nama) },
            )
        }
    }

    fun dismissReconcile() {
        _reconcile.value = ReconcileSheetState()
    }

    fun pilihWalletReconcile(id: String) {
        val entry = wallets.value.firstOrNull { it.wallet.id == id } ?: return
        _reconcile.value = buildReconcileForEntry(entry, _reconcile.value.wallets)
    }

    fun kembaliPilihDompet() {
        _reconcile.value = _reconcile.value.copy(pilihDompet = true, hasilCocok = null)
    }

    fun setSaldoAsliInputReconcile(text: String) {
        _reconcile.value = _reconcile.value.copy(
            saldoAsliInput = sanitizeAmountInput(text, _reconcile.value.currencyCode),
            hasilCocok = null,
        )
    }

    fun cocokkanSaldo() {
        val state = _reconcile.value
        if (state.menyimpan) return
        val walletId = state.walletId ?: return
        val walletEntry = wallets.value.firstOrNull { it.wallet.id == walletId }
        val code = CurrencyFormat.byCode(walletEntry?.wallet?.currencyCode ?: state.currencyCode).code
        val isForeign = CurrencyFormat.isForeign(code)
        val saldoPrediksi = walletEntry?.let { if (isForeign) it.nativeSaldo else it.saldo }
            ?: state.saldoPrediksiRaw
            ?: return
        val saldoAsli = if (isForeign) {
            CurrencyFormat.parseDecimalInputToMinor(state.saldoAsliInput, code)
        } else {
            state.saldoAsliInput.toLongOrNull()
        } ?: return
        _reconcile.value = state.copy(menyimpan = true)
        viewModelScope.launch {
            val result = runCatching { ledger.reconcile(walletId, saldoPrediksi, saldoAsli) }
            if (!_reconcile.value.terbuka || _reconcile.value.walletId != walletId) return@launch
            result.onSuccess { koreksi ->
                val diff = saldoAsli - saldoPrediksi
                val hasil = if (koreksi == null) {
                    "Saldo sudah sesuai."
                } else if (isForeign) {
                    val sign = if (diff >= 0L) "+" else Rupiah.MINUS.toString()
                    "Saldo disesuaikan $sign${CurrencyFormat.formatMinor(kotlin.math.abs(diff), code)}."
                } else {
                    "Saldo disesuaikan ${Rupiah.signed(diff)}."
                }
                val newPrediksi = if (isForeign) {
                    CurrencyFormat.formatMinor(saldoAsli, code)
                } else {
                    formatHero(saldoAsli)
                }
                _reconcile.value = _reconcile.value.copy(
                    saldoAsliInput = "",
                    saldoPrediksi = newPrediksi,
                    saldoPrediksiRaw = saldoAsli,
                    hasilCocok = hasil,
                    currencyCode = code,
                )
            }.onFailure {
                _events.trySend("Gagal menyamakan saldo.")
            }
            _reconcile.value = _reconcile.value.copy(menyimpan = false)
        }
    }

    private fun sanitizeAmountInput(text: String, currencyCode: String): String {
        val currency = CurrencyFormat.byCode(currencyCode)
        if (currency.decimals == 0) {
            return sanitizeSaldoDigits(text)
        }
        val out = StringBuilder(text.length)
        var seenSep = false
        var intCount = 0
        var fracCount = 0
        for (ch in text) {
            when {
                ch.isDigit() -> {
                    if (!seenSep) {
                        if (intCount < MAX_INT_DIGITS) {
                            out.append(ch)
                            intCount++
                        }
                    } else if (fracCount < currency.decimals) {
                        out.append(ch)
                        fracCount++
                    }
                }
                (ch == '.' || ch == ',') && !seenSep -> {
                    seenSep = true
                    if (out.isEmpty()) {
                        out.append('0')
                        intCount = 1
                    }
                    out.append('.')
                }
            }
        }
        val result = out.toString()
        val sepIdx = result.indexOf('.')
        if (sepIdx < 0) {
            return if (result.length > 1) result.trimStart('0').ifEmpty { "0" } else result
        }
        val intPart = result.substring(0, sepIdx).trimStart('0').ifEmpty { "0" }
        return intPart + result.substring(sepIdx)
    }

    private fun sanitizeSaldoDigits(text: String): String {
        val digits = text.filter(Char::isDigit).take(MAX_DIGITS)
        return if (digits.length > 1) digits.trimStart('0').ifEmpty { "0" } else digits
    }

    private companion object {
        const val MAX_DIGITS = 12
        const val MAX_INT_DIGITS = 10
        const val MAX_RATE_DIGITS = 10
        const val REPORTED_BALANCE_MAX_AGE_MILLIS = 24 * 3_600_000L
    }
}
