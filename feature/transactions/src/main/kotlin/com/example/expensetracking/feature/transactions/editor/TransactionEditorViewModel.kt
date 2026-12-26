package com.example.expensetracking.feature.transactions.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.example.expensetracking.core.domain.insights.RefundMatcher
import com.example.expensetracking.core.domain.repository.AccountRepository
import com.example.expensetracking.core.domain.repository.CategoryRepository
import com.example.expensetracking.core.domain.repository.DetectedTransactionRepository
import com.example.expensetracking.core.domain.repository.TransactionRepository
import com.example.expensetracking.core.domain.repository.UserPreferencesRepository
import com.example.expensetracking.core.domain.usecase.SaveTransactionResult
import com.example.expensetracking.core.domain.usecase.SaveTransactionUseCase
import com.example.expensetracking.core.domain.usecase.TransactionFormError
import com.example.expensetracking.core.model.Account
import com.example.expensetracking.core.model.AmountInput
import com.example.expensetracking.core.model.Category
import com.example.expensetracking.core.model.Money
import com.example.expensetracking.core.model.Transaction
import com.example.expensetracking.core.model.TransactionKind
import com.example.expensetracking.core.ui.mvi.MviViewModel
import com.example.expensetracking.core.ui.mvi.UiEffect
import com.example.expensetracking.core.ui.mvi.UiIntent
import com.example.expensetracking.core.ui.mvi.UiState
import com.example.expensetracking.feature.transactions.TransactionEditorDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class TransactionEditorUiState(
    val transactionId: String? = null,
    val isLoading: Boolean = true,
    val kind: TransactionKind = TransactionKind.EXPENSE,
    val amountText: String = "",
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val selectedAccountId: String? = null,
    val selectedCategoryId: String? = null,
    /** Transfers: where the money went. */
    val toAccountId: String? = null,
    /** Income that gives money back for an expense. */
    val refundMode: Boolean = false,
    val refundOf: Transaction? = null,
    val refundCandidates: List<Transaction> = emptyList(),
    val showRefundPicker: Boolean = false,
    val date: LocalDate = LocalDate.now(),
    val note: String = "",
    val errors: Set<TransactionFormError> = emptySet(),
    val isSaving: Boolean = false,
    val showDatePicker: Boolean = false,
    val showDeleteConfirmation: Boolean = false,
    /** Set when this entry is being created from a detected bank SMS / UPI notification. */
    val detectedId: String? = null,
    val detectedSource: String? = null,
) : UiState {
    val isEditing: Boolean get() = transactionId != null

    /**
     * Expense categories for expenses (and for refunds, which give money back to one),
     * income categories for income, none for transfers.
     */
    val visibleCategories: List<Category>
        get() = when {
            kind == TransactionKind.TRANSFER -> emptyList()
            kind == TransactionKind.INCOME && refundMode -> categories.filter { it.kind == TransactionKind.EXPENSE }
            else -> categories.filter { it.kind == kind }
        }

    val toAccounts: List<Account> get() = accounts.filter { it.id != selectedAccountId }
}

sealed interface TransactionEditorIntent : UiIntent {
    data class KindChanged(val kind: TransactionKind) : TransactionEditorIntent
    data class AmountChanged(val text: String) : TransactionEditorIntent
    data class AccountSelected(val id: String) : TransactionEditorIntent
    data class ToAccountSelected(val id: String) : TransactionEditorIntent
    data class CategorySelected(val id: String) : TransactionEditorIntent
    data class RefundModeChanged(val enabled: Boolean) : TransactionEditorIntent
    data class RefundPickerVisibility(val visible: Boolean) : TransactionEditorIntent
    data class RefundOfSelected(val transaction: Transaction?) : TransactionEditorIntent
    data class DateSelected(val date: LocalDate) : TransactionEditorIntent
    data class NoteChanged(val note: String) : TransactionEditorIntent
    data class DatePickerVisibility(val visible: Boolean) : TransactionEditorIntent
    data class DeleteConfirmationVisibility(val visible: Boolean) : TransactionEditorIntent
    data object Save : TransactionEditorIntent
    data object Delete : TransactionEditorIntent
}

sealed interface TransactionEditorEffect : UiEffect {
    data object Saved : TransactionEditorEffect
    data object Deleted : TransactionEditorEffect
    data object NotFound : TransactionEditorEffect
}

@HiltViewModel
class TransactionEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val transactionRepository: TransactionRepository,
    accountRepository: AccountRepository,
    categoryRepository: CategoryRepository,
    preferencesRepository: UserPreferencesRepository,
    private val detectedRepository: DetectedTransactionRepository,
    private val saveTransaction: SaveTransactionUseCase,
) : MviViewModel<TransactionEditorUiState, TransactionEditorIntent, TransactionEditorEffect>(
    TransactionEditorUiState(),
) {
    private val route = savedStateHandle.toRoute<TransactionEditorDestination>()
    private val transactionId: String? = route.transactionId

    init {
        viewModelScope.launch {
            val existing = transactionId?.let { transactionRepository.getTransaction(it) }
            if (transactionId != null && existing == null) {
                sendEffect(TransactionEditorEffect.NotFound)
                return@launch
            }
            val lastAccount = preferencesRepository.preferences.first().lastUsedAccountId
            val template = route.copyFromId?.let { transactionRepository.getTransaction(it) }
            val detected = route.detectedId?.let { detectedRepository.get(it) }
            when {
                existing != null -> {
                    setState { fillFrom(existing).copy(transactionId = existing.id, date = existing.date) }
                    existing.refundOfId?.let { id -> transactionRepository.getTransaction(id) }?.let { original ->
                        setState { copy(refundOf = original) }
                    }
                }
                // A recurring payment: same details, today's date.
                template != null -> setState { fillFrom(template).copy(date = LocalDate.now(), refundMode = false) }
                detected != null -> {
                    val source = listOfNotNull(
                        detected.sourceApp?.takeIf { it != "SMS" } ?: "an SMS",
                        detected.bankName,
                        detected.accountHint?.let { "••$it" },
                        detected.channel.label,
                    )
                    val refundOf = detected.suggestedRefundOfId?.let { transactionRepository.getTransaction(it) }
                    setState {
                        copy(
                            detectedId = detected.id,
                            detectedSource = "From " + source.joinToString(" · "),
                            kind = detected.kind,
                            amountText = detected.amount.toEditableString(),
                            selectedAccountId = detected.suggestedAccountId ?: lastAccount,
                            selectedCategoryId = detected.suggestedCategoryId,
                            toAccountId = detected.suggestedToAccountId,
                            refundMode = refundOf != null,
                            refundOf = refundOf,
                            date = detected.receivedAt.atZone(ZoneId.systemDefault()).toLocalDate(),
                            note = when (detected.kind) {
                                TransactionKind.TRANSFER -> if (detected.channel.name == "ATM") "ATM cash withdrawal" else "Credit card bill"
                                else -> detected.merchant.orEmpty()
                            }.take(SaveTransactionUseCase.MAX_NOTE_LENGTH),
                        )
                    }
                }
                else -> setState { copy(selectedAccountId = lastAccount) }
            }

            // Archived items stay hidden from the pickers, unless this entry already uses them.
            combine(
                accountRepository.observeAccounts(includeArchived = true),
                categoryRepository.observeCategories(includeArchived = true),
            ) { accounts, categories -> accounts to categories }
                .collect { (accounts, categories) ->
                    setState {
                        val accountId = selectedAccountId
                            ?.takeIf { id -> accounts.any { it.id == id && (!it.isArchived || isEditing) } }
                            ?: accounts.firstOrNull { !it.isArchived }?.id
                        copy(
                            isLoading = false,
                            accounts = accounts.filter { !it.isArchived || it.id == accountId || it.id == toAccountId },
                            categories = categories.filter {
                                it.kind != TransactionKind.TRANSFER && (!it.isArchived || it.id == selectedCategoryId)
                            },
                            selectedAccountId = accountId,
                        )
                    }
                }
        }
    }

    private fun TransactionEditorUiState.fillFrom(t: Transaction) = copy(
        kind = t.kind,
        amountText = t.amount.toEditableString(),
        selectedAccountId = t.account.id,
        selectedCategoryId = t.category.id.takeIf { t.kind != TransactionKind.TRANSFER },
        toAccountId = t.toAccount?.id,
        refundMode = t.isRefund,
        note = t.note,
    )

    override fun onIntent(intent: TransactionEditorIntent) {
        when (intent) {
            is TransactionEditorIntent.KindChanged -> setState {
                val next = copy(
                    kind = intent.kind,
                    refundMode = refundMode && intent.kind == TransactionKind.INCOME,
                    refundOf = refundOf.takeIf { intent.kind == TransactionKind.INCOME },
                )
                // A category picked for the other kind no longer applies.
                next.copy(selectedCategoryId = selectedCategoryId.takeIf { id -> next.visibleCategories.any { it.id == id } })
            }
            is TransactionEditorIntent.AmountChanged -> {
                val sanitized = AmountInput.sanitize(intent.text) ?: return
                setState { copy(amountText = sanitized, errors = errors - TransactionFormError.INVALID_AMOUNT) }
            }
            is TransactionEditorIntent.AccountSelected -> setState {
                copy(
                    selectedAccountId = intent.id,
                    toAccountId = toAccountId.takeIf { it != intent.id },
                    errors = errors - TransactionFormError.MISSING_ACCOUNT - TransactionFormError.SAME_ACCOUNT,
                )
            }
            is TransactionEditorIntent.ToAccountSelected -> setState {
                copy(toAccountId = intent.id, errors = errors - TransactionFormError.MISSING_TO_ACCOUNT - TransactionFormError.SAME_ACCOUNT)
            }
            is TransactionEditorIntent.CategorySelected ->
                setState { copy(selectedCategoryId = intent.id, errors = errors - TransactionFormError.MISSING_CATEGORY) }
            is TransactionEditorIntent.RefundModeChanged -> setState {
                val next = copy(refundMode = intent.enabled, refundOf = refundOf.takeIf { intent.enabled })
                next.copy(selectedCategoryId = selectedCategoryId.takeIf { id -> next.visibleCategories.any { it.id == id } })
            }
            is TransactionEditorIntent.RefundPickerVisibility -> {
                setState { copy(showRefundPicker = intent.visible) }
                if (intent.visible) loadRefundCandidates()
            }
            is TransactionEditorIntent.RefundOfSelected -> setState {
                val original = intent.transaction
                copy(
                    refundOf = original,
                    showRefundPicker = false,
                    selectedCategoryId = original?.category?.id ?: selectedCategoryId,
                    note = if (note.isBlank() && original != null) "Refund: ${original.note.ifBlank { original.category.name }}".take(SaveTransactionUseCase.MAX_NOTE_LENGTH) else note,
                    errors = errors - TransactionFormError.MISSING_CATEGORY,
                )
            }
            is TransactionEditorIntent.DateSelected -> setState { copy(date = intent.date, showDatePicker = false) }
            is TransactionEditorIntent.NoteChanged -> {
                if (intent.note.length > SaveTransactionUseCase.MAX_NOTE_LENGTH) return
                setState { copy(note = intent.note, errors = errors - TransactionFormError.NOTE_TOO_LONG) }
            }
            is TransactionEditorIntent.DatePickerVisibility -> setState { copy(showDatePicker = intent.visible) }
            is TransactionEditorIntent.DeleteConfirmationVisibility ->
                setState { copy(showDeleteConfirmation = intent.visible) }
            TransactionEditorIntent.Save -> save()
            TransactionEditorIntent.Delete -> delete()
        }
    }

    private fun loadRefundCandidates() {
        val s = currentState
        viewModelScope.launch {
            val expenses = transactionRepository.observeTransactions(s.date.minusDays(90), s.date).first()
            val amount = Money.parseOrNull(s.amountText) ?: Money(1)
            setState { copy(refundCandidates = RefundMatcher.candidates(expenses, amount, s.date).take(30)) }
        }
    }

    private fun save() {
        val s = currentState
        if (s.isSaving) return
        setState { copy(isSaving = true) }
        viewModelScope.launch {
            val result = saveTransaction(
                id = s.transactionId,
                amountText = s.amountText,
                kind = s.kind,
                accountId = s.selectedAccountId,
                categoryId = s.selectedCategoryId,
                date = s.date,
                note = s.note,
                toAccountId = s.toAccountId,
                refundOfId = s.refundOf?.id.takeIf { s.refundMode },
            )
            when (result) {
                is SaveTransactionResult.Saved -> {
                    s.detectedId?.let { detectedRepository.markAdded(it, result.id) }
                    sendEffect(TransactionEditorEffect.Saved)
                }
                is SaveTransactionResult.Invalid -> setState { copy(isSaving = false, errors = result.errors) }
            }
        }
    }

    private fun delete() {
        val id = currentState.transactionId ?: return
        setState { copy(showDeleteConfirmation = false) }
        viewModelScope.launch {
            transactionRepository.delete(id)
            sendEffect(TransactionEditorEffect.Deleted)
        }
    }
}
