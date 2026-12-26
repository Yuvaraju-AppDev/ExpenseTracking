package com.example.expensetracking.core.automation

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.expensetracking.core.automation.work.DailyReminderWorker
import com.example.expensetracking.core.automation.work.InsightsWorker
import com.example.expensetracking.core.automation.work.SmsScanWorker
import com.example.expensetracking.core.model.ReminderTime
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * All WorkManager scheduling in one place. WorkManager keeps the schedule across app restarts
 * and reboots. Only work names go into its (unencrypted) database, never SMS or amounts.
 */
@Singleton
class AutomationScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val clock: Clock,
) {
    private val workManager: WorkManager get() = WorkManager.getInstance(context)

    /** Catch-up scan every 3 hours, for anything the live SMS receiver missed. */
    fun ensurePeriodicScan() {
        val request = PeriodicWorkRequestBuilder<SmsScanWorker>(3, TimeUnit.HOURS, 1, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        workManager.enqueueUniquePeriodicWork(WORK_PERIODIC_SCAN, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancelPeriodicScan() = workManager.cancelUniqueWork(WORK_PERIODIC_SCAN)

    /** Bills due, recurring payments due and the weekly summary: checked twice a day. */
    fun ensureInsightsCheck() {
        val request = PeriodicWorkRequestBuilder<InsightsWorker>(12, TimeUnit.HOURS, 2, TimeUnit.HOURS).build()
        workManager.enqueueUniquePeriodicWork(WORK_INSIGHTS, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun checkInsightsSoon() {
        workManager.enqueueUniqueWork(WORK_INSIGHTS_NOW, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<InsightsWorker>().build())
    }

    fun scanSoon() {
        workManager.enqueueUniqueWork(
            WORK_SCAN_NOW,
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<SmsScanWorker>().build(),
        )
    }

    /**
     * Schedules the next daily reminder. [replaceExisting] = true when the user changed the time;
     * on app start the already-scheduled reminder is kept.
     */
    fun scheduleReminder(time: ReminderTime, replaceExisting: Boolean) {
        val policy = if (replaceExisting) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        workManager.enqueueUniqueWork(WORK_REMINDER, policy, reminderRequest(time))
    }

    /** Called by the reminder worker itself: queue tomorrow's reminder behind the running one. */
    fun scheduleNextReminder(time: ReminderTime) {
        workManager.enqueueUniqueWork(WORK_REMINDER, ExistingWorkPolicy.APPEND_OR_REPLACE, reminderRequest(time))
    }

    fun cancelReminder() = workManager.cancelUniqueWork(WORK_REMINDER)

    private fun reminderRequest(time: ReminderTime) = OneTimeWorkRequestBuilder<DailyReminderWorker>()
        .setInitialDelay(delayUntil(ZonedDateTime.now(clock), time).toMillis(), TimeUnit.MILLISECONDS)
        .build()

    internal companion object {
        /** Time until the next [time] of day; never "today" again once it has passed or is just now. */
        fun delayUntil(now: ZonedDateTime, time: ReminderTime): Duration {
            var next = now.withHour(time.hour).withMinute(time.minute).withSecond(0).withNano(0)
            if (!next.isAfter(now.plusMinutes(1))) next = next.plusDays(1)
            return Duration.between(now, next)
        }

        private const val WORK_PERIODIC_SCAN = "sms_scan_periodic"
        private const val WORK_SCAN_NOW = "sms_scan_now"
        private const val WORK_REMINDER = "daily_reminder"
        private const val WORK_INSIGHTS = "insights_periodic"
        private const val WORK_INSIGHTS_NOW = "insights_now"
    }
}
