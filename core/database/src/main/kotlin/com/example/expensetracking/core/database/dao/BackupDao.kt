package com.example.expensetracking.core.database.dao

import androidx.room.Dao
import androidx.room.Transaction
import androidx.room.Upsert
import com.example.expensetracking.core.database.entity.AccountEntity
import com.example.expensetracking.core.database.entity.BudgetEntity
import com.example.expensetracking.core.database.entity.CategoryEntity
import com.example.expensetracking.core.database.entity.TransactionEntity

/** Restores a backup in a single database transaction: all of it or none of it. */
@Dao
abstract class BackupDao {
    @Upsert protected abstract suspend fun upsertAccounts(rows: List<AccountEntity>)
    @Upsert protected abstract suspend fun upsertCategories(rows: List<CategoryEntity>)
    @Upsert protected abstract suspend fun upsertTransactions(rows: List<TransactionEntity>)
    @Upsert protected abstract suspend fun upsertBudgets(rows: List<BudgetEntity>)

    @Transaction
    open suspend fun restore(
        accounts: List<AccountEntity>,
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>,
        budgets: List<BudgetEntity>,
    ) {
        // Parents first, so the transactions' foreign keys are satisfied.
        upsertAccounts(accounts)
        upsertCategories(categories)
        upsertTransactions(transactions)
        upsertBudgets(budgets)
    }
}
