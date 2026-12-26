package com.example.expensetracking.core.data.repository

import com.example.expensetracking.core.data.toModel
import com.example.expensetracking.core.database.dao.AccountDao
import com.example.expensetracking.core.database.entity.AccountEntity
import com.example.expensetracking.core.domain.repository.AccountInput
import com.example.expensetracking.core.domain.repository.AccountRepository
import com.example.expensetracking.core.model.Account
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.util.UUID
import javax.inject.Inject

internal class OfflineAccountRepository @Inject constructor(
    private val dao: AccountDao,
    private val clock: Clock,
) : AccountRepository {

    override fun observeAccounts(includeArchived: Boolean): Flow<List<Account>> =
        dao.observeAll(includeArchived).map { rows -> rows.map { it.toModel() } }

    override suspend fun save(input: AccountInput): String {
        val now = clock.millis()
        val existing = input.id?.let { dao.getById(it) }
        val entity = AccountEntity(
            id = existing?.id ?: UUID.randomUUID().toString(),
            name = input.name.trim(),
            type = input.type.name,
            emoji = input.emoji.ifBlank { input.type.defaultEmoji },
            lastFourDigits = input.lastFourDigits?.takeIf { it.isNotBlank() },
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
