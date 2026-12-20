package com.nijika21.yourmoney.domain.model

object CategoryIds {
    const val MAKAN = "makan"
    const val TRANSPORT = "transport"
    const val TAGIHAN = "tagihan"
    const val BELANJA = "belanja"
    const val LANGGANAN = "langganan"
    const val HIBURAN = "hiburan"
    const val KESEHATAN = "kesehatan"
    const val LAINNYA = "lainnya"
}

data class Category(
    val id: String,
    val nama: String,
    val urutan: Int,
    val isBuiltIn: Boolean,
)

data class MerchantCategoryRule(
    val id: String,
    val keyword: String,
    val categoryId: String,
    val isBuiltIn: Boolean,
    val createdAt: Long,
)

data class MonthlyBudget(
    val id: String,
    val categoryId: String?,
    val limitAmount: Long,
    val updatedAt: Long,
) {
    companion object {
        const val GLOBAL_ID = "GLOBAL"

        fun categoryBudgetId(categoryId: String) = "CAT:$categoryId"
    }
}

object CategoryCatalog {
    val builtInCategories: List<Category> = listOf(
        Category(CategoryIds.MAKAN, "Makan", 0, true),
        Category(CategoryIds.TRANSPORT, "Transport", 1, true),
        Category(CategoryIds.TAGIHAN, "Tagihan", 2, true),
        Category(CategoryIds.BELANJA, "Belanja", 3, true),
        Category(CategoryIds.LANGGANAN, "Langganan", 4, true),
        Category(CategoryIds.HIBURAN, "Hiburan", 5, true),
        Category(CategoryIds.KESEHATAN, "Kesehatan", 6, true),
        Category(CategoryIds.LAINNYA, "Lainnya", 7, true),
    )

    private val byIdMap = builtInCategories.associateBy { it.id }

    fun byId(id: String): Category? = byIdMap[id]
}
