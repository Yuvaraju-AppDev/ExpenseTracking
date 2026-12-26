package com.example.expensetracking.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val emoji: String,
    val colorArgb: Long,
    /** [com.example.expensetracking.core.model.TransactionKind] name. Added in DB version 2. */
    @ColumnInfo(defaultValue = "EXPENSE") val kind: String,
    val isArchived: Boolean,
    val sortOrder: Int,
    val createdAt: Long,
    val updatedAt: Long,
)
