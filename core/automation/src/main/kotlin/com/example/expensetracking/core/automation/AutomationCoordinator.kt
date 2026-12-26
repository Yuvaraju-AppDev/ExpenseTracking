package com.example.expensetracking.core.automation

import android.content.Context
import com.example.expensetracking.core.automation.quickadd.QuickAddWidgetProvider
import com.example.expensetracking.core.common.ApplicationScope
import com.example.expensetracking.core.domain.repository.DetectedTransactionRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import com.example.expensetracking.core.domain.repository.UserPreferencesRepository
import com.example.expensetracking.core.model.ReminderTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the background work in line with the settings: the Settings screen only changes
 * preferences, and this class (started from Application.onCreate) schedules or cancels work.
 */
@Singleton
class AutomationCoordinator @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val scheduler: AutomationScheduler,
    private val notifier: TransactionNotifier,
    private val budgetWatcher: BudgetWatcher,
    private val detectedRepository: DetectedTransactionRepository,
    @param:ApplicationContext private val context: Context,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private data class Config(val smsEnabled: Boolean, val reminderEnabled: Boolean, val reminderTime: ReminderTime)

    fun start() {
        notifier.ensureChannels()
        scheduler.ensureInsightsCheck()
        scheduler.checkInsightsSoon()
        budgetWatcher.start(scope)
        // Keep the home-screen widget's "Review (n)" in step.
        scope.launch {
            detectedRepository.observePendingCount().distinctUntilChanged().collect { count ->
                QuickAddWidgetProvider.refresh(context, count)
            }
        }
        scope.launch {
            var previous: Config? = null
            preferencesRepository.preferences
                .map { Config(it.smsDetectionEnabled, it.dailyReminderEnabled, it.reminderTime) }
                .distinctUntilChanged()
                .collect { config ->
                    if (config.smsEnabled) {
                        scheduler.ensurePeriodicScan()
                        // On app start and right after opting in: look at the inbox straight away.
                        if (previous?.smsEnabled != true) scheduler.scanSoon()
                    } else {
                        scheduler.cancelPeriodicScan()
                    }

                    if (config.reminderEnabled) {
                        val changed = previous != null &&
                            (previous?.reminderEnabled != true || previous?.reminderTime != config.reminderTime)
                        scheduler.scheduleReminder(config.reminderTime, replaceExisting = changed)
                    } else {
                        scheduler.cancelReminder()
                    }
                    previous = config
                }
        }
    }
}
