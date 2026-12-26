package com.example.expensetracking.feature.settings.budgets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.expensetracking.core.domain.repository.BudgetRepository
import com.example.expensetracking.core.domain.repository.CategoryRepository
import com.example.expensetracking.core.domain.repository.TransactionRepository
import com.example.expensetracking.core.domain.usecase.MonthlySummaryCalculator
import com.example.expensetracking.core.model.AmountInput
import com.example.expensetracking.core.model.Category
import com.example.expensetracking.core.model.Money
import com.example.expensetracking.core.model.TransactionKind
import com.example.expensetracking.core.ui.component.EmojiBadge
import com.example.expensetracking.core.ui.component.categoryTint
import com.example.expensetracking.core.ui.format.MoneyFormatter
import com.example.expensetracking.core.ui.mvi.MviViewModel
import com.example.expensetracking.core.ui.mvi.UiEffect
import com.example.expensetracking.core.ui.mvi.UiIntent
import com.example.expensetracking.core.ui.mvi.UiState
import com.example.expensetracking.feature.settings.BackButton
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.YearMonth
import javax.inject.Inject

data class BudgetRowState(val category: Category, val limit: Money?, val spent: Money)

data class BudgetsUiState(val rows: List<BudgetRowState> = emptyList(), val editing: BudgetRowState? = null) : UiState

sealed interface BudgetsIntent : UiIntent {
    data class Edit(val row: BudgetRowState?) : BudgetsIntent
    data class Save(val categoryId: String, val limit: Money?) : BudgetsIntent
}

@HiltViewModel
class BudgetsViewModel @Inject constructor(
    private val budgetRepository: BudgetRepository,
    categoryRepository: CategoryRepository,
    transactionRepository: TransactionRepository,
) : MviViewModel<BudgetsUiState, BudgetsIntent, UiEffect>(BudgetsUiState()) {

    init {
        val month = YearMonth.now()
        viewModelScope.launch {
            combine(
                categoryRepository.observeCategories(),
                budgetRepository.observeBudgets(),
                transactionRepository.observeTransactions(month.atDay(1), month.atEndOfMonth()),
            ) { categories, budgets, transactions ->
                val limits = budgets.associate { it.categoryId to it.limit }
                val spent = transactions.groupBy { it.category.id }.mapValues { MonthlySummaryCalculator.netSpending(it.value) }
                categories.filter { it.kind == TransactionKind.EXPENSE }
                    .map { BudgetRowState(it, limits[it.id], spent[it.id] ?: Money.ZERO) }
                    // Categories with a budget first.
                    .sortedBy { if (it.limit != null) 0 else 1 }
            }.collect { rows -> setState { copy(rows = rows) } }
        }
    }

    override fun onIntent(intent: BudgetsIntent) {
        when (intent) {
            is BudgetsIntent.Edit -> setState { copy(editing = intent.row) }
            is BudgetsIntent.Save -> {
                setState { copy(editing = null) }
                viewModelScope.launch { budgetRepository.setBudget(intent.categoryId, intent.limit) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetsRoute(onBack: () -> Unit, viewModel: BudgetsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(topBar = { TopAppBar(title = { Text("Monthly budgets") }, navigationIcon = { BackButton(onBack) }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                Text(
                    "Set a monthly limit for any category. You'll get an alert at 80% and when it's used up. Refunds count back.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
            items(state.rows, key = { it.category.id }) { row ->
                ListItem(
                    leadingContent = { EmojiBadge(row.category.emoji, tint = categoryTint(row.category.colorArgb)) },
                    headlineContent = { Text(row.category.name) },
                    supportingContent = {
                        val limit = row.limit
                        if (limit == null) {
                            Text("No budget · spent ${MoneyFormatter.format(row.spent)} this month")
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${MoneyFormatter.format(row.spent)} of ${MoneyFormatter.format(limit)} this month")
                                val fraction = if (limit.isZero) 0f else row.spent.minorUnits.toFloat() / limit.minorUnits
                                LinearProgressIndicator(
                                    progress = { fraction.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = if (fraction >= 1f) MaterialTheme.colorScheme.error else Color(row.category.colorArgb),
                                    drawStopIndicator = {},
                                )
                            }
                        }
                    },
                    trailingContent = { Text(row.limit?.let { MoneyFormatter.format(it) } ?: "Set") },
                    modifier = Modifier.clickable { viewModel.onIntent(BudgetsIntent.Edit(row)) },
                )
            }
        }
    }
    state.editing?.let { row ->
        var text by remember(row.category.id) { mutableStateOf(row.limit?.toEditableString().orEmpty()) }
        AlertDialog(
            onDismissRequest = { viewModel.onIntent(BudgetsIntent.Edit(null)) },
            title = { Text("${row.category.emoji} ${row.category.name}") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { input -> AmountInput.sanitize(input)?.let { text = it } },
                    label = { Text("Monthly limit") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.onIntent(BudgetsIntent.Save(row.category.id, Money.parseOrNull(text))) }) { Text("Save") }
            },
            dismissButton = {
                if (row.limit != null) {
                    TextButton(onClick = { viewModel.onIntent(BudgetsIntent.Save(row.category.id, null)) }) { Text("Remove") }
                } else {
                    TextButton(onClick = { viewModel.onIntent(BudgetsIntent.Edit(null)) }) { Text("Cancel") }
                }
            },
        )
    }
}
