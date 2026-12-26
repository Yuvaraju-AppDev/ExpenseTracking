package com.example.expensetracking.core.data.repository

import com.example.expensetracking.core.data.toModel
import com.example.expensetracking.core.database.dao.CategoryDao
import com.example.expensetracking.core.database.entity.CategoryEntity
import com.example.expensetracking.core.domain.repository.CategoryInput
import com.example.expensetracking.core.domain.repository.CategoryRepository
import com.example.expensetracking.core.model.Category
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.util.UUID
import javax.inject.Inject

internal class OfflineCategoryRepository @Inject constructor(
    private val dao: CategoryDao,
    private val clock: Clock,
) : CategoryRepository {

    override fun observeCategories(includeArchived: Boolean): Flow<List<Category>> =
        dao.observeAll(includeArchived).map { rows -> rows.map { it.toModel() } }

    override suspend fun save(input: CategoryInput): String {
        val now = clock.millis()
        val existing = input.id?.let { dao.getById(it) }
        val entity = CategoryEntity(
            id = existing?.id ?: UUID.randomUUID().toString(),
            name = input.name.trim(),
            emoji = input.emoji.ifBlank { "📦" },
            colorArgb = input.colorArgb,
            kind = input.kind.name,
            isArchived = existing?.isArchived ?: false,
            sortOrder = existing?.sortOrder ?: (dao.maxSortOrder() + 1),
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )
        dao.upsert(entity)
        return entity.id
    }

    override suspend fun setArchived(id: String, archived: Boolean) =
        dao.setArchived(id, archived, clock.millis())
}
