package com.nijika21.yourmoney.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nijika21.yourmoney.data.db.entity.WalletEntity
import kotlinx.coroutines.flow.Flow

data class WalletBalanceRow(
    val id: String,
    val nama: String,
    val jenis: String,
    val terhubung: Boolean,
    val saldoAwal: Long,
    val urutan: Int,
    val packageHint: String?,
    val saldo: Long,
    val pernahOtomatis: Boolean,
)

@Dao
interface WalletDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(wallets: List<WalletEntity>)

    @Query("SELECT * FROM wallet ORDER BY urutan ASC")
    suspend fun all(): List<WalletEntity>

    @Query("SELECT id FROM wallet")
    suspend fun allIds(): List<String>

    @Query("DELETE FROM wallet")
    suspend fun deleteAll()

    @Query("UPDATE wallet SET saldoAwal = :saldoAwal WHERE id = :id")
    suspend fun updateSaldoAwal(id: String, saldoAwal: Long)

    /** Computes each wallet's live balance from `saldoAwal` plus non-deleted transactions. */
    @Query(
        """
        SELECT w.id, w.nama, w.jenis, w.terhubung, w.saldoAwal, w.urutan, w.packageHint,
          w.saldoAwal
          + IFNULL((SELECT SUM(CASE t.jenis
                WHEN 'MASUK' THEN t.nominal - t.biayaAdmin
                WHEN 'KOREKSI_NAIK' THEN t.nominal - t.biayaAdmin
                ELSE -(t.nominal + t.biayaAdmin) END)
              FROM `transaction` t
              WHERE t.walletId = w.id AND t.deletedAt IS NULL), 0)
          + IFNULL((SELECT SUM(t.nominal) FROM `transaction` t
              WHERE t.walletTujuanId = w.id
                AND t.jenis = 'PINDAH_DOMPET' AND t.deletedAt IS NULL), 0)
          AS saldo,
          EXISTS(
            SELECT 1 FROM `transaction` t
            WHERE (t.walletId = w.id OR (t.walletTujuanId = w.id AND t.jenis = 'PINDAH_DOMPET'))
              AND t.sumber = 'OTOMATIS' AND t.deletedAt IS NULL
          ) AS pernahOtomatis
        FROM wallet w
        ORDER BY w.urutan ASC
        """,
    )
    fun observeWithBalances(): Flow<List<WalletBalanceRow>>
}
