package com.example.expensetracking.core.domain.usecase

import com.example.expensetracking.core.model.Budget
import com.example.expensetracking.core.model.BudgetStatus
import com.example.expensetracking.core.model.Category
import com.example.expensetracking.core.model.Transaction

object BudgetStatusCalculator {
    /** Spending (net of refunds) against each budget, most used first. [transactions] = one month. */
    fun calculate(budgets: List<Budget>, categories: List<Category>, transactions: List<Transaction>): List<BudgetStatus> {
        val byId = categories.associateBy { it.id }
        val spentByCategory = transactions.groupBy { it.category.id }
            .mapValues { (_, items) -> MonthlySummaryCalculator.netSpending(items) }
        return budgets.mapNotNull { budget ->
            val category = byId[budget.categoryId] ?: return@mapNotNull null
            BudgetStatus(category, budget.limit, spentByCategory[budget.categoryId] ?: com.example.expensetracking.core.model.Money.ZERO)
        }.sortedByDescending { it.fraction }
    }
}
