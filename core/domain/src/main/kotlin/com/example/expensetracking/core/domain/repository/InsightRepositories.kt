package com.example.expensetracking.core.domain.repository

import com.example.expensetracking.core.model.BillReminder
import com.example.expensetracking.core.model.Budget
import com.example.expensetracking.core.model.Money
import kotlinx.coroutines.flow.Flow

interface BudgetRepository {
    fun observeBudgets(): Flow<List<Budget>>

    /** [limit] null or zero removes the budget. */
    suspend fun setBudget(categoryId: String, limit: Money?)
}

interface BillReminderRepository {
    /** Bills not yet paid or dismissed, soonest due first. */
    fun observePending(): Flow<List<BillReminder>>

    suspend fun pending(): List<BillReminder>

    /** Ignores a statement already stored. Returns true when it was new. */
    suspend fun addIfNew(bill: BillReminder): Boolean

    suspend fun markPaid(id: String)

    suspend fun dismiss(id: String)
}

/** Encrypted backup and CSV export. Locations are content:// URIs picked by the user. */
interface BackupService {
    suspend fun exportEncrypted(uri: String, password: CharArray): BackupResult

    suspend fun restoreEncrypted(uri: String, password: CharArray): BackupResult

    suspend fun exportCsv(uri: String): BackupResult
}

sealed interface BackupResult {
    data class Success(val transactionCount: Int) : BackupResult
    data object WrongPassword : BackupResult
    data object NotABackup : BackupResult
    data class Failed(val reason: String) : BackupResult
}
