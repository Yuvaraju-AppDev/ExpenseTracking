package com.example.expensetracking.core.database.di

import android.content.Context
import androidx.room.Room
import com.example.expensetracking.core.database.ExpenseDatabase
import com.example.expensetracking.core.database.SeedData
import com.example.expensetracking.core.database.dao.AccountDao
import com.example.expensetracking.core.database.dao.BackupDao
import com.example.expensetracking.core.database.dao.BillReminderDao
import com.example.expensetracking.core.database.dao.BudgetDao
import com.example.expensetracking.core.database.dao.CategoryDao
import com.example.expensetracking.core.database.dao.DetectedTransactionDao
import com.example.expensetracking.core.database.dao.TransactionDao
import com.example.expensetracking.core.security.DatabasePassphraseProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
        passphraseProvider: DatabasePassphraseProvider,
    ): ExpenseDatabase {
        // The whole SQLite file is encrypted with SQLCipher (AES-256). The passphrase
        // itself is protected by the Android Keystore — see DatabasePassphraseProvider.
        System.loadLibrary("sqlcipher")
        val factory = SupportOpenHelperFactory(passphraseProvider.getPassphrase())
        return Room.databaseBuilder(context, ExpenseDatabase::class.java, ExpenseDatabase.NAME)
            .openHelperFactory(factory)
            .addCallback(SeedData.callback)
            .addMigrations(SeedData.MIGRATION_1_2)
            .build()
    }

    @Provides
    fun transactionDao(db: ExpenseDatabase): TransactionDao = db.transactionDao()

    @Provides
    fun accountDao(db: ExpenseDatabase): AccountDao = db.accountDao()

    @Provides
    fun categoryDao(db: ExpenseDatabase): CategoryDao = db.categoryDao()

    @Provides
    fun detectedTransactionDao(db: ExpenseDatabase): DetectedTransactionDao = db.detectedTransactionDao()

    @Provides
    fun budgetDao(db: ExpenseDatabase): BudgetDao = db.budgetDao()

    @Provides
    fun billReminderDao(db: ExpenseDatabase): BillReminderDao = db.billReminderDao()

    @Provides
    fun backupDao(db: ExpenseDatabase): BackupDao = db.backupDao()
}
