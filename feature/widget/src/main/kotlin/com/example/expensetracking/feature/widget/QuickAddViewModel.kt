package com.example.expensetracking.feature.widget

import androidx.lifecycle.viewModelScope
import com.example.expensetracking.core.domain.repository.AccountRepository
import com.example.expensetracking.core.domain.repository.CategoryRepository
import com.example.expensetracking.core.domain.repository.UserPreferencesRepository
import com.example.expensetracking.core.domain.sms.CategorySuggester
import com.example.expensetracking.core.domain.usecase.SaveTransactionResult
import com.example.expensetracking.core.domain.usecase.SaveTransactionUseCase
import com.example.expensetracking.core.domain.usecase.TransactionFormError
import com.example.expensetracking.core.model.Account
import com.example.expensetracking.core.model.AmountInput
import com.example.expensetracking.core.model.Category
import com.example.expensetracking.core.model.PaymentChannel
import com.example.expensetracking.core.model.TRANSFER_CATEGORY_ID
import com.example.expensetracking.core.model.TransactionKind
import com.example.expensetracking.core.ui.mvi.MviViewModel
import com.example.expensetracking.core.ui.mvi.UiEffect
import com.example.expensetracking.core.ui.mvi.UiIntent
import com.example.expensetracking.core.ui.mvi.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/**
 * The quick-add popup only *writes* an expense. It loads nothing but the names it needs for the
 * pickers (accounts and categories) — no amounts, totals or past entries.
 */
data class QuickAddUiState(
    val amountText: String = "",
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val accountId: String? = null,
    val categoryId: String? = null,
    /** True once the user picked a category, so typing "For" no longer changes it. */
    val categoryPickedByUser: Boolean = false,
    val note: String = "",
    val errors: Set<TransactionFormError> = emptySet(),
    val isSaving: Boolean = false,
) : UiState

sealed interface QuickAddIntent : UiIntent {
    data class AmountChanged(val text: String) : QuickAddIntent
    data class AccountSelected(val id: String) : QuickAddIntent
    data class CategorySelected(val id: String) : QuickAddIntent
    data class NoteChanged(val text: String) : QuickAddIntent
    data object Save : QuickAddIntent
}

sealed interface QuickAddEffect : UiEffect {
    data class Saved(val categoryName: String) : QuickAddEffect
}

@HiltViewModel
class QuickAddViewModel @Inject constructor(
    accountRepository: AccountRepository,
    categoryRepository: CategoryRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val saveTransaction: SaveTransactionUseCase,
    private val clock: Clock,
) : MviViewModel<QuickAddUiState, QuickAddIntent, QuickAddEffect>(QuickAddUiState()) {

    init {
        viewModelScope.launch {
            val lastAccountId = preferencesRepository.preferences.first().lastUsedAccountId
            combine(
                accountRepository.observeAccounts(),
                categoryRepository.observeCategories(),
            ) { accounts, categories ->
                accounts to categories.filter { it.kind == TransactionKind.EXPENSE && it.id != TRANSFER_CATEGORY_ID }
            }.collect { (accounts, categories) ->
                setState {
                    copy(
                        accounts = accounts,
                        categories = categories,
                        accountId = accountId?.takeIf { id -> accounts.any { it.id == id } }
                            ?: lastAccountId?.takeIf { id -> accounts.any { it.id == id } }
                            ?: accounts.firstOrNull()?.id,
                    )
                }
            }
        }
    }

    override fun onIntent(intent: QuickAddIntent) {
        when (intent) {
            is QuickAddIntent.AmountChanged -> {
                val sanitized = AmountInput.sanitize(intent.text) ?: return
                setState { copy(amountText = sanitized, errors = errors - TransactionFormError.INVALID_AMOUNT) }
            }
            is QuickAddIntent.AccountSelected ->
                setState { copy(accountId = intent.id, errors = errors - TransactionFormError.MISSING_ACCOUNT) }
            is QuickAddIntent.CategorySelected ->
                setState {
                    copy(categoryId = intent.id, categoryPickedByUser = true, errors = errors - TransactionFormError.MISSING_CATEGORY)
                }
            is QuickAddIntent.NoteChanged -> setState {
                // "Swiggy" → Food & Dining, until the user picks a category themselves.
                val suggested = if (categoryPickedByUser) null else {
                    CategorySuggester.suggest(TransactionKind.EXPENSE, intent.text, "", PaymentChannel.OTHER)
                        ?.takeIf { id -> categories.any { it.id == id } }
                }
                copy(
                    note = intent.text,
                    categoryId = suggested ?: categoryId.takeIf { categoryPickedByUser },
                    errors = errors - TransactionFormError.NOTE_TOO_LONG,
                )
            }
            QuickAddIntent.Save -> save()
        }
    }

    private fun save() {
        val form = currentState
        if (form.isSaving) return
        setState { copy(isSaving = true) }
        viewModelScope.launch {
            val result = saveTransaction(
                id = null,
                amountText = form.amountText,
                kind = TransactionKind.EXPENSE,
                accountId = form.accountId,
                categoryId = form.categoryId,
                date = LocalDate.now(clock),
                note = form.note,
            )
            when (result) {
                is SaveTransactionResult.Saved -> {
                    val name = form.categories.firstOrNull { it.id == form.categoryId }?.name.orEmpty()
                    sendEffect(QuickAddEffect.Saved(name))
                }
                is SaveTransactionResult.Invalid -> setState { copy(isSaving = false, errors = result.errors) }
            }
        }
    }
}
