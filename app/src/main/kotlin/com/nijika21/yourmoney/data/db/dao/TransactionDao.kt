package com.nijika21.yourmoney.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.nijika21.yourmoney.data.db.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(tx: TransactionEntity)

    @Update
    suspend fun update(tx: TransactionEntity)

    @Query("SELECT * FROM `transaction` WHERE id = :id")
    suspend fun byId(id: String): TransactionEntity?

    @Query(
        """
        SELECT * FROM `transaction`
        WHERE deletedAt IS NULL
        ORDER BY waktu DESC
        LIMIT :limit
        """,
    )
    fun observeRecent(limit: Int): Flow<List<TransactionEntity>>

    @Query("SELECT COUNT(*) FROM `transaction` WHERE deletedAt IS NULL")
    fun observeCount(): Flow<Long>

    /**
     * Counts soft-deleted rows too, deliberately: the seeder uses this to decide
     * whether the ledger has ever been written to, and a deleted row still means
     * it has.
     */
    @Query("SELECT COUNT(*) FROM `transaction`")
    suspend fun count(): Long

    /**
     * Half-open window, `[from, until)` — see `DayWindow`. An inclusive upper
     * bound needs a "23:59:59.999" and then a midnight transaction lands in two
     * days or neither.
     */
    @Query(
        """
        SELECT * FROM `transaction`
        WHERE deletedAt IS NULL AND waktu >= :from AND waktu < :until
        ORDER BY waktu DESC, id ASC
        """,
    )
    fun observeBetween(from: Long, until: Long): Flow<List<TransactionEntity>>

    /**
     * Home's own window (§8.3). Today's rows — the `[from, until)` window,
     * which is where a hand-logged past entry lands because its `waktu` was
     * saved as *today* — plus every MANUAL row dated ahead, so a scheduled
     * future row badges itself down (`besok` → `3 hari lagi`) until its day
     * arrives and it slides into the window on its own. OTOMATIS rows never
     * carry a future `waktu`, so the OR can't drag the whole pipeline in.
     */
    @Query(
        """
        SELECT * FROM `transaction`
        WHERE deletedAt IS NULL
          AND ((waktu >= :from AND waktu < :until) OR (sumber = 'MANUAL' AND waktu >= :until))
        ORDER BY waktu DESC, id ASC
        """,
    )
    fun observeHome(from: Long, until: Long): Flow<List<TransactionEntity>>

    /** Drives the detail sheet, so an edit made inside it is reflected live. */
    @Query("SELECT * FROM `transaction` WHERE id = :id")
    fun observeById(id: String): Flow<TransactionEntity?>

    /**
     * Soft delete (§6.4). Nothing in the ledger is ever physically removed —
     * corrections are a first-class concept and the audit trail is the point.
     */
    @Query("UPDATE `transaction` SET deletedAt = :now WHERE id = :id")
    suspend fun softDelete(id: String, now: Long)

    /** The note is user-owned; a parser re-run must never touch it (§6.8). */
    @Query("UPDATE `transaction` SET catatan = :catatan, editedAt = :now WHERE id = :id")
    suspend fun updateCatatan(id: String, catatan: String?, now: Long)

    /**
     * The edit sheet's write (§8.4): the three user-editable columns travel
     * together, and the [waktu]/[tanggalTransaksi] couple is always complete
     * (§8.3 save semantics), so the DAO never needs a "null = leave alone"
     * reading for either. [catatan] is the full desired text, null meaning
     * "cleared". Nothing the parser owns (`keterangan`, `matchState`,
     * provenance) is touched, and a soft-deleted row is protected.
     */
    @Query(
        """
        UPDATE `transaction`
        SET nominal = :nominal,
            biayaAdmin = :biayaAdmin,
            walletId = :walletId,
            waktu = :waktu,
            tanggalTransaksi = :tanggalTransaksi,
            catatan = :catatan,
            editedAt = :now
        WHERE id = :id AND deletedAt IS NULL
        """,
    )
    suspend fun updateUserEdits(
        id: String,
        nominal: Long,
        biayaAdmin: Long,
        walletId: String,
        waktu: Long,
        tanggalTransaksi: Long?,
        catatan: String?,
        now: Long,
    )

    @Query("SELECT EXISTS(SELECT 1 FROM `transaction` WHERE rawNotificationId = :rawId)")
    suspend fun existsForRaw(rawId: String): Boolean

    /**
     * Live rows around a moment, for the duplicate check (§3.6). Inclusive on
     * both ends here, unlike the half-open day window above: this is a
     * "within N seconds either side" neighbourhood, not a calendar bucket, so a
     * row landing exactly on the boundary is a neighbour rather than a
     * different day's problem.
     */
    @Query(
        """
        SELECT * FROM `transaction`
        WHERE deletedAt IS NULL AND waktu >= :from AND waktu <= :until
        ORDER BY waktu ASC, id ASC
        """,
    )
    suspend fun liveBetween(from: Long, until: Long): List<TransactionEntity>

    /**
     * Rows waiting on a "is this the same transaction twice?" answer (§3.6 as
     * amended). They are still counted in every total while they sit here —
     * being unsure is not a reason to stop showing the user their own money.
     */
    @Query(
        """
        SELECT * FROM `transaction`
        WHERE deletedAt IS NULL AND dupState = 'MUNGKIN'
        ORDER BY waktu DESC, id ASC
        """,
    )
    fun observeDuplicateQuestions(): Flow<List<TransactionEntity>>

    /**
     * Live rows whose **duplicate** question nobody has answered. The repair pass
     * re-runs the rule over these, so a fix to it reaches rows already written
     * under the broken version.
     *
     * Keyed on `dupState` alone since schema 2. It used to test `matchState`,
     * which meant a row merged into a transfer counted as settled for duplicates
     * too — two unrelated verdicts tangled together — while every hand-logged
     * row (`matchState IS NULL` forever) came back on every single cold start.
     */
    @Query(
        """
        SELECT * FROM `transaction`
        WHERE deletedAt IS NULL AND dupState IS NULL
        ORDER BY waktu ASC, id ASC
        """,
    )
    suspend fun unresolved(): List<TransactionEntity>

    /** Transfer candidates still waiting for a counterpart (§3.5). */
    @Query(
        """
        SELECT * FROM `transaction`
        WHERE deletedAt IS NULL AND matchState = 'PENDING'
        ORDER BY waktu ASC, id ASC
        """,
    )
    suspend fun openCandidates(): List<TransactionEntity>

    /**
     * Live rows whose transfer window closed with no counterpart (§3.5). Not a
     * pending decision — the row is already an ordinary MASUK/KELUAR and
     * already counted normally. This is visibility only: surfacing *why* a
     * transaction that once looked like half a transfer ended up alone.
     */
    @Query(
        """
        SELECT * FROM `transaction`
        WHERE deletedAt IS NULL AND matchState = 'UNMATCHED'
        ORDER BY waktu DESC, id ASC
        """,
    )
    fun observeUnmatched(): Flow<List<TransactionEntity>>

    /**
     * Column-scoped writes for the matcher and the deduplicator.
     *
     * These replace full-row `@Update`s built from a list snapshot. That pattern
     * wrote all 17 columns from an object read at some earlier point, so anything
     * another writer changed in between was silently reverted — a row the user
     * had just deleted came back from the dead with `deletedAt = null` and
     * started counting again, and a note typed during a sweep was overwritten
     * with the snapshot's old `catatan`. The note case is exactly what
     * [updateCatatan] exists to prevent; the machine-owned path simply never got
     * the same treatment.
     *
     * Every one of them is also guarded on `deletedAt IS NULL`, which turns "do
     * not touch a deleted row" from a convention into something the database
     * enforces.
     */
    @Query(
        """
        UPDATE `transaction` SET matchState = :state, editedAt = :now
        WHERE id = :id AND deletedAt IS NULL
        """,
    )
    suspend fun setMatchState(id: String, state: String?, now: Long)

    /**
     * The duplicate verdict, and only it. `matchState` is untouched, so a row
     * waiting on this question keeps whatever transfer status it already had.
     * `COALESCE` so an existing group is never re-pointed — see
     * `TransferMatcher.merge`.
     */
    @Query(
        """
        UPDATE `transaction`
        SET dupState = :dupState, groupId = COALESCE(groupId, :groupId), editedAt = :now
        WHERE id = :id AND deletedAt IS NULL
        """,
    )
    suspend fun setDupStateAndGroup(id: String, dupState: String?, groupId: String?, now: Long)

    /** Confirming a duplicate: out of every figure, still on the record (§6.4). */
    @Query(
        """
        UPDATE `transaction`
        SET dupState = :dupState, groupId = COALESCE(groupId, :groupId),
            deletedAt = :now, editedAt = :now
        WHERE id = :id AND deletedAt IS NULL
        """,
    )
    suspend fun markDuplicateDeleted(id: String, dupState: String, groupId: String?, now: Long)

    /** Links a twin to a freshly minted group without disturbing anything else. */
    @Query("UPDATE `transaction` SET groupId = :groupId WHERE id = :id AND groupId IS NULL")
    suspend fun linkToGroupIfUnlinked(id: String, groupId: String)

    /**
     * The two writes of a transfer merge, as one unit.
     *
     * Atomicity is the whole point: [pindah] adds the money to the destination
     * wallet and [absorbed] removes the row that already claimed it. Landing the
     * first without the second is a double-counted income — exactly the bug the
     * matcher exists to prevent — so a partial apply must not be reachable.
     */
    @Transaction
    suspend fun applyMerge(pindah: TransactionEntity, absorbed: TransactionEntity) {
        update(pindah)
        update(absorbed)
    }
}
