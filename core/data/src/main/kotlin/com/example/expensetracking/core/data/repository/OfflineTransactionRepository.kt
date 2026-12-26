package com.example.expensetracking.core.data.repository

import com.example.expensetracking.core.data.toModel
import com.example.expensetracking.core.database.dao.TransactionDao
import com.example.expensetracking.core.database.entity.TransactionEntity
import com.example.expensetracking.core.domain.repository.TransactionInput
import com.example.expensetracking.core.domain.repository.TransactionRepository
import com.example.expensetracking.core.model.Transaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

/**
 * Local-first implementation. A future remote sync (Firebase/Supabase) can sit
 * behind this same interface without touching any UI code.
 */
internal class OfflineTransactionRepository @Inject constructor(
    private val dao: TransactionDao,
    private val clock: Clock,
) : TransactionRepository {

    override fun observeTransactions(from: LocalDate, to: LocalDate): Flow<List<Transaction>> =
        dao.observeBetween(from.toEpochDay(), to.toEpochDay()).map { rows -> rows.map { it.toModel() } }

    override fun observeRecent(limit: Int): Flow<List<Transaction>> =
        dao.observeRecent(limit).map { rows -> rows.map { it.toModel() } }

    override suspend fun getTransaction(id: String): Transaction? = dao.getById(id)?.toModel()

    override suspend fun save(input: TransactionInput): String {
        val now = clock.millis()
        val id = input.id ?: UUID.randomUUID().toString()
        val createdAt = input.id?.let { dao.getCreatedAt(it) } ?: now
        dao.upsert(
            TransactionEntity(
                id = id,
                amountMinor = input.amount.minorUnits,
                kind = input.kind.name,
                accountId = input.accountId,
                categoryId = input.categoryId,
                dateEpochDay = input.date.toEpochDay(),
                note = input.note,
                createdAt = createdAt,
                updatedAt = now,
                toAccountId = input.toAccountId,
                refundOfId = input.refundOfId,
            ),
        )
        return id
    }

    override suspend fun delete(id: String) = dao.softDelete(id, clock.millis())
}
