package com.example.expensetracking.core.automation.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.expensetracking.core.automation.AutomationScheduler
import com.example.expensetracking.core.automation.SmsImporter
import com.example.expensetracking.core.automation.TransactionNotifier
import com.example.expensetracking.core.domain.repository.DetectedTransactionRepository
import com.example.expensetracking.core.domain.repository.UserPreferencesRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

/** Fires once a day at the user's chosen time, then queues tomorrow's run. */
@HiltWorker
class DailyReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val preferencesRepository: UserPreferencesRepository,
    private val detectedRepository: DetectedTransactionRepository,
    private val importer: SmsImporter,
    private val notifier: TransactionNotifier,
    private val scheduler: AutomationScheduler,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val prefs = preferencesRepository.preferences.first()
        if (!prefs.dailyReminderEnabled) return Result.success()
        try {
            // Pick up anything that arrived since the last scan, so the count is current.
            importer.scanNow()
            notifier.notifyReminder(detectedRepository.observePendingCount().first())
        } finally {
            scheduler.scheduleNextReminder(prefs.reminderTime)
        }
        return Result.success()
    }
}
