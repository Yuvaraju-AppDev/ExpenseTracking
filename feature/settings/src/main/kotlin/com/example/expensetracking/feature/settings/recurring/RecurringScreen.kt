package com.example.expensetracking.feature.settings.recurring

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.expensetracking.core.domain.insights.RecurringDetector
import com.example.expensetracking.core.domain.repository.TransactionRepository
import com.example.expensetracking.core.domain.repository.UserPreferencesRepository
import com.example.expensetracking.core.model.RecurringPayment
import com.example.expensetracking.core.ui.component.EmojiBadge
import com.example.expensetracking.core.ui.component.EmptyState
import com.example.expensetracking.core.ui.component.SectionHeader
import com.example.expensetracking.core.ui.component.categoryTint
import com.example.expensetracking.core.ui.format.DateFormatter
import com.example.expensetracking.core.ui.format.MoneyFormatter
import com.example.expensetracking.core.ui.mvi.MviViewModel
import com.example.expensetracking.core.ui.mvi.UiEffect
import com.example.expensetracking.core.ui.mvi.UiIntent
import com.example.expensetracking.core.ui.mvi.UiState
import com.example.expensetracking.feature.settings.BackButton
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class RecurringUiState(
    val active: List<RecurringPayment> = emptyList(),
    val hidden: List<RecurringPayment> = emptyList(),
    val isLoading: Boolean = true,
) : UiState

sealed interface RecurringIntent : UiIntent {
    data class Hide(val key: String, val hidden: Boolean) : RecurringIntent
}

@HiltViewModel
class RecurringViewModel @Inject constructor(
    transactionRepository: TransactionRepository,
    private val preferencesRepository: UserPreferencesRepository,
) : MviViewModel<RecurringUiState, RecurringIntent, UiEffect>(RecurringUiState()) {
    init {
        val today = LocalDate.now()
        viewModelScope.launch {
            combine(
                transactionRepository.observeTransactions(today.minusMonths(6).withDayOfMonth(1), today),
                preferencesRepository.preferences,
            ) { history, prefs ->
                val all = RecurringDetector.detect(history, today)
                RecurringUiState(
                    active = all.filter { it.key !in prefs.hiddenRecurringKeys },
                    hidden = all.filter { it.key in prefs.hiddenRecurringKeys },
                    isLoading = false,
                )
            }.collect { newState -> setState { newState } }
        }
    }

    override fun onIntent(intent: RecurringIntent) {
        when (intent) {
            is RecurringIntent.Hide -> viewModelScope.launch { preferencesRepository.setRecurringHidden(intent.key, intent.hidden) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringRoute(onBack: () -> Unit, viewModel: RecurringViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(topBar = { TopAppBar(title = { Text("Recurring payments") }, navigationIcon = { BackButton(onBack) }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                Text(
                    "Found automatically: the same payment on about the same day in consecutive months. " +
                        "You get a reminder the day before it's due, with one tap to add it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
            if (!state.isLoading && state.active.isEmpty()) {
                item {
                    EmptyState("🔁", "None yet", "Rent, EMIs, OTT or SIPs show up here after they've happened in two months in a row.")
                }
            }
            items(state.active, key = { it.key }) { p ->
                RecurringItem(p, "Not recurring") { viewModel.onIntent(RecurringIntent.Hide(p.key, true)) }
            }
            if (state.hidden.isNotEmpty()) {
                item { SectionHeader("Hidden") }
                items(state.hidden, key = { "h_" + it.key }) { p ->
                    RecurringItem(p, "Restore") { viewModel.onIntent(RecurringIntent.Hide(p.key, false)) }
                }
            }
        }
    }
}

@Composable
private fun RecurringItem(p: RecurringPayment, action: String, onAction: () -> Unit) {
    ListItem(
        leadingContent = { EmojiBadge(p.category.emoji, tint = categoryTint(p.category.colorArgb)) },
        headlineContent = { Text("${p.title} · ${MoneyFormatter.format(p.amount)}") },
        supportingContent = {
            Text(
                "Around the ${ordinal(p.dayOfMonth)} · ${p.account.displayName} · " +
                    (if (p.paidThisCycle) "paid this month, next " else "next ") + DateFormatter.relativeDay(p.nextDueDate),
            )
        },
        trailingContent = { TextButton(onClick = onAction) { Text(action) } },
    )
}

private fun ordinal(day: Int): String = day.toString() + when {
    day in 11..13 -> "th"
    day % 10 == 1 -> "st"
    day % 10 == 2 -> "nd"
    day % 10 == 3 -> "rd"
    else -> "th"
}
