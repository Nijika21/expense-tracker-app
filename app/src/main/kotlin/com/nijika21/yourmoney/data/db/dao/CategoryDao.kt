package com.nijika21.yourmoney.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nijika21.yourmoney.data.db.entity.CategoryEntity
import com.nijika21.yourmoney.data.db.entity.MerchantCategoryRuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {

    @Query("SELECT * FROM category ORDER BY urutan ASC, nama ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM category ORDER BY urutan ASC, nama ASC")
    suspend fun allCategories(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategoryIgnore(entity: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategoriesIgnore(entities: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(entity: CategoryEntity)

    @Query("DELETE FROM category WHERE id = :id")
    suspend fun deleteCategoryById(id: String)

    @Query("DELETE FROM category")
    suspend fun deleteAllCategories()

    @Query("SELECT * FROM merchant_category_rule ORDER BY createdAt DESC")
    fun observeRules(): Flow<List<MerchantCategoryRuleEntity>>

    @Query("SELECT * FROM merchant_category_rule ORDER BY createdAt DESC")
    suspend fun allRules(): List<MerchantCategoryRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRule(rule: MerchantCategoryRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRules(rules: List<MerchantCategoryRuleEntity>)

    @Query("DELETE FROM merchant_category_rule WHERE id = :id")
    suspend fun deleteRuleById(id: String)

    @Query("DELETE FROM merchant_category_rule WHERE categoryId = :categoryId")
    suspend fun deleteRulesByCategory(categoryId: String)

    @Query("DELETE FROM merchant_category_rule")
    suspend fun deleteAllRules()
}
