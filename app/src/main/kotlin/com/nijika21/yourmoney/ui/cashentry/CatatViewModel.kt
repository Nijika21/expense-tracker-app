package com.nijika21.yourmoney.ui.cashentry

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.repository.CategoryRepository
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.data.repository.ReminderRepository
import com.nijika21.yourmoney.data.repository.ReminderSettingsRepository
import com.nijika21.yourmoney.domain.ledger.CategoryAutoTagger
import com.nijika21.yourmoney.domain.model.Category
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.TalanganState
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.model.WalletJenis
import com.nijika21.yourmoney.domain.money.CurrencyFormat
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.platform.alarm.ReminderScheduler
import com.nijika21.yourmoney.platform.notification.ReminderForegroundService
import com.nijika21.yourmoney.ui.format.formatClock
import com.nijika21.yourmoney.ui.format.formatDate
import com.nijika21.yourmoney.ui.format.waktuLagi
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject

data class WalletChoice(
    val id: String,
    val nama: String,
    val currencyCode: String = "IDR",
    val exchangeRateToIdr: Long = 1L,
)

data class CatatJadwal(val waktuMillis: Long, val tanggalTransaksi: Long?)

/** Computes `(waktuMillis, tanggalTransaksi)`: past entries log on today with `tanggalTransaksi` set; today/future stay on [tanggal]. */
fun catatJadwal(
    tanggal: LocalDate,
    today: LocalDate,
    menit: Int?,
    nowMenit: Int,
    zone: ZoneId,
): CatatJadwal {
    val minutes = (menit ?: nowMenit).coerceIn(0, 1439)
    fun millis(date: LocalDate): Long =
        date.atTime(LocalTime.ofSecondOfDay(minutes * 60L))
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
    return if (tanggal < today) {
        CatatJadwal(millis(today), tanggal.toEpochDay())
    } else {
        CatatJadwal(millis(tanggal), null)
    }
}

data class CatatUiState(
    val nominalText: String = "",
    val biayaAdminText: String = "",
    val jenis: Jenis = Jenis.KELUAR,
    val keterangan: String = "",
    val catatan: String = "",
    val tanggalEpochDay: Long = 0L,
    val waktuMenit: Int? = null,
    val jamRingkas: String = "",
    val wallets: List<WalletChoice> = emptyList(),
    val walletId: String? = null,
    val walletTujuanId: String? = null,
    val categories: List<Category> = emptyList(),
    val selectedCategoryId: String? = null,
    val selectedCategoryName: String = "Otomatis",
    val isAutoCategory: Boolean = false,
    val isTalangan: Boolean = false,
    val menyimpan: Boolean = false,
    val errorText: String? = null,
    val currencyCode: String = "IDR",
    val exchangeRateToIdr: Long = 1L,
    val idrPreviewLabel: String? = null,
) {
    private fun parsedNominalMinor(): Long? = if (CurrencyFormat.isForeign(currencyCode)) {
        CurrencyFormat.parseDecimalInputToMinor(nominalText, currencyCode)
    } else {
        nominalText.toLongOrNull()
    }

    val bisaSimpan: Boolean
        get() = !menyimpan && walletId != null && (parsedNominalMinor() ?: 0L) > 0L &&
            keterangan.isNotBlank() &&
            (jenis != Jenis.PINDAH_DOMPET || (walletTujuanId != null && walletTujuanId != walletId))

    val dirty: Boolean
        get() = (parsedNominalMinor() ?: 0L) > 0L ||
            (walletId != WalletIds.TUNAI && (biayaAdminText.toLongOrNull() ?: 0L) > 0L) ||
            keterangan.isNotBlank() ||
            catatan.isNotBlank()
}

/** Manages manual transaction entry with SavedStateHandle draft persistence. */
@HiltViewModel
class CatatViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val ledger: LedgerRepository,
    private val categoryRepository: CategoryRepository,
    private val reminderRepository: ReminderRepository,
    private val reminderSettingsRepository: ReminderSettingsRepository,
    private val reminderScheduler: ReminderScheduler,
    private val time: TimeProvider,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val nominal = savedState.getStateFlow(KEY_NOMINAL, "")
    private val biayaAdmin = savedState.getStateFlow(KEY_BIAYA_ADMIN, "")
    private val jenis = savedState.getStateFlow(KEY_JENIS, Jenis.KELUAR.name)
    private val keterangan = savedState.getStateFlow(KEY_KETERANGAN, "")
    private val catatan = savedState.getStateFlow(KEY_CATATAN, "")
    private val tanggalEpochDay = savedState.getStateFlow(KEY_TANGGAL, time.today().toEpochDay())
    private val waktuMenit = savedState.getStateFlow<Int?>(KEY_WAKTU_MENIT, null)
    private val walletId = savedState.getStateFlow<String?>(KEY_WALLET, null)
    private val walletTujuanId = savedState.getStateFlow<String?>(KEY_WALLET_TUJUAN, null)
    private val selectedCategoryId = savedState.getStateFlow<String?>(KEY_CATEGORY_ID, null)
    private val categoryManual = savedState.getStateFlow(KEY_CATEGORY_MANUAL, false)
    private val talangan = savedState.getStateFlow(KEY_TALANGAN, false)
    private val menyimpan = savedState.getStateFlow(KEY_MENYIMPAN, false)
    private val unmatchedSourceId = savedState.getStateFlow(KEY_UNMATCHED_ID, "")
    private val _error = MutableStateFlow<String?>(null)

    private val tersimpan = Channel<Unit>(Channel.BUFFERED)
    val saved: Flow<Unit> = tersimpan.receiveAsFlow()

    private val startNonTunaiRequested = MutableStateFlow(false)

    init {
        val prefillDay = savedState.get<Long>(KEY_PREFILL_DAY) ?: -1L
        if (prefillDay > 0L) {
            savedState[KEY_TANGGAL] = prefillDay
            savedState[KEY_WALLET] = WalletIds.TUNAI
            savedState[KEY_JENIS] = Jenis.KELUAR.name
            savedState[KEY_PREFILL_DAY] = -1L
        }
        val startNonTunai = savedState.get<Boolean>(KEY_START_NON_TUNAI) ?: false
        if (startNonTunai) {
            startNonTunaiRequested.value = true
            savedState[KEY_START_NON_TUNAI] = false
        }
        val startJenis = savedState.get<String>(KEY_START_JENIS)?.takeIf { it.isNotBlank() }
        if (startJenis != null) {
            runCatching { Jenis.valueOf(startJenis) }.getOrNull()?.let {
                savedState[KEY_JENIS] = it.name
            }
            savedState[KEY_START_JENIS] = ""
        }
        val unmatchedId = savedState.get<String>(KEY_UNMATCHED_ID)?.takeIf { it.isNotBlank() }
        val alreadySeeded = savedState.get<Boolean>(KEY_UNMATCHED_SEEDED) ?: false
        if (unmatchedId != null && !alreadySeeded) {
            savedState[KEY_UNMATCHED_SEEDED] = true
            viewModelScope.launch {
                val row = ledger.transaksi(unmatchedId) ?: return@launch
                savedState[KEY_JENIS] = Jenis.PINDAH_DOMPET.name
                savedState[KEY_NOMINAL] = row.nominal.toString()
                when (row.jenis) {
                    Jenis.KELUAR -> savedState[KEY_WALLET] = row.walletId
                    Jenis.MASUK -> savedState[KEY_WALLET_TUJUAN] = row.walletId
                    else -> Unit
                }
                val zoned = Instant.ofEpochMilli(row.waktu).atZone(time.zone())
                savedState[KEY_TANGGAL] = zoned.toLocalDate().toEpochDay()
                savedState[KEY_WAKTU_MENIT] = zoned.toLocalTime().toSecondOfDay() / 60
            }
        }
    }

    private data class Draft(
        val nominal: String,
        val biayaAdmin: String,
        val jenis: String,
        val keterangan: String,
        val catatan: String,
        val tanggalEpochDay: Long,
        val waktuMenit: Int?,
        val walletId: String?,
        val walletTujuanId: String?,
        val categoryId: String?,
        val categoryManual: Boolean,
        val talangan: Boolean,
    )

    private data class TextFields(val jenis: String, val keterangan: String, val catatan: String)

    private val amountAndText = combine(
        combine(nominal, biayaAdmin) { n, b -> n to b },
        combine(jenis, keterangan, catatan) { j, k, c -> TextFields(j, k, c) },
    ) { a, t -> a to t }

    private val categoryMeta = combine(selectedCategoryId, categoryManual, talangan) { cid, manual, tal ->
        Triple(cid, manual, tal)
    }

    private val draft: Flow<Draft> = combine(
        amountAndText,
        combine(tanggalEpochDay, waktuMenit) { t, w -> t to w },
        combine(walletId, walletTujuanId) { w, wt -> w to wt },
        categoryMeta,
    ) { (a, t), (tanggal, waktu), (wallet, walletTujuan), (cid, manual, tal) ->
        Draft(
            nominal = a.first,
            biayaAdmin = a.second,
            jenis = t.jenis,
            keterangan = t.keterangan,
            catatan = t.catatan,
            tanggalEpochDay = tanggal,
            waktuMenit = waktu,
            walletId = wallet,
            walletTujuanId = walletTujuan,
            categoryId = cid,
            categoryManual = manual,
            talangan = tal,
        )
    }

    private val categoryData = combine(
        categoryRepository.observeCategories(),
        categoryRepository.observeRules(),
    ) { cats, rules -> cats to rules }

    private val submitAndPref = combine(menyimpan, _error, startNonTunaiRequested) { saving, error, preferNonTunai ->
        Triple(saving, error, preferNonTunai)
    }

    val uiState: StateFlow<CatatUiState> = combine(
        ledger.observeWallets(),
        draft,
        categoryData,
        submitAndPref,
    ) { wallets, form, (categories, rules), (saving, error, preferNonTunai) ->
        val tanggal = LocalDate.ofEpochDay(form.tanggalEpochDay)
        val jenis = Jenis.valueOf(form.jenis)
        val jamHari = if (form.tanggalEpochDay == time.today().toEpochDay()) "Hari ini" else formatDate(tanggal)
        val jamMenit = form.waktuMenit ?: (LocalTime.now(time.clock).toSecondOfDay() / 60)
        val ringkasMillis = tanggal.atTime(LocalTime.ofSecondOfDay(jamMenit * 60L))
            .atZone(time.zone()).toInstant().toEpochMilli()
        val lagi = waktuLagi(null, ringkasMillis, time.nowMillis(), time.today(), zone = time.zone())
        val activeIds = wallets.mapTo(HashSet()) { it.wallet.id }
        val validFormWallet = form.walletId?.takeIf { it in activeIds }
        val resolvedWalletId = validFormWallet
            ?: if (preferNonTunai) {
                wallets.firstOrNull { it.wallet.jenis != WalletJenis.CASH }?.wallet?.id
                    ?: wallets.firstOrNull()?.wallet?.id
            } else {
                wallets.firstOrNull { it.wallet.jenis == WalletJenis.CASH }?.wallet?.id
                    ?: wallets.firstOrNull()?.wallet?.id
            }
        val validTujuanId = form.walletTujuanId?.takeIf { it in activeIds && it != resolvedWalletId }
        val resolvedJenis = if (wallets.size < 2 && jenis == Jenis.PINDAH_DOMPET) Jenis.KELUAR else jenis
        val validCategoryIds = categories.mapTo(HashSet()) { it.id }
        val autoCategoryId = if (!form.categoryManual && resolvedJenis == Jenis.KELUAR) {
            CategoryAutoTagger.resolveCategory(
                jenis = resolvedJenis,
                keterangan = form.keterangan,
                catatan = form.catatan.ifBlank { null },
                userRules = rules,
                validCategoryIds = validCategoryIds.ifEmpty { null },
            )
        } else {
            null
        }
        val effectiveCategoryId = if (resolvedJenis != Jenis.KELUAR) {
            null
        } else if (form.categoryManual) {
            form.categoryId?.takeIf { validCategoryIds.isEmpty() || it in validCategoryIds }
        } else {
            autoCategoryId
        }
        val isAutoCategory = resolvedJenis == Jenis.KELUAR && !form.categoryManual && autoCategoryId != null
        val matchedCategoryName = effectiveCategoryId?.let { id ->
            categories.firstOrNull { it.id == id }?.nama
        }
        val selectedCategoryName = when {
            matchedCategoryName != null -> matchedCategoryName
            !form.categoryManual -> "Otomatis"
            else -> "Tanpa kategori"
        }
        val selectedWallet = resolvedWalletId?.let { id -> wallets.firstOrNull { it.wallet.id == id }?.wallet }
        val resolvedCurrencyCode = CurrencyFormat.byCode(selectedWallet?.currencyCode ?: "IDR").code
        val resolvedRate = if (CurrencyFormat.isForeign(resolvedCurrencyCode)) {
            (selectedWallet?.exchangeRateToIdr ?: CurrencyFormat.defaultRateFor(resolvedCurrencyCode))
                .coerceAtLeast(1L)
        } else {
            1L
        }
        val idrPreviewLabel = if (CurrencyFormat.isForeign(resolvedCurrencyCode)) {
            val minor = CurrencyFormat.parseDecimalInputToMinor(form.nominal, resolvedCurrencyCode)
            if (minor != null && minor > 0L) {
                val idr = CurrencyFormat.toIdr(minor, resolvedCurrencyCode, resolvedRate)
                "≈ ${Rupiah.format(idr)} · ${CurrencyFormat.formatRate(resolvedCurrencyCode, resolvedRate)}"
            } else {
                null
            }
        } else {
            null
        }

        CatatUiState(
            nominalText = form.nominal,
            biayaAdminText = form.biayaAdmin,
            jenis = resolvedJenis,
            keterangan = form.keterangan,
            catatan = form.catatan,
            tanggalEpochDay = form.tanggalEpochDay,
            waktuMenit = form.waktuMenit,
            jamRingkas = "$jamHari, ${formatClock(ringkasMillis, time.zone())}" + (lagi?.let { " ($it)" } ?: ""),
            wallets = wallets.map {
                WalletChoice(
                    id = it.wallet.id,
                    nama = it.wallet.nama,
                    currencyCode = it.wallet.currencyCode,
                    exchangeRateToIdr = it.wallet.exchangeRateToIdr,
                )
            },
            walletId = resolvedWalletId,
            walletTujuanId = validTujuanId,
            categories = categories,
            selectedCategoryId = effectiveCategoryId,
            selectedCategoryName = selectedCategoryName,
            isAutoCategory = isAutoCategory,
            isTalangan = resolvedJenis == Jenis.KELUAR && form.talangan,
            menyimpan = saving,
            errorText = error,
            currencyCode = resolvedCurrencyCode,
            exchangeRateToIdr = resolvedRate,
            idrPreviewLabel = idrPreviewLabel,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CatatUiState(),
    )

    fun setNominal(raw: String) {
        _error.value = null
        val currency = CurrencyFormat.byCode(uiState.value.currencyCode)
        savedState[KEY_NOMINAL] = if (currency.decimals == 0) {
            raw.filter { it.isDigit() }.trimStart('0').take(MAX_DIGITS)
        } else {
            sanitizeDecimalNominal(raw, currency.decimals)
        }
    }

    fun setBiayaAdmin(raw: String) {
        _error.value = null
        savedState[KEY_BIAYA_ADMIN] = raw.filter { it.isDigit() }.trimStart('0').take(MAX_DIGITS)
    }

    fun setJenis(value: Jenis) {
        _error.value = null
        savedState[KEY_JENIS] = value.name
    }

    fun setKeterangan(value: String) {
        _error.value = null
        savedState[KEY_KETERANGAN] = value.take(MAX_KETERANGAN_LEN)
    }

    fun setCatatan(value: String) {
        _error.value = null
        savedState[KEY_CATATAN] = value.take(MAX_CATATAN_LEN)
    }

    fun setTanggal(date: LocalDate) {
        savedState[KEY_TANGGAL] = date.toEpochDay()
    }

    fun setWaktu(menit: Int?) {
        savedState[KEY_WAKTU_MENIT] = menit
    }

    fun setWallet(id: String) {
        _error.value = null
        val currentState = uiState.value
        val prevCode = currentState.currencyCode
        val nextCode = currentState.wallets.firstOrNull { it.id == id }?.currencyCode ?: "IDR"
        val prevDecimals = CurrencyFormat.byCode(prevCode).decimals
        val nextDecimals = CurrencyFormat.byCode(nextCode).decimals
        if (CurrencyFormat.isForeign(prevCode) != CurrencyFormat.isForeign(nextCode) ||
            prevDecimals != nextDecimals
        ) {
            savedState[KEY_NOMINAL] = ""
        }
        savedState[KEY_WALLET] = id
        if (id == WalletIds.TUNAI) {
            savedState[KEY_BIAYA_ADMIN] = ""
        }
        if (savedState.get<String?>(KEY_WALLET_TUJUAN) == id) {
            savedState[KEY_WALLET_TUJUAN] = null
        }
    }

    fun setWalletTujuan(id: String) {
        _error.value = null
        savedState[KEY_WALLET_TUJUAN] = id
    }

    fun setCategory(id: String?) {
        _error.value = null
        savedState[KEY_CATEGORY_MANUAL] = true
        savedState[KEY_CATEGORY_ID] = id
    }

    fun setTalangan(enabled: Boolean) {
        _error.value = null
        savedState[KEY_TALANGAN] = enabled
    }

    fun simpan() {
        if (menyimpan.value) return
        val state = uiState.value
        if (!state.bisaSimpan) return
        val walletId = state.walletId ?: return
        val isForeign = CurrencyFormat.isForeign(state.currencyCode)
        val nominalIdr: Long
        val originalAmount: Long?
        val rateSnapshot: Long?
        if (isForeign) {
            val minor = CurrencyFormat.parseDecimalInputToMinor(state.nominalText, state.currencyCode) ?: return
            val rate = state.exchangeRateToIdr.coerceAtLeast(1L)
            nominalIdr = CurrencyFormat.toIdr(minor, state.currencyCode, rate)
            originalAmount = minor
            rateSnapshot = rate
        } else {
            nominalIdr = state.nominalText.toLongOrNull() ?: return
            originalAmount = null
            rateSnapshot = null
        }

        val tanggal = LocalDate.ofEpochDay(state.tanggalEpochDay)
        val jadwal = catatJadwal(
            tanggal = tanggal,
            today = time.today(),
            menit = state.waktuMenit,
            nowMenit = LocalTime.now(time.clock).toSecondOfDay() / 60,
            zone = time.zone(),
        )

        _error.value = null
        savedState[KEY_MENYIMPAN] = true
        viewModelScope.launch {
            runCatching {
                ledger.catat(
                    jenis = state.jenis,
                    nominal = nominalIdr,
                    walletId = walletId,
                    keterangan = state.keterangan.trim(),
                    catatan = state.catatan.trim().ifBlank { null },
                    waktu = jadwal.waktuMillis,
                    tanggalTransaksi = jadwal.tanggalTransaksi,
                    walletTujuanId = state.walletTujuanId.takeIf { state.jenis == Jenis.PINDAH_DOMPET },
                    biayaAdmin = state.biayaAdminText.toLongOrNull() ?: 0L,
                    categoryId = if (state.jenis == Jenis.KELUAR) state.selectedCategoryId else null,
                    talanganState = if (state.jenis == Jenis.KELUAR && state.isTalangan) TalanganState.OPEN else null,
                    originalAmount = originalAmount,
                    rateSnapshot = rateSnapshot,
                )
            }.onSuccess { savedTx ->
                if (state.jenis == Jenis.MASUK) {
                    runCatching { ledger.tryAutoOffsetTalangan(savedTx) }
                }
                unmatchedSourceId.value.takeIf { it.isNotBlank() }?.let { orphanId ->
                    runCatching { ledger.hapus(orphanId) }
                }
                if (walletId == WalletIds.TUNAI && state.jenis == Jenis.KELUAR) {
                    runCatching {
                        reminderRepository.markTercatat(tanggal)
                        if (reminderRepository.pendingDays().isEmpty()) {
                            reminderScheduler.cancelSnoozeAndRepeat()
                            reminderSettingsRepository.setSnoozedUntil(0L)
                            ReminderForegroundService.stop(context)
                        }
                    }
                }
                savedState[KEY_MENYIMPAN] = false
                resetDraft()
                tersimpan.send(Unit)
            }.onFailure { err ->
                savedState[KEY_MENYIMPAN] = false
                _error.value = err.message ?: "Gagal menyimpan transaksi."
            }
        }
    }

    fun buangDraft() {
        _error.value = null
        resetDraft()
    }

    private fun resetDraft() {
        savedState[KEY_NOMINAL] = ""
        savedState[KEY_BIAYA_ADMIN] = ""
        savedState[KEY_JENIS] = Jenis.KELUAR.name
        savedState[KEY_KETERANGAN] = ""
        savedState[KEY_CATATAN] = ""
        savedState[KEY_TANGGAL] = time.today().toEpochDay()
        savedState[KEY_WAKTU_MENIT] = null
        savedState[KEY_WALLET] = null
        savedState[KEY_WALLET_TUJUAN] = null
        savedState[KEY_CATEGORY_ID] = null
        savedState[KEY_CATEGORY_MANUAL] = false
        savedState[KEY_TALANGAN] = false
        savedState[KEY_UNMATCHED_ID] = ""
        savedState[KEY_UNMATCHED_SEEDED] = false
    }

    private fun sanitizeDecimalNominal(raw: String, maxDecimals: Int): String {
        val out = StringBuilder(raw.length)
        var seenSep = false
        var intCount = 0
        var fracCount = 0
        for (ch in raw) {
            when {
                ch.isDigit() -> {
                    if (!seenSep) {
                        if (intCount < MAX_INT_DIGITS) {
                            out.append(ch)
                            intCount++
                        }
                    } else if (fracCount < maxDecimals) {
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

    private companion object {
        const val MAX_DIGITS = 12
        const val MAX_INT_DIGITS = 10
        const val MAX_KETERANGAN_LEN = 64
        const val MAX_CATATAN_LEN = 240
        const val KEY_NOMINAL = "nominal"
        const val KEY_BIAYA_ADMIN = "biayaAdmin"
        const val KEY_JENIS = "jenis"
        const val KEY_KETERANGAN = "keterangan"
        const val KEY_CATATAN = "catatan"
        const val KEY_TANGGAL = "tanggalEpochDay"
        const val KEY_WAKTU_MENIT = "waktuMenit"
        const val KEY_WALLET = "walletId"
        const val KEY_WALLET_TUJUAN = "walletTujuanId"
        const val KEY_CATEGORY_ID = "categoryId"
        const val KEY_CATEGORY_MANUAL = "categoryManual"
        const val KEY_TALANGAN = "isTalangan"
        const val KEY_MENYIMPAN = "menyimpan"
        const val KEY_UNMATCHED_ID = "unmatchedId"
        const val KEY_UNMATCHED_SEEDED = "unmatchedSeeded"
        const val KEY_PREFILL_DAY = "dateEpochDay"
        const val KEY_START_NON_TUNAI = "nonTunai"
        const val KEY_START_JENIS = "initialJenis"
    }
}
