package com.nijika21.yourmoney.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nijika21.yourmoney.data.db.entity.ReconcileEventEntity

@Dao
interface ReconcileDao {

    @Insert
    suspend fun insert(event: ReconcileEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(events: List<ReconcileEventEntity>)

    @Query("SELECT * FROM reconcile_event ORDER BY waktu ASC")
    suspend fun all(): List<ReconcileEventEntity>

    @Query("DELETE FROM reconcile_event WHERE walletId = :walletId")
    suspend fun deleteByWalletId(walletId: String)

    @Query("DELETE FROM reconcile_event")
    suspend fun deleteAll()
}
