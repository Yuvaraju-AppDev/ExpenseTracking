package com.example.expensetracking.feature.lock

import com.example.expensetracking.core.ui.mvi.MviViewModel
import com.example.expensetracking.core.ui.mvi.UiEffect
import com.example.expensetracking.core.ui.mvi.UiIntent
import com.example.expensetracking.core.ui.mvi.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

data class LockUiState(
    val errorMessage: String? = null,
) : UiState

sealed interface LockIntent : UiIntent {
    data object AuthSucceeded : LockIntent
    data class AuthFailed(val message: String) : LockIntent
    data object AuthCancelled : LockIntent
    /** Only offered when the device itself has no screen lock to verify against. */
    data object ContinueWithoutDeviceLock : LockIntent
}

sealed interface LockEffect : UiEffect

@HiltViewModel
class LockViewModel @Inject constructor(
    private val appLockManager: AppLockManager,
) : MviViewModel<LockUiState, LockIntent, LockEffect>(LockUiState()) {

    override fun onIntent(intent: LockIntent) {
        when (intent) {
            LockIntent.AuthSucceeded, LockIntent.ContinueWithoutDeviceLock -> {
                setState { copy(errorMessage = null) }
                appLockManager.unlock()
            }
            is LockIntent.AuthFailed -> setState { copy(errorMessage = intent.message) }
            LockIntent.AuthCancelled -> setState { copy(errorMessage = null) }
        }
    }
}
