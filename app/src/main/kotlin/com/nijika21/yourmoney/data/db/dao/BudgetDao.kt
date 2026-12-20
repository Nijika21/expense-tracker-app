package com.nijika21.yourmoney.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nijika21.yourmoney.data.db.entity.MonthlyBudgetEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BudgetDao {

    @Query("SELECT * FROM monthly_budget ORDER BY id ASC")
    fun observeAll(): Flow<List<MonthlyBudgetEntity>>

    @Query("SELECT * FROM monthly_budget ORDER BY id ASC")
    suspend fun all(): List<MonthlyBudgetEntity>

    @Query("SELECT * FROM monthly_budget WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): MonthlyBudgetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MonthlyBudgetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<MonthlyBudgetEntity>)

    @Query("DELETE FROM monthly_budget WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM monthly_budget")
    suspend fun deleteAll()
}
