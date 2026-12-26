package com.example.expensetracking.feature.settings.accounts

import androidx.lifecycle.viewModelScope
import com.example.expensetracking.core.domain.repository.AccountInput
import com.example.expensetracking.core.domain.repository.AccountRepository
import com.example.expensetracking.core.model.Account
import com.example.expensetracking.core.model.AccountType
import com.example.expensetracking.core.ui.mvi.MviViewModel
import com.example.expensetracking.core.ui.mvi.UiEffect
import com.example.expensetracking.core.ui.mvi.UiIntent
import com.example.expensetracking.core.ui.mvi.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AccountDraft(
    val id: String? = null,
    val name: String = "",
    val type: AccountType = AccountType.BANK,
    val emoji: String = AccountType.BANK.defaultEmoji,
    val lastFourDigits: String = "",
    val isArchived: Boolean = false,
    val showNameError: Boolean = false,
)

data class AccountsUiState(
    val accounts: List<Account> = emptyList(),
    val draft: AccountDraft? = null,
) : UiState

sealed interface AccountsIntent : UiIntent {
    data object AddClicked : AccountsIntent
    data class EditClicked(val account: Account) : AccountsIntent
    data class DraftChanged(val draft: AccountDraft) : AccountsIntent
    data object SaveDraft : AccountsIntent
    data object DismissDraft : AccountsIntent
    data class ArchiveToggled(val id: String, val archived: Boolean) : AccountsIntent
}

sealed interface AccountsEffect : UiEffect

@HiltViewModel
class AccountsViewModel @Inject constructor(
    private val repository: AccountRepository,
) : MviViewModel<AccountsUiState, AccountsIntent, AccountsEffect>(AccountsUiState()) {

    init {
        viewModelScope.launch {
            repository.observeAccounts(includeArchived = true).collect { setState { copy(accounts = it) } }
        }
    }

    override fun onIntent(intent: AccountsIntent) {
        when (intent) {
            AccountsIntent.AddClicked -> setState { copy(draft = AccountDraft()) }
            is AccountsIntent.EditClicked -> setState {
                copy(
                    draft = AccountDraft(
                        id = intent.account.id,
                        name = intent.account.name,
                        type = intent.account.type,
                        emoji = intent.account.emoji,
                        lastFourDigits = intent.account.lastFourDigits.orEmpty(),
                        isArchived = intent.account.isArchived,
                    ),
                )
            }
            is AccountsIntent.DraftChanged -> setState {
                val sanitized = intent.draft.copy(
                    name = intent.draft.name.take(MAX_NAME),
                    lastFourDigits = intent.draft.lastFourDigits.filter(Char::isDigit).take(4),
                    emoji = intent.draft.emoji.take(MAX_EMOJI_CHARS),
                )
                copy(draft = sanitized)
            }
            AccountsIntent.DismissDraft -> setState { copy(draft = null) }
            AccountsIntent.SaveDraft -> save()
            is AccountsIntent.ArchiveToggled -> {
                setState { copy(draft = null) }
                viewModelScope.launch { repository.setArchived(intent.id, intent.archived) }
            }
        }
    }

    private fun save() {
        val draft = currentState.draft ?: return
        if (draft.name.isBlank()) {
            setState { copy(draft = draft.copy(showNameError = true)) }
            return
        }
        setState { copy(draft = null) }
        viewModelScope.launch {
            repository.save(
                AccountInput(
                    id = draft.id,
                    name = draft.name,
                    type = draft.type,
                    emoji = draft.emoji,
                    lastFourDigits = draft.lastFourDigits.takeIf { it.length == 4 },
                ),
            )
        }
    }

    private companion object {
        const val MAX_NAME = 30
        const val MAX_EMOJI_CHARS = 8
    }
}
