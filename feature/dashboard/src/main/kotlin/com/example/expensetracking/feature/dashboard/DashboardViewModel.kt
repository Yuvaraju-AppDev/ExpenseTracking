package com.example.expensetracking.feature.dashboard

import androidx.lifecycle.viewModelScope
import com.example.expensetracking.core.domain.insights.RecurringDetector
import com.example.expensetracking.core.domain.repository.BillReminderRepository
import com.example.expensetracking.core.domain.repository.BudgetRepository
import com.example.expensetracking.core.domain.repository.CategoryRepository
import com.example.expensetracking.core.domain.repository.TransactionRepository
import com.example.expensetracking.core.domain.repository.UserPreferencesRepository
import com.example.expensetracking.core.domain.usecase.BudgetStatusCalculator
import com.example.expensetracking.core.domain.usecase.ObserveMonthlySummaryUseCase
import com.example.expensetracking.core.model.BillReminder
import com.example.expensetracking.core.model.BudgetStatus
import com.example.expensetracking.core.model.MonthlySummary
import com.example.expensetracking.core.model.RecurringPayment
import com.example.expensetracking.core.model.Transaction
import com.example.expensetracking.core.ui.mvi.MviViewModel
import com.example.expensetracking.core.ui.mvi.UiEffect
import com.example.expensetracking.core.ui.mvi.UiIntent
import com.example.expensetracking.core.ui.mvi.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

/** Something coming up this month. */
sealed interface UpcomingItem {
    val dueDate: LocalDate

    data class Recurring(val payment: RecurringPayment) : UpcomingItem {
        override val dueDate: LocalDate get() = payment.nextDueDate
    }

    data class Bill(val bill: BillReminder) : UpcomingItem {
        override val dueDate: LocalDate get() = bill.dueDate
    }
}

data class DashboardUiState(
    val month: YearMonth = YearMonth.now(),
    val isLoading: Boolean = true,
    val summary: MonthlySummary? = null,
    /** Latest entries — only shown while looking at the current month. */
    val recent: List<Transaction> = emptyList(),
    val budgets: List<BudgetStatus> = emptyList(),
    /** Recurring payments and card bills due soon (current month only). */
    val upcoming: List<UpcomingItem> = emptyList(),
) : UiState {
    val isCurrentMonth: Boolean get() = month == YearMonth.now()
}

sealed interface DashboardIntent : UiIntent {
    data object PreviousMonth : DashboardIntent
    data object NextMonth : DashboardIntent
}

sealed interface DashboardEffect : UiEffect

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    observeMonthlySummary: ObserveMonthlySummaryUseCase,
    private val transactionRepository: TransactionRepository,
    budgetRepository: BudgetRepository,
    categoryRepository: CategoryRepository,
    private val billRepository: BillReminderRepository,
    private val preferencesRepository: UserPreferencesRepository,
) : MviViewModel<DashboardUiState, DashboardIntent, DashboardEffect>(DashboardUiState()) {

    private val month = MutableStateFlow(YearMonth.now())

    init {
        viewModelScope.launch {
            month.flatMapLatest { selected ->
                val isCurrent = selected == YearMonth.now()
                val recentFlow = if (isCurrent) transactionRepository.observeRecent(RECENT_LIMIT) else flowOf(emptyList())
                val budgetsFlow = combine(
                    budgetRepository.observeBudgets(),
                    categoryRepository.observeCategories(includeArchived = true),
                    transactionRepository.observeTransactions(selected.atDay(1), selected.atEndOfMonth()),
                ) { budgets, categories, transactions -> BudgetStatusCalculator.calculate(budgets, categories, transactions) }
                val upcomingFlow = if (isCurrent) upcoming() else flowOf(emptyList())
                combine(observeMonthlySummary(selected), recentFlow, budgetsFlow, upcomingFlow) { summary, recent, budgets, upcoming ->
                    DashboardUiState(
                        month = selected,
                        isLoading = false,
                        summary = summary,
                        recent = recent,
                        budgets = budgets,
                        upcoming = upcoming,
                    )
                }
            }.collect { newState -> setState { newState } }
        }
    }

    private fun upcoming(): Flow<List<UpcomingItem>> {
        val today = LocalDate.now()
        return combine(
            transactionRepository.observeTransactions(today.minusMonths(6).withDayOfMonth(1), today),
            billRepository.observePending(),
            preferencesRepository.preferences,
        ) { history, bills, prefs ->
            val recurring = RecurringDetector.detect(history, today, prefs.hiddenRecurringKeys)
                .filter { !it.paidThisCycle && !it.nextDueDate.isAfter(today.plusDays(UPCOMING_DAYS)) }
                .map { UpcomingItem.Recurring(it) }
            (recurring + bills.map { UpcomingItem.Bill(it) }).sortedBy { it.dueDate }
        }
    }

    override fun onIntent(intent: DashboardIntent) {
        when (intent) {
            DashboardIntent.PreviousMonth -> changeMonth(month.value.minusMonths(1))
            DashboardIntent.NextMonth -> {
                val next = month.value.plusMonths(1)
                if (!next.isAfter(YearMonth.now())) changeMonth(next)
            }
        }
    }

    private fun changeMonth(newMonth: YearMonth) {
        setState { copy(month = newMonth, isLoading = true) }
        month.value = newMonth
    }

    private companion object {
        const val RECENT_LIMIT = 5
        const val UPCOMING_DAYS = 10L
    }
}
