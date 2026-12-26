package com.example.expensetracking.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String,
    val name: String,
    /** [com.example.expensetracking.core.model.AccountType] name. */
    val type: String,
    val emoji: String,
    val lastFourDigits: String?,
    val isArchived: Boolean,
    val sortOrder: Int,
    val createdAt: Long,
    val updatedAt: Long,
)
