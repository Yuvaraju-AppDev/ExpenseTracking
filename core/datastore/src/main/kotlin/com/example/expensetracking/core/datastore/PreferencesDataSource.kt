package com.example.expensetracking.core.datastore

import androidx.datastore.core.DataStore
import com.example.expensetracking.core.model.AutoLockTimeout
import com.example.expensetracking.core.model.ReminderTime
import com.example.expensetracking.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PreferencesDataSource @Inject internal constructor(
    private val dataStore: DataStore<StoredPreferences>,
) {
    val preferences: Flow<UserPreferences> = dataStore.data.map { stored ->
        UserPreferences(
            appLockEnabled = stored.appLockEnabled,
            autoLockTimeout = AutoLockTimeout.fromSeconds(stored.autoLockTimeoutSeconds),
            lastUsedAccountId = stored.lastUsedAccountId,
            smsDetectionEnabled = stored.smsDetectionEnabled,
            detectionNotificationsEnabled = stored.detectionNotificationsEnabled,
            dailyReminderEnabled = stored.dailyReminderEnabled,
            reminderTime = ReminderTime.fromMinuteOfDay(stored.reminderMinuteOfDay),
            upiNotificationDetectionEnabled = stored.upiNotificationDetectionEnabled,
            budgetAlertsEnabled = stored.budgetAlertsEnabled,
            billRemindersEnabled = stored.billRemindersEnabled,
            recurringRemindersEnabled = stored.recurringRemindersEnabled,
            weeklySummaryEnabled = stored.weeklySummaryEnabled,
            hiddenRecurringKeys = stored.hiddenRecurringKeys,
        )
    }

    suspend fun setAppLockEnabled(enabled: Boolean) = update { copy(appLockEnabled = enabled) }

    suspend fun setAutoLockTimeout(timeout: AutoLockTimeout) = update { copy(autoLockTimeoutSeconds = timeout.seconds) }

    suspend fun setLastUsedAccount(accountId: String) = update { copy(lastUsedAccountId = accountId) }

    /** Turning detection off also forgets the checkpoint, so turning it back on starts fresh. */
    suspend fun setSmsDetectionEnabled(enabled: Boolean) = update {
        copy(smsDetectionEnabled = enabled, smsCheckpointMillis = if (enabled) smsCheckpointMillis else 0)
    }

    suspend fun setDetectionNotificationsEnabled(enabled: Boolean) = update { copy(detectionNotificationsEnabled = enabled) }

    suspend fun setDailyReminderEnabled(enabled: Boolean) = update { copy(dailyReminderEnabled = enabled) }

    suspend fun setReminderTime(time: ReminderTime) = update { copy(reminderMinuteOfDay = time.minuteOfDay) }

    suspend fun getSmsCheckpoint(): Long = dataStore.data.first().smsCheckpointMillis

    suspend fun setSmsCheckpoint(epochMillis: Long) = update { copy(smsCheckpointMillis = epochMillis) }

    suspend fun setUpiNotificationDetectionEnabled(enabled: Boolean) = update { copy(upiNotificationDetectionEnabled = enabled) }

    suspend fun setBudgetAlertsEnabled(enabled: Boolean) = update { copy(budgetAlertsEnabled = enabled) }

    suspend fun setBillRemindersEnabled(enabled: Boolean) = update { copy(billRemindersEnabled = enabled) }

    suspend fun setRecurringRemindersEnabled(enabled: Boolean) = update { copy(recurringRemindersEnabled = enabled) }

    suspend fun setWeeklySummaryEnabled(enabled: Boolean) = update { copy(weeklySummaryEnabled = enabled) }

    suspend fun setRecurringHidden(key: String, hidden: Boolean) = update {
        copy(hiddenRecurringKeys = if (hidden) hiddenRecurringKeys + key else hiddenRecurringKeys - key)
    }

    /** Records [key] and returns true if it was not recorded before. */
    suspend fun markAlertSent(key: String): Boolean {
        var isNew = false
        update {
            if (key in sentAlertKeys) {
                this
            } else {
                isNew = true
                copy(sentAlertKeys = (sentAlertKeys + key).takeLast(MAX_ALERT_KEYS))
            }
        }
        return isNew
    }

    private suspend fun update(transform: StoredPreferences.() -> StoredPreferences) {
        dataStore.updateData { it.transform() }
    }

    private companion object {
        const val MAX_ALERT_KEYS = 300
    }
}
