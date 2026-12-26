package com.example.expensetracking.feature.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracking.core.model.AccountTotal
import com.example.expensetracking.core.model.BudgetStatus
import com.example.expensetracking.core.model.CategoryTotal
import com.example.expensetracking.core.model.MonthlySummary
import com.example.expensetracking.core.ui.component.EmojiBadge
import com.example.expensetracking.core.ui.component.EmptyState
import com.example.expensetracking.core.ui.component.LoadingState
import com.example.expensetracking.core.ui.component.MonthSwitcher
import com.example.expensetracking.core.ui.component.SectionHeader
import com.example.expensetracking.core.ui.component.TransactionRow
import com.example.expensetracking.core.ui.component.categoryTint
import com.example.expensetracking.core.ui.format.DateFormatter
import com.example.expensetracking.core.ui.format.MoneyFormatter
import com.example.expensetracking.core.ui.theme.AmountHeroStyle
import com.example.expensetracking.core.ui.theme.incomeColor
import com.example.expensetracking.core.ui.theme.tabular
import kotlin.math.roundToInt

@Composable
fun DashboardRoute(
    onAddTransaction: () -> Unit,
    onTransactionClick: (String) -> Unit,
    onSeeAllTransactions: () -> Unit,
    onAddFromRecurring: (String) -> Unit,
    onOpenReview: () -> Unit,
    onManageBudgets: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    DashboardScreen(
        state = state,
        onIntent = viewModel::onIntent,
        onAddTransaction = onAddTransaction,
        onTransactionClick = onTransactionClick,
        onSeeAllTransactions = onSeeAllTransactions,
        onAddFromRecurring = onAddFromRecurring,
        onOpenReview = onOpenReview,
        onManageBudgets = onManageBudgets,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DashboardScreen(
    state: DashboardUiState,
    onIntent: (DashboardIntent) -> Unit,
    onAddTransaction: () -> Unit,
    onTransactionClick: (String) -> Unit,
    onSeeAllTransactions: () -> Unit,
    onAddFromRecurring: (String) -> Unit = {},
    onOpenReview: () -> Unit = {},
    onManageBudgets: () -> Unit = {},
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("Overview") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddTransaction,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Add expense") },
            )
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
                    onPrevious = { onIntent(DashboardIntent.PreviousMonth) },
                    onNext = { onIntent(DashboardIntent.NextMonth) },
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            if (state.upcoming.isNotEmpty()) {
                item { SectionHeader("Coming up") }
                items(state.upcoming, key = { item ->
                    when (item) {
                        is UpcomingItem.Recurring -> "u_r_" + item.payment.key
                        is UpcomingItem.Bill -> "u_b_" + item.bill.id
                    }
                }) { item ->
                    UpcomingRow(
                        item = item,
                        onClick = {
                            when (item) {
                                is UpcomingItem.Recurring -> onAddFromRecurring(item.payment.lastTransactionId)
                                is UpcomingItem.Bill -> onOpenReview()
                            }
                        },
                    )
                }
            }
            val summary = state.summary
            when {
                state.isLoading && summary == null -> item { LoadingState(Modifier.height(240.dp)) }
                summary == null || summary.transactionCount == 0 -> item {
                    EmptyState(
                        emoji = "🧾",
                        title = "Nothing in ${DateFormatter.month(state.month)} yet",
                        message = "Tap “Add expense” to log what you spent — amount, which bank it came from and what it was for.",
                    )
                }
                else -> {
                    item { SummaryCard(summary) }
                    if (state.budgets.isNotEmpty()) {
                        item {
                            SectionHeader("Budgets") {
                                TextButton(onClick = onManageBudgets) { Text("Edit") }
                            }
                        }
                        items(state.budgets, key = { "b_" + it.category.id }) { BudgetRow(it) }
                    }
                    if (summary.byCategory.isNotEmpty()) {
                        item { SectionHeader("Where the money went") }
                        items(summary.byCategory, key = { "c_" + it.category.id }) { CategoryRow(it) }
                    }
                    item { SectionHeader("By account") }
                    items(summary.byAccount, key = { "a_" + it.account.id }) { AccountRow(it) }

                    if (state.isCurrentMonth && state.recent.isNotEmpty()) {
                        item {
                            SectionHeader("Recent") {
                                TextButton(onClick = onSeeAllTransactions) { Text("See all") }
                            }
                        }
                        items(state.recent, key = { "r_" + it.id }) { txn ->
                            TransactionRow(txn, onClick = { onTransactionClick(txn.id) }, showDate = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(summary: MonthlySummary) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text("Spent", style = MaterialTheme.typography.labelLarge)
            Text(MoneyFormatter.format(summary.totalExpense), style = AmountHeroStyle)
            Text(
                "${summary.transactionCount} ${if (summary.transactionCount == 1) "entry" else "entries"}",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                SummaryFigure(label = "Received", value = MoneyFormatter.format(summary.totalIncome))
                SummaryFigure(
                    label = "Net",
                    value = MoneyFormatter.format(summary.net, signed = true),
                )
            }
        }
    }
}

@Composable
private fun SummaryFigure(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.titleMedium.tabular)
    }
}

@Composable
private fun CategoryRow(item: CategoryTotal) {
    val color = Color(item.category.colorArgb)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EmojiBadge(item.category.emoji, tint = categoryTint(item.category.colorArgb))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.category.name,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    MoneyFormatter.format(item.total),
                    style = MaterialTheme.typography.bodyLarge.tabular,
                )
            }
            LinearProgressIndicator(
                progress = { item.share.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = color,
                trackColor = color.copy(alpha = 0.15f),
                strokeCap = StrokeCap.Round,
                drawStopIndicator = {},
            )
            Text(
                "${(item.share * 100).roundToInt()}% · ${item.count} ${if (item.count == 1) "entry" else "entries"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AccountRow(item: AccountTotal) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EmojiBadge(item.account.emoji)
        Column(Modifier.weight(1f)) {
            Text(item.account.displayName, style = MaterialTheme.typography.bodyLarge)
            Text(
                item.account.type.label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(MoneyFormatter.format(item.spent), style = MaterialTheme.typography.bodyLarge.tabular)
            if (item.received.isPositive) {
                Text(
                    MoneyFormatter.format(item.received, signed = true),
                    style = MaterialTheme.typography.bodySmall.tabular,
                    color = incomeColor,
                )
            }
        }
    }
}

@Composable
private fun BudgetRow(item: BudgetStatus) {
    val over = item.fraction >= 1f
    val warn = item.fraction >= 0.8f
    val color = when {
        over -> MaterialTheme.colorScheme.error
        warn -> Color(0xFFEF6C00)
        else -> Color(item.category.colorArgb)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EmojiBadge(item.category.emoji, tint = categoryTint(item.category.colorArgb))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.category.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1)
                Text(
                    "${MoneyFormatter.format(item.spent)} / ${MoneyFormatter.format(item.limit)}",
                    style = MaterialTheme.typography.bodyMedium.tabular,
                )
            }
            LinearProgressIndicator(
                progress = { item.fraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = color,
                trackColor = color.copy(alpha = 0.15f),
                strokeCap = StrokeCap.Round,
                drawStopIndicator = {},
            )
            Text(
                if (over) "Over by ${MoneyFormatter.format(-item.remaining)}" else "${MoneyFormatter.format(item.remaining)} left",
                style = MaterialTheme.typography.bodySmall,
                color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun UpcomingRow(item: UpcomingItem, onClick: () -> Unit) {
    val today = java.time.LocalDate.now()
    val overdue = item.dueDate.isBefore(today)
    val (emoji, title, amount, subtitle) = when (item) {
        is UpcomingItem.Recurring -> Quad(
            item.payment.category.emoji,
            item.payment.title,
            MoneyFormatter.format(item.payment.amount),
            "Monthly · ${item.payment.account.displayName} · tap to add",
        )
        is UpcomingItem.Bill -> Quad(
            "💳",
            listOfNotNull(item.bill.bankName, item.bill.cardHint?.let { "••$it" }).joinToString(" ").ifBlank { "Card" } + " bill",
            MoneyFormatter.format(item.bill.totalDue),
            item.bill.minimumDue?.let { "Minimum ${MoneyFormatter.format(it)}" } ?: "Credit card statement",
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EmojiBadge(emoji)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(amount, style = MaterialTheme.typography.bodyLarge.tabular)
            Text(
                when {
                    overdue -> "Was due ${DateFormatter.relativeDay(item.dueDate)}"
                    item.dueDate == today -> "Due today"
                    else -> "Due ${DateFormatter.relativeDay(item.dueDate)}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (overdue || item.dueDate == today) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private data class Quad(val a: String, val b: String, val c: String, val d: String)
