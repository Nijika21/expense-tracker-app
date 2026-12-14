package com.nijika21.yourmoney.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.Sumber
import com.nijika21.yourmoney.domain.model.Transaction
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.ui.cashentry.CatatJadwal
import com.nijika21.yourmoney.ui.cashentry.WalletChoice
import com.nijika21.yourmoney.ui.cashentry.catatJadwal
import com.nijika21.yourmoney.ui.format.displayKeterangan
import com.nijika21.yourmoney.ui.format.formatDateTime
import com.nijika21.yourmoney.ui.format.formatRowAmount
import com.nijika21.yourmoney.ui.format.waktuLagi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.abs
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

/** A candidate opposite-direction transaction from another wallet for manual Pindah Dompet linking. */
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
    val amount: String = "",
    /** Raw rupiah digits for inline nominal editing on manual transactions. */
    val nominalDraft: String = "",
    /** True for manual transactions (both Tunai and Non-Tunai); locked for OTOMATIS. */
    val nominalBisaDiedit: Boolean = false,
    /** Raw rupiah digits for admin fee / tax (non-cash only, both manual and online). */
    val biayaAdminDraft: String = "",
    /** True for any non-cash transaction (manual or automatic), false for Tunai. */
    val biayaBisaDiedit: Boolean = false,
    /** True for plain MASUK/KELUAR rows that can be merged with a partner into PINDAH_DOMPET. */
    val bisaSambungkanPindah: Boolean = false,
    val kandidatPindah: List<LinkCandidateUi> = emptyList(),
    val jenis: Jenis = Jenis.KELUAR,
    /** Display value of the tapped wallet — draft-aware (§8.4). */
    val walletNama: String = "",
    val walletTujuanNama: String? = null,
    /** Display value of the date+time — draft-aware (§8.4). */
    val waktu: String = "",
    val otomatis: Boolean = false,
    val sudahDiubah: Boolean = false,
    /** Manual and not a Pindah: wallet/time pickers are unlocked. */
    val dapatDiubah: Boolean = false,
    val options: List<WalletChoice> = emptyList(),
    /** Draft ≠ the stored snapshot across nominal/catatan/walletId/waktu. */
    val dirty: Boolean = false,
    /** Dirty and valid to commit (nominal must stay > 0 when editable). */
    val bisaSimpan: Boolean = false,
    /** The draft couple the pickers seed from (§8.4). */
    val draftWalletId: String? = null,
    val draftEpochDay: Long = 0,
    val draftMenit: Int = 0,
) {
    val terbuka: Boolean get() = id != null
}

/** Editable drafts travelling together — see the nested `combine`. */
data class Edits(
    val wallet: String? = null,
    val epochDay: Long? = null,
    val menit: Int? = null,
    val catatan: String = "",
    val nominal: String? = null,
    val biayaAdmin: String? = null,
)

/**
 * The stored date a row really counts (§8.3): the transcribed day for a past
 * log, else its own `waktu` day. Shared by the edit sheet's snapshot and the
 * window the picker opens on.
 */
fun tanggalTersimpan(tx: Transaction, zone: java.time.ZoneId): LocalDate =
    tx.tanggalTransaksi?.let { LocalDate.ofEpochDay(it) }
        ?: LocalDate.ofInstant(java.time.Instant.ofEpochMilli(tx.waktu), zone)

/** Minutes-since-midnight the stored `waktu` reads. */
fun menitTersimpan(tx: Transaction, zone: java.time.ZoneId): Int =
    LocalTime.ofInstant(java.time.Instant.ofEpochMilli(tx.waktu), zone).toSecondOfDay() / 60

/** Sentinel draft value: the wheel's "Otomatis" — an explicit *change* that
 * makes the time whatever the clock says at save instant. Never collides with a
 * real minute, so "untouched" (null) and "otomatis" stay distinct. */
const val MENIT_OTOMATIS = -1

/**
 * §8.4 dirty morph: true when the editable drafts no longer equal the stored
 * snapshot. Compares the *committed* note (trimmed, empty→null) so a stray
 * trailing space never looks like an edit, and treats [MENIT_OTOMATIS] as a
 * real change — picking "Otomatis" intentionally moves the time.
 */
fun editsDirty(edits: Edits, tx: Transaction, zone: java.time.ZoneId): Boolean {
    fun cleaned(text: String): String? = text.trim().takeIf { it.isNotEmpty() }
    val hari = edits.epochDay
    val dateChanged =
        hari != null && LocalDate.ofEpochDay(hari) != tanggalTersimpan(tx, zone)
    val menitChanged = edits.menit != null && edits.menit != menitTersimpan(tx, zone)
    val nominalChanged = tx.sumber == Sumber.MANUAL &&
        edits.nominal != null &&
        edits.nominal.toLongOrNull() != tx.nominal
    val effWallet = edits.wallet ?: tx.walletId
    val biayaChanged = effWallet != WalletIds.TUNAI &&
        edits.biayaAdmin != null &&
        (edits.biayaAdmin.toLongOrNull() ?: 0L) != tx.biayaAdmin
    return nominalChanged ||
        biayaChanged ||
        (edits.wallet != null && edits.wallet != tx.walletId) ||
        dateChanged || menitChanged ||
        cleaned(edits.catatan) != tx.catatan
}

/**
 * The transaction detail sheet (§6.8, §14, §8.4).
 *
 * It is not a navigation destination. A sheet keeps the list visible behind the
 * scrim, which is what removes the misattribution risk a full-screen push
 * creates — two Indomaret charges on the same day are indistinguishable once the
 * list is gone.
 *
 * The open row's id and the editable drafts all live in [SavedStateHandle], so a
 * rotation or a background kill mid-typing does not discard either.
 *
 * §8.4 turns the sheet into a small editor for manual rows: catatan, Dompet and
 * Waktu are draftable, and [dirty] is the morph signal — the bottom button is
 * "Hapus Transaksi" while clean and "Simpan Perubahan" while not. The Waktu
 * couple is kept coherent through the same `catatJadwal` semantics Catat uses.
 */
@HiltViewModel
class TransactionSheetViewModel @Inject constructor(
    private val ledger: LedgerRepository,
    private val time: TimeProvider,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val openId = savedState.getStateFlow<String?>(KEY_OPEN_ID, null)
    private val draftWallet = savedState.getStateFlow<String?>(KEY_WALLET, null)
    private val draftEpochDay = savedState.getStateFlow<Long?>(KEY_EPOCH_DAY, null)
    private val draftMenit = savedState.getStateFlow<Int?>(KEY_MENIT, null)
    private val draftNominal = savedState.getStateFlow<String?>(KEY_NOMINAL, null)
    private val draftBiayaAdmin = savedState.getStateFlow<String?>(KEY_BIAYA_ADMIN, null)
    /** Live note draft — collected separately so the field updates instantly. */
    val draft: StateFlow<String> = savedState.getStateFlow(KEY_DRAFT, "")
    private val walletFlow = ledger.observeWallets()
    private val recentFlow = ledger.observeRecent(limit = 60)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val transaction = openId.flatMapLatest { id ->
        if (id == null) flowOf(null) else ledger.observeTransaction(id)
    }

    private val draftAmounts = combine(draftNominal, draftBiayaAdmin) { n, b -> Pair(n, b) }

    val state: StateFlow<TransactionSheetState> = combine(
        combine(transaction, walletFlow, recentFlow) { tx, wallets, recent -> Triple(tx, wallets, recent) },
        combine(draftWallet, draftEpochDay, draftMenit, draft, draftAmounts) { w, d, m, c, (n, b) ->
            Edits(w, d, m, c, n, b)
        },
    ) { (tx, wallets, recent), edits ->
        if (tx == null) return@combine TransactionSheetState()

        val zone = time.zone()
        fun namaOf(walletId: String?) =
            wallets.firstOrNull { it.wallet.id == walletId }?.wallet?.nama

        val options = wallets
            .filterNot { it.wallet.id == tx.walletTujuanId }
            .map { WalletChoice(it.wallet.id, it.wallet.nama) }

        val effWallet = edits.wallet ?: tx.walletId
        val effDate = edits.epochDay?.let { LocalDate.ofEpochDay(it) } ?: tanggalTersimpan(tx, zone)
        val effMenit = when (edits.menit) {
            MENIT_OTOMATIS -> LocalTime.now(time.clock).toSecondOfDay() / 60
            else -> edits.menit ?: menitTersimpan(tx, zone)
        }
        val effNominalText = edits.nominal ?: tx.nominal.toString()
        val effBiayaText = edits.biayaAdmin ?: if (tx.biayaAdmin > 0L) tx.biayaAdmin.toString() else ""
        val nominalBisaDiedit = tx.sumber == Sumber.MANUAL
        val biayaBisaDiedit = effWallet != WalletIds.TUNAI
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
                    val srcNama = namaOf(outTx.walletId) ?: outTx.walletId
                    val dstNama = namaOf(inTx.walletId) ?: inTx.walletId
                    val candWalletNama = namaOf(cand.walletId) ?: cand.walletId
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

        val dirty = editsDirty(edits, tx, zone)
        val nominalValid = !nominalBisaDiedit || (effNominalText.toLongOrNull() ?: 0L) > 0L

        val displayMillis = effDate
            .atTime(LocalTime.ofSecondOfDay(effMenit * 60L))
            .atZone(zone).toInstant().toEpochMilli()
        val lagi = waktuLagi(null, displayMillis, time.nowMillis(), time.today(), zone)

        TransactionSheetState(
            id = tx.id,
            keterangan = displayKeterangan(tx.keterangan, tx.jenis),
            amount = formatRowAmount(tx.jenis, tx.nominal),
            nominalDraft = effNominalText,
            nominalBisaDiedit = nominalBisaDiedit,
            biayaAdminDraft = effBiayaText,
            biayaBisaDiedit = biayaBisaDiedit,
            bisaSambungkanPindah = bisaSambungkanPindah,
            kandidatPindah = kandidatPindah,
            jenis = tx.jenis,
            walletNama = namaOf(effWallet) ?: effWallet,
            walletTujuanNama = namaOf(tx.walletTujuanId),
            waktu = formatDateTime(displayMillis, zone) + (lagi?.let { " ($it)" } ?: ""),
            otomatis = tx.sumber == Sumber.OTOMATIS,
            sudahDiubah = tx.editedAt != null,
            dapatDiubah = tx.sumber == Sumber.MANUAL && tx.jenis != Jenis.PINDAH_DOMPET,
            options = options,
            dirty = dirty,
            bisaSimpan = dirty && nominalValid,
            draftWalletId = effWallet,
            draftEpochDay = effDate.toEpochDay(),
            draftMenit = effMenit,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TransactionSheetState(),
    )

    fun open(id: String) {
        savedState[KEY_OPEN_ID] = id
        viewModelScope.launch {
            val tx = ledger.transaksi(id) ?: return@launch
            val zone = time.zone()
            savedState[KEY_WALLET] = tx.walletId
            savedState[KEY_EPOCH_DAY] = tanggalTersimpan(tx, zone).toEpochDay()
            savedState[KEY_MENIT] = menitTersimpan(tx, zone)
            savedState[KEY_DRAFT] = tx.catatan.orEmpty()
            savedState[KEY_NOMINAL] = tx.nominal.toString()
            savedState[KEY_BIAYA_ADMIN] = if (tx.biayaAdmin > 0L) tx.biayaAdmin.toString() else ""
        }
    }

    fun setNominal(raw: String) {
        val capped = raw.filter { it.isDigit() }.trimStart('0').take(MAX_DIGITS)
        savedState[KEY_NOMINAL] = capped
    }

    fun setBiayaAdmin(raw: String) {
        savedState[KEY_BIAYA_ADMIN] = raw.filter { it.isDigit() }.trimStart('0').take(MAX_DIGITS)
    }

    fun setCatatan(value: String) {
        savedState[KEY_DRAFT] = value
    }

    fun setWalletId(walletId: String) {
        savedState[KEY_WALLET] = walletId
    }

    fun setWaktu(date: LocalDate, menit: Int?) {
        savedState[KEY_EPOCH_DAY] = date.toEpochDay()
        // The wheel's Otomatis (menit == null) is stored as the explicit sentinel,
        // so "untouched" and "otomatis" stay distinguishable for the dirty check.
        savedState[KEY_MENIT] = menit ?: MENIT_OTOMATIS
    }

    /**
     * "Simpan Perubahan" — commits the §8.4 edit as one write. The Waktu couple
     * is re-derived here through [catatJadwal], the same semantics as Catat:
     * a past-dated pick stores today's `waktu` with the day transcribed, a
     * future pick keeps its own day. Then the sheet closes.
     */
    fun simpanPerubahan() {
        val id = openId.value ?: return
        val date = savedState.get<Long>(KEY_EPOCH_DAY)?.let { LocalDate.ofEpochDay(it) }
        val wallet = savedState.get<String>(KEY_WALLET)
        val catatan = savedState.get<String>(KEY_DRAFT).orEmpty()
        val nominal = savedState.get<String>(KEY_NOMINAL)?.toLongOrNull()
        val biayaAdmin = savedState.get<String>(KEY_BIAYA_ADMIN)?.toLongOrNull() ?: 0L
        val menit = savedState.get<Int>(KEY_MENIT)?.takeIf { it != MENIT_OTOMATIS }
        if (date == null || wallet == null) return
        viewModelScope.launch {
            val tx = ledger.transaksi(id) ?: return@launch
            if (tx.sumber == Sumber.MANUAL && (nominal == null || nominal <= 0L)) return@launch
            val jadwal: CatatJadwal = catatJadwal(
                tanggal = date,
                today = time.today(),
                menit = menit,
                nowMenit = LocalTime.now(time.clock).toSecondOfDay() / 60,
                zone = time.zone(),
            )
            ledger.updateUserEdits(
                id = id,
                walletId = wallet,
                waktu = jadwal.waktuMillis,
                tanggalTransaksi = jadwal.tanggalTransaksi,
                catatan = catatan,
                nominal = nominal,
                biayaAdmin = biayaAdmin,
            )
            close()
        }
    }

    /** "Ya, buang" — discards the edits and closes; nothing is written. */
    fun buangPerubahan() = close()

    /**
     * Clean close. Nothing to commit by definition — dirty closing routes through
     * the confirm flow in the sheet, which calls [simpanPerubahan] or
     * [buangPerubahan] instead.
     */
    fun dismiss() = close()

    fun sambungkanPindah(partnerId: String, biayaAdminDigits: String) {
        val id = openId.value ?: return
        val candidate = state.value.kandidatPindah.firstOrNull { it.id == partnerId } ?: return
        val biaya = biayaAdminDigits.filter { it.isDigit() }.toLongOrNull() ?: 0L
        val label = "${candidate.sourceNama} \u2192 ${candidate.destNama}"
        viewModelScope.launch {
            val merged = ledger.gabungkanPindahDompet(
                firstId = id,
                secondId = partnerId,
                biayaAdmin = biaya,
                keterangan = label,
            )
            if (merged) close()
        }
    }

    fun hapus() {
        val id = openId.value ?: return
        close()
        viewModelScope.launch { ledger.hapus(id) }
    }

    private fun close() {
        savedState[KEY_OPEN_ID] = null
        savedState[KEY_DRAFT] = ""
        savedState[KEY_WALLET] = null
        savedState[KEY_EPOCH_DAY] = null
        savedState[KEY_MENIT] = null
        savedState[KEY_NOMINAL] = null
        savedState[KEY_BIAYA_ADMIN] = null
    }

    private companion object {
        const val MAX_DIGITS = 12
        const val KEY_OPEN_ID = "openId"
        const val KEY_DRAFT = "catatanDraft"
        const val KEY_WALLET = "walletDraft"
        const val KEY_EPOCH_DAY = "dateDraft"
        const val KEY_MENIT = "menitDraft"
        const val KEY_NOMINAL = "nominalDraft"
        const val KEY_BIAYA_ADMIN = "biayaAdminDraft"
    }
}