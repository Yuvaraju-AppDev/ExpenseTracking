package com.example.expensetracking.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.expensetracking.core.domain.repository.DetectedTransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** App-wide UI state: the badge on the Review tab. */
@HiltViewModel
class AppViewModel @Inject constructor(
    detectedRepository: DetectedTransactionRepository,
) : ViewModel() {
    val pendingReviewCount: StateFlow<Int> = detectedRepository.observePendingCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
}
