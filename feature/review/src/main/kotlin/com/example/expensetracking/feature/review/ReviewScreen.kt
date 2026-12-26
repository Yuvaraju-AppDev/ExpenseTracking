package com.example.expensetracking.feature.review

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracking.core.model.BillReminder
import com.example.expensetracking.core.model.DetectedTransaction
import com.example.expensetracking.core.model.TransactionKind
import com.example.expensetracking.core.ui.component.AmountText
import com.example.expensetracking.core.ui.component.EmojiBadge
import com.example.expensetracking.core.ui.component.EmptyState
import com.example.expensetracking.core.ui.component.LoadingState
import com.example.expensetracking.core.ui.component.categoryTint
import com.example.expensetracking.core.ui.format.DateFormatter
import com.example.expensetracking.core.ui.format.MoneyFormatter
import com.example.expensetracking.core.ui.mvi.CollectEffects
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ReviewRoute(
    onAddDetected: (String) -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: ReviewViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    CollectEffects(viewModel.effects) { effect ->
        when (effect) {
            is ReviewEffect.OpenEditor -> onAddDetected(effect.detectedId)
            is ReviewEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.text)
        }
    }
    LifecycleResumeEffect(Unit) {
        viewModel.onIntent(ReviewIntent.ScreenResumed)
        onPauseOrDispose { }
    }
    ReviewScreen(state, viewModel::onIntent, onOpenSettings, snackbarHostState)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReviewScreen(
    state: ReviewUiState,
    onIntent: (ReviewIntent) -> Unit,
    onOpenSettings: () -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("To review") },
                actions = {
                    if (state.items.size > 1) {
                        TextButton(onClick = { onIntent(ReviewIntent.IgnoreAllConfirmationVisibility(true)) }) {
                            Text("Ignore all")
                        }
                    }
                    if (state.smsDetectionEnabled) {
                        if (state.isScanning) {
                            CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
                        } else {
                            IconButton(onClick = { onIntent(ReviewIntent.Refresh) }) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Check messages now")
                            }
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        if (state.isLoading) {
            LoadingState(Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                !state.smsDetectionEnabled -> item {
                    SetupCard(
                        title = "Find payments automatically",
                        message = "Turn on bank SMS detection and every debit or credit alert shows up here, " +
                            "ready to add with one tap. Messages are read on this phone only — the app has no internet access.",
                        action = "Set up in Settings",
                        onClick = onOpenSettings,
                    )
                }
                state.permissionMissing -> item {
                    SetupCard(
                        title = "SMS permission is off",
                        message = "Allow the app to read SMS so it can find your bank alerts.",
                        action = "Open Settings",
                        onClick = onOpenSettings,
                    )
                }
            }
            if (state.bills.isNotEmpty()) {
                item {
                    Text("Card bills", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                }
                items(state.bills, key = { "bill_" + it.id }) { bill -> BillCard(bill, onIntent) }
                if (state.items.isNotEmpty()) {
                    item {
                        Text("Payments to add", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (state.items.isEmpty() && state.bills.isEmpty()) {
                item {
                    EmptyState(
                        emoji = "✅",
                        title = "All caught up",
                        message = if (state.smsDetectionEnabled) {
                            "New bank transactions will appear here. Cash payments still need to be added by hand."
                        } else {
                            "Nothing to review."
                        },
                    )
                }
            }
            items(state.items, key = { it.id }) { item ->
                DetectedCard(
                    item = item,
                    state = state,
                    expanded = item.id in state.expandedMessageIds,
                    onIntent = onIntent,
                )
            }
        }
    }

    if (state.showIgnoreAllConfirmation) {
        AlertDialog(
            onDismissRequest = { onIntent(ReviewIntent.IgnoreAllConfirmationVisibility(false)) },
            title = { Text("Ignore all ${state.items.size}?") },
            text = { Text("They won't be added to your expenses and won't be shown again.") },
            confirmButton = { TextButton(onClick = { onIntent(ReviewIntent.IgnoreAllConfirmed) }) { Text("Ignore all") } },
            dismissButton = {
                TextButton(onClick = { onIntent(ReviewIntent.IgnoreAllConfirmationVisibility(false)) }) { Text("Cancel") }
            },
        )
    }
}

private val timeFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

@Composable
private fun DetectedCard(
    item: DetectedTransaction,
    state: ReviewUiState,
    expanded: Boolean,
    onIntent: (ReviewIntent) -> Unit,
) {
    val category = item.suggestedCategoryId?.let { state.categories[it] }
    val account = item.suggestedAccountId?.let { state.accounts[it] }
    val received = item.receivedAt.atZone(ZoneId.systemDefault())
    val toAccount = item.suggestedToAccountId?.let { state.accounts[it] }
    val title = when (item.kind) {
        TransactionKind.TRANSFER -> if (item.channel.name == "ATM") "ATM cash withdrawal" else "Credit card bill payment"
        TransactionKind.EXPENSE -> item.merchant ?: "Payment"
        TransactionKind.INCOME -> (if (item.suggestedRefundOfId != null) "Refund · " else "") + (item.merchant ?: "Money received")
    }
    val fromApp = item.sourceApp?.takeIf { it != "SMS" }
    val fromText = account?.displayName
        ?: listOfNotNull(item.bankName, item.accountHint?.let { "••$it" }).joinToString(" ").ifBlank { null }
    val source = when {
        item.kind == TransactionKind.TRANSFER -> "${fromText ?: item.sender} → ${toAccount?.displayName ?: "?"}"
        fromApp != null -> listOfNotNull(fromApp, fromText).joinToString(" · ")
        else -> fromText ?: item.sender
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                EmojiBadge(
                    emoji = category?.emoji ?: when (item.kind) {
                        TransactionKind.EXPENSE -> "💳"
                        TransactionKind.INCOME -> "💰"
                        TransactionKind.TRANSFER -> "🔁"
                    },
                    tint = category?.let { categoryTint(it.colorArgb) } ?: MaterialTheme.colorScheme.secondaryContainer,
                )
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "$source · ${item.channel.label} · ${DateFormatter.relativeDay(received.toLocalDate())}, ${timeFormat.format(received)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
                AmountText(item.amount, item.kind)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (category != null) {
                    AssistChip(onClick = { onIntent(ReviewIntent.Add(item.id)) }, label = { Text("${category.emoji} ${category.name}") })
                }
                if (item.possibleDuplicate) {
                    AssistChip(
                        onClick = { onIntent(ReviewIntent.ToggleMessage(item.id)) },
                        label = { Text("Maybe already added") },
                        leadingIcon = { Icon(Icons.Filled.Warning, contentDescription = null, Modifier.size(18.dp)) },
                        colors = AssistChipDefaults.assistChipColors(
                            labelColor = MaterialTheme.colorScheme.error,
                            leadingIconContentColor = MaterialTheme.colorScheme.error,
                        ),
                    )
                }
            }

            Text(
                text = if (expanded) "Hide message" else "Show message",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { onIntent(ReviewIntent.ToggleMessage(item.id)) },
            )
            if (expanded) {
                Text(
                    "${item.sender}\n${item.messageBody}" +
                        (item.availableBalance?.let { "\n\nBalance after: ${MoneyFormatter.format(it)}" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { onIntent(ReviewIntent.Ignore(item.id)) }, modifier = Modifier.weight(1f)) {
                    Text("Ignore")
                }
                Button(onClick = { onIntent(ReviewIntent.Add(item.id)) }, modifier = Modifier.weight(1f)) {
                    Text(
                        when (item.kind) {
                            TransactionKind.EXPENSE -> "Add expense"
                            TransactionKind.INCOME -> if (item.suggestedRefundOfId != null) "Add refund" else "Add income"
                            TransactionKind.TRANSFER -> "Add transfer"
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun BillCard(bill: BillReminder, onIntent: (ReviewIntent) -> Unit) {
    val today = LocalDate.now()
    val days = ChronoUnit.DAYS.between(today, bill.dueDate)
    val card = listOfNotNull(bill.bankName, bill.cardHint?.let { "••$it" }).joinToString(" ").ifBlank { "Credit card" }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                EmojiBadge("💳")
                Column(Modifier.weight(1f)) {
                    Text("$card bill", style = MaterialTheme.typography.titleMedium)
                    Text(
                        when {
                            days < 0 -> "Was due ${DateFormatter.relativeDay(bill.dueDate)}"
                            days == 0L -> "Due today"
                            days == 1L -> "Due tomorrow"
                            else -> "Due ${DateFormatter.relativeDay(bill.dueDate)} · in $days days"
                        } + (bill.minimumDue?.let { " · min ${MoneyFormatter.format(it)}" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (days <= 1) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(MoneyFormatter.format(bill.totalDue), style = MaterialTheme.typography.titleMedium)
            }
            Text(
                "Paying it is a transfer from your bank to the card — it's marked paid automatically when that transfer is added.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { onIntent(ReviewIntent.BillDismissed(bill.id)) }, modifier = Modifier.weight(1f)) { Text("Dismiss") }
                Button(onClick = { onIntent(ReviewIntent.BillPaid(bill.id)) }, modifier = Modifier.weight(1f)) { Text("Mark paid") }
            }
        }
    }
}

@Composable
private fun SetupCard(title: String, message: String, action: String, onClick: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(message, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.size(4.dp))
            Button(onClick = onClick) { Text(action) }
        }
    }
}
