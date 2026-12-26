package com.example.expensetracking.core.data.di

import com.example.expensetracking.core.data.backup.DefaultBackupService
import com.example.expensetracking.core.data.repository.DefaultUserPreferencesRepository
import com.example.expensetracking.core.data.repository.OfflineBillReminderRepository
import com.example.expensetracking.core.data.repository.OfflineBudgetRepository
import com.example.expensetracking.core.data.repository.OfflineDetectedTransactionRepository
import com.example.expensetracking.core.data.repository.OfflineAccountRepository
import com.example.expensetracking.core.data.repository.OfflineCategoryRepository
import com.example.expensetracking.core.data.repository.OfflineTransactionRepository
import com.example.expensetracking.core.domain.repository.AccountRepository
import com.example.expensetracking.core.domain.repository.BackupService
import com.example.expensetracking.core.domain.repository.BillReminderRepository
import com.example.expensetracking.core.domain.repository.BudgetRepository
import com.example.expensetracking.core.domain.repository.CategoryRepository
import com.example.expensetracking.core.domain.repository.DetectedTransactionRepository
import com.example.expensetracking.core.domain.repository.TransactionRepository
import com.example.expensetracking.core.domain.repository.UserPreferencesRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class DataModule {

    @Binds
    @Singleton
    abstract fun transactionRepository(impl: OfflineTransactionRepository): TransactionRepository

    @Binds
    @Singleton
    abstract fun accountRepository(impl: OfflineAccountRepository): AccountRepository

    @Binds
    @Singleton
    abstract fun categoryRepository(impl: OfflineCategoryRepository): CategoryRepository

    @Binds
    @Singleton
    abstract fun userPreferencesRepository(impl: DefaultUserPreferencesRepository): UserPreferencesRepository

    @Binds
    @Singleton
    abstract fun detectedTransactionRepository(impl: OfflineDetectedTransactionRepository): DetectedTransactionRepository

    @Binds
    @Singleton
    abstract fun budgetRepository(impl: OfflineBudgetRepository): BudgetRepository

    @Binds
    @Singleton
    abstract fun billReminderRepository(impl: OfflineBillReminderRepository): BillReminderRepository

    @Binds
    abstract fun backupService(impl: DefaultBackupService): BackupService
}
