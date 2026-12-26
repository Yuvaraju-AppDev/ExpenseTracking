package com.example.expensetracking.feature.transactions.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import com.example.expensetracking.core.ui.format.MoneyFormatter
import androidx.compose.ui.Alignment
import androidx.compose.material3.Switch
import androidx.compose.material3.ListItem
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracking.core.domain.usecase.SaveTransactionUseCase
import com.example.expensetracking.core.domain.usecase.TransactionFormError
import com.example.expensetracking.core.model.TransactionKind
import com.example.expensetracking.core.ui.component.LoadingState
import com.example.expensetracking.core.ui.format.DateFormatter
import com.example.expensetracking.core.ui.mvi.CollectEffects
import com.example.expensetracking.core.ui.theme.AmountHeroStyle
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun TransactionEditorRoute(
    onDone: () -> Unit,
    viewModel: TransactionEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    CollectEffects(viewModel.effects) { effect ->
        when (effect) {
            TransactionEditorEffect.Saved,
            TransactionEditorEffect.Deleted,
            TransactionEditorEffect.NotFound,
            -> onDone()
        }
    }
    TransactionEditorScreen(state = state, onIntent = viewModel::onIntent, onClose = onDone)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun TransactionEditorScreen(
    state: TransactionEditorUiState,
    onIntent: (TransactionEditorIntent) -> Unit,
    onClose: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.isEditing) "Edit entry" else "New entry") },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                },
                actions = {
                    if (state.isEditing) {
                        IconButton(onClick = { onIntent(TransactionEditorIntent.DeleteConfirmationVisibility(true)) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete")
                        }
                    }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Button(
                    onClick = { onIntent(TransactionEditorIntent.Save) },
                    enabled = !state.isSaving && !state.isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(16.dp)
                        .height(52.dp),
                ) {
                    Text(if (state.isEditing) "Save changes" else "Save")
                }
            }
        },
    ) { padding ->
        if (state.isLoading) {
            LoadingState(Modifier.padding(padding))
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            state.detectedSource?.let { source ->
                Text(
                    source + if (state.kind == TransactionKind.TRANSFER) "\nCheck the accounts and save." else "\nCheck the details, pick a category and save.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            KindSelector(state.kind) { onIntent(TransactionEditorIntent.KindChanged(it)) }
            AmountField(state, onIntent)

            FormSection(
                title = when (state.kind) {
                    TransactionKind.EXPENSE -> "Paid from"
                    TransactionKind.INCOME -> "Received in"
                    TransactionKind.TRANSFER -> "From"
                },
                error = "Pick an account".takeIf { TransactionFormError.MISSING_ACCOUNT in state.errors },
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.accounts.forEach { account ->
                        FilterChip(
                            selected = account.id == state.selectedAccountId,
                            onClick = { onIntent(TransactionEditorIntent.AccountSelected(account.id)) },
                            label = { Text("${account.emoji}  ${account.displayName}") },
                        )
                    }
                }
            }

            if (state.kind == TransactionKind.TRANSFER) {
                FormSection(
                    title = "To",
                    error = when {
                        TransactionFormError.MISSING_TO_ACCOUNT in state.errors -> "Pick where the money went"
                        TransactionFormError.SAME_ACCOUNT in state.errors -> "Pick a different account"
                        else -> null
                    },
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.toAccounts.forEach { account ->
                            FilterChip(
                                selected = account.id == state.toAccountId,
                                onClick = { onIntent(TransactionEditorIntent.ToAccountSelected(account.id)) },
                                label = { Text("${account.emoji}  ${account.displayName}") },
                            )
                        }
                    }
                    Text(
                        "Moving your own money (card bill, ATM cash, own account) isn't counted as spending or income.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (state.kind == TransactionKind.INCOME) {
                RefundSection(state, onIntent)
            }

            if (state.kind != TransactionKind.TRANSFER) {
                FormSection(
                    title = if (state.refundMode && state.kind == TransactionKind.INCOME) "Refund for which category?" else "Category",
                    error = "Pick a category".takeIf { TransactionFormError.MISSING_CATEGORY in state.errors },
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.visibleCategories.forEach { category ->
                            FilterChip(
                                selected = category.id == state.selectedCategoryId,
                                onClick = { onIntent(TransactionEditorIntent.CategorySelected(category.id)) },
                                label = { Text("${category.emoji}  ${category.name}") },
                            )
                        }
                    }
                }
            }

            FormSection(title = "Date") {
                DateChips(state.date, onIntent)
            }

            OutlinedTextField(
                value = state.note,
                onValueChange = { onIntent(TransactionEditorIntent.NoteChanged(it)) },
                label = { Text(if (state.kind == TransactionKind.EXPENSE) "What was it for?" else "Note") },
                placeholder = { Text("e.g. Dinner with team, electricity bill") },
                supportingText = { Text("${state.note.length} / ${SaveTransactionUseCase.MAX_NOTE_LENGTH}") },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3,
            )
            Spacer(Modifier.height(8.dp))
        }
    }

    if (state.showDatePicker) {
        EditorDatePicker(
            initial = state.date,
            onConfirm = { onIntent(TransactionEditorIntent.DateSelected(it)) },
            onDismiss = { onIntent(TransactionEditorIntent.DatePickerVisibility(false)) },
        )
    }
    if (state.showRefundPicker) {
        RefundPickerDialog(state, onIntent)
    }
    if (state.showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = { onIntent(TransactionEditorIntent.DeleteConfirmationVisibility(false)) },
            title = { Text("Delete this entry?") },
            text = { Text("It will be removed from your totals. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = { onIntent(TransactionEditorIntent.Delete) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { onIntent(TransactionEditorIntent.DeleteConfirmationVisibility(false)) }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun RefundSection(state: TransactionEditorUiState, onIntent: (TransactionEditorIntent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.toggleable(
                value = state.refundMode,
                role = Role.Switch,
                onValueChange = { onIntent(TransactionEditorIntent.RefundModeChanged(it)) },
            ),
        ) {
            Column(Modifier.weight(1f)) {
                Text("This is a refund", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Money back for something you bought. It reduces that category's spending instead of counting as income.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = state.refundMode, onCheckedChange = null)
        }
        if (state.refundMode) {
            val original = state.refundOf
            AssistChip(
                onClick = { onIntent(TransactionEditorIntent.RefundPickerVisibility(true)) },
                label = {
                    Text(
                        if (original == null) "Link the original payment (optional)"
                        else "Refund of: ${original.note.ifBlank { original.category.name }} · ${MoneyFormatter.format(original.amount)} · ${DateFormatter.relativeDay(original.date)}",
                    )
                },
            )
        }
    }
}

@Composable
private fun RefundPickerDialog(state: TransactionEditorUiState, onIntent: (TransactionEditorIntent) -> Unit) {
    AlertDialog(
        onDismissRequest = { onIntent(TransactionEditorIntent.RefundPickerVisibility(false)) },
        title = { Text("Which payment is refunded?") },
        text = {
            if (state.refundCandidates.isEmpty()) {
                Text("No expenses of at least this amount in the last 90 days.")
            } else {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    state.refundCandidates.forEach { t ->
                        ListItem(
                            headlineContent = { Text(t.note.ifBlank { t.category.name }) },
                            supportingContent = { Text("${t.category.emoji} ${t.category.name} · ${DateFormatter.relativeDay(t.date)}") },
                            trailingContent = { Text(MoneyFormatter.format(t.amount)) },
                            modifier = Modifier.clickable { onIntent(TransactionEditorIntent.RefundOfSelected(t)) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onIntent(TransactionEditorIntent.RefundPickerVisibility(false)) }) { Text("Close") }
        },
        dismissButton = if (state.refundOf != null) {
            { TextButton(onClick = { onIntent(TransactionEditorIntent.RefundOfSelected(null)) }) { Text("Unlink") } }
        } else {
            null
        },
    )
}

@Composable
private fun KindSelector(kind: TransactionKind, onChange: (TransactionKind) -> Unit) {
    val options = listOf(
        TransactionKind.EXPENSE to "Expense",
        TransactionKind.INCOME to "Income",
        TransactionKind.TRANSFER to "Transfer",
    )
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (value, label) ->
            SegmentedButton(
                selected = kind == value,
                onClick = { onChange(value) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
            ) { Text(label) }
        }
    }
}

@Composable
private fun AmountField(state: TransactionEditorUiState, onIntent: (TransactionEditorIntent) -> Unit) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (!state.isEditing && state.detectedId == null) focusRequester.requestFocus() }
    val hasError = TransactionFormError.INVALID_AMOUNT in state.errors
    OutlinedTextField(
        value = state.amountText,
        onValueChange = { onIntent(TransactionEditorIntent.AmountChanged(it)) },
        label = { Text("Amount") },
        prefix = { Text("₹ ", style = AmountHeroStyle) },
        placeholder = { Text("0", style = AmountHeroStyle) },
        textStyle = AmountHeroStyle,
        isError = hasError,
        supportingText = if (hasError) {
            { Text("Enter an amount greater than zero") }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester),
    )
}

@Composable
private fun FormSection(title: String, error: String? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        content()
        if (error != null) {
            Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun DateChips(date: LocalDate, onIntent: (TransactionEditorIntent) -> Unit) {
    val today = LocalDate.now()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = date == today,
            onClick = { onIntent(TransactionEditorIntent.DateSelected(today)) },
            label = { Text("Today") },
        )
        FilterChip(
            selected = date == today.minusDays(1),
            onClick = { onIntent(TransactionEditorIntent.DateSelected(today.minusDays(1))) },
            label = { Text("Yesterday") },
        )
        AssistChip(
            onClick = { onIntent(TransactionEditorIntent.DatePickerVisibility(true)) },
            label = { Text(DateFormatter.full(date)) },
            leadingIcon = { Icon(Icons.Filled.DateRange, contentDescription = null) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorDatePicker(initial: LocalDate, onConfirm: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    // Material's DatePicker works in UTC milliseconds.
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                pickerState.selectedDateMillis
                    ?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    ?.let(onConfirm) ?: onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DatePicker(state = pickerState)
    }
}
