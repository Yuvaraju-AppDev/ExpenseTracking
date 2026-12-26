package com.example.expensetracking.core.data.repository

import com.example.expensetracking.core.datastore.PreferencesDataSource
import com.example.expensetracking.core.domain.repository.UserPreferencesRepository
import com.example.expensetracking.core.model.AutoLockTimeout
import com.example.expensetracking.core.model.ReminderTime
import com.example.expensetracking.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

internal class DefaultUserPreferencesRepository @Inject constructor(
    private val dataSource: PreferencesDataSource,
) : UserPreferencesRepository {
    override val preferences: Flow<UserPreferences> = dataSource.preferences
    override suspend fun setAppLockEnabled(enabled: Boolean) = dataSource.setAppLockEnabled(enabled)
    override suspend fun setAutoLockTimeout(timeout: AutoLockTimeout) = dataSource.setAutoLockTimeout(timeout)
    override suspend fun setLastUsedAccount(accountId: String) = dataSource.setLastUsedAccount(accountId)
    override suspend fun setSmsDetectionEnabled(enabled: Boolean) = dataSource.setSmsDetectionEnabled(enabled)
    override suspend fun setDetectionNotificationsEnabled(enabled: Boolean) =
        dataSource.setDetectionNotificationsEnabled(enabled)
    override suspend fun setDailyReminderEnabled(enabled: Boolean) = dataSource.setDailyReminderEnabled(enabled)
    override suspend fun setReminderTime(time: ReminderTime) = dataSource.setReminderTime(time)
    override suspend fun getSmsCheckpoint(): Long = dataSource.getSmsCheckpoint()
    override suspend fun setSmsCheckpoint(epochMillis: Long) = dataSource.setSmsCheckpoint(epochMillis)
    override suspend fun setUpiNotificationDetectionEnabled(enabled: Boolean) =
        dataSource.setUpiNotificationDetectionEnabled(enabled)
    override suspend fun setBudgetAlertsEnabled(enabled: Boolean) = dataSource.setBudgetAlertsEnabled(enabled)
    override suspend fun setBillRemindersEnabled(enabled: Boolean) = dataSource.setBillRemindersEnabled(enabled)
    override suspend fun setRecurringRemindersEnabled(enabled: Boolean) = dataSource.setRecurringRemindersEnabled(enabled)
    override suspend fun setWeeklySummaryEnabled(enabled: Boolean) = dataSource.setWeeklySummaryEnabled(enabled)
    override suspend fun setRecurringHidden(key: String, hidden: Boolean) = dataSource.setRecurringHidden(key, hidden)
    override suspend fun markAlertSent(key: String): Boolean = dataSource.markAlertSent(key)
}
