package com.example.expensetracking.core.model

import java.time.YearMonth

/** The app's version of the sheet's pivot table, for one month. */
data class MonthlySummary(
    val month: YearMonth,
    val totalExpense: Money,
    val totalIncome: Money,
    val transactionCount: Int,
    val byCategory: List<CategoryTotal>,
    val byAccount: List<AccountTotal>,
) {
    val net: Money get() = totalIncome - totalExpense
}

data class CategoryTotal(
    val category: Category,
    val total: Money,
    val count: Int,
    /** Share of the month's total expense, 0f..1f. */
    val share: Float,
)

data class AccountTotal(
    val account: Account,
    val spent: Money,
    val received: Money,
    val count: Int,
)
