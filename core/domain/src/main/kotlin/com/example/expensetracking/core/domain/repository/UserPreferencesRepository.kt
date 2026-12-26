package com.example.expensetracking.core.domain.repository

import com.example.expensetracking.core.model.AutoLockTimeout
import com.example.expensetracking.core.model.ReminderTime
import com.example.expensetracking.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow

interface UserPreferencesRepository {
    val preferences: Flow<UserPreferences>

    suspend fun setAppLockEnabled(enabled: Boolean)

    suspend fun setAutoLockTimeout(timeout: AutoLockTimeout)

    suspend fun setLastUsedAccount(accountId: String)

    suspend fun setSmsDetectionEnabled(enabled: Boolean)

    suspend fun setDetectionNotificationsEnabled(enabled: Boolean)

    suspend fun setDailyReminderEnabled(enabled: Boolean)

    suspend fun setReminderTime(time: ReminderTime)

    /** Timestamp of the newest SMS already scanned; 0 = never scanned. */
    suspend fun getSmsCheckpoint(): Long

    suspend fun setSmsCheckpoint(epochMillis: Long)

    suspend fun setUpiNotificationDetectionEnabled(enabled: Boolean)

    suspend fun setBudgetAlertsEnabled(enabled: Boolean)

    suspend fun setBillRemindersEnabled(enabled: Boolean)

    suspend fun setRecurringRemindersEnabled(enabled: Boolean)

    suspend fun setWeeklySummaryEnabled(enabled: Boolean)

    suspend fun setRecurringHidden(key: String, hidden: Boolean)

    /** Remembers that an alert was shown. Returns false if it already was (so don't show it again). */
    suspend fun markAlertSent(key: String): Boolean
}
