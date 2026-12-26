package com.example.expensetracking.feature.transactions.list

import androidx.lifecycle.viewModelScope
import com.example.expensetracking.core.domain.repository.AccountRepository
import com.example.expensetracking.core.domain.repository.CategoryRepository
import com.example.expensetracking.core.domain.repository.TransactionRepository
import com.example.expensetracking.core.model.Account
import com.example.expensetracking.core.model.Category
import com.example.expensetracking.core.model.Money
import com.example.expensetracking.core.model.Transaction
import com.example.expensetracking.core.model.TransactionKind
import com.example.expensetracking.core.domain.usecase.MonthlySummaryCalculator
import com.example.expensetracking.core.model.sumOfMoney
import com.example.expensetracking.core.ui.mvi.MviViewModel
import com.example.expensetracking.core.ui.mvi.UiEffect
import com.example.expensetracking.core.ui.mvi.UiIntent
import com.example.expensetracking.core.ui.mvi.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

data class TransactionFilters(
    val query: String = "",
    val kind: TransactionKind? = null,
    val accountId: String? = null,
    val categoryId: String? = null,
) {
    val isActive: Boolean get() = query.isNotBlank() || kind != null || accountId != null || categoryId != null
}

data class DayGroup(
    val date: LocalDate,
    val transactions: List<Transaction>,
    val spent: Money,
)

data class TransactionsUiState(
    val month: YearMonth = YearMonth.now(),
    val filters: TransactionFilters = TransactionFilters(),
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val days: List<DayGroup> = emptyList(),
    val totalSpent: Money = Money.ZERO,
    val totalReceived: Money = Money.ZERO,
    val resultCount: Int = 0,
    val isLoading: Boolean = true,
) : UiState

sealed interface TransactionsIntent : UiIntent {
    data object PreviousMonth : TransactionsIntent
    data object NextMonth : TransactionsIntent
    data class QueryChanged(val query: String) : TransactionsIntent
    data class KindFilterChanged(val kind: TransactionKind?) : TransactionsIntent
    data class AccountFilterToggled(val accountId: String) : TransactionsIntent
    data class CategoryFilterToggled(val categoryId: String) : TransactionsIntent
    data object ClearFilters : TransactionsIntent
}

sealed interface TransactionsEffect : UiEffect

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TransactionsViewModel @Inject constructor(
    transactionRepository: TransactionRepository,
    accountRepository: AccountRepository,
    categoryRepository: CategoryRepository,
) : MviViewModel<TransactionsUiState, TransactionsIntent, TransactionsEffect>(TransactionsUiState()) {

    private val month = MutableStateFlow(YearMonth.now())
    private val filters = MutableStateFlow(TransactionFilters())

    init {
        viewModelScope.launch {
            val monthTransactions = month.flatMapLatest { m ->
                transactionRepository.observeTransactions(m.atDay(1), m.atEndOfMonth())
            }
            combine(
                month,
                monthTransactions,
                filters,
                accountRepository.observeAccounts(includeArchived = false),
                categoryRepository.observeCategories(includeArchived = false)
                    .map { list -> list.filter { it.kind != TransactionKind.TRANSFER } },
            ) { m, all, f, accounts, categories ->
                val filtered = all.filter { it.matches(f) }
                TransactionsUiState(
                    month = m,
                    filters = f,
                    accounts = accounts,
                    categories = categories,
                    days = filtered.groupBy { it.date }.map { (date, items) ->
                        DayGroup(
                            date = date,
                            transactions = items,
                            spent = MonthlySummaryCalculator.netSpending(items),
                        )
                    },
                    // Same rules as the overview: transfers don't count, refunds reduce spending.
                    totalSpent = MonthlySummaryCalculator.netSpending(filtered),
                    totalReceived = filtered.filter { it.kind == TransactionKind.INCOME && !it.isRefund }.sumOfMoney { it.amount },
                    resultCount = filtered.size,
                    isLoading = false,
                )
            }.collect { newState -> setState { newState } }
        }
    }

    override fun onIntent(intent: TransactionsIntent) {
        when (intent) {
            TransactionsIntent.PreviousMonth -> month.update { it.minusMonths(1) }
            TransactionsIntent.NextMonth -> month.update { current ->
                current.plusMonths(1).takeUnless { it.isAfter(YearMonth.now()) } ?: current
            }
            is TransactionsIntent.QueryChanged -> filters.update { it.copy(query = intent.query) }
            is TransactionsIntent.KindFilterChanged -> filters.update { it.copy(kind = intent.kind) }
            is TransactionsIntent.AccountFilterToggled -> filters.update {
                it.copy(accountId = intent.accountId.takeUnless { id -> id == it.accountId })
            }
            is TransactionsIntent.CategoryFilterToggled -> filters.update {
                it.copy(categoryId = intent.categoryId.takeUnless { id -> id == it.categoryId })
            }
            TransactionsIntent.ClearFilters -> filters.value = TransactionFilters()
        }
    }
}

private fun Transaction.matches(f: TransactionFilters): Boolean {
    if (f.kind != null && kind != f.kind) return false
    if (f.accountId != null && account.id != f.accountId) return false
    if (f.categoryId != null && category.id != f.categoryId) return false
    val q = f.query.trim()
    if (q.isNotEmpty()) {
        val haystack = listOfNotNull(note, category.name, account.name, toAccount?.name, amount.toEditableString())
        if (haystack.none { it.contains(q, ignoreCase = true) }) return false
    }
    return true
}
