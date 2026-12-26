package com.example.expensetracking.core.automation

import com.example.expensetracking.core.domain.insights.RecurringDetector
import com.example.expensetracking.core.domain.insights.WeeklySummaryCalculator
import com.example.expensetracking.core.domain.repository.BillReminderRepository
import com.example.expensetracking.core.domain.repository.TransactionRepository
import com.example.expensetracking.core.domain.repository.UserPreferencesRepository
import com.example.expensetracking.core.model.AccountType
import com.example.expensetracking.core.model.TransactionKind
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The twice-daily check: recurring payments due, card bills due, and the weekly summary.
 * Every alert is recorded (encrypted settings) so it is shown only once.
 */
@Singleton
class InsightsChecker @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val billRepository: BillReminderRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val notifier: TransactionNotifier,
    private val clock: Clock,
) {
    suspend fun run() {
        val prefs = preferencesRepository.preferences.first()
        val today = LocalDate.now(clock)
        val history = transactionRepository.observeTransactions(today.minusMonths(6).withDayOfMonth(1), today).first()

        if (prefs.recurringRemindersEnabled) {
            RecurringDetector.detect(history, today, prefs.hiddenRecurringKeys)
                .filter { !it.paidThisCycle && !it.nextDueDate.isBefore(today) && !it.nextDueDate.isAfter(today.plusDays(1)) }
                .forEach { payment ->
                    if (preferencesRepository.markAlertSent("recurring|${payment.key}|${payment.nextDueDate}")) {
                        notifier.notifyRecurringDue(payment, today)
                    }
                }
        }

        val bills = billRepository.pending()
        for (bill in bills) {
            // Paid automatically: a transfer to a credit card for at least the minimum, after the statement.
            val receivedOn = bill.receivedAt.atZone(clock.zone).toLocalDate()
            val paid = history.any { t ->
                t.kind == TransactionKind.TRANSFER &&
                    t.toAccount?.type == AccountType.CREDIT_CARD &&
                    !t.date.isBefore(receivedOn) &&
                    t.amount >= (bill.minimumDue ?: bill.totalDue)
            }
            when {
                paid -> billRepository.markPaid(bill.id)
                bill.dueDate.isBefore(today.minusDays(3)) -> billRepository.dismiss(bill.id)
                prefs.billRemindersEnabled -> {
                    val daysLeft = ChronoUnit.DAYS.between(today, bill.dueDate)
                    if (daysLeft in listOf(3L, 1L, 0L) && preferencesRepository.markAlertSent("bill|${bill.id}|$daysLeft")) {
                        notifier.notifyBillDue(bill, today)
                    }
                }
            }
        }

        // Weekly summary on Monday-Wednesday, once per week.
        if (prefs.weeklySummaryEnabled && today.dayOfWeek <= DayOfWeek.WEDNESDAY) {
            val week = "${today.get(IsoFields.WEEK_BASED_YEAR)}-W${today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}"
            val summary = WeeklySummaryCalculator.lastWeek(history, today)
            if (summary.count > 0 && preferencesRepository.markAlertSent("weekly|$week")) {
                notifier.notifyWeekly(summary)
            }
        }
    }
}
