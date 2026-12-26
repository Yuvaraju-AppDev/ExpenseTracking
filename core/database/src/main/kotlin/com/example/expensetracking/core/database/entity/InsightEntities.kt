package com.example.expensetracking.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Monthly limit for one expense category. */
@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey val categoryId: String,
    val limitMinor: Long,
    val updatedAt: Long,
)

/** A credit-card statement found in an SMS. */
@Entity(tableName = "bill_reminders", indices = [Index("status"), Index("dueDateEpochDay")])
data class BillReminderEntity(
    /** Fingerprint of the statement SMS. */
    @PrimaryKey val id: String,
    val bankName: String?,
    val cardHint: String?,
    val totalDueMinor: Long,
    val minimumDueMinor: Long?,
    val dueDateEpochDay: Long,
    val sender: String,
    val messageBody: String,
    val receivedAt: Long,
    /** PENDING, PAID or DISMISSED. */
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
)
