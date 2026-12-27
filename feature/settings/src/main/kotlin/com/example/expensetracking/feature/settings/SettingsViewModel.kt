package com.example.expensetracking.feature.settings

import androidx.lifecycle.viewModelScope
import com.example.expensetracking.core.domain.repository.UserPreferencesRepository
import com.example.expensetracking.core.model.AutoLockTimeout
import com.example.expensetracking.core.model.ReminderTime
import com.example.expensetracking.core.model.UserPreferences
import com.example.expensetracking.core.ui.mvi.MviViewModel
import com.example.expensetracking.core.ui.mvi.UiEffect
import com.example.expensetracking.core.ui.mvi.UiIntent
import com.example.expensetracking.core.ui.mvi.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import com.example.expensetracking.core.domain.widget.HomeWidgetController
import javax.inject.Inject

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val showTimeoutPicker: Boolean = false,
    val showReminderTimePicker: Boolean = false,
    /** The launcher supports "Add widget to home screen" from inside the app. */
    val canPinWidget: Boolean = false,
) : UiState

sealed interface SettingsIntent : UiIntent {
    data class AppLockToggled(val enabled: Boolean) : SettingsIntent
    /** Sent by the screen after the user re-authenticated to turn the lock off. */
    data object DisableAppLockConfirmed : SettingsIntent
    data class TimeoutPickerVisibility(val visible: Boolean) : SettingsIntent
    data class TimeoutSelected(val timeout: AutoLockTimeout) : SettingsIntent
    /** Sent only after the SMS permission was granted (the screen asks for it). */
    data class SmsDetectionChanged(val enabled: Boolean) : SettingsIntent
    data class DetectionNotificationsChanged(val enabled: Boolean) : SettingsIntent
    data class DailyReminderChanged(val enabled: Boolean) : SettingsIntent
    data class ReminderTimePickerVisibility(val visible: Boolean) : SettingsIntent
    data class ReminderTimeSelected(val time: ReminderTime) : SettingsIntent
    data class UpiNotificationsChanged(val enabled: Boolean) : SettingsIntent
    data class BudgetAlertsChanged(val enabled: Boolean) : SettingsIntent
    data class BillRemindersChanged(val enabled: Boolean) : SettingsIntent
    data class RecurringRemindersChanged(val enabled: Boolean) : SettingsIntent
    data class WeeklySummaryChanged(val enabled: Boolean) : SettingsIntent
    data object AddWidgetToHomeScreen : SettingsIntent
}

sealed interface SettingsEffect : UiEffect {
    /** Turning protection off must be confirmed by the device owner. */
    data object RequestAuthToDisableLock : SettingsEffect
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val homeWidgets: HomeWidgetController,
) : MviViewModel<SettingsUiState, SettingsIntent, SettingsEffect>(SettingsUiState()) {

    init {
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs -> setState { copy(preferences = prefs) } }
        }
        setState { copy(canPinWidget = homeWidgets.canRequestPin()) }
    }

    override fun onIntent(intent: SettingsIntent) {
        when (intent) {
            is SettingsIntent.AppLockToggled -> if (intent.enabled) {
                viewModelScope.launch { preferencesRepository.setAppLockEnabled(true) }
            } else {
                sendEffect(SettingsEffect.RequestAuthToDisableLock)
            }
            SettingsIntent.DisableAppLockConfirmed ->
                viewModelScope.launch { preferencesRepository.setAppLockEnabled(false) }
            is SettingsIntent.TimeoutPickerVisibility -> setState { copy(showTimeoutPicker = intent.visible) }
            is SettingsIntent.TimeoutSelected -> {
                setState { copy(showTimeoutPicker = false) }
                viewModelScope.launch { preferencesRepository.setAutoLockTimeout(intent.timeout) }
            }
            is SettingsIntent.SmsDetectionChanged ->
                viewModelScope.launch { preferencesRepository.setSmsDetectionEnabled(intent.enabled) }
            is SettingsIntent.DetectionNotificationsChanged ->
                viewModelScope.launch { preferencesRepository.setDetectionNotificationsEnabled(intent.enabled) }
            is SettingsIntent.DailyReminderChanged ->
                viewModelScope.launch { preferencesRepository.setDailyReminderEnabled(intent.enabled) }
            is SettingsIntent.ReminderTimePickerVisibility -> setState { copy(showReminderTimePicker = intent.visible) }
            is SettingsIntent.UpiNotificationsChanged ->
                viewModelScope.launch { preferencesRepository.setUpiNotificationDetectionEnabled(intent.enabled) }
            is SettingsIntent.BudgetAlertsChanged ->
                viewModelScope.launch { preferencesRepository.setBudgetAlertsEnabled(intent.enabled) }
            is SettingsIntent.BillRemindersChanged ->
                viewModelScope.launch { preferencesRepository.setBillRemindersEnabled(intent.enabled) }
            is SettingsIntent.RecurringRemindersChanged ->
                viewModelScope.launch { preferencesRepository.setRecurringRemindersEnabled(intent.enabled) }
            is SettingsIntent.WeeklySummaryChanged ->
                viewModelScope.launch { preferencesRepository.setWeeklySummaryEnabled(intent.enabled) }
            SettingsIntent.AddWidgetToHomeScreen -> homeWidgets.requestPin()
            is SettingsIntent.ReminderTimeSelected -> {
                setState { copy(showReminderTimePicker = false) }
                viewModelScope.launch { preferencesRepository.setReminderTime(intent.time) }
            }
        }
    }
}
