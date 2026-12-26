package com.example.expensetracking.feature.settings.categories

import androidx.lifecycle.viewModelScope
import com.example.expensetracking.core.domain.repository.CategoryInput
import com.example.expensetracking.core.domain.repository.CategoryRepository
import com.example.expensetracking.core.model.Category
import com.example.expensetracking.core.model.CategoryPalette
import com.example.expensetracking.core.model.TransactionKind
import com.example.expensetracking.core.ui.mvi.MviViewModel
import com.example.expensetracking.core.ui.mvi.UiEffect
import com.example.expensetracking.core.ui.mvi.UiIntent
import com.example.expensetracking.core.ui.mvi.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CategoryDraft(
    val id: String? = null,
    val name: String = "",
    val emoji: String = "📦",
    val colorArgb: Long = CategoryPalette.colors.first(),
    val kind: TransactionKind = TransactionKind.EXPENSE,
    val isArchived: Boolean = false,
    val showNameError: Boolean = false,
)

data class CategoriesUiState(
    val categories: List<Category> = emptyList(),
    val draft: CategoryDraft? = null,
) : UiState

sealed interface CategoriesIntent : UiIntent {
    data object AddClicked : CategoriesIntent
    data class EditClicked(val category: Category) : CategoriesIntent
    data class DraftChanged(val draft: CategoryDraft) : CategoriesIntent
    data object SaveDraft : CategoriesIntent
    data object DismissDraft : CategoriesIntent
    data class ArchiveToggled(val id: String, val archived: Boolean) : CategoriesIntent
}

sealed interface CategoriesEffect : UiEffect

@HiltViewModel
class CategoriesViewModel @Inject constructor(
    private val repository: CategoryRepository,
) : MviViewModel<CategoriesUiState, CategoriesIntent, CategoriesEffect>(CategoriesUiState()) {

    init {
        viewModelScope.launch {
            repository.observeCategories(includeArchived = true).collect { setState { copy(categories = it) } }
        }
    }

    override fun onIntent(intent: CategoriesIntent) {
        when (intent) {
            CategoriesIntent.AddClicked -> setState {
                copy(draft = CategoryDraft(colorArgb = CategoryPalette.colors[categories.size % CategoryPalette.colors.size]))
            }
            is CategoriesIntent.EditClicked -> setState {
                copy(
                    draft = CategoryDraft(
                        id = intent.category.id,
                        name = intent.category.name,
                        emoji = intent.category.emoji,
                        colorArgb = intent.category.colorArgb,
                        kind = intent.category.kind,
                        isArchived = intent.category.isArchived,
                    ),
                )
            }
            is CategoriesIntent.DraftChanged -> setState {
                copy(draft = intent.draft.copy(name = intent.draft.name.take(30), emoji = intent.draft.emoji.take(8)))
            }
            CategoriesIntent.DismissDraft -> setState { copy(draft = null) }
            CategoriesIntent.SaveDraft -> save()
            is CategoriesIntent.ArchiveToggled -> {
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
            repository.save(CategoryInput(draft.id, draft.name, draft.emoji, draft.colorArgb, draft.kind))
        }
    }
}
