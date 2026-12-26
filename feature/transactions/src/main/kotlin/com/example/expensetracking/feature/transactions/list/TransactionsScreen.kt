package com.example.expensetracking.feature.transactions.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracking.core.model.TransactionKind
import com.example.expensetracking.core.ui.component.EmptyState
import com.example.expensetracking.core.ui.component.LoadingState
import com.example.expensetracking.core.ui.component.MonthSwitcher
import com.example.expensetracking.core.ui.component.TransactionRow
import com.example.expensetracking.core.ui.format.DateFormatter
import com.example.expensetracking.core.ui.format.MoneyFormatter
import com.example.expensetracking.core.ui.theme.incomeColor
import com.example.expensetracking.core.ui.theme.tabular

@Composable
fun TransactionsRoute(
    onAddTransaction: () -> Unit,
    onTransactionClick: (String) -> Unit,
    viewModel: TransactionsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    TransactionsScreen(state, viewModel::onIntent, onAddTransaction, onTransactionClick)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransactionsScreen(
    state: TransactionsUiState,
    onIntent: (TransactionsIntent) -> Unit,
    onAddTransaction: () -> Unit,
    onTransactionClick: (String) -> Unit,
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("Transactions") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddTransaction) {
                Icon(Icons.Filled.Add, contentDescription = "Add expense")
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 88.dp,
            ),
        ) {
            item {
                MonthSwitcher(
                    month = state.month,
                    onPrevious = { onIntent(TransactionsIntent.PreviousMonth) },
                    onNext = { onIntent(TransactionsIntent.NextMonth) },
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            item {
                OutlinedTextField(
                    value = state.filters.query,
                    onValueChange = { onIntent(TransactionsIntent.QueryChanged(it)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    placeholder = { Text("Search what it was for, category, bank…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.filters.query.isNotEmpty()) {
                            IconButton(onClick = { onIntent(TransactionsIntent.QueryChanged("")) }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                )
            }
            item { FilterRows(state, onIntent) }
            item { TotalsBar(state, onClear = { onIntent(TransactionsIntent.ClearFilters) }) }

            when {
                state.isLoading -> item { LoadingState(Modifier.padding(32.dp)) }
                state.days.isEmpty() -> item {
                    if (state.filters.isActive) {
                        EmptyState("🔍", "No matches", "Try a different search or clear the filters.")
                    } else {
                        EmptyState(
                            "🧾",
                            "No entries in ${DateFormatter.month(state.month)}",
                            "Everything you add will show up here, grouped by day.",
                        )
                    }
                }
                else -> state.days.forEach { day ->
                    item(key = "h_${day.date}") { DayHeader(day) }
                    items(day.transactions, key = { it.id }) { txn ->
                        TransactionRow(txn, onClick = { onTransactionClick(txn.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterRows(state: TransactionsUiState, onIntent: (TransactionsIntent) -> Unit) {
    val chipPadding = PaddingValues(horizontal = 16.dp)
    LazyRow(
        contentPadding = chipPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 8.dp),
    ) {
        item {
            FilterChip(
                selected = state.filters.kind == TransactionKind.EXPENSE,
                onClick = {
                    onIntent(
                        TransactionsIntent.KindFilterChanged(
                            TransactionKind.EXPENSE.takeUnless { state.filters.kind == it },
                        ),
                    )
                },
                label = { Text("Expenses") },
            )
        }
        item {
            FilterChip(
                selected = state.filters.kind == TransactionKind.INCOME,
                onClick = {
                    onIntent(
                        TransactionsIntent.KindFilterChanged(
                            TransactionKind.INCOME.takeUnless { state.filters.kind == it },
                        ),
                    )
                },
                label = { Text("Income") },
            )
        }
        item {
            FilterChip(
                selected = state.filters.kind == TransactionKind.TRANSFER,
                onClick = {
                    onIntent(
                        TransactionsIntent.KindFilterChanged(
                            TransactionKind.TRANSFER.takeUnless { state.filters.kind == it },
                        ),
                    )
                },
                label = { Text("Transfers") },
            )
        }
        items(state.accounts, key = { it.id }) { account ->
            FilterChip(
                selected = state.filters.accountId == account.id,
                onClick = { onIntent(TransactionsIntent.AccountFilterToggled(account.id)) },
                label = { Text("${account.emoji} ${account.displayName}") },
            )
        }
    }
    LazyRow(
        contentPadding = chipPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val categories = state.categories.filter { state.filters.kind == null || it.kind == state.filters.kind }
        items(categories, key = { it.id }) { category ->
            FilterChip(
                selected = state.filters.categoryId == category.id,
                onClick = { onIntent(TransactionsIntent.CategoryFilterToggled(category.id)) },
                label = { Text("${category.emoji} ${category.name}") },
            )
        }
    }
}

@Composable
private fun TotalsBar(state: TransactionsUiState, onClear: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = buildString {
                append("${state.resultCount} ${if (state.resultCount == 1) "entry" else "entries"}")
                append(" · spent ${MoneyFormatter.format(state.totalSpent)}")
            },
            style = MaterialTheme.typography.bodySmall.tabular,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (state.totalReceived.isPositive) {
            Text(
                MoneyFormatter.format(state.totalReceived, signed = true),
                style = MaterialTheme.typography.bodySmall.tabular,
                color = incomeColor,
            )
        }
        if (state.filters.isActive) {
            TextButton(onClick = onClear) { Text("Clear") }
        }
    }
}

@Composable
private fun DayHeader(day: DayGroup) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            DateFormatter.relativeDay(day.date),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f),
        )
        if (day.spent.isPositive) {
            Text(
                MoneyFormatter.format(day.spent),
                style = MaterialTheme.typography.labelLarge.tabular,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
