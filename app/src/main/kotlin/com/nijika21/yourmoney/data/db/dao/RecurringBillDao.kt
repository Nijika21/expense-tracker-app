package com.nijika21.yourmoney.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nijika21.yourmoney.data.db.entity.RecurringBillEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RecurringBillDao {

    @Query("SELECT * FROM recurring_bill ORDER BY aktif DESC, dueDayOfMonth ASC, nama ASC")
    fun observeAll(): Flow<List<RecurringBillEntity>>

    @Query("SELECT * FROM recurring_bill ORDER BY aktif DESC, dueDayOfMonth ASC, nama ASC")
    suspend fun all(): List<RecurringBillEntity>

    @Query("SELECT * FROM recurring_bill WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): RecurringBillEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecurringBillEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<RecurringBillEntity>)

    @Query("UPDATE recurring_bill SET aktif = :aktif WHERE id = :id")
    suspend fun setAktif(id: String, aktif: Boolean)

    @Query("UPDATE recurring_bill SET lastPaidYearMonth = :yearMonth WHERE id = :id")
    suspend fun markPaid(id: String, yearMonth: String?)

    @Query("DELETE FROM recurring_bill WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM recurring_bill")
    suspend fun deleteAll()
}
