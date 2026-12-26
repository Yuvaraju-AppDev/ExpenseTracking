package com.example.expensetracking.core.automation

import com.example.expensetracking.core.domain.repository.BudgetRepository
import com.example.expensetracking.core.domain.repository.CategoryRepository
import com.example.expensetracking.core.domain.repository.TransactionRepository
import com.example.expensetracking.core.domain.repository.UserPreferencesRepository
import com.example.expensetracking.core.domain.usecase.BudgetStatusCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

/** Alerts once at 80% and once at 100% of each category's monthly budget, as soon as it happens. */
@Singleton
class BudgetWatcher @Inject constructor(
    private val budgetRepository: BudgetRepository,
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val notifier: TransactionNotifier,
    private val clock: Clock,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun start(scope: CoroutineScope) {
        val currentMonth = flow {
            while (true) {
                emit(YearMonth.now(clock))
                delay(60 * 60 * 1000L)
            }
        }.distinctUntilChanged()

        scope.launch {
            currentMonth.flatMapLatest { month ->
                combine(
                    budgetRepository.observeBudgets(),
                    categoryRepository.observeCategories(includeArchived = true),
                    transactionRepository.observeTransactions(month.atDay(1), month.atEndOfMonth()),
                    preferencesRepository.preferences,
                ) { budgets, categories, transactions, prefs ->
                    if (!prefs.budgetAlertsEnabled) emptyList()
                    else BudgetStatusCalculator.calculate(budgets, categories, transactions).map { month to it }
                }
            }.collect { statuses ->
                for ((month, status) in statuses) {
                    val level = when {
                        status.fraction >= 1f -> 100
                        status.fraction >= 0.8f -> 80
                        else -> continue
                    }
                    if (preferencesRepository.markAlertSent("budget|${status.category.id}|$month|$level")) {
                        notifier.notifyBudget(status, level)
                    }
                }
            }
        }
    }
}
