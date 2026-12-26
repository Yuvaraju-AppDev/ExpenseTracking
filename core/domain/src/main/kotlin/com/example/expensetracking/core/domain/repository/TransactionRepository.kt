package com.example.expensetracking.core.domain.repository

import com.example.expensetracking.core.model.Money
import com.example.expensetracking.core.model.Transaction
import com.example.expensetracking.core.model.TransactionKind
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface TransactionRepository {
    /** Transactions with a date in [from]..[to] (inclusive), newest first. */
    fun observeTransactions(from: LocalDate, to: LocalDate): Flow<List<Transaction>>

    fun observeRecent(limit: Int): Flow<List<Transaction>>

    suspend fun getTransaction(id: String): Transaction?

    /** Inserts when [TransactionInput.id] is null, updates otherwise. Returns the id. */
    suspend fun save(input: TransactionInput): String

    suspend fun delete(id: String)
}

data class TransactionInput(
    val id: String?,
    val amount: Money,
    val kind: TransactionKind,
    val accountId: String,
    val categoryId: String,
    val date: LocalDate,
    val note: String,
    val toAccountId: String? = null,
    val refundOfId: String? = null,
)
