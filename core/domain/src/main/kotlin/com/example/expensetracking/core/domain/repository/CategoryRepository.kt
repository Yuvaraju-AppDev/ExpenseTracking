package com.example.expensetracking.core.domain.repository

import com.example.expensetracking.core.model.Category
import com.example.expensetracking.core.model.TransactionKind
import kotlinx.coroutines.flow.Flow

interface CategoryRepository {
    fun observeCategories(includeArchived: Boolean = false): Flow<List<Category>>

    suspend fun save(input: CategoryInput): String

    suspend fun setArchived(id: String, archived: Boolean)
}

data class CategoryInput(
    val id: String?,
    val name: String,
    val emoji: String,
    val colorArgb: Long,
    val kind: TransactionKind,
)
