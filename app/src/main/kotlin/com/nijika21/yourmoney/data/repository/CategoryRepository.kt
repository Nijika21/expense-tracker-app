package com.nijika21.yourmoney.data.repository

import com.nijika21.yourmoney.data.db.dao.CategoryDao
import com.nijika21.yourmoney.data.db.dao.TransactionDao
import com.nijika21.yourmoney.data.db.entity.MerchantCategoryRuleEntity
import com.nijika21.yourmoney.data.db.entity.toDomain
import com.nijika21.yourmoney.data.db.entity.toEntity
import com.nijika21.yourmoney.domain.ledger.CategoryAutoTagger
import com.nijika21.yourmoney.domain.model.Category
import com.nijika21.yourmoney.domain.model.CategoryCatalog
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.MerchantCategoryRule
import com.nijika21.yourmoney.domain.time.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Read/write gateway for spending categories and merchant auto-tagging rules. */
@Singleton
class CategoryRepository @Inject constructor(
    private val categoryDao: CategoryDao,
    private val transactionDao: TransactionDao,
    private val time: TimeProvider,
) {
    /** Idempotently inserts built-in categories without touching custom user rows. */
    suspend fun seedBuiltInIfEmpty() {
        categoryDao.insertCategoriesIgnore(CategoryCatalog.builtInCategories.map { it.toEntity() })
    }

    fun observeCategories(): Flow<List<Category>> =
        categoryDao.observeCategories().map { rows -> rows.map { it.toDomain() } }

    fun observeRules(): Flow<List<MerchantCategoryRule>> =
        categoryDao.observeRules().map { rows -> rows.map { it.toDomain() } }

    suspend fun addCustomCategory(nama: String): Category {
        val cleaned = nama.trim().take(MAX_CATEGORY_NAME_LEN)
        require(cleaned.isNotEmpty()) { "Nama kategori tidak boleh kosong." }

        val existing = categoryDao.allCategories()
        require(existing.none { it.nama.equals(cleaned, ignoreCase = true) }) {
            "Kategori \"$cleaned\" sudah ada."
        }

        val nextOrder = (existing.maxOfOrNull { it.urutan } ?: LAST_BUILT_IN_ORDER) + 1
        val category = Category(
            id = "cat_${UUID.randomUUID().toString().take(8)}",
            nama = cleaned,
            urutan = nextOrder,
            isBuiltIn = false,
        )
        categoryDao.upsertCategory(category.toEntity())
        return category
    }

    /** Deletes a custom category, clears it from referencing transactions, and removes its rules. */
    suspend fun deleteCustomCategory(id: String): Boolean {
        val target = categoryDao.allCategories().firstOrNull { it.id == id } ?: return false
        if (target.isBuiltIn) return false

        transactionDao.clearCategory(id)
        categoryDao.deleteRulesByCategory(id)
        categoryDao.deleteCategoryById(id)
        return true
    }

    suspend fun addMerchantRule(keyword: String, categoryId: String): MerchantCategoryRule {
        val cleaned = keyword.trim().take(MAX_KEYWORD_LEN)
        require(cleaned.length >= MIN_KEYWORD_LEN) { "Kata kunci minimal 2 karakter." }

        val categoryExists = categoryDao.allCategories().any { it.id == categoryId } ||
            CategoryCatalog.byId(categoryId) != null
        require(categoryExists) { "Kategori tidak ditemukan." }

        val existingId = categoryDao.allRules()
            .firstOrNull { it.keyword.equals(cleaned, ignoreCase = true) }
            ?.id
        val entity = MerchantCategoryRuleEntity(
            id = existingId ?: UUID.randomUUID().toString(),
            keyword = cleaned,
            categoryId = categoryId,
            isBuiltIn = false,
            createdAt = time.nowMillis(),
        )
        categoryDao.upsertRule(entity)
        return entity.toDomain()
    }

    suspend fun deleteMerchantRule(id: String) {
        categoryDao.deleteRuleById(id)
    }

    suspend fun resolveCategory(
        jenis: Jenis,
        keterangan: String,
        catatan: String? = null,
    ): String? {
        val cats = categoryDao.allCategories()
        val validIds = cats.map { it.id }.toSet().takeIf { it.isNotEmpty() }
        val rules = categoryDao.allRules().map { it.toDomain() }
        return CategoryAutoTagger.resolveCategory(jenis, keterangan, catatan, rules, validIds)
    }

    private companion object {
        const val MAX_CATEGORY_NAME_LEN = 24
        const val MAX_KEYWORD_LEN = 32
        const val MIN_KEYWORD_LEN = 2
        const val LAST_BUILT_IN_ORDER = 7
    }
}
