package com.example.expensetracking.feature.review

import androidx.lifecycle.viewModelScope
import com.example.expensetracking.core.domain.repository.AccountRepository
import com.example.expensetracking.core.domain.repository.BillReminderRepository
import com.example.expensetracking.core.domain.repository.CategoryRepository
import com.example.expensetracking.core.domain.repository.DetectedTransactionRepository
import com.example.expensetracking.core.domain.repository.ScanResult
import com.example.expensetracking.core.domain.repository.TransactionScanner
import com.example.expensetracking.core.domain.repository.UserPreferencesRepository
import com.example.expensetracking.core.model.Account
import com.example.expensetracking.core.model.BillReminder
import com.example.expensetracking.core.model.Category
import com.example.expensetracking.core.model.DetectedTransaction
import com.example.expensetracking.core.ui.mvi.MviViewModel
import com.example.expensetracking.core.ui.mvi.UiEffect
import com.example.expensetracking.core.ui.mvi.UiIntent
import com.example.expensetracking.core.ui.mvi.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ReviewUiState(
    val isLoading: Boolean = true,
    val items: List<DetectedTransaction> = emptyList(),
    val bills: List<BillReminder> = emptyList(),
    val accounts: Map<String, Account> = emptyMap(),
    val categories: Map<String, Category> = emptyMap(),
    val smsDetectionEnabled: Boolean = false,
    val permissionMissing: Boolean = false,
    val isScanning: Boolean = false,
    val expandedMessageIds: Set<String> = emptySet(),
    val showIgnoreAllConfirmation: Boolean = false,
) : UiState

sealed interface ReviewIntent : UiIntent {
    data object Refresh : ReviewIntent
    /** Sent when the screen becomes visible, e.g. after granting the permission in Settings. */
    data object ScreenResumed : ReviewIntent
    data class Add(val id: String) : ReviewIntent
    data class Ignore(val id: String) : ReviewIntent
    data class ToggleMessage(val id: String) : ReviewIntent
    data class IgnoreAllConfirmationVisibility(val visible: Boolean) : ReviewIntent
    data object IgnoreAllConfirmed : ReviewIntent
    data class BillPaid(val id: String) : ReviewIntent
    data class BillDismissed(val id: String) : ReviewIntent
}

sealed interface ReviewEffect : UiEffect {
    data class OpenEditor(val detectedId: String) : ReviewEffect
    data class ShowMessage(val text: String) : ReviewEffect
}

@HiltViewModel
class ReviewViewModel @Inject constructor(
    private val detectedRepository: DetectedTransactionRepository,
    private val scanner: TransactionScanner,
    private val billRepository: BillReminderRepository,
    accountRepository: AccountRepository,
    categoryRepository: CategoryRepository,
    preferencesRepository: UserPreferencesRepository,
) : MviViewModel<ReviewUiState, ReviewIntent, ReviewEffect>(ReviewUiState()) {

    init {
        viewModelScope.launch {
            billRepository.observePending().collect { bills -> setState { copy(bills = bills) } }
        }
        viewModelScope.launch {
            combine(
                detectedRepository.observePending(),
                accountRepository.observeAccounts(includeArchived = true),
                categoryRepository.observeCategories(includeArchived = true),
                preferencesRepository.preferences,
            ) { items, accounts, categories, prefs ->
                ReviewData(items, accounts.associateBy { it.id }, categories.associateBy { it.id }, prefs.smsDetectionEnabled)
            }.collect { data ->
                setState {
                    copy(
                        isLoading = false,
                        items = data.items,
                        accounts = data.accounts,
                        categories = data.categories,
                        smsDetectionEnabled = data.smsEnabled,
                        permissionMissing = data.smsEnabled && !scanner.canScan(),
                    )
                }
            }
        }
    }

    private data class ReviewData(
        val items: List<DetectedTransaction>,
        val accounts: Map<String, Account>,
        val categories: Map<String, Category>,
        val smsEnabled: Boolean,
    )

    override fun onIntent(intent: ReviewIntent) {
        when (intent) {
            ReviewIntent.Refresh -> scan(reportResult = true)
            ReviewIntent.ScreenResumed -> {
                setState { copy(permissionMissing = smsDetectionEnabled && !scanner.canScan()) }
                scan(reportResult = false)
            }
            is ReviewIntent.Add -> sendEffect(ReviewEffect.OpenEditor(intent.id))
            is ReviewIntent.Ignore -> viewModelScope.launch { detectedRepository.dismiss(intent.id) }
            is ReviewIntent.ToggleMessage -> setState {
                copy(expandedMessageIds = if (intent.id in expandedMessageIds) expandedMessageIds - intent.id else expandedMessageIds + intent.id)
            }
            is ReviewIntent.IgnoreAllConfirmationVisibility -> setState { copy(showIgnoreAllConfirmation = intent.visible) }
            is ReviewIntent.BillPaid -> viewModelScope.launch { billRepository.markPaid(intent.id) }
            is ReviewIntent.BillDismissed -> viewModelScope.launch { billRepository.dismiss(intent.id) }
            ReviewIntent.IgnoreAllConfirmed -> {
                setState { copy(showIgnoreAllConfirmation = false) }
                viewModelScope.launch { detectedRepository.dismissAllPending() }
            }
        }
    }

    private fun scan(reportResult: Boolean) {
        if (currentState.isScanning) return
        setState { copy(isScanning = true) }
        viewModelScope.launch {
            val result = runCatching { scanner.scanNow() }.getOrNull()
            setState { copy(isScanning = false, permissionMissing = smsDetectionEnabled && !scanner.canScan()) }
            if (!reportResult) return@launch
            val message = when (result) {
                is ScanResult.Success -> when (result.newCount) {
                    0 -> "No new transactions"
                    1 -> "Found 1 new transaction"
                    else -> "Found ${result.newCount} new transactions"
                }
                ScanResult.Disabled -> "Turn on SMS detection in Settings first"
                ScanResult.PermissionMissing -> "SMS permission is off — allow it in Settings"
                null -> "Couldn't read messages right now"
            }
            sendEffect(ReviewEffect.ShowMessage(message))
        }
    }
}
