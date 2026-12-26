package com.example.expensetracking.core.domain.repository

import com.example.expensetracking.core.model.Account
import com.example.expensetracking.core.model.AccountType
import kotlinx.coroutines.flow.Flow

interface AccountRepository {
    fun observeAccounts(includeArchived: Boolean = false): Flow<List<Account>>

    suspend fun save(input: AccountInput): String

    suspend fun setArchived(id: String, archived: Boolean)
}

data class AccountInput(
    val id: String?,
    val name: String,
    val type: AccountType,
    val emoji: String,
    val lastFourDigits: String?,
)
