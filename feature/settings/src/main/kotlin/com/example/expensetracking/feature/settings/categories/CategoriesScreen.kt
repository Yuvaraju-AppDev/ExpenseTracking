package com.example.expensetracking.feature.settings.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracking.core.model.Category
import com.example.expensetracking.core.model.CategoryPalette
import com.example.expensetracking.core.model.TransactionKind
import com.example.expensetracking.core.ui.component.SectionHeader
import com.example.expensetracking.core.ui.component.EmojiBadge
import com.example.expensetracking.core.ui.component.categoryTint
import com.example.expensetracking.feature.settings.BackButton

@Composable
fun CategoriesRoute(onBack: () -> Unit, viewModel: CategoriesViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    CategoriesScreen(state, viewModel::onIntent, onBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CategoriesScreen(state: CategoriesUiState, onIntent: (CategoriesIntent) -> Unit, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Categories") },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    IconButton(onClick = { onIntent(CategoriesIntent.AddClicked) }) {
                        Icon(Icons.Filled.Add, contentDescription = "Add category")
                    }
                },
            )
        },
    ) { padding ->
        val sections = listOf(
            "Expense" to state.categories.filter { !it.isArchived && it.kind == TransactionKind.EXPENSE },
            "Income" to state.categories.filter { !it.isArchived && it.kind == TransactionKind.INCOME },
            "Archived" to state.categories.filter { it.isArchived },
        )
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            sections.forEach { (title, list) ->
                if (list.isNotEmpty()) {
                    item(key = "h_$title") { SectionHeader("$title · ${list.size}") }
                    items(list, key = { it.id }) { category ->
                        CategoryItem(category) { onIntent(CategoriesIntent.EditClicked(category)) }
                    }
                }
            }
        }
    }
    state.draft?.let { CategoryDialog(it, onIntent) }
}

@Composable
private fun CategoryItem(category: Category, onClick: () -> Unit) {
    ListItem(
        leadingContent = { EmojiBadge(category.emoji, tint = categoryTint(category.colorArgb)) },
        headlineContent = { Text(category.name) },
        trailingContent = {
            Box(Modifier.size(12.dp).background(Color(category.colorArgb), CircleShape))
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryDialog(draft: CategoryDraft, onIntent: (CategoriesIntent) -> Unit) {
    fun update(d: CategoryDraft) = onIntent(CategoriesIntent.DraftChanged(d))
    AlertDialog(
        onDismissRequest = { onIntent(CategoriesIntent.DismissDraft) },
        title = { Text(if (draft.id == null) "New category" else "Edit category") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val kinds = listOf(TransactionKind.EXPENSE to "Expense", TransactionKind.INCOME to "Income")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    kinds.forEachIndexed { index, (kind, label) ->
                        SegmentedButton(
                            selected = draft.kind == kind,
                            onClick = { update(draft.copy(kind = kind)) },
                            shape = SegmentedButtonDefaults.itemShape(index, kinds.size),
                        ) { Text(label) }
                    }
                }
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { update(draft.copy(name = it, showNameError = false)) },
                    label = { Text("Name") },
                    isError = draft.showNameError,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = draft.emoji,
                    onValueChange = { update(draft.copy(emoji = it)) },
                    label = { Text("Emoji") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Colour", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CategoryPalette.colors.forEach { argb ->
                        val selected = argb == draft.colorArgb
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(Color(argb), CircleShape)
                                .then(
                                    if (selected) {
                                        Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable { update(draft.copy(colorArgb = argb)) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) Icon(Icons.Filled.Check, contentDescription = "Selected", tint = Color.White)
                        }
                    }
                }
                if (draft.id != null) {
                    TextButton(
                        onClick = { onIntent(CategoriesIntent.ArchiveToggled(draft.id, !draft.isArchived)) },
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Text(
                            if (draft.isArchived) "Restore category" else "Archive (hide from new entries)",
                            color = if (draft.isArchived) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onIntent(CategoriesIntent.SaveDraft) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = { onIntent(CategoriesIntent.DismissDraft) }) { Text("Cancel") } },
    )
}
