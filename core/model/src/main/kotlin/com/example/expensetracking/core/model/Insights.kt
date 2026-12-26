package com.example.expensetracking.core.model

import java.time.Instant
import java.time.LocalDate

/** Monthly spending limit for one expense category. */
data class Budget(val categoryId: String, val limit: Money)

data class BudgetStatus(
    val category: Category,
    val limit: Money,
    val spent: Money,
) {
    /** 0.0 = nothing spent, 1.0 = exactly at the limit, above 1.0 = over budget. */
    val fraction: Float get() = if (limit.isZero) 0f else (spent.minorUnits.toDouble() / limit.minorUnits).toFloat()
    val remaining: Money get() = limit - spent
}

/** A payment that has happened on about the same day for several months (rent, EMI, OTT, SIP...). */
data class RecurringPayment(
    /** Stable id built from category + what it was for. */
    val key: String,
    val title: String,
    val category: Category,
    val account: Account,
    val kind: TransactionKind,
    val amount: Money,
    val dayOfMonth: Int,
    val lastDate: LocalDate,
    val nextDueDate: LocalDate,
    val monthsSeen: Int,
    /** Most recent occurrence, used to pre-fill the next one. */
    val lastTransactionId: String,
    /** Already recorded in the month of [nextDueDate]'s cycle. */
    val paidThisCycle: Boolean,
)

/** A credit-card statement found in an SMS: what is due and by when. */
data class BillReminder(
    val id: String,
    val bankName: String?,
    val cardHint: String?,
    val totalDue: Money,
    val minimumDue: Money?,
    val dueDate: LocalDate,
    val sender: String,
    val messageBody: String,
    val receivedAt: Instant,
    val status: BillStatus,
)

enum class BillStatus { PENDING, PAID, DISMISSED }

data class WeeklySummary(
    val from: LocalDate,
    val to: LocalDate,
    val spent: Money,
    val previousWeekSpent: Money,
    val topCategory: Category?,
    val topCategorySpent: Money,
    val count: Int,
)
