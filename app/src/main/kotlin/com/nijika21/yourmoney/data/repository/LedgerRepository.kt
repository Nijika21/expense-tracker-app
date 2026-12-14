package com.nijika21.yourmoney.data.repository

import com.nijika21.yourmoney.data.db.dao.ReconcileDao
import com.nijika21.yourmoney.data.db.dao.TransactionDao
import com.nijika21.yourmoney.data.db.dao.WalletDao
import com.nijika21.yourmoney.data.db.entity.ReconcileEventEntity
import com.nijika21.yourmoney.data.db.entity.toDomain
import com.nijika21.yourmoney.data.db.entity.toEntity
import com.nijika21.yourmoney.domain.matcher.TransferMatcher
import com.nijika21.yourmoney.domain.model.DupState
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.MatchState
import com.nijika21.yourmoney.domain.model.Sumber
import com.nijika21.yourmoney.domain.model.Transaction
import com.nijika21.yourmoney.domain.model.Wallet
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.model.WalletJenis
import com.nijika21.yourmoney.domain.model.WalletWithBalance
import com.nijika21.yourmoney.domain.parser.ParsedTransaction
import com.nijika21.yourmoney.domain.time.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The read and write side of the ledger.
 *
 * Every read is a Room `Flow` (§4) — no in-memory mirror of DB state exists
 * anywhere, and balances come from the SQL aggregate rather than being stored, so
 * a wrong balance is impossible by construction rather than by discipline.
 */
@Singleton
class LedgerRepository @Inject constructor(
    private val walletDao: WalletDao,
    private val transactionDao: TransactionDao,
    private val reconcileDao: ReconcileDao,
    private val time: TimeProvider,
) {

    fun observeWallets(): Flow<List<WalletWithBalance>> =
        walletDao.observeWithBalances().map { rows ->
            rows.map { row ->
                WalletWithBalance(
                    wallet = Wallet(
                        id = row.id,
                        nama = row.nama,
                        jenis = WalletJenis.valueOf(row.jenis),
                        terhubung = row.terhubung,
                        saldoAwal = row.saldoAwal,
                        urutan = row.urutan,
                        packageHint = row.packageHint,
                    ),
                    saldo = row.saldo,
                    pernahOtomatis = row.pernahOtomatis,
                )
            }
        }

    fun observeBetween(from: Long, until: Long): Flow<List<Transaction>> =
        transactionDao.observeBetween(from, until).map { rows -> rows.map { it.toDomain() } }

    /** Home's view of the ledger — today plus future-dated MANUAL rows (§8.3). */
    fun observeHome(from: Long, until: Long): Flow<List<Transaction>> =
        transactionDao.observeHome(from, until).map { rows -> rows.map { it.toDomain() } }

    fun observeRecent(limit: Int = 50): Flow<List<Transaction>> =
        transactionDao.observeRecent(limit).map { rows -> rows.map { it.toDomain() } }

    fun observeTransaction(id: String): Flow<Transaction?> =
        transactionDao.observeById(id).map { it?.toDomain() }

    /**
     * Records a hand-logged transaction — the cash half of the product (screen
     * 02). [sumber] is always MANUAL here; OTOMATIS rows only ever come from a
     * parser in M3.
     */
    suspend fun catat(
        jenis: Jenis,
        nominal: Long,
        walletId: String,
        keterangan: String,
        catatan: String? = null,
        waktu: Long = time.nowMillis(),
        walletTujuanId: String? = null,
        /**
         * The day the money actually moved when that is not the log day (§8.3) —
         * set by Catat for back-dated entries; null everywhere else.
         */
        tanggalTransaksi: Long? = null,
        /** Optional fee/tax for non-cash wallets; always forced to 0 for cash. */
        biayaAdmin: Long = 0L,
    ): Transaction {
        val now = time.nowMillis()
        val effectiveBiaya = if (walletId == WalletIds.TUNAI) 0L else biayaAdmin.coerceAtLeast(0L)
        val transaction = Transaction(
            id = UUID.randomUUID().toString(),
            jenis = jenis,
            nominal = nominal,
            biayaAdmin = effectiveBiaya,
            waktu = waktu,
            walletId = walletId,
            walletTujuanId = walletTujuanId,
            keterangan = keterangan,
            catatan = catatan?.trim()?.takeIf { it.isNotEmpty() },
            sumber = Sumber.MANUAL,
            tanggalTransaksi = tanggalTransaksi,
            createdAt = now,
        )
        require(transaction.movesMoneyCoherently) {
            "$jenis with walletTujuanId=$walletTujuanId would not balance"
        }
        transactionDao.insert(transaction.toEntity())
        return transaction
    }

    /**
     * The parser's write path — the OTOMATIS half of [catat].
     *
     * Kept separate rather than adding parameters to [catat] because the two
     * have opposite contracts. A hand-logged row is whatever the user typed and
     * is never rewritten; an automatic one carries the provenance triple
     * (`parserId`, `parserVersion`, `rawNotificationId`) that makes a re-run over
     * history possible (§3.4), and its `keterangan` is parser-owned and *will* be
     * rewritten by a later parser version. `catatan` is never set here at all —
     * that column belongs to the user, and a re-parse must not touch it (§6.8).
     */
    suspend fun catatOtomatis(
        parsed: ParsedTransaction,
        parserId: String,
        parserVersion: Int,
        rawNotificationId: String,
    ): Transaction {
        val transaction = Transaction(
            id = UUID.randomUUID().toString(),
            jenis = parsed.jenis,
            nominal = parsed.nominal,
            // The notification's own post time, not the moment we parsed it: a
            // backlog swept at app start would otherwise stamp days-old
            // transactions as happening now.
            waktu = parsed.waktu,
            walletId = parsed.walletId,
            walletTujuanId = parsed.walletTujuanId,
            keterangan = parsed.keterangan,
            sumber = Sumber.OTOMATIS,
            parserId = parserId,
            parserVersion = parserVersion,
            rawNotificationId = rawNotificationId,
            matchState = if (parsed.transferCandidate) MatchState.PENDING else null,
            createdAt = time.nowMillis(),
        )
        require(transaction.movesMoneyCoherently) {
            "${parsed.jenis} from parser $parserId would not balance"
        }
        transactionDao.insert(transaction.toEntity())
        return transaction
    }

    /** Live rows around a moment, for the duplicate check (§3.6). */
    suspend fun liveBetween(from: Long, until: Long): List<Transaction> =
        transactionDao.liveBetween(from, until).map { it.toDomain() }

    /** Transfer candidates still waiting for a counterpart (§3.5). */
    suspend fun openCandidates(): List<Transaction> =
        transactionDao.openCandidates().map { it.toDomain() }

    /** Live rows nothing has settled yet, for the duplicate repair pass. */
    suspend fun unresolved(): List<Transaction> =
        transactionDao.unresolved().map { it.toDomain() }

    /** Rows waiting on a duplicate answer (§3.6 as amended). Still fully counted. */
    fun observeDuplicateQuestions(): Flow<List<Transaction>> =
        transactionDao.observeDuplicateQuestions().map { rows -> rows.map { it.toDomain() } }

    /** Rows whose transfer window closed with no counterpart (§3.5). */
    fun observeUnmatched(): Flow<List<Transaction>> =
        transactionDao.observeUnmatched().map { rows -> rows.map { it.toDomain() } }

    suspend fun transaksi(id: String): Transaction? = transactionDao.byId(id)?.toDomain()

    suspend fun sudahAdaUntukRaw(rawNotificationId: String): Boolean =
        transactionDao.existsForRaw(rawNotificationId)

    /**
     * Writes back a row the matcher or the deduplicator changed. Full-row update
     * on purpose — unlike [setCatatan], everything these two touch is
     * machine-owned, so there is no user text to protect from being overwritten.
     */
    suspend fun perbarui(transaction: Transaction) =
        transactionDao.update(transaction.toEntity())

    /**
     * Applies a [Deduplicator]/[TransferMatcher] decision by writing **only** the
     * columns that decision owns.
     *
     * The pure functions still compute the outcome as a whole [Transaction] —
     * that is what makes them testable without a database — but persisting that
     * object wholesale would carry a stale `deletedAt` and a stale `catatan` back
     * to disk with it. Here only the resolution columns travel.
     */
    suspend fun terapkanKeputusan(decided: Transaction, now: Long) {
        when {
            // Confirmed duplicate: collapse it and stop it counting.
            decided.deletedAt != null -> transactionDao.markDuplicateDeleted(
                id = decided.id,
                dupState = (decided.dupState ?: DupState.DUPLIKAT).name,
                groupId = decided.groupId,
                now = now,
            )

            // Flagged or answered. Deliberately does not carry matchState with
            // it: the duplicate question and the transfer question are separate
            // columns since schema 2, and writing both here is what used to
            // erase a row's PENDING status.
            decided.dupState != null -> transactionDao.setDupStateAndGroup(
                id = decided.id,
                dupState = decided.dupState.name,
                groupId = decided.groupId,
                now = now,
            )

            else -> transactionDao.setMatchState(decided.id, decided.matchState?.name, now)
        }
    }

    /** Links a row to a group without touching anything else it owns. */
    suspend fun tautkanKeGrup(id: String, groupId: String) =
        transactionDao.linkToGroupIfUnlinked(id, groupId)

    /** Applies a transfer merge as one unit — see `TransactionDao.applyMerge`. */
    suspend fun terapkanPencocokan(merge: TransferMatcher.Merge) =
        transactionDao.applyMerge(
            pindah = merge.pindah.toEntity(),
            absorbed = merge.absorbed.toEntity(),
        )

    /**
     * User-initiated transfer link: merges an opposite-direction pair (one KELUAR,
     * one MASUK on different wallets) into a single `PINDAH_DOMPET` plus optional
     * [biayaAdmin]. Preserves the OTOMATIS row's provenance when one half came from
     * a notification so a parser sweep never re-creates it.
     */
    suspend fun gabungkanPindahDompet(
        firstId: String,
        secondId: String,
        biayaAdmin: Long,
        keterangan: String,
    ): Boolean {
        if (firstId == secondId) return false
        val first = transactionDao.byId(firstId)?.toDomain() ?: return false
        val second = transactionDao.byId(secondId)?.toDomain() ?: return false
        if (first.isDeleted || second.isDeleted) return false
        if (first.walletId == second.walletId) return false

        val (outTx, inTx) = when {
            first.jenis == Jenis.KELUAR && second.jenis == Jenis.MASUK -> first to second
            first.jenis == Jenis.MASUK && second.jenis == Jenis.KELUAR -> second to first
            else -> return false
        }

        val now = time.nowMillis()
        val groupId = outTx.groupId ?: inTx.groupId ?: UUID.randomUUID().toString()
        val transferNominal = minOf(outTx.nominal, inTx.nominal)
        val effectiveBiaya = if (outTx.walletId == WalletIds.TUNAI) 0L else biayaAdmin.coerceAtLeast(0L)
        val combinedNote = listOfNotNull(outTx.catatan, inTx.catatan)
            .distinct()
            .joinToString(" · ")
            .takeIf { it.isNotBlank() }

        // Keep the automatic notification row as survivor when available so rawNotificationId
        // remains anchored to the merged transfer.
        val survivor = if (inTx.sumber == Sumber.OTOMATIS && outTx.sumber == Sumber.MANUAL) inTx else outTx
        val victim = if (survivor.id == outTx.id) inTx else outTx

        val pindah = survivor.copy(
            jenis = Jenis.PINDAH_DOMPET,
            nominal = transferNominal,
            biayaAdmin = effectiveBiaya,
            walletId = outTx.walletId,
            walletTujuanId = inTx.walletId,
            keterangan = keterangan,
            catatan = combinedNote,
            matchState = MatchState.MATCHED,
            groupId = groupId,
            editedAt = now,
        )
        val absorbed = victim.copy(
            matchState = MatchState.MATCHED,
            groupId = groupId,
            deletedAt = now,
            editedAt = now,
        )
        require(pindah.movesMoneyCoherently) { "merged transfer must have a destination wallet" }
        transactionDao.applyMerge(pindah.toEntity(), absorbed.toEntity())
        return true
    }

    /** Note-only write (§6.8). Deliberately its own query rather than a full row
     * update: a re-parse rewrites `keterangan`, and the note must survive that
     * untouched. Sharing an update path between the two is how notes get wiped.
     *
     * `editedAt` moves only when the trimmed text actually differs, so opening
     * and closing the sheet without typing does not dirty the row.
     */
    suspend fun setCatatan(id: String, catatan: String?) {
        val current = transactionDao.byId(id) ?: return
        val cleaned = catatan?.trim()?.takeIf { it.isNotEmpty() }
        if (cleaned == current.catatan) return
        transactionDao.updateCatatan(id, cleaned, time.nowMillis())
    }

    /**
     * The edit sheet's "Simpan Perubahan" write (§8.4): wallet, the
     * [waktu]/[tanggalTransaksi] couple, and the note commit as one column-scoped
     * update. The couple is always derived fresh by `catatJadwal` before the call,
     * so a past log re-records today's `waktu` with the chosen day transcribed —
     * same semantics as Catat. Skips the write entirely when nothing the user
     * can edit actually changed, so "Simpan Perubahan" on an unchanged row does
     * not stamp `editedAt`.
     */
    suspend fun updateUserEdits(
        id: String,
        walletId: String,
        waktu: Long,
        tanggalTransaksi: Long?,
        catatan: String?,
        nominal: Long? = null,
        biayaAdmin: Long? = null,
    ) {
        val current = transactionDao.byId(id) ?: return
        if (current.deletedAt != null) return
        val cleaned = catatan?.trim()?.takeIf { it.isNotEmpty() }
        val effectiveNominal = if (current.sumber == Sumber.MANUAL.name && nominal != null && nominal > 0L) {
            nominal
        } else {
            current.nominal
        }
        val effectiveWallet = if (current.sumber == Sumber.MANUAL.name) walletId else current.walletId
        val effectiveWaktu = if (current.sumber == Sumber.MANUAL.name) waktu else current.waktu
        val effectiveTanggal = if (current.sumber == Sumber.MANUAL.name) tanggalTransaksi else current.tanggalTransaksi
        val effectiveBiaya = if (effectiveWallet == WalletIds.TUNAI) {
            0L
        } else {
            (biayaAdmin ?: current.biayaAdmin).coerceAtLeast(0L)
        }
        val unchanged = cleaned == current.catatan &&
            effectiveNominal == current.nominal &&
            effectiveBiaya == current.biayaAdmin &&
            effectiveWallet == current.walletId &&
            effectiveWaktu == current.waktu &&
            effectiveTanggal == current.tanggalTransaksi
        if (unchanged) return
        transactionDao.updateUserEdits(
            id = id,
            nominal = effectiveNominal,
            biayaAdmin = effectiveBiaya,
            walletId = effectiveWallet,
            waktu = effectiveWaktu,
            tanggalTransaksi = effectiveTanggal,
            catatan = cleaned,
            now = time.nowMillis(),
        )
    }

    /** Soft delete (§6.4). The row stays for the audit trail and stops moving money. */
    suspend fun hapus(id: String) = transactionDao.softDelete(id, time.nowMillis())

    /**
     * The one wallet field the user edits directly (M5, Dompet-07) — everything
     * else about balance is computed, never stored (§6.3).
     */
    suspend fun setSaldoAwal(walletId: String, saldoAwal: Long) =
        walletDao.updateSaldoAwal(walletId, saldoAwal)

    /**
     * M5's reconcile wizard (06). [saldoPrediksi] is what the app computed for
     * [walletId] at the moment reconciling started — passed in rather than
     * re-read here, so the event records what the *user actually compared
     * against*, not a value that may have moved a beat later.
     *
     * A `reconcile_event` row is written either way, since "checked and it was
     * already right" is worth recording too. A correcting `KOREKSI_NAIK`/
     * `KOREKSI_TURUN` transaction is written only when [saldoAsli] actually
     * differs — same shape [catat] already produces, so `PeriodTotals` keeps it
     * out of the headline Masuk/Keluar figures automatically (§4).
     */
    suspend fun reconcile(walletId: String, saldoPrediksi: Long, saldoAsli: Long): Transaction? {
        val now = time.nowMillis()
        val selisih = saldoAsli - saldoPrediksi
        val koreksi = if (selisih != 0L) {
            catat(
                jenis = if (selisih > 0) Jenis.KOREKSI_NAIK else Jenis.KOREKSI_TURUN,
                nominal = kotlin.math.abs(selisih),
                walletId = walletId,
                keterangan = "Penyesuaian saldo",
                waktu = now,
            )
        } else {
            null
        }
        reconcileDao.insert(
            ReconcileEventEntity(
                id = UUID.randomUUID().toString(),
                walletId = walletId,
                waktu = now,
                saldoPrediksi = saldoPrediksi,
                saldoAsli = saldoAsli,
                selisih = selisih,
                transactionId = koreksi?.id,
            ),
        )
        return koreksi
    }

    /**
     * Puts the user's wallets in place before the ledger has anything in it.
     *
     * Checked on every start rather than in a Room `onCreate` callback, because
     * the database on the phone was created by M1 and would never fire `onCreate`
     * again — an `onCreate`-only seed would leave the existing install with no
     * wallets and no way to get any until M8's setup wizard.
     *
     * The guard is **"no transactions yet"**, not "no wallets yet". Until the
     * first row exists the wallet list is still setup rather than data, so a
     * corrected default set should replace the old one instead of stranding it on
     * the device — which is exactly what happened when GoPay went from two
     * wallets to one. The moment anything is recorded this stops touching
     * anything, and it disappears entirely once M8 owns setup.
     *
     * `saldoAwal` is 0 for all of them. That is not a placeholder: balance is
     * derived (§6.3), so a wrong opening balance would silently misstate every
     * figure afterwards. Reconcile (06) and Dompet (07) are where the real
     * opening numbers get entered, by the one person who knows them.
     */
    suspend fun seedWalletsIfEmpty() {
        if (transactionDao.count() > 0) return

        val existing = walletDao.allIds().toSet()
        val wanted = defaultWallets.map { it.id }.toSet()
        if (existing == wanted) return

        // Nothing references these yet, so replacing the set is safe.
        walletDao.deleteAll()
        walletDao.insertAll(defaultWallets.map { it.toEntity() })
    }

    private companion object {
        /**
         * **One GoPay, not two.** The second account never appears in
         * notifications — only the signed-in one posts them — so a second GoPay
         * wallet would be a balance that capture can never move and reconcile
         * could never explain. If it is ever needed it belongs in Dompet (07) as
         * a hand-managed wallet, entered deliberately.
         */
        val defaultWallets = listOf(
            Wallet(
                id = WalletIds.BCA,
                nama = "BCA",
                jenis = WalletJenis.BANK,
                terhubung = true,
                saldoAwal = 0,
                urutan = 0,
                packageHint = "com.bca",
            ),
            Wallet(
                id = WalletIds.GOPAY,
                nama = "GoPay",
                jenis = WalletJenis.EWALLET,
                terhubung = true,
                saldoAwal = 0,
                urutan = 1,
                packageHint = "com.gojek.gopay",
            ),
            Wallet(
                id = WalletIds.OVO,
                nama = "OVO",
                jenis = WalletJenis.EWALLET,
                terhubung = true,
                saldoAwal = 0,
                urutan = 2,
                packageHint = "ovo.id",
            ),
            Wallet(
                id = WalletIds.SHOPEEPAY,
                nama = "ShopeePay",
                jenis = WalletJenis.EWALLET,
                terhubung = true,
                saldoAwal = 0,
                urutan = 3,
                // The standalone app. `com.shopee.id` is whitelisted too, but a
                // wallet carries one hint and this is the one that owns the money.
                packageHint = "com.shopeepay.id",
            ),
            Wallet(
                id = WalletIds.TUNAI,
                nama = "Tunai",
                jenis = WalletJenis.CASH,
                terhubung = false,
                saldoAwal = 0,
                urutan = 4,
                packageHint = null,
            ),
        )
    }
}
