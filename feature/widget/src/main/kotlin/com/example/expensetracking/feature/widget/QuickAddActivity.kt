package com.example.expensetracking.feature.widget

import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracking.core.domain.usecase.SaveTransactionUseCase
import com.example.expensetracking.core.domain.usecase.TransactionFormError
import com.example.expensetracking.core.ui.mvi.CollectEffects
import com.example.expensetracking.core.ui.theme.ExpenseTheme
import dagger.hilt.android.AndroidEntryPoint

/**
 * "Add expense" popup shown over the home screen when the widget is tapped.
 *
 * It only adds an entry: it shows no totals or history, so it doesn't need the app lock.
 * It closes as soon as you leave it (noHistory) and never appears in Recents.
 */
@AndroidEntryPoint
class QuickAddActivity : ComponentActivity() {

    private val viewModel: QuickAddViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Same rule as the main app: release builds block screenshots and screen recording.
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        }
        enableEdgeToEdge()
        setContent {
            ExpenseTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                CollectEffects(viewModel.effects) { effect ->
                    when (effect) {
                        is QuickAddEffect.Saved -> {
                            val what = effect.categoryName.ifBlank { "Expense" }
                            Toast.makeText(this@QuickAddActivity, "$what added", Toast.LENGTH_SHORT).show()
                            finish()
                        }
                    }
                }
                QuickAddSheet(state, viewModel::onIntent, onDismiss = ::finish)
            }
        }
    }
}

@Composable
private fun QuickAddSheet(state: QuickAddUiState, onIntent: (QuickAddIntent) -> Unit, onDismiss: () -> Unit) {
    val amountFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { amountFocus.requestFocus() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
            // On short screens with the keyboard up, the sheet stops below the status bar.
            .statusBarsPadding(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                // Taps inside the sheet must not close it.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        ) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .heightIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Add expense", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

                OutlinedTextField(
                    value = state.amountText,
                    onValueChange = { onIntent(QuickAddIntent.AmountChanged(it)) },
                    label = { Text("Amount") },
                    prefix = { Text("₹ ") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.headlineSmall,
                    isError = TransactionFormError.INVALID_AMOUNT in state.errors,
                    supportingText = if (TransactionFormError.INVALID_AMOUNT in state.errors) {
                        { Text("Enter an amount above ₹0") }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth().focusRequester(amountFocus),
                )

                OutlinedTextField(
                    value = state.note,
                    onValueChange = { onIntent(QuickAddIntent.NoteChanged(it)) },
                    label = { Text("For (optional)") },
                    placeholder = { Text("Tea, auto, Swiggy…") },
                    singleLine = true,
                    isError = TransactionFormError.NOTE_TOO_LONG in state.errors,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onIntent(QuickAddIntent.Save) }),
                    supportingText = { Text("${state.note.length}/${SaveTransactionUseCase.MAX_NOTE_LENGTH}") },
                    modifier = Modifier.fillMaxWidth(),
                )

                Label("Paid from", error = TransactionFormError.MISSING_ACCOUNT in state.errors)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.accounts.forEach { account ->
                        FilterChip(
                            selected = account.id == state.accountId,
                            onClick = { onIntent(QuickAddIntent.AccountSelected(account.id)) },
                            label = { Text("${account.emoji}  ${account.displayName}") },
                        )
                    }
                }

                Label("Category", error = TransactionFormError.MISSING_CATEGORY in state.errors)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.categories.forEach { category ->
                        FilterChip(
                            selected = category.id == state.categoryId,
                            onClick = { onIntent(QuickAddIntent.CategorySelected(category.id)) },
                            label = { Text("${category.emoji}  ${category.name}") },
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.padding(4.dp))
                    Button(onClick = { onIntent(QuickAddIntent.Save) }, enabled = !state.isSaving) {
                        Text("Save", fontSize = 16.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Label(text: String, error: Boolean) {
    Text(
        text = if (error) "$text — pick one" else text,
        style = MaterialTheme.typography.titleSmall,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
