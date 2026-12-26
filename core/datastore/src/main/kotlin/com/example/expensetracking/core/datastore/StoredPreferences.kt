package com.example.expensetracking.core.datastore

import kotlinx.serialization.Serializable

/**
 * On-disk shape of the settings. The whole object is encrypted before it is written.
 * New fields need defaults so files written by older versions still load.
 */
@Serializable
internal data class StoredPreferences(
    val appLockEnabled: Boolean = true,
    val autoLockTimeoutSeconds: Int = 60,
    val lastUsedAccountId: String? = null,
    val smsDetectionEnabled: Boolean = false,
    val detectionNotificationsEnabled: Boolean = true,
    val dailyReminderEnabled: Boolean = false,
    val reminderMinuteOfDay: Int = 21 * 60,
    val smsCheckpointMillis: Long = 0,
    val upiNotificationDetectionEnabled: Boolean = false,
    val budgetAlertsEnabled: Boolean = true,
    val billRemindersEnabled: Boolean = true,
    val recurringRemindersEnabled: Boolean = true,
    val weeklySummaryEnabled: Boolean = true,
    val hiddenRecurringKeys: Set<String> = emptySet(),
    /** Alerts already shown ("budget|cat_food|2026-12|80"), so each one fires once. Newest last. */
    val sentAlertKeys: List<String> = emptyList(),
)
