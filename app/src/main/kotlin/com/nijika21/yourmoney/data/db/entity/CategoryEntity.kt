package com.nijika21.yourmoney.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.nijika21.yourmoney.domain.model.Category
import com.nijika21.yourmoney.domain.model.MerchantCategoryRule
import com.nijika21.yourmoney.domain.model.MonthlyBudget

@Entity(tableName = "category")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val nama: String,
    val urutan: Int,
    @ColumnInfo(defaultValue = "0")
    val isBuiltIn: Boolean = false,
)

fun CategoryEntity.toDomain(): Category = Category(
    id = id,
    nama = nama,
    urutan = urutan,
    isBuiltIn = isBuiltIn,
)

fun Category.toEntity(): CategoryEntity = CategoryEntity(
    id = id,
    nama = nama,
    urutan = urutan,
    isBuiltIn = isBuiltIn,
)

@Entity(
    tableName = "merchant_category_rule",
    indices = [Index(value = ["categoryId"])],
)
data class MerchantCategoryRuleEntity(
    @PrimaryKey val id: String,
    val keyword: String,
    val categoryId: String,
    @ColumnInfo(defaultValue = "0")
    val isBuiltIn: Boolean = false,
    val createdAt: Long,
)

fun MerchantCategoryRuleEntity.toDomain(): MerchantCategoryRule = MerchantCategoryRule(
    id = id,
    keyword = keyword,
    categoryId = categoryId,
    isBuiltIn = isBuiltIn,
    createdAt = createdAt,
)

fun MerchantCategoryRule.toEntity(): MerchantCategoryRuleEntity = MerchantCategoryRuleEntity(
    id = id,
    keyword = keyword,
    categoryId = categoryId,
    isBuiltIn = isBuiltIn,
    createdAt = createdAt,
)

@Entity(tableName = "monthly_budget")
data class MonthlyBudgetEntity(
    @PrimaryKey val id: String,
    val categoryId: String? = null,
    val limitAmount: Long,
    val updatedAt: Long,
)

fun MonthlyBudgetEntity.toDomain(): MonthlyBudget = MonthlyBudget(
    id = id,
    categoryId = categoryId,
    limitAmount = limitAmount,
    updatedAt = updatedAt,
)

fun MonthlyBudget.toEntity(): MonthlyBudgetEntity = MonthlyBudgetEntity(
    id = id,
    categoryId = categoryId,
    limitAmount = limitAmount,
    updatedAt = updatedAt,
)
