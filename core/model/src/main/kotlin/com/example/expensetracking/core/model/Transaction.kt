package com.example.expensetracking.core.model

import java.time.Instant
import java.time.LocalDate

/**
 * EXPENSE and INCOME change what you spent or received.
 * TRANSFER moves money between your own accounts (credit-card bill, ATM cash, own transfer)
 * and is left out of the spent/received totals, so it is never counted twice.
 */
enum class TransactionKind { EXPENSE, INCOME, TRANSFER }

/** One row of the sheet: Amount, From, Type, Date and For. */
data class Transaction(
    val id: String,
    val amount: Money,
    val kind: TransactionKind,
    val account: Account,
    val category: Category,
    val date: LocalDate,
    /** The "For" column — what this was for. */
    val note: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** Destination account of a [TransactionKind.TRANSFER]. */
    val toAccount: Account? = null,
    /** For a refund: the expense it gives money back for. */
    val refundOfId: String? = null,
) {
    /**
     * Money back for an earlier expense: recorded as income, but against an expense category,
     * so it reduces that category's spending instead of counting as income.
     */
    val isRefund: Boolean get() = kind == TransactionKind.INCOME && category.kind == TransactionKind.EXPENSE
}
