package com.example.expensetracking.core.domain.usecase

import com.example.expensetracking.core.model.AccountTotal
import com.example.expensetracking.core.model.CategoryTotal
import com.example.expensetracking.core.model.Money
import com.example.expensetracking.core.model.MonthlySummary
import com.example.expensetracking.core.model.Transaction
import com.example.expensetracking.core.model.TransactionKind
import com.example.expensetracking.core.model.sum
import com.example.expensetracking.core.model.sumOfMoney
import java.time.YearMonth

/**
 * Pure function that builds the pivot-table style summary. Kept separate so it is trivially testable.
 *
 * Rules:
 * - Transfers (card bill, ATM cash, own accounts) are neither spending nor income.
 * - Refunds reduce the spending of the category they refund instead of counting as income,
 *   but never below zero (a refund this month for last month's purchase can't make "spent" negative).
 */
object MonthlySummaryCalculator {

    fun calculate(month: YearMonth, transactions: List<Transaction>): MonthlySummary {
        val counted = transactions.filter { it.kind != TransactionKind.TRANSFER }
        val spending = counted.filter { it.kind == TransactionKind.EXPENSE || it.isRefund }
        val totalExpense = spending.groupBy { it.category.id }.values.map(::netSpending).sum()
        val totalIncome = counted
            .filter { it.kind == TransactionKind.INCOME && !it.isRefund }
            .sumOfMoney { it.amount }

        val byCategory = spending
            .groupBy { it.category.id }
            .map { (_, items) ->
                val total = netSpending(items)
                CategoryTotal(
                    category = items.first().category,
                    total = total,
                    count = items.size,
                    share = shareOf(total, totalExpense),
                )
            }
            .filter { it.total.isPositive }
            .sortedByDescending { it.total }

        val byAccount = counted
            .groupBy { it.account.id }
            .map { (_, items) ->
                AccountTotal(
                    account = items.first().account,
                    spent = items.filter { it.kind == TransactionKind.EXPENSE }.sumOfMoney { it.amount },
                    received = items.filter { it.kind == TransactionKind.INCOME }.sumOfMoney { it.amount },
                    count = items.size,
                )
            }
            .sortedByDescending { it.spent }

        return MonthlySummary(
            month = month,
            totalExpense = totalExpense,
            totalIncome = totalIncome,
            transactionCount = transactions.size,
            byCategory = byCategory,
            byAccount = byAccount,
        )
    }

    /** Expenses minus refunds, never below zero. */
    fun netSpending(items: List<Transaction>): Money {
        val net = items.filter { it.kind == TransactionKind.EXPENSE }.sumOfMoney { it.amount } -
            items.filter { it.isRefund }.sumOfMoney { it.amount }
        return if (net.isPositive) net else Money.ZERO
    }

    private fun shareOf(part: Money, whole: Money): Float =
        if (!whole.isPositive) 0f else (part.minorUnits.toDouble() / whole.minorUnits.toDouble()).toFloat()
}
