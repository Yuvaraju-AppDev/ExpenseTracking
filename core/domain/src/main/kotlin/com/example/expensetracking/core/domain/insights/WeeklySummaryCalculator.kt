package com.example.expensetracking.core.domain.insights

import com.example.expensetracking.core.domain.usecase.MonthlySummaryCalculator
import com.example.expensetracking.core.model.Money
import com.example.expensetracking.core.model.Transaction
import com.example.expensetracking.core.model.TransactionKind
import com.example.expensetracking.core.model.WeeklySummary
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

object WeeklySummaryCalculator {

    /** Summary of the last full Monday–Sunday week before [today]. */
    fun lastWeek(transactions: List<Transaction>, today: LocalDate): WeeklySummary {
        val thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val from = thisMonday.minusWeeks(1)
        val to = thisMonday.minusDays(1)
        fun inRange(t: Transaction, start: LocalDate, end: LocalDate) = !t.date.isBefore(start) && !t.date.isAfter(end)

        val week = transactions.filter { inRange(it, from, to) && (it.kind == TransactionKind.EXPENSE || it.isRefund) }
        val previous = transactions.filter {
            inRange(it, from.minusWeeks(1), to.minusWeeks(1)) && (it.kind == TransactionKind.EXPENSE || it.isRefund)
        }
        val top = week.groupBy { it.category.id }
            .map { (_, items) -> items.first().category to MonthlySummaryCalculator.netSpending(items) }
            .maxByOrNull { it.second.minorUnits }
        return WeeklySummary(
            from = from,
            to = to,
            spent = MonthlySummaryCalculator.netSpending(week),
            previousWeekSpent = MonthlySummaryCalculator.netSpending(previous),
            topCategory = top?.first,
            topCategorySpent = top?.second ?: Money.ZERO,
            count = week.count { it.kind == TransactionKind.EXPENSE },
        )
    }
}
