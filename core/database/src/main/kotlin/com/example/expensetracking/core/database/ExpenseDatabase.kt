package com.example.expensetracking.core.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.expensetracking.core.database.dao.AccountDao
import com.example.expensetracking.core.database.dao.BackupDao
import com.example.expensetracking.core.database.dao.BillReminderDao
import com.example.expensetracking.core.database.dao.BudgetDao
import com.example.expensetracking.core.database.dao.CategoryDao
import com.example.expensetracking.core.database.dao.DetectedTransactionDao
import com.example.expensetracking.core.database.dao.TransactionDao
import com.example.expensetracking.core.database.entity.AccountEntity
import com.example.expensetracking.core.database.entity.BillReminderEntity
import com.example.expensetracking.core.database.entity.BudgetEntity
import com.example.expensetracking.core.database.entity.CategoryEntity
import com.example.expensetracking.core.database.entity.DetectedTransactionEntity
import com.example.expensetracking.core.database.entity.TransactionEntity

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        DetectedTransactionEntity::class,
        BudgetEntity::class,
        BillReminderEntity::class,
    ],
    version = 4,
    exportSchema = true,
    // v3: detected_transactions table. v4: transfers/refunds columns, budgets, bill reminders.
    // Only additions, which Room migrates by itself; the v4 spec also adds the transfer category.
    autoMigrations = [
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4, spec = SeedData.Migration3To4::class),
    ],
)
abstract class ExpenseDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun detectedTransactionDao(): DetectedTransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun backupDao(): BackupDao
    abstract fun billReminderDao(): BillReminderDao

    companion object {
        const val NAME = "expense_vault.db"
    }
}
