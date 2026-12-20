package com.nijika21.yourmoney.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.repository.CategoryRepository
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.domain.model.Category
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.Sumber
import com.nijika21.yourmoney.domain.model.TalanganState
import com.nijika21.yourmoney.domain.model.Transaction
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.ui.cashentry.WalletChoice
import com.nijika21.yourmoney.ui.cashentry.catatJadwal
import com.nijika21.yourmoney.ui.format.displayKeterangan
import com.nijika21.yourmoney.ui.format.formatDateTime
import com.nijika21.yourmoney.ui.format.formatRowAmount
import com.nijika21.yourmoney.ui.format.waktuLagi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import kotlin.math.abs

data class LinkCandidateUi(
    val id: String,
    val keterangan: String,
    val walletAndTime: String,
    val amount: String,
    val jenis: Jenis,
    val sourceNama: String,
    val destNama: String,
    val transferNominal: String,
    val suggestedBiayaDigits: String,
    val bisaBiaya: Boolean,
)

data class TransactionSheetState(
    val id: String? = null,
    val keterangan: String = "",
    val keteranganDraft: String = "",
    val keteranganBisaDiedit: Boolean = false,
    val isKoreksi: Boolean = false,
    val amount: String = "",
    val nominalDraft: String = "",
    val nominalBisaDiedit: Boolean = false,
    val biayaAdminDraft: String = "",
    val biayaBisaDiedit: Boolean = false,
    val bisaSambungkanPindah: Boolean = false,
    val kandidatPindah: List<LinkCandidateUi> = emptyList(),
    val jenis: Jenis = Jenis.KELUAR,
    val walletNama: String = "",
    val walletTujuanNama: String? = null,
    val waktu: String = "",
    val otomatis: Boolean = false,
    val sudahDiubah: Boolean = false,
    val dapatDiubah: Boolean = false,
    val isTransfer: Boolean = false,
    val options: List<WalletChoice> = emptyList(),
    val walletTujuanOptions: List<WalletChoice> = emptyList(),
    val categories: List<Category> = emptyList(),
    val categoryIdDraft: String? = null,
    val categoryNama: String = "Tanpa kategori",
    val categoryBisaDiedit: Boolean = false,
    val saveMerchantRule: Boolean = false,
    val talanganState: TalanganState? = null,
    val talanganPersistedOpen: Boolean = false,
    val talanganBisaDiedit: Boolean = false,
    val dirty: Boolean = false,
    val bisaSimpan: Boolean = false,
    val draftWalletId: String? = null,
    val draftWalletTujuanId: String? = null,
    val draftEpochDay: Long = 0,
    val draftMenit: Int = 0,
    val menyimpan: Boolean = false,
    val errorText: String? = null,
) {
    val terbuka: Boolean get() = id != null
}

data class Edits(
    val wallet: String? = null,
    val epochDay: Long? = null,
    val menit: Int? = null,
    val catatan: String = "",
    val nominal: String? = null,
    val biayaAdmin: String? = null,
    val keterangan: String? = null,
    val walletTujuanId: String? = null,
    val categoryId: String? = null,
    val categoryChanged: Boolean = false,
    val saveMerchantRule: Boolean = false,
    val talanganOpen: Boolean? = null,
    val talanganChanged: Boolean = false,
)

/** Returns the effective calendar date of [tx] (transcribed day for back-dated rows, else `waktu`). */
fun tanggalTersimpan(tx: Transaction, zone: ZoneId): LocalDate =
    tx.tanggalTransaksi?.let { LocalDate.ofEpochDay(it) }
        ?: LocalDate.ofInstant(Instant.ofEpochMilli(tx.waktu), zone)

/** Returns minutes-since-midnight of [tx.waktu] in [zone]. */
fun menitTersimpan(tx: Transaction, zone: ZoneId): Int =
    LocalTime.ofInstant(Instant.ofEpochMilli(tx.waktu), zone).toSecondOfDay() / 60

/** Sentinel value for "Sekarang/Otomatis" on the time picker wheel. */
const val MENIT_OTOMATIS = -1

/** True when any editable draft differs from the stored [tx] snapshot. */
fun editsDirty(edits: Edits, tx: Transaction, zone: ZoneId): Boolean {
    fun cleaned(text: String): String? = text.trim().takeIf { it.isNotEmpty() }
    val koreksi = tx.jenis.isKoreksi
    val hari = edits.epochDay
    val dateChanged = !koreksi && hari != null && LocalDate.ofEpochDay(hari) != tanggalTersimpan(tx, zone)
    val menitChanged = !koreksi && edits.menit != null && edits.menit != menitTersimpan(tx, zone)
    val nominalChanged = tx.sumber == Sumber.MANUAL &&
        !koreksi &&
        edits.nominal != null &&
        edits.nominal.toLongOrNull() != tx.nominal
    val keteranganChanged = tx.sumber == Sumber.MANUAL &&
        !koreksi &&
        edits.keterangan != null &&
        edits.keterangan.trim() != tx.keterangan
    val tujuanChanged = tx.sumber == Sumber.MANUAL &&
        !koreksi &&
        tx.jenis == Jenis.PINDAH_DOMPET &&
        edits.walletTujuanId != null &&
        edits.walletTujuanId != tx.walletTujuanId
    val effWallet = edits.wallet ?: tx.walletId
    val biayaChanged = !koreksi &&
        effWallet != WalletIds.TUNAI &&
        edits.biayaAdmin != null &&
        (edits.biayaAdmin.toLongOrNull() ?: 0L) != tx.biayaAdmin
    val categoryChanged = !koreksi &&
        tx.jenis == Jenis.KELUAR &&
        edits.categoryChanged &&
        (edits.categoryId != tx.categoryId || (edits.saveMerchantRule && edits.categoryId != null))
    val effTalangan = if (edits.talanganOpen == true) TalanganState.OPEN else null
    val talanganChanged = !koreksi &&
        tx.jenis == Jenis.KELUAR &&
        tx.talanganState != TalanganState.SETTLED &&
        edits.talanganChanged &&
        effTalangan != tx.talanganState
    return nominalChanged ||
        biayaChanged ||
        keteranganChanged ||
        tujuanChanged ||
        categoryChanged ||
        talanganChanged ||
        (!koreksi && edits.wallet != null && edits.wallet != tx.walletId) ||
        dateChanged || menitChanged ||
        cleaned(edits.catatan) != tx.catatan
}

/** Manages the transaction detail/edit bottom sheet with SavedStateHandle draft persistence. */
@HiltViewModel
class TransactionSheetViewModel @Inject constructor(
    private val ledger: LedgerRepository,
    private val categoryRepository: CategoryRepository,
    private val time: TimeProvider,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val openId = savedState.getStateFlow<String?>(KEY_OPEN_ID, null)
    private val draftWallet = savedState.getStateFlow<String?>(KEY_WALLET, null)
    private val draftWalletTujuan = savedState.getStateFlow<String?>(KEY_WALLET_TUJUAN, null)
    private val draftEpochDay = savedState.getStateFlow<Long?>(KEY_EPOCH_DAY, null)
    private val draftMenit = savedState.getStateFlow<Int?>(KEY_MENIT, null)
    private val draftNominal = savedState.getStateFlow<String?>(KEY_NOMINAL, null)
    private val draftBiayaAdmin = savedState.getStateFlow<String?>(KEY_BIAYA_ADMIN, null)
    private val draftKeterangan = savedState.getStateFlow<String?>(KEY_KETERANGAN, null)
    private val draftCategoryId = savedState.getStateFlow<String?>(KEY_CATEGORY_ID, null)
    private val draftCategoryChanged = savedState.getStateFlow(KEY_CATEGORY_CHANGED, false)
    private val draftSaveMerchantRule = savedState.getStateFlow(KEY_SAVE_MERCHANT_RULE, false)
    private val draftTalanganOpen = savedState.getStateFlow<Boolean?>(KEY_TALANGAN_OPEN, null)
    private val draftTalanganChanged = savedState.getStateFlow(KEY_TALANGAN_CHANGED, false)
    val draft: StateFlow<String> = savedState.getStateFlow(KEY_DRAFT, "")
    private val _menyimpan = MutableStateFlow(false)
    private val _errorText = MutableStateFlow<String?>(null)

    private val walletFlow = ledger.observeAllWallets()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val transaction = openId.flatMapLatest { id ->
        if (id == null) flowOf(null) else ledger.observeTransaction(id)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val recentFlow = openId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else ledger.observeRecent(limit = 60)
    }

    private data class ExtraDrafts(
        val categoryId: String?,
        val categoryChanged: Boolean,
        val saveMerchantRule: Boolean,
        val talanganOpen: Boolean?,
        val talanganChanged: Boolean,
    )

    private val draftWallets = combine(draftWallet, draftWalletTujuan) { w, wt -> w to wt }
    private val draftAmounts = combine(draftNominal, draftBiayaAdmin, draftKeterangan) { n, b, k -> Triple(n, b, k) }
    private val draftExtras = combine(
        draftCategoryId,
        draftCategoryChanged,
        draftSaveMerchantRule,
        draftTalanganOpen,
        draftTalanganChanged,
    ) { cid, cChanged, saveRule, tOpen, tChanged ->
        ExtraDrafts(cid, cChanged, saveRule, tOpen, tChanged)
    }
    private val editsFlow = combine(
        combine(draftWallets, draftEpochDay, draftMenit) { ww, d, m -> Triple(ww, d, m) },
        draft,
        draftAmounts,
        draftExtras,
    ) { (ww, d, m), c, (n, b, k), extras ->
        Edits(
            wallet = ww.first,
            epochDay = d,
            menit = m,
            catatan = c,
            nominal = n,
            biayaAdmin = b,
            keterangan = k,
            walletTujuanId = ww.second,
            categoryId = extras.categoryId,
            categoryChanged = extras.categoryChanged,
            saveMerchantRule = extras.saveMerchantRule,
            talanganOpen = extras.talanganOpen,
            talanganChanged = extras.talanganChanged,
        )
    }
    private val submitState = combine(_menyimpan, _errorText) { saving, error -> saving to error }
    private var openJob: Job? = null
    private var submitInFlight = false

    val state: StateFlow<TransactionSheetState> = combine(
        combine(transaction, walletFlow) { tx, wallets -> tx to wallets },
        combine(recentFlow, categoryRepository.observeCategories()) { recent, categories -> recent to categories },
        editsFlow,
        submitState,
    ) { (tx, wallets), (recent, categories), edits, (menyimpan, errorText) ->
        if (tx == null) return@combine TransactionSheetState()

        val zone = time.zone()
        val walletNames = wallets.associate { it.wallet.id to it.wallet.nama }
        val isTransfer = tx.jenis == Jenis.PINDAH_DOMPET
        val koreksi = tx.jenis.isKoreksi
        val effWallet = edits.wallet ?: tx.walletId
        val effTujuan = if (isTransfer) (edits.walletTujuanId ?: tx.walletTujuanId) else null
        val options = wallets
            .filter { it.wallet.aktif || it.wallet.id == tx.walletId || it.wallet.id == effWallet }
            .map { WalletChoice(it.wallet.id, it.wallet.nama) }
        val walletTujuanOptions = if (isTransfer) {
            wallets
                .filter {
                    (it.wallet.aktif || it.wallet.id == tx.walletTujuanId || it.wallet.id == effTujuan) &&
                        it.wallet.id != effWallet
                }
                .map { WalletChoice(it.wallet.id, it.wallet.nama) }
        } else {
            emptyList()
        }

        val effDate = edits.epochDay?.let { LocalDate.ofEpochDay(it) } ?: tanggalTersimpan(tx, zone)
        val effMenit = when (edits.menit) {
            MENIT_OTOMATIS -> LocalTime.now(time.clock).toSecondOfDay() / 60
            else -> edits.menit ?: menitTersimpan(tx, zone)
        }
        val effNominalText = edits.nominal ?: tx.nominal.toString()
        val effBiayaText = edits.biayaAdmin ?: if (tx.biayaAdmin > 0L) tx.biayaAdmin.toString() else ""
        val effKeteranganDraft = edits.keterangan ?: tx.keterangan
        val nominalBisaDiedit = tx.sumber == Sumber.MANUAL && !koreksi
        val keteranganBisaDiedit = tx.sumber == Sumber.MANUAL && !koreksi
        val biayaBisaDiedit = !koreksi && effWallet != WalletIds.TUNAI
        val bisaSambungkanPindah = tx.jenis == Jenis.MASUK || tx.jenis == Jenis.KELUAR

        val kandidatPindah = if (bisaSambungkanPindah) {
            val wantedJenis = if (tx.jenis == Jenis.KELUAR) Jenis.MASUK else Jenis.KELUAR
            recent.asSequence()
                .filter { cand ->
                    cand.id != tx.id &&
                        !cand.isDeleted &&
                        cand.jenis == wantedJenis &&
                        cand.walletId != tx.walletId
                }
                .sortedBy { abs(it.waktu - tx.waktu) }
                .take(15)
                .map { cand ->
                    val (outTx, inTx) = if (tx.jenis == Jenis.KELUAR) tx to cand else cand to tx
                    val diffFee = (outTx.nominal - inTx.nominal).coerceAtLeast(0L) +
                        outTx.biayaAdmin + inTx.biayaAdmin
                    val transferNom = minOf(outTx.nominal, inTx.nominal)
                    val srcNama = walletNames[outTx.walletId] ?: outTx.walletId
                    val dstNama = walletNames[inTx.walletId] ?: inTx.walletId
                    val candWalletNama = walletNames[cand.walletId] ?: cand.walletId
                    LinkCandidateUi(
                        id = cand.id,
                        keterangan = displayKeterangan(cand.keterangan, cand.jenis),
                        walletAndTime = "$candWalletNama · ${formatDateTime(cand.waktu, zone)}",
                        amount = formatRowAmount(cand.jenis, cand.nominal),
                        jenis = cand.jenis,
                        sourceNama = srcNama,
                        destNama = dstNama,
                        transferNominal = Rupiah.format(transferNom),
                        suggestedBiayaDigits = if (outTx.walletId != WalletIds.TUNAI && diffFee > 0L) {
                            diffFee.toString()
                        } else {
                            ""
                        },
                        bisaBiaya = outTx.walletId != WalletIds.TUNAI,
                    )
                }
                .toList()
        } else {
            emptyList()
        }

        val categoryBisaDiedit = !koreksi && tx.jenis == Jenis.KELUAR
        val effCategoryId = if (categoryBisaDiedit && edits.categoryChanged) edits.categoryId else tx.categoryId
        val categoryNama = effCategoryId?.let { id -> categories.firstOrNull { it.id == id }?.nama } ?: "Tanpa kategori"
        val talanganBisaDiedit = !koreksi && tx.jenis == Jenis.KELUAR && tx.talanganState != TalanganState.SETTLED
        val effTalanganState: TalanganState? = when {
            tx.jenis != Jenis.KELUAR || koreksi -> null
            tx.talanganState == TalanganState.SETTLED -> TalanganState.SETTLED
            edits.talanganChanged -> if (edits.talanganOpen == true) TalanganState.OPEN else null
            else -> tx.talanganState
        }

        val draftsLoaded = edits.wallet != null
        val dirty = draftsLoaded && editsDirty(edits, tx, zone)
        val nominalValid = !nominalBisaDiedit || (effNominalText.toLongOrNull() ?: 0L) > 0L
        val keteranganValid = !keteranganBisaDiedit || effKeteranganDraft.isNotBlank()

        val tujuanValid = !isTransfer || (!effTujuan.isNullOrBlank() && effTujuan != effWallet)

        val displayMillis = effDate
            .atTime(LocalTime.ofSecondOfDay(effMenit * 60L))
            .atZone(zone).toInstant().toEpochMilli()
        val lagi = waktuLagi(null, displayMillis, time.nowMillis(), time.today(), zone)

        TransactionSheetState(
            id = tx.id,
            keterangan = displayKeterangan(tx.keterangan, tx.jenis),
            keteranganDraft = effKeteranganDraft,
            keteranganBisaDiedit = keteranganBisaDiedit,
            isKoreksi = koreksi,
            amount = formatRowAmount(tx.jenis, tx.nominal),
            nominalDraft = effNominalText,
            nominalBisaDiedit = nominalBisaDiedit,
            biayaAdminDraft = effBiayaText,
            biayaBisaDiedit = biayaBisaDiedit,
            bisaSambungkanPindah = bisaSambungkanPindah,
            kandidatPindah = kandidatPindah,
            jenis = tx.jenis,
            walletNama = walletNames[effWallet] ?: effWallet,
            walletTujuanNama = effTujuan?.let { walletNames[it] ?: it },
            waktu = formatDateTime(displayMillis, zone) + (lagi?.let { " ($it)" } ?: ""),
            otomatis = tx.sumber == Sumber.OTOMATIS,
            sudahDiubah = tx.editedAt != null,
            dapatDiubah = tx.sumber == Sumber.MANUAL && !koreksi,
            isTransfer = isTransfer,
            options = options,
            walletTujuanOptions = walletTujuanOptions,
            categories = categories,
            categoryIdDraft = effCategoryId,
            categoryNama = categoryNama,
            categoryBisaDiedit = categoryBisaDiedit,
            saveMerchantRule = categoryBisaDiedit && edits.saveMerchantRule && effCategoryId != null,
            talanganState = effTalanganState,
            talanganPersistedOpen = tx.talanganState == TalanganState.OPEN && effTalanganState == TalanganState.OPEN,
            talanganBisaDiedit = talanganBisaDiedit,
            dirty = dirty,
            bisaSimpan = dirty && nominalValid && keteranganValid && tujuanValid && !menyimpan,
            draftWalletId = effWallet,
            draftWalletTujuanId = effTujuan,
            draftEpochDay = effDate.toEpochDay(),
            draftMenit = effMenit,
            menyimpan = menyimpan,
            errorText = errorText,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TransactionSheetState(),
    )

    fun open(id: String) {
        openJob?.cancel()
        clearDrafts()
        _errorText.value = null
        savedState[KEY_OPEN_ID] = id
        openJob = viewModelScope.launch {
            val tx = ledger.transaksi(id) ?: return@launch
            if (openId.value != id) return@launch
            val zone = time.zone()
            savedState[KEY_WALLET] = tx.walletId
            savedState[KEY_WALLET_TUJUAN] = tx.walletTujuanId
            savedState[KEY_EPOCH_DAY] = tanggalTersimpan(tx, zone).toEpochDay()
            savedState[KEY_MENIT] = menitTersimpan(tx, zone)
            savedState[KEY_DRAFT] = tx.catatan.orEmpty()
            savedState[KEY_NOMINAL] = tx.nominal.toString()
            savedState[KEY_BIAYA_ADMIN] = if (tx.biayaAdmin > 0L) tx.biayaAdmin.toString() else ""
            savedState[KEY_KETERANGAN] = tx.keterangan
            savedState[KEY_CATEGORY_ID] = tx.categoryId
            savedState[KEY_CATEGORY_CHANGED] = false
            savedState[KEY_SAVE_MERCHANT_RULE] = false
            savedState[KEY_TALANGAN_OPEN] = tx.talanganState == TalanganState.OPEN
            savedState[KEY_TALANGAN_CHANGED] = false
        }
    }

    fun setNominal(raw: String) {
        _errorText.value = null
        savedState[KEY_NOMINAL] = raw.filter { it.isDigit() }.trimStart('0').take(MAX_DIGITS)
    }

    fun setBiayaAdmin(raw: String) {
        _errorText.value = null
        savedState[KEY_BIAYA_ADMIN] = raw.filter { it.isDigit() }.trimStart('0').take(MAX_DIGITS)
    }

    fun setKeterangan(value: String) {
        _errorText.value = null
        savedState[KEY_KETERANGAN] = value.take(MAX_KETERANGAN_LEN)
    }

    fun setCatatan(value: String) {
        _errorText.value = null
        savedState[KEY_DRAFT] = value.take(MAX_CATATAN_LEN)
    }

    fun setWalletId(walletId: String) {
        _errorText.value = null
        val prevDari = savedState.get<String>(KEY_WALLET)
        val prevTujuan = savedState.get<String>(KEY_WALLET_TUJUAN)
        savedState[KEY_WALLET] = walletId
        if (state.value.isTransfer && walletId == prevTujuan && prevDari != null && prevDari != walletId) {
            savedState[KEY_WALLET_TUJUAN] = prevDari
        }
    }

    fun setWalletTujuan(id: String) {
        _errorText.value = null
        savedState[KEY_WALLET_TUJUAN] = id
    }

    fun setWaktu(date: LocalDate, menit: Int?) {
        _errorText.value = null
        savedState[KEY_EPOCH_DAY] = date.toEpochDay()
        savedState[KEY_MENIT] = menit ?: MENIT_OTOMATIS
    }

    fun setCategory(id: String?, saveRuleForMerchant: Boolean = false) {
        _errorText.value = null
        savedState[KEY_CATEGORY_ID] = id
        savedState[KEY_CATEGORY_CHANGED] = true
        savedState[KEY_SAVE_MERCHANT_RULE] = id != null && saveRuleForMerchant
    }

    fun toggleTalangan() {
        val current = state.value
        if (!current.talanganBisaDiedit) return
        _errorText.value = null
        savedState[KEY_TALANGAN_OPEN] = current.talanganState != TalanganState.OPEN
        savedState[KEY_TALANGAN_CHANGED] = true
    }

    /** Commits edited fields; preserves original `waktu`/`tanggalTransaksi` unless date or time changed. */
    fun simpanPerubahan() {
        if (submitInFlight) return
        val id = openId.value ?: return
        val date = savedState.get<Long>(KEY_EPOCH_DAY)?.let { LocalDate.ofEpochDay(it) } ?: return
        val wallet = savedState.get<String>(KEY_WALLET) ?: return
        val walletTujuan = savedState.get<String>(KEY_WALLET_TUJUAN)
        val catatan = savedState.get<String>(KEY_DRAFT).orEmpty()
        val nominal = savedState.get<String>(KEY_NOMINAL)?.toLongOrNull()
        val biayaAdmin = savedState.get<String>(KEY_BIAYA_ADMIN)?.toLongOrNull() ?: 0L
        val keterangan = savedState.get<String>(KEY_KETERANGAN)
        val catId = savedState.get<String>(KEY_CATEGORY_ID)
        val catChanged = savedState.get<Boolean>(KEY_CATEGORY_CHANGED) ?: false
        val saveMerchantRule = savedState.get<Boolean>(KEY_SAVE_MERCHANT_RULE) ?: false
        val talOpen = savedState.get<Boolean>(KEY_TALANGAN_OPEN)
        val talChanged = savedState.get<Boolean>(KEY_TALANGAN_CHANGED) ?: false
        val rawMenit = savedState.get<Int>(KEY_MENIT)
        val menit = rawMenit?.takeIf { it != MENIT_OTOMATIS }
        submitInFlight = true
        _menyimpan.value = true
        _errorText.value = null
        viewModelScope.launch {
            try {
                val tx = ledger.transaksi(id)
                if (tx == null) {
                    _errorText.value = "Transaksi tidak ditemukan."
                    return@launch
                }
                if (tx.sumber == Sumber.MANUAL && !tx.jenis.isKoreksi && (nominal == null || nominal <= 0L)) {
                    _errorText.value = "Nominal harus lebih dari 0."
                    return@launch
                }
                val effTujuan = if (tx.jenis == Jenis.PINDAH_DOMPET) {
                    walletTujuan ?: tx.walletTujuanId
                } else {
                    null
                }
                val zone = time.zone()
                val dateChanged = date != tanggalTersimpan(tx, zone)
                val menitChanged = rawMenit != null && rawMenit != menitTersimpan(tx, zone)
                val (finalWaktu, finalTanggal) = if (dateChanged || menitChanged) {
                    val jadwal = catatJadwal(
                        tanggal = date,
                        today = time.today(),
                        menit = menit,
                        nowMenit = LocalTime.now(time.clock).toSecondOfDay() / 60,
                        zone = zone,
                    )
                    jadwal.waktuMillis to jadwal.tanggalTransaksi
                } else {
                    tx.waktu to tx.tanggalTransaksi
                }
                val canEditCategory = !tx.jenis.isKoreksi && tx.jenis == Jenis.KELUAR
                val canEditTalangan = !tx.jenis.isKoreksi &&
                    tx.jenis == Jenis.KELUAR &&
                    tx.talanganState != TalanganState.SETTLED
                val effCategoryId = if (canEditCategory && catChanged) catId else tx.categoryId
                val shouldUpdateCategory = canEditCategory && catChanged && effCategoryId != tx.categoryId
                val effTalanganState = if (canEditTalangan && talChanged) {
                    if (talOpen == true) TalanganState.OPEN else null
                } else {
                    tx.talanganState
                }
                val shouldUpdateTalangan = canEditTalangan && talChanged && effTalanganState != tx.talanganState
                ledger.updateUserEdits(
                    id = id,
                    walletId = wallet,
                    waktu = finalWaktu,
                    tanggalTransaksi = finalTanggal,
                    catatan = catatan,
                    nominal = nominal,
                    biayaAdmin = biayaAdmin,
                    keterangan = keterangan,
                    walletTujuanId = effTujuan,
                    categoryId = effCategoryId,
                    updateCategory = shouldUpdateCategory,
                    talanganState = effTalanganState,
                    updateTalangan = shouldUpdateTalangan,
                )
                val effKet = (
                    if (tx.sumber == Sumber.MANUAL && !tx.jenis.isKoreksi && !keterangan.isNullOrBlank()) {
                        keterangan
                    } else {
                        tx.keterangan
                    }
                    ).trim()
                if (canEditCategory && saveMerchantRule && effCategoryId != null && effKet.length >= 2) {
                    runCatching { categoryRepository.addMerchantRule(effKet, effCategoryId) }
                }
                close()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                _errorText.value = e.message ?: "Periksa kembali data transaksi."
            } catch (_: Exception) {
                _errorText.value = "Gagal menyimpan perubahan. Coba lagi."
            } finally {
                _menyimpan.value = false
                submitInFlight = false
            }
        }
    }

    fun buangPerubahan() = close()

    fun dismiss() = close()

    fun sambungkanPindah(partnerId: String, biayaAdminDigits: String) {
        if (submitInFlight) return
        val id = openId.value ?: return
        val candidate = state.value.kandidatPindah.firstOrNull { it.id == partnerId } ?: return
        val biaya = biayaAdminDigits.filter { it.isDigit() }.toLongOrNull() ?: 0L
        val label = "${candidate.sourceNama} \u2192 ${candidate.destNama}"
        submitInFlight = true
        viewModelScope.launch {
            try {
                val merged = ledger.gabungkanPindahDompet(
                    firstId = id,
                    secondId = partnerId,
                    biayaAdmin = biaya,
                    keterangan = label,
                )
                if (merged) close()
            } finally {
                submitInFlight = false
            }
        }
    }

    fun hapus() {
        val id = openId.value ?: return
        close()
        viewModelScope.launch { ledger.hapus(id) }
    }

    private fun close() {
        openJob?.cancel()
        savedState[KEY_OPEN_ID] = null
        _errorText.value = null
        clearDrafts()
    }

    private fun clearDrafts() {
        savedState[KEY_DRAFT] = ""
        savedState[KEY_WALLET] = null
        savedState[KEY_WALLET_TUJUAN] = null
        savedState[KEY_EPOCH_DAY] = null
        savedState[KEY_MENIT] = null
        savedState[KEY_NOMINAL] = null
        savedState[KEY_BIAYA_ADMIN] = null
        savedState[KEY_KETERANGAN] = null
        savedState[KEY_CATEGORY_ID] = null
        savedState[KEY_CATEGORY_CHANGED] = false
        savedState[KEY_SAVE_MERCHANT_RULE] = false
        savedState[KEY_TALANGAN_OPEN] = null
        savedState[KEY_TALANGAN_CHANGED] = false
    }

    private companion object {
        const val MAX_DIGITS = 12
        const val MAX_KETERANGAN_LEN = 64
        const val MAX_CATATAN_LEN = 240
        const val KEY_OPEN_ID = "openId"
        const val KEY_DRAFT = "catatanDraft"
        const val KEY_WALLET = "walletDraft"
        const val KEY_WALLET_TUJUAN = "walletTujuanDraft"
        const val KEY_EPOCH_DAY = "dateDraft"
        const val KEY_MENIT = "menitDraft"
        const val KEY_NOMINAL = "nominalDraft"
        const val KEY_BIAYA_ADMIN = "biayaAdminDraft"
        const val KEY_KETERANGAN = "keteranganDraft"
        const val KEY_CATEGORY_ID = "categoryDraft"
        const val KEY_CATEGORY_CHANGED = "categoryChanged"
        const val KEY_SAVE_MERCHANT_RULE = "saveMerchantRule"
        const val KEY_TALANGAN_OPEN = "talanganOpen"
        const val KEY_TALANGAN_CHANGED = "talanganChanged"
    }
}
