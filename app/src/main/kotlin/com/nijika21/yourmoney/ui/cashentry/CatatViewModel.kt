package com.nijika21.yourmoney.ui.cashentry

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.data.repository.ReminderRepository
import com.nijika21.yourmoney.data.repository.ReminderSettingsRepository
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.WalletIds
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

data class WalletChoice(val id: String, val nama: String)

/**
 * The (waktu, tanggalTransaksi) couple a Catat save stores (§8.3). Pure — held
 * in this file next to the one place that builds it, so the semantics can be
 * unit-tested without spinning up the ViewModel.
 */
data class CatatJadwal(val waktuMillis: Long, val tanggalTransaksi: Long?)

/**
 * §8.3 save semantics: figures always follow the day the entry was logged.
 *
 * - Past date: `waktu` = **today** (counts in "hari ini", rolls off with
 *   tonight's rollover) and the chosen day is transcribed to
 *   `tanggalTransaksi`, which Home badges `kemarin` / `2 hari yang lalu`.
 * - Future date / today: `waktu` = the chosen date (counts its own day) and
 *   `tanggalTransaksi` stays null.
 *
 * [menit] is minutes since local midnight omitted only when the form was left on
 * "otomatis", in which case [nowMenit] — the live wall-clock reading — is used.
 */
fun catatJadwal(
    tanggal: LocalDate,
    today: LocalDate,
    menit: Int?,
    nowMenit: Int,
    zone: java.time.ZoneId,
): CatatJadwal {
    val m = menit ?: nowMenit
    val minutes = m.coerceIn(0, 1439)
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
    /** Raw digits. The `Rp` and the dots are a visual layer over this. */
    val nominalText: String = "",
    /** Optional admin fee / tax digits (non-cash only). */
    val biayaAdminText: String = "",
    /** Caret position within [nominalText], so a mistyped digit can be picked out. */
    val cursor: Int = 0,
    val jenis: Jenis = Jenis.KELUAR,
    val keterangan: String = "",
    /**
     * The user's own free note — optional, unlike [keterangan]. Present in the
     * Catat form itself (not only the later edit sheet) per the account
     * holder's explicit ask: a hand-logged entry should be able to carry a
     * note from the moment it's written, not only after the fact.
     */
    val catatan: String = "",
    /** `null` epoch day never reaches the UI — always resolved to today by default. */
    val tanggalEpochDay: Long = 0L,
    /** Minutes since local midnight, or `null` for "whatever time it's actually saved". */
    val waktuMenit: Int? = null,
    /**
     * The collapsed "Jam" row's whole display — `"Hari ini, 10:05"` or
     * `"5 Agu 2026, 10:05"`. Replaces the old separate Tanggal/Waktu rows'
     * `tanggalTransaksi`/`waktuDisplay` strings, which nothing else read once
     * the row collapsed to one.
     */
    val jamRingkas: String = "",
    val wallets: List<WalletChoice> = emptyList(),
    val walletId: String? = null,
    /** Only meaningful when [jenis] is `PINDAH_DOMPET` — the other wallet a hand-typed transfer moves money into. */
    val walletTujuanId: String? = null,
    val menyimpan: Boolean = false,
) {
    /**
     * Zero is not a transaction. A transfer additionally needs a destination
     * distinct from the source — otherwise it would move money nowhere, which
     * [Transaction.movesMoneyCoherently] would reject anyway, just later and
     * with no explanation on screen. Keterangan is required (account holder's
     * standing note) — unlike the note field on the detail sheet, this is the
     * only label a hand-logged row ever gets.
     */
    val bisaSimpan: Boolean
        get() = !menyimpan && walletId != null && (nominalText.toLongOrNull() ?: 0L) > 0L &&
            keterangan.isNotBlank() &&
            (jenis != Jenis.PINDAH_DOMPET || (walletTujuanId != null && walletTujuanId != walletId))

    /**
     * Whether leaving the screen would throw away work worth asking about.
     *
     * Content only, deliberately: the three fields the user actually types.
     * Jenis, wallet and the date/time row all open on a sensible default and
     * cost nothing to lose, so toggling Keluar/Masuk on the way past must not
     * put a dialog between the user and the exit. This is not [bisaSimpan] —
     * a half-filled form is exactly the case worth protecting, and that one is
     * false until the form is complete.
     *
     * Opening Catat from Home's unmatched-transfer nudge pre-fills the nominal,
     * so that flow reads as dirty from the start. Accepted: backing out of it
     * does abandon a correction that was genuinely begun.
     */
    val dirty: Boolean
        get() = (nominalText.toLongOrNull() ?: 0L) > 0L ||
            (biayaAdminText.toLongOrNull() ?: 0L) > 0L ||
            keterangan.isNotBlank() ||
            catatan.isNotBlank()
}

/**
 * Screen 02 — the only place a transaction is created by hand.
 *
 * Draft fields live in [SavedStateHandle] rather than `remember`, so rotating the
 * phone or losing the process to a background kill mid-entry does not silently
 * discard a half-typed amount. §6.8 asks for this in the detail sheet; the same
 * reasoning applies with more force here, where there is more to lose.
 */
@HiltViewModel
class CatatViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val ledger: LedgerRepository,
    private val reminderRepository: ReminderRepository,
    private val reminderSettingsRepository: ReminderSettingsRepository,
    private val reminderScheduler: ReminderScheduler,
    private val time: TimeProvider,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val nominal = savedState.getStateFlow(KEY_NOMINAL, "")
    private val biayaAdmin = savedState.getStateFlow(KEY_BIAYA_ADMIN, "")
    private val cursor = savedState.getStateFlow(KEY_CURSOR, 0)
    private val jenis = savedState.getStateFlow(KEY_JENIS, Jenis.KELUAR.name)
    private val keterangan = savedState.getStateFlow(KEY_KETERANGAN, "")
    private val catatan = savedState.getStateFlow(KEY_CATATAN, "")
    // Absent until touched, so an untouched form still back-dates to *today*,
    // not to whatever day the screen happened to first compose on.
    private val tanggalEpochDay = savedState.getStateFlow(KEY_TANGGAL, time.today().toEpochDay())
    // `null` means "whatever time it's actually saved at" (§6 item 10 /
    // handoff open thread #4) — not midnight, and not the moment the screen
    // opened, which would go stale the longer the form sits half-filled.
    private val waktuMenit = savedState.getStateFlow<Int?>(KEY_WAKTU_MENIT, null)
    private val walletId = savedState.getStateFlow<String?>(KEY_WALLET, null)
    private val walletTujuanId = savedState.getStateFlow<String?>(KEY_WALLET_TUJUAN, null)
    private val menyimpan = savedState.getStateFlow(KEY_MENYIMPAN, false)

    /**
     * Non-blank only when this draft was opened from Home's unmatched-transfer
     * nudge — remembered in [SavedStateHandle] like every other field, so the
     * origin survives a rotation mid-fill. Read once in [simpan] to soft-delete
     * the orphaned row it is replacing.
     */
    private val unmatchedSourceId = savedState.getStateFlow(KEY_UNMATCHED_ID, "")

    private val tersimpan = Channel<Unit>(Channel.BUFFERED)

    /** One-shot, so a save navigates exactly once and not again on recomposition. */
    val saved: Flow<Unit> = tersimpan.receiveAsFlow()

    /**
     * Seeds a Pindah draft from the row Home's unmatched-transfer nudge is
     * about to replace — one `savedState[KEY_UNMATCHED_ID]` nav arg is all
     * [NavGraph] passes; everything else (which wallet, which direction, when
     * it happened) is read back from the row itself rather than ferried
     * through the route, since that is exactly what [LedgerRepository.transaksi]
     * already exists to answer.
     *
     * Which field the known wallet fills depends on the row's own [Jenis]: an
     * unmatched KELUAR is the *source* half of the missing transfer, an
     * unmatched MASUK is the *destination* half — getting this backwards would
     * silently reverse the correction. Only [Jenis.MASUK]/[Jenis.KELUAR] rows
     * are ever unmatched (§3.5), so nothing else reaches this branch.
     */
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
            savedState[KEY_WALLET] = WalletIds.BCA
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
        if (unmatchedId != null) {
            viewModelScope.launch {
                val row = ledger.transaksi(unmatchedId) ?: return@launch
                savedState[KEY_JENIS] = Jenis.PINDAH_DOMPET.name
                savedState[KEY_NOMINAL] = row.nominal.toString()
                savedState[KEY_CURSOR] = row.nominal.toString().length
                when (row.jenis) {
                    Jenis.KELUAR -> savedState[KEY_WALLET] = row.walletId
                    Jenis.MASUK -> savedState[KEY_WALLET_TUJUAN] = row.walletId
                    else -> Unit
                }
                // Back-dated to when the money actually moved, not to today —
                // the whole point of correcting an old unmatched row is that it
                // is usually not from today.
                val zoned = Instant.ofEpochMilli(row.waktu).atZone(time.zone())
                savedState[KEY_TANGGAL] = zoned.toLocalDate().toEpochDay()
                savedState[KEY_WAKTU_MENIT] = zoned.toLocalTime().toSecondOfDay() / 60
            }
        }
    }

    private data class Draft(
        val nominal: String,
        val biayaAdmin: String,
        val cursor: Int,
        val jenis: String,
        val keterangan: String,
        val catatan: String,
        val tanggalEpochDay: Long,
        val waktuMenit: Int?,
        val walletId: String?,
        val walletTujuanId: String?,
    )

    private data class AmountFields(val nominal: String, val biayaAdmin: String, val cursor: Int)
    private val amount: Flow<AmountFields> =
        combine(nominal, biayaAdmin, cursor) { text, fee, at ->
            AmountFields(text, fee, at.coerceIn(0, text.length))
        }

    private data class TextFields(val jenis: String, val keterangan: String, val catatan: String)
    private val textFields: Flow<TextFields> =
        combine(jenis, keterangan, catatan) { j, k, c -> TextFields(j, k, c) }

    private val amountAndText: Flow<Pair<AmountFields, TextFields>> =
        combine(amount, textFields) { a, t -> a to t }

    private val draft: Flow<Draft> =
        combine(
            amountAndText,
            tanggalEpochDay,
            waktuMenit,
            walletId,
            walletTujuanId,
        ) { (a, t), tanggal, waktu, wallet, walletTujuan ->
            Draft(
                nominal = a.nominal,
                biayaAdmin = a.biayaAdmin,
                cursor = a.cursor,
                jenis = t.jenis,
                keterangan = t.keterangan,
                catatan = t.catatan,
                tanggalEpochDay = tanggal,
                waktuMenit = waktu,
                walletId = wallet,
                walletTujuanId = walletTujuan,
            )
        }

    val uiState: StateFlow<CatatUiState> = combine(
        ledger.observeWallets(),
        draft,
        menyimpan,
    ) { wallets, form, saving ->
        val tanggal = LocalDate.ofEpochDay(form.tanggalEpochDay)
        val jenis = Jenis.valueOf(form.jenis)
        // "Hari ini" reads better than the date spelled out, and is what the
        // collapsed row shows before it's touched — the underlying epoch day
        // is unchanged either way.
        val jamHari = if (form.tanggalEpochDay == time.today().toEpochDay()) "Hari ini" else formatDate(tanggal)
        // Live wall-clock reading when untouched, not the save-time text the
        // old separate row used — this recomputes on every state emission, so
        // it drifts forward while the form sits open, same as it will read
        // once actually saved.
        val jamMenit = form.waktuMenit ?: (LocalTime.now(time.clock).toSecondOfDay() / 60)
        // Preview of the picker selection only — shows the picked date and clock
        // regardless of past/future. The stored couple is decided in catatJadwal
        // at save time.
        val ringkasMillis = tanggal.atTime(LocalTime.ofSecondOfDay(jamMenit * 60L))
            .atZone(time.zone()).toInstant().toEpochMilli()
        // Package G: only ever fires for today's own upcoming time — never
        // stacked with "Hari ini" (that string is a same-day label already,
        // not dayBadge's off-day one), so there's no double-badging to guard.
        val lagi = waktuLagi(null, ringkasMillis, time.nowMillis(), time.today(), time.zone())
        // Cash is the default because this screen exists for cash. The other
        // wallets are still offered: a missed notification has to be
        // recordable by hand, or the ledger stops reconciling.
        val resolvedWalletId = form.walletId
            ?: wallets.firstOrNull { !it.wallet.terhubung }?.wallet?.id
            ?: wallets.firstOrNull()?.wallet?.id

        CatatUiState(
            nominalText = form.nominal,
            biayaAdminText = form.biayaAdmin,
            cursor = form.cursor,
            jenis = jenis,
            keterangan = form.keterangan,
            catatan = form.catatan,
            tanggalEpochDay = form.tanggalEpochDay,
            waktuMenit = form.waktuMenit,
            jamRingkas = "$jamHari, ${formatClock(ringkasMillis, time.zone())}" + (lagi?.let { " ($it)" } ?: ""),
            wallets = wallets.map { WalletChoice(it.wallet.id, it.wallet.nama) },
            walletId = resolvedWalletId,
            walletTujuanId = form.walletTujuanId,
            menyimpan = saving,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CatatUiState(),
    )

    /**
     * All three edits act at the caret, not at the end of the string. Typing
     * `205000` when you meant `25000` should cost one tap and one backspace, not
     * a full retype — which is what an append-only keypad forced.
     */
    fun insertDigit(digit: Char) {
        val current = nominal.value
        // 12 digits is a hundred billion rupiah. Past that it is a typo, and the
        // cap keeps the display from overflowing its line.
        if (current.length >= MAX_DIGITS) return
        // A leading zero is never meaningful in an amount, and allowing one makes
        // "0" and "" two states that look identical.
        if (cursor.value == 0 && digit == '0') return
        insert(digit.toString())
    }

    fun insertTripleZero() {
        val current = nominal.value
        if (current.isEmpty()) return
        if (current.length + 3 > MAX_DIGITS) return
        insert("000")
    }

    fun backspace() {
        val current = nominal.value
        val at = caret(current)
        if (at == 0) return
        savedState[KEY_NOMINAL] = current.removeRange(at - 1, at)
        savedState[KEY_CURSOR] = at - 1
    }

    /** Where the user tapped. Clamped, because the field's length changes under it. */
    fun setCursor(index: Int) {
        savedState[KEY_CURSOR] = index.coerceIn(0, nominal.value.length)
    }

    /**
     * The native-keyboard path: [raw] is the field's whole value after one
     * edit, not a single keystroke, so the rules [insertDigit] enforces one
     * key at a time (the digit cap, no meaningful leading zero) get re-applied
     * to the full string instead.
     */
    fun setNominal(raw: String) {
        val capped = raw.filter { it.isDigit() }.trimStart('0').take(MAX_DIGITS)
        savedState[KEY_NOMINAL] = capped
        savedState[KEY_CURSOR] = capped.length
    }

    fun setBiayaAdmin(raw: String) {
        savedState[KEY_BIAYA_ADMIN] = raw.filter { it.isDigit() }.trimStart('0').take(MAX_DIGITS)
    }

    private fun insert(digits: String) {
        val current = nominal.value
        val at = caret(current)
        savedState[KEY_NOMINAL] = current.substring(0, at) + digits + current.substring(at)
        savedState[KEY_CURSOR] = at + digits.length
    }

    private fun caret(current: String): Int = cursor.value.coerceIn(0, current.length)

    fun setJenis(value: Jenis) {
        savedState[KEY_JENIS] = value.name
    }

    fun setKeterangan(value: String) {
        savedState[KEY_KETERANGAN] = value
    }

    fun setCatatan(value: String) {
        savedState[KEY_CATATAN] = value
    }

    /** Picking a date never touches [waktuMenit] — back-dating the day and
     * leaving the clock on "otomatis" is the common case, not the exception. */
    fun setTanggal(date: LocalDate) {
        savedState[KEY_TANGGAL] = date.toEpochDay()
    }

    /** `null` resets to "otomatis" — the actual save instant, not midnight. */
    fun setWaktu(menit: Int?) {
        savedState[KEY_WAKTU_MENIT] = menit
    }

    fun setWallet(id: String) {
        savedState[KEY_WALLET] = id
        // A transfer whose source and destination are the same wallet moves
        // no money — clearing rather than leaving it stuck matches picking a
        // new source after a duplicate answer elsewhere: silently keeping an
        // invalid pairing around is worse than asking the destination again.
        if (savedState.get<String?>(KEY_WALLET_TUJUAN) == id) {
            savedState[KEY_WALLET_TUJUAN] = null
        }
    }

    /** Only used when [Jenis.PINDAH_DOMPET] is selected. */
    fun setWalletTujuan(id: String) {
        savedState[KEY_WALLET_TUJUAN] = id
    }

    fun simpan() {
        val state = uiState.value
        if (!state.bisaSimpan) return
        val walletId = state.walletId ?: return
        val amount = state.nominalText.toLongOrNull() ?: return

        val tanggal = LocalDate.ofEpochDay(state.tanggalEpochDay)
        val today = time.today()
        // §8.3 save semantics — counts by log day, real day transcribed. Pure
        // and unit-tested in `CatatJadwal`.
        val jadwal = catatJadwal(
            tanggal = tanggal,
            today = today,
            menit = state.waktuMenit,
            nowMenit = LocalTime.now(time.clock).toSecondOfDay() / 60,
            zone = time.zone(),
        )

        savedState[KEY_MENYIMPAN] = true
        viewModelScope.launch {
            runCatching {
                ledger.catat(
                    jenis = state.jenis,
                    nominal = amount,
                    walletId = walletId,
                    // An empty label is normal — most cash spending has no name
                    // worth typing — and it is stored empty rather than filled
                    // with "Tunai", which only repeated the wallet name back in
                    // the row. The list supplies a title at display time.
                    keterangan = state.keterangan.trim(),
                    // Optional, unlike keterangan — a note is worth writing at
                    // entry time when there's something to say, but most cash
                    // spending has nothing worth adding. Still editable later
                    // from the detail sheet either way.
                    catatan = state.catatan.trim().ifBlank { null },
                    waktu = jadwal.waktuMillis,
                    tanggalTransaksi = jadwal.tanggalTransaksi,
                    walletTujuanId = state.walletTujuanId.takeIf { state.jenis == Jenis.PINDAH_DOMPET },
                    biayaAdmin = state.biayaAdminText.toLongOrNull() ?: 0L,
                )
            }.onSuccess {
                // The row this draft came from now lives inside the Pindah entry
                // just written. Leaving it in place would debit the source
                // wallet a second time and still credit nothing on the other
                // side — soft-deleted rather than left counting twice. Read
                // before resetDraft() clears KEY_UNMATCHED_ID.
                unmatchedSourceId.value.takeIf { it.isNotBlank() }?.let { orphanId ->
                    runCatching { ledger.hapus(orphanId) }
                }
                // Logging a cash expense settles that day's reminder automatically (M4).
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
                resetDraft()
                tersimpan.send(Unit)
            }.also {
                savedState[KEY_MENYIMPAN] = false
            }
        }
    }

    /**
     * "Ya, buang" on the way out of the screen.
     *
     * Has to clear the stored draft, not merely navigate away: the form lives
     * in [SavedStateHandle] and this ViewModel outlives a single visit, so
     * leaving the fields in place would bring the discarded entry straight
     * back on the next open — which is the opposite of what the user just
     * asked for.
     */
    fun buangDraft() = resetDraft()

    /**
     * The backstack entry (and this ViewModel) is reused across separate Catat
     * visits, not recreated — so without this, a fresh visit silently opens on
     * the just-saved draft instead of a blank form (reported: "type 2, get
     * 2000, like the previous entry is still held").
     */
    private fun resetDraft() {
        savedState[KEY_NOMINAL] = ""
        savedState[KEY_BIAYA_ADMIN] = ""
        savedState[KEY_CURSOR] = 0
        savedState[KEY_JENIS] = Jenis.KELUAR.name
        savedState[KEY_KETERANGAN] = ""
        savedState[KEY_CATATAN] = ""
        savedState[KEY_TANGGAL] = time.today().toEpochDay()
        savedState[KEY_WAKTU_MENIT] = null
        savedState[KEY_WALLET] = null
        savedState[KEY_WALLET_TUJUAN] = null
        savedState[KEY_UNMATCHED_ID] = ""
    }

    private companion object {
        const val MAX_DIGITS = 12
        const val KEY_NOMINAL = "nominal"
        const val KEY_BIAYA_ADMIN = "biayaAdmin"
        const val KEY_CURSOR = "cursor"
        const val KEY_JENIS = "jenis"
        const val KEY_KETERANGAN = "keterangan"
        const val KEY_CATATAN = "catatan"
        const val KEY_TANGGAL = "tanggalEpochDay"
        const val KEY_WAKTU_MENIT = "waktuMenit"
        const val KEY_WALLET = "walletId"
        const val KEY_WALLET_TUJUAN = "walletTujuanId"
        const val KEY_MENYIMPAN = "menyimpan"
        /** Matches the nav argument name in `NavGraph.Destination.CATAT` exactly. */
        const val KEY_UNMATCHED_ID = "unmatchedId"
        const val KEY_PREFILL_DAY = "dateEpochDay"
        const val KEY_START_NON_TUNAI = "nonTunai"
        const val KEY_START_JENIS = "initialJenis"
    }
}
