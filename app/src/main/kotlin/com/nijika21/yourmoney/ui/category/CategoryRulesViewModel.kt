package com.nijika21.yourmoney.ui.category

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.repository.CategoryRepository
import com.nijika21.yourmoney.domain.model.Category
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MerchantCategoryRuleUi(
    val id: String,
    val keyword: String,
    val categoryId: String,
    val categoryName: String,
)

data class CategoryRulesUiState(
    val categories: List<Category> = emptyList(),
    val rules: List<MerchantCategoryRuleUi> = emptyList(),
)

@HiltViewModel
class CategoryRulesViewModel @Inject constructor(
    private val categoryRepository: CategoryRepository,
) : ViewModel() {

    private val _events = Channel<String>(Channel.BUFFERED)
    val events: Flow<String> = _events.receiveAsFlow()

    val uiState: StateFlow<CategoryRulesUiState> = combine(
        categoryRepository.observeCategories(),
        categoryRepository.observeRules(),
    ) { categories, rules ->
        val categoryNames = categories.associate { it.id to it.nama }
        val userRules = rules
            .filterNot { it.isBuiltIn }
            .map { rule ->
                MerchantCategoryRuleUi(
                    id = rule.id,
                    keyword = rule.keyword,
                    categoryId = rule.categoryId,
                    categoryName = categoryNames[rule.categoryId] ?: "Lainnya",
                )
            }
        CategoryRulesUiState(
            categories = categories,
            rules = userRules,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CategoryRulesUiState(),
    )

    fun addCategory(nama: String): String? {
        val cleaned = nama.trim().take(MAX_CATEGORY_NAME_LEN)
        if (cleaned.isEmpty()) return "Nama kategori wajib diisi."
        val duplicate = uiState.value.categories.any { it.nama.equals(cleaned, ignoreCase = true) }
        if (duplicate) return "Kategori \"$cleaned\" sudah ada."

        viewModelScope.launch {
            runCatching { categoryRepository.addCustomCategory(cleaned) }
                .onSuccess { _events.trySend("Kategori ${it.nama} ditambahkan.") }
                .onFailure { _events.trySend(it.message ?: "Gagal menambahkan kategori.") }
        }
        return null
    }

    fun deleteCategory(id: String) {
        viewModelScope.launch {
            runCatching { categoryRepository.deleteCustomCategory(id) }
                .onSuccess { deleted ->
                    _events.trySend(
                        if (deleted) "Kategori dihapus." else "Kategori bawaan tidak dapat dihapus.",
                    )
                }
                .onFailure { _events.trySend(it.message ?: "Gagal menghapus kategori.") }
        }
    }

    fun addRule(keyword: String, categoryId: String): String? {
        val cleaned = keyword.trim().take(MAX_KEYWORD_LEN)
        if (cleaned.length < MIN_KEYWORD_LEN) return "Kata kunci minimal 2 karakter."
        if (categoryId.isBlank() || uiState.value.categories.none { it.id == categoryId }) {
            return "Pilih kategori terlebih dahulu."
        }
        val duplicate = uiState.value.rules.any { it.keyword.equals(cleaned, ignoreCase = true) }
        if (duplicate) return "Aturan untuk \"$cleaned\" sudah ada."

        viewModelScope.launch {
            runCatching { categoryRepository.addMerchantRule(cleaned, categoryId) }
                .onSuccess { _events.trySend("Aturan \"$cleaned\" disimpan.") }
                .onFailure { _events.trySend(it.message ?: "Gagal menyimpan aturan.") }
        }
        return null
    }

    fun deleteRule(id: String) {
        viewModelScope.launch {
            runCatching { categoryRepository.deleteMerchantRule(id) }
                .onSuccess { _events.trySend("Aturan dihapus.") }
                .onFailure { _events.trySend(it.message ?: "Gagal menghapus aturan.") }
        }
    }

    private companion object {
        const val MAX_CATEGORY_NAME_LEN = 24
        const val MAX_KEYWORD_LEN = 32
        const val MIN_KEYWORD_LEN = 2
    }
}
