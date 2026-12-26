package com.example.expensetracking.feature.settings.accounts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracking.core.model.AccountType
import com.example.expensetracking.core.ui.component.EmojiBadge
import com.example.expensetracking.feature.settings.BackButton

@Composable
fun AccountsRoute(onBack: () -> Unit, viewModel: AccountsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AccountsScreen(state, viewModel::onIntent, onBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountsScreen(state: AccountsUiState, onIntent: (AccountsIntent) -> Unit, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Accounts") },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    IconButton(onClick = { onIntent(AccountsIntent.AddClicked) }) {
                        Icon(Icons.Filled.Add, contentDescription = "Add account")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            items(state.accounts, key = { it.id }) { account ->
                ListItem(
                    leadingContent = { EmojiBadge(account.emoji) },
                    headlineContent = { Text(account.displayName) },
                    supportingContent = {
                        Text(if (account.isArchived) "${account.type.label} · Archived" else account.type.label)
                    },
                    modifier = Modifier.clickable { onIntent(AccountsIntent.EditClicked(account)) },
                )
            }
        }
    }
    state.draft?.let { AccountDialog(it, onIntent) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountDialog(draft: AccountDraft, onIntent: (AccountsIntent) -> Unit) {
    fun update(d: AccountDraft) = onIntent(AccountsIntent.DraftChanged(d))
    AlertDialog(
        onDismissRequest = { onIntent(AccountsIntent.DismissDraft) },
        title = { Text(if (draft.id == null) "New account" else "Edit account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { update(draft.copy(name = it, showNameError = false)) },
                    label = { Text("Name (e.g. SBI, Axis card)") },
                    isError = draft.showNameError,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccountType.entries.forEach { type ->
                        FilterChip(
                            selected = draft.type == type,
                            onClick = {
                                val keepEmoji = draft.emoji.isNotBlank() &&
                                    AccountType.entries.none { it.defaultEmoji == draft.emoji }
                                update(draft.copy(type = type, emoji = if (keepEmoji) draft.emoji else type.defaultEmoji))
                            },
                            label = { Text("${type.defaultEmoji} ${type.label}") },
                        )
                    }
                }
                OutlinedTextField(
                    value = draft.emoji,
                    onValueChange = { update(draft.copy(emoji = it)) },
                    label = { Text("Emoji") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = draft.lastFourDigits,
                    onValueChange = { update(draft.copy(lastFourDigits = it)) },
                    label = { Text("Last 4 digits (optional)") },
                    supportingText = { Text("Only to tell similar accounts apart. Never enter full numbers.") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (draft.id != null) {
                    TextButton(
                        onClick = { onIntent(AccountsIntent.ArchiveToggled(draft.id, !draft.isArchived)) },
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Text(
                            if (draft.isArchived) "Restore account" else "Archive (hide from new entries)",
                            color = if (draft.isArchived) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onIntent(AccountsIntent.SaveDraft) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = { onIntent(AccountsIntent.DismissDraft) }) { Text("Cancel") } },
    )
}
