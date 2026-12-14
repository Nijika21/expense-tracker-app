package com.nijika21.yourmoney.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.nijika21.yourmoney.data.db.entity.MonthlySummaryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MonthlySummaryDao {

    @Upsert
    suspend fun upsert(entity: MonthlySummaryEntity)

    @Upsert
    suspend fun upsertAll(entities: List<MonthlySummaryEntity>)

    @Query("SELECT * FROM monthly_summary WHERE yearMonth = :yearMonth")
    suspend fun byYearMonth(yearMonth: String): MonthlySummaryEntity?

    @Query("SELECT * FROM monthly_summary WHERE yearMonth = :yearMonth")
    fun observeByYearMonth(yearMonth: String): Flow<MonthlySummaryEntity?>

    @Query("SELECT * FROM monthly_summary ORDER BY yearMonth DESC")
    suspend fun all(): List<MonthlySummaryEntity>

    @Query("DELETE FROM monthly_summary")
    suspend fun deleteAll()
}
