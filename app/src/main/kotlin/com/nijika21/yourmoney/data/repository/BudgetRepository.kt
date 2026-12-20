package com.nijika21.yourmoney.data.repository

import com.nijika21.yourmoney.data.db.dao.BudgetDao
import com.nijika21.yourmoney.data.db.entity.MonthlyBudgetEntity
import com.nijika21.yourmoney.data.db.entity.toDomain
import com.nijika21.yourmoney.domain.model.MonthlyBudget
import com.nijika21.yourmoney.domain.time.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Read/write gateway for global and per-category monthly spending budgets. */
@Singleton
class BudgetRepository @Inject constructor(
    private val budgetDao: BudgetDao,
    private val time: TimeProvider,
) {
    fun observeBudgets(): Flow<List<MonthlyBudget>> =
        budgetDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    suspend fun setGlobalBudget(limitAmount: Long) {
        if (limitAmount <= 0L) {
            budgetDao.deleteById(MonthlyBudget.GLOBAL_ID)
        } else {
            budgetDao.upsert(
                MonthlyBudgetEntity(
                    id = MonthlyBudget.GLOBAL_ID,
                    categoryId = null,
                    limitAmount = limitAmount,
                    updatedAt = time.nowMillis(),
                ),
            )
        }
    }

    suspend fun setCategoryBudget(categoryId: String, limitAmount: Long) {
        val id = MonthlyBudget.categoryBudgetId(categoryId)
        if (limitAmount <= 0L) {
            budgetDao.deleteById(id)
        } else {
            budgetDao.upsert(
                MonthlyBudgetEntity(
                    id = id,
                    categoryId = categoryId,
                    limitAmount = limitAmount,
                    updatedAt = time.nowMillis(),
                ),
            )
        }
    }
}
