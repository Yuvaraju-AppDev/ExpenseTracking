package com.example.expensetracking.core.model

data class UserPreferences(
    val appLockEnabled: Boolean = true,
    val autoLockTimeout: AutoLockTimeout = AutoLockTimeout.ONE_MINUTE,
    val lastUsedAccountId: String? = null,
    /** Read bank SMS on this phone and collect transactions for review. Off until the user opts in. */
    val smsDetectionEnabled: Boolean = false,
    /** Post a notification as soon as a new transaction is detected. */
    val detectionNotificationsEnabled: Boolean = true,
    /** A daily "time to update your expenses" nudge. */
    val dailyReminderEnabled: Boolean = false,
    val reminderTime: ReminderTime = ReminderTime.DEFAULT,
    /** Read payment notifications from UPI apps (GPay, PhonePe, Paytm, BHIM...). */
    val upiNotificationDetectionEnabled: Boolean = false,
    val budgetAlertsEnabled: Boolean = true,
    val billRemindersEnabled: Boolean = true,
    val recurringRemindersEnabled: Boolean = true,
    val weeklySummaryEnabled: Boolean = true,
    /** Recurring payments the user said aren't recurring. */
    val hiddenRecurringKeys: Set<String> = emptySet(),
)

/** Time of day for the daily reminder, in the phone's local time. */
data class ReminderTime(val hour: Int, val minute: Int) {
    init {
        require(hour in 0..23 && minute in 0..59) { "Invalid time $hour:$minute" }
    }

    val minuteOfDay: Int get() = hour * 60 + minute

    companion object {
        val DEFAULT = ReminderTime(21, 0)

        fun fromMinuteOfDay(value: Int): ReminderTime =
            if (value in 0 until 24 * 60) ReminderTime(value / 60, value % 60) else DEFAULT
    }
}

enum class AutoLockTimeout(val seconds: Int, val label: String) {
    IMMEDIATELY(0, "Immediately"),
    THIRTY_SECONDS(30, "After 30 seconds"),
    ONE_MINUTE(60, "After 1 minute"),
    FIVE_MINUTES(300, "After 5 minutes");

    companion object {
        fun fromSeconds(seconds: Int): AutoLockTimeout =
            entries.firstOrNull { it.seconds == seconds } ?: ONE_MINUTE
    }
}
