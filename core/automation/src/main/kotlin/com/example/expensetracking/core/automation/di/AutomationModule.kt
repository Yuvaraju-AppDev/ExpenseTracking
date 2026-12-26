package com.example.expensetracking.core.automation.di

import com.example.expensetracking.core.automation.SmsImporter
import com.example.expensetracking.core.domain.repository.TransactionScanner
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class AutomationModule {
    @Binds
    abstract fun transactionScanner(impl: SmsImporter): TransactionScanner
}
