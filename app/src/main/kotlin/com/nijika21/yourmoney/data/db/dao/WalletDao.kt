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
    val aktif: Boolean,
    val reportedBalance: Long?,
    val reportedBalanceAt: Long?,
    val currencyCode: String,
    val exchangeRateToIdr: Long,
    val parentWalletId: String?,
    val saldo: Long,
    val nativeSaldo: Long,
    val pernahOtomatis: Boolean,
)

@Dao
interface WalletDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(wallets: List<WalletEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(wallet: WalletEntity)

    @Query("SELECT * FROM wallet ORDER BY CASE WHEN jenis = 'CASH' THEN 1 ELSE 0 END ASC, urutan ASC")
    suspend fun all(): List<WalletEntity>

    @Query("SELECT * FROM wallet WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): WalletEntity?

    @Query("SELECT id FROM wallet")
    suspend fun allIds(): List<String>

    @Query("SELECT MAX(urutan) FROM wallet")
    suspend fun maxUrutan(): Int?

    @Query("SELECT aktif FROM wallet WHERE id = :id LIMIT 1")
    suspend fun isActive(id: String): Boolean?

    @Query("UPDATE wallet SET aktif = :aktif WHERE id = :id")
    suspend fun setAktif(id: String, aktif: Boolean)

    @Query("UPDATE wallet SET nama = :nama, jenis = :jenis, terhubung = :terhubung, packageHint = :packageHint, aktif = :aktif WHERE id = :id")
    suspend fun updateDetails(id: String, nama: String, jenis: String, terhubung: Boolean, packageHint: String?, aktif: Boolean)

    @Query("DELETE FROM wallet WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM wallet")
    suspend fun deleteAll()

    @Query("UPDATE wallet SET saldoAwal = :saldoAwal WHERE id = :id")
    suspend fun updateSaldoAwal(id: String, saldoAwal: Long)

    @Query("UPDATE wallet SET reportedBalance = :balance, reportedBalanceAt = :at WHERE id = :id")
    suspend fun updateReportedBalance(id: String, balance: Long, at: Long)

    @Query("UPDATE wallet SET reportedBalance = NULL, reportedBalanceAt = NULL WHERE id = :id")
    suspend fun clearReportedBalance(id: String)

    @Query("UPDATE wallet SET currencyCode = :currencyCode, exchangeRateToIdr = :exchangeRateToIdr WHERE id = :id")
    suspend fun updateCurrency(id: String, currencyCode: String, exchangeRateToIdr: Long)

    @Query("SELECT * FROM wallet WHERE parentWalletId = :parentWalletId ORDER BY urutan ASC")
    suspend fun childrenOf(parentWalletId: String): List<WalletEntity>

    /** Computes each active wallet's live balance from `saldoAwal` plus non-deleted transactions. */
    @Query(
        """
        SELECT w.id, w.nama, w.jenis, w.terhubung, w.saldoAwal, w.urutan, w.packageHint, w.aktif,
          w.reportedBalance, w.reportedBalanceAt, w.currencyCode, w.exchangeRateToIdr, w.parentWalletId,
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
          w.saldoAwal
          + IFNULL((SELECT SUM(CASE t.jenis
                WHEN 'MASUK' THEN COALESCE(t.originalAmount, t.nominal) - CASE WHEN w.currencyCode = 'IDR' THEN t.biayaAdmin ELSE 0 END
                WHEN 'KOREKSI_NAIK' THEN COALESCE(t.originalAmount, t.nominal) - CASE WHEN w.currencyCode = 'IDR' THEN t.biayaAdmin ELSE 0 END
                ELSE -(COALESCE(t.originalAmount, t.nominal) + CASE WHEN w.currencyCode = 'IDR' THEN t.biayaAdmin ELSE 0 END) END)
              FROM `transaction` t
              WHERE t.walletId = w.id AND t.deletedAt IS NULL), 0)
          + IFNULL((SELECT SUM(COALESCE(t.originalAmount, t.nominal)) FROM `transaction` t
              WHERE t.walletTujuanId = w.id
                AND t.jenis = 'PINDAH_DOMPET' AND t.deletedAt IS NULL), 0)
          AS nativeSaldo,
          EXISTS(
            SELECT 1 FROM `transaction` t
            WHERE (t.walletId = w.id OR (t.walletTujuanId = w.id AND t.jenis = 'PINDAH_DOMPET'))
              AND t.sumber = 'OTOMATIS' AND t.deletedAt IS NULL
          ) AS pernahOtomatis
        FROM wallet w
        WHERE w.aktif = 1
        ORDER BY CASE WHEN w.jenis = 'CASH' THEN 1 ELSE 0 END ASC, w.urutan ASC
        """,
    )
    fun observeWithBalances(): Flow<List<WalletBalanceRow>>

    /** Computes all wallets (including archived ones) for wallet management and historical name lookup. */
    @Query(
        """
        SELECT w.id, w.nama, w.jenis, w.terhubung, w.saldoAwal, w.urutan, w.packageHint, w.aktif,
          w.reportedBalance, w.reportedBalanceAt, w.currencyCode, w.exchangeRateToIdr, w.parentWalletId,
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
          w.saldoAwal
          + IFNULL((SELECT SUM(CASE t.jenis
                WHEN 'MASUK' THEN COALESCE(t.originalAmount, t.nominal) - CASE WHEN w.currencyCode = 'IDR' THEN t.biayaAdmin ELSE 0 END
                WHEN 'KOREKSI_NAIK' THEN COALESCE(t.originalAmount, t.nominal) - CASE WHEN w.currencyCode = 'IDR' THEN t.biayaAdmin ELSE 0 END
                ELSE -(COALESCE(t.originalAmount, t.nominal) + CASE WHEN w.currencyCode = 'IDR' THEN t.biayaAdmin ELSE 0 END) END)
              FROM `transaction` t
              WHERE t.walletId = w.id AND t.deletedAt IS NULL), 0)
          + IFNULL((SELECT SUM(COALESCE(t.originalAmount, t.nominal)) FROM `transaction` t
              WHERE t.walletTujuanId = w.id
                AND t.jenis = 'PINDAH_DOMPET' AND t.deletedAt IS NULL), 0)
          AS nativeSaldo,
          EXISTS(
            SELECT 1 FROM `transaction` t
            WHERE (t.walletId = w.id OR (t.walletTujuanId = w.id AND t.jenis = 'PINDAH_DOMPET'))
              AND t.sumber = 'OTOMATIS' AND t.deletedAt IS NULL
          ) AS pernahOtomatis
        FROM wallet w
        ORDER BY CASE WHEN w.jenis = 'CASH' THEN 1 ELSE 0 END ASC, w.urutan ASC
        """,
    )
    fun observeAllWithBalances(): Flow<List<WalletBalanceRow>>
}
