package com.nijika21.yourmoney.data.db.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.nijika21.yourmoney.data.db.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(tx: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<TransactionEntity>)

    @Query("SELECT * FROM `transaction` ORDER BY waktu ASC, id ASC")
    suspend fun all(): List<TransactionEntity>

    @Query("DELETE FROM `transaction`")
    suspend fun deleteAll()

    @Query("SELECT * FROM `transaction` WHERE id = :id")
    suspend fun byId(id: String): TransactionEntity?

    @Query(
        """
        SELECT * FROM `transaction`
        WHERE deletedAt IS NULL
        ORDER BY waktu DESC, id ASC
        LIMIT :limit
        """,
    )
    fun observeRecent(limit: Int): Flow<List<TransactionEntity>>

    /** Counts all rows including soft-deleted ones so the seeder knows if the ledger was ever written. */
    @Query("SELECT COUNT(*) FROM `transaction`")
    suspend fun count(): Long

    @Query("SELECT COUNT(*) FROM `transaction` WHERE walletId = :walletId OR walletTujuanId = :walletId")
    suspend fun countForWallet(walletId: String): Int

    @Query("SELECT * FROM `transaction` WHERE deletedAt IS NULL AND groupId = :groupId ORDER BY waktu ASC")
    suspend fun byGroupId(groupId: String): List<TransactionEntity>

    @Query("SELECT MAX(MAX(createdAt, IFNULL(editedAt, 0), IFNULL(deletedAt, 0))) FROM `transaction` WHERE waktu >= :from AND waktu < :until")
    suspend fun latestMutationBetween(from: Long, until: Long): Long?

    @Query("SELECT COALESCE(SUM(nominal), 0) FROM `transaction` WHERE deletedAt IS NULL AND walletId = 'tunai' AND jenis = 'KELUAR' AND (tanggalTransaksi = :epochDay OR (tanggalTransaksi IS NULL AND waktu >= :from AND waktu < :until))")
    suspend fun cashKeluarOnDate(epochDay: Long, from: Long, until: Long): Long

    /** Half-open `[from, until)` window. */
    @Query(
        """
        SELECT * FROM `transaction`
        WHERE deletedAt IS NULL AND waktu >= :from AND waktu < :until
        ORDER BY waktu DESC, id ASC
        """,
    )
    fun observeBetween(from: Long, until: Long): Flow<List<TransactionEntity>>

    @Query(
        """
        SELECT * FROM `transaction`
        WHERE deletedAt IS NULL AND waktu >= :from AND waktu < :until
        ORDER BY waktu DESC, id ASC
        """,
    )
    suspend fun betweenOnce(from: Long, until: Long): List<TransactionEntity>

    /** Filtered Paging 3 source for multi-day Riwayat with optional wallet, jenis, text search, and sort. */
    @Query(
        """
        SELECT * FROM `transaction`
        WHERE deletedAt IS NULL
          AND waktu >= :from AND waktu < :until
          AND (:walletId IS NULL OR walletId = :walletId OR walletTujuanId = :walletId)
          AND (:jenis IS NULL OR (:jenis = 'KOREKSI' AND jenis IN ('KOREKSI_NAIK', 'KOREKSI_TURUN')) OR jenis = :jenis)
          AND (:query IS NULL OR keterangan LIKE '%' || :query || '%' ESCAPE '\' OR catatan LIKE '%' || :query || '%' ESCAPE '\')
        ORDER BY
          CASE WHEN :sortBy = 'TERBARU'  THEN waktu END DESC,
          CASE WHEN :sortBy = 'TERLAMA'  THEN waktu END ASC,
          CASE WHEN :sortBy = 'TERBESAR' THEN nominal END DESC,
          CASE WHEN :sortBy = 'TERKECIL' THEN nominal END ASC,
          waktu DESC,
          id ASC
        """,
    )
    fun pagingFiltered(
        from: Long,
        until: Long,
        walletId: String?,
        jenis: String?,
        query: String?,
        sortBy: String = "TERBARU",
    ): PagingSource<Int, TransactionEntity>

    /** Today's `[from, until)` rows plus future-dated MANUAL entries. */
    @Query(
        """
        SELECT * FROM `transaction`
        WHERE deletedAt IS NULL
          AND waktu >= :from
          AND (waktu < :until OR sumber = 'MANUAL')
        ORDER BY waktu DESC, id ASC
        """,
    )
    fun observeHome(from: Long, until: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM `transaction` WHERE id = :id")
    fun observeById(id: String): Flow<TransactionEntity?>

    /** Soft-deletes a transaction while preserving audit history. */
    @Query("UPDATE `transaction` SET deletedAt = :now WHERE id = :id")
    suspend fun softDelete(id: String, now: Long)

    /** Column-scoped user edit write; leaves parser-owned columns and deleted rows untouched. */
    @Query(
        """
        UPDATE `transaction`
        SET nominal = :nominal,
            biayaAdmin = :biayaAdmin,
            walletId = :walletId,
            walletTujuanId = :walletTujuanId,
            waktu = :waktu,
            tanggalTransaksi = :tanggalTransaksi,
            keterangan = :keterangan,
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
        walletTujuanId: String?,
        waktu: Long,
        tanggalTransaksi: Long?,
        keterangan: String,
        catatan: String?,
        now: Long,
    )

    @Query("UPDATE `transaction` SET categoryId = :categoryId, editedAt = :now WHERE id = :id")
    suspend fun updateCategory(id: String, categoryId: String?, now: Long)

    @Query("UPDATE `transaction` SET categoryId = NULL WHERE categoryId = :categoryId")
    suspend fun clearCategory(categoryId: String)

    @Query("UPDATE `transaction` SET talanganState = :talanganState, talanganRefId = :talanganRefId, groupId = COALESCE(:groupId, groupId), editedAt = :now WHERE id = :id")
    suspend fun updateTalangan(id: String, talanganState: String?, talanganRefId: String?, groupId: String?, now: Long)

    @Query("SELECT * FROM `transaction` WHERE deletedAt IS NULL AND talanganState = :state ORDER BY waktu DESC")
    fun observeByTalanganState(state: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM `transaction` WHERE deletedAt IS NULL AND talanganState = 'OPEN' AND jenis = 'KELUAR' AND waktu >= :sinceMillis ORDER BY waktu DESC")
    suspend fun openTalanganSince(sinceMillis: Long): List<TransactionEntity>

    @Query("SELECT * FROM `transaction` WHERE deletedAt IS NULL AND jenis = 'MASUK' AND talanganState IS NULL AND waktu >= :sinceMillis ORDER BY waktu DESC LIMIT :limit")
    suspend fun recentUnlinkedMasuk(sinceMillis: Long, limit: Int = 50): List<TransactionEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM `transaction` WHERE rawNotificationId = :rawId)")
    suspend fun existsForRaw(rawId: String): Boolean

    /** Inclusive `[from, until]` neighbourhood query for duplicate/window checks. */
    @Query(
        """
        SELECT * FROM `transaction`
        WHERE deletedAt IS NULL AND waktu >= :from AND waktu <= :until
        ORDER BY waktu ASC, id ASC
        """,
    )
    suspend fun liveBetween(from: Long, until: Long): List<TransactionEntity>

    @Query(
        """
        SELECT * FROM `transaction`
        WHERE deletedAt IS NULL AND dupState = 'MUNGKIN'
        ORDER BY waktu DESC, id ASC
        """,
    )
    fun observeDuplicateQuestions(): Flow<List<TransactionEntity>>

    /** Live rows with unresolved `dupState`, ordered oldest-first for sliding-window dedup. */
    @Query(
        """
        SELECT * FROM `transaction`
        WHERE deletedAt IS NULL AND dupState IS NULL
        ORDER BY waktu ASC, id ASC
        """,
    )
    suspend fun unresolved(): List<TransactionEntity>

    @Query(
        """
        SELECT * FROM `transaction`
        WHERE deletedAt IS NULL AND matchState = 'PENDING'
        ORDER BY waktu ASC, id ASC
        """,
    )
    suspend fun openCandidates(): List<TransactionEntity>

    @Query(
        """
        SELECT * FROM `transaction`
        WHERE deletedAt IS NULL AND matchState = 'UNMATCHED'
        ORDER BY waktu DESC, id ASC
        """,
    )
    fun observeUnmatched(): Flow<List<TransactionEntity>>

    @Query(
        """
        UPDATE `transaction` SET matchState = :state, editedAt = :now
        WHERE id = :id AND deletedAt IS NULL
        """,
    )
    suspend fun setMatchState(id: String, state: String?, now: Long)

    @Query(
        """
        UPDATE `transaction`
        SET dupState = :dupState, groupId = COALESCE(groupId, :groupId), editedAt = :now
        WHERE id = :id AND deletedAt IS NULL
        """,
    )
    suspend fun setDupStateAndGroup(id: String, dupState: String?, groupId: String?, now: Long)

    @Query(
        """
        UPDATE `transaction`
        SET dupState = :dupState, groupId = COALESCE(groupId, :groupId),
            deletedAt = :now, editedAt = :now
        WHERE id = :id AND deletedAt IS NULL
        """,
    )
    suspend fun markDuplicateDeleted(id: String, dupState: String, groupId: String?, now: Long)

    @Query("UPDATE `transaction` SET groupId = :groupId WHERE id = :id AND groupId IS NULL")
    suspend fun linkToGroupIfUnlinked(id: String, groupId: String)

    /** Column-scoped survivor update for transfer merge; fails if row was concurrently deleted. */
    @Query(
        """
        UPDATE `transaction`
        SET jenis = :jenis,
            nominal = :nominal,
            biayaAdmin = :biayaAdmin,
            walletId = :walletId,
            walletTujuanId = :walletTujuanId,
            keterangan = :keterangan,
            catatan = COALESCE(:catatan, catatan),
            matchState = :matchState,
            groupId = COALESCE(groupId, :groupId),
            editedAt = :editedAt
        WHERE id = :id AND deletedAt IS NULL
        """,
    )
    suspend fun updateMergedPindah(
        id: String,
        jenis: String,
        nominal: Long,
        biayaAdmin: Long,
        walletId: String,
        walletTujuanId: String?,
        keterangan: String,
        catatan: String?,
        matchState: String?,
        groupId: String?,
        editedAt: Long?,
    ): Int

    /** Column-scoped victim soft-delete for transfer merge; fails if row was concurrently deleted. */
    @Query(
        """
        UPDATE `transaction`
        SET matchState = :matchState,
            groupId = COALESCE(groupId, :groupId),
            deletedAt = :deletedAt,
            editedAt = :editedAt
        WHERE id = :id AND deletedAt IS NULL
        """,
    )
    suspend fun markMergedAbsorbed(
        id: String,
        matchState: String?,
        groupId: String?,
        deletedAt: Long,
        editedAt: Long?,
    ): Int

    /** Atomically applies both halves of a transfer merge, rolling back if either row was deleted. */
    @Transaction
    suspend fun applyMerge(pindah: TransactionEntity, absorbed: TransactionEntity) {
        val updatedPindah = updateMergedPindah(
            id = pindah.id,
            jenis = pindah.jenis,
            nominal = pindah.nominal,
            biayaAdmin = pindah.biayaAdmin,
            walletId = pindah.walletId,
            walletTujuanId = pindah.walletTujuanId,
            keterangan = pindah.keterangan,
            catatan = pindah.catatan,
            matchState = pindah.matchState,
            groupId = pindah.groupId,
            editedAt = pindah.editedAt,
        )
        val updatedAbsorbed = markMergedAbsorbed(
            id = absorbed.id,
            matchState = absorbed.matchState,
            groupId = absorbed.groupId,
            deletedAt = absorbed.deletedAt ?: System.currentTimeMillis(),
            editedAt = absorbed.editedAt,
        )
        check(updatedPindah == 1 && updatedAbsorbed == 1) {
            "Transfer merge aborted: concurrent delete on ${pindah.id} or ${absorbed.id}"
        }
    }
}
