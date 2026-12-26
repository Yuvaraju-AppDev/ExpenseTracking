package com.example.expensetracking.core.automation

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.expensetracking.core.automation.receiver.NotificationActionReceiver
import com.example.expensetracking.core.model.BillReminder
import com.example.expensetracking.core.model.BudgetStatus
import com.example.expensetracking.core.model.DetectedTransaction
import com.example.expensetracking.core.model.RecurringPayment
import com.example.expensetracking.core.model.WeeklySummary
import com.example.expensetracking.core.model.Money
import com.example.expensetracking.core.model.TransactionKind
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Currency
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Notifications for detected transactions and the daily reminder.
 *
 * Amounts are banking details, so every notification is VISIBILITY_PRIVATE: on a locked
 * screen only the neutral "public version" is shown, the details appear after unlocking.
 */
@Singleton
class TransactionNotifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val manager = NotificationManagerCompat.from(context)

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val system = context.getSystemService(NotificationManager::class.java)
        system.createNotificationChannel(
            NotificationChannel(CHANNEL_DETECTED, "Detected transactions", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "A payment or credit was found in a bank SMS"
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            },
        )
        system.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, "Budgets, bills and summaries", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Budget limits, card bills due, recurring payments and the weekly summary"
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            },
        )
        system.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDER, "Daily reminder", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "A daily nudge to log your expenses"
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            },
        )
    }

    fun canNotify(): Boolean {
        val permitted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return permitted && manager.areNotificationsEnabled()
    }

    @SuppressLint("MissingPermission") // Checked by canNotify().
    fun notifyDetected(newOnes: List<DetectedTransaction>, pendingCount: Int) {
        if (newOnes.isEmpty() || !canNotify()) return
        val builder = baseBuilder(CHANNEL_DETECTED)
            .setPublicVersion(publicVersion(CHANNEL_DETECTED, "New transaction detected", "Unlock to review it"))

        if (newOnes.size == 1 && pendingCount <= 1) {
            val item = newOnes.single()
            val verb = if (item.kind == TransactionKind.EXPENSE) "paid" else "received"
            val party = item.merchant?.let { if (item.kind == TransactionKind.EXPENSE) " to $it" else " from $it" }.orEmpty()
            val source = listOfNotNull(item.bankName, item.accountHint?.let { "••$it" }).joinToString(" ")
            builder
                .setContentTitle("${formatMoney(item.amount)} $verb$party")
                .setContentText(listOf(source, "Tap to add it").filter { it.isNotBlank() }.joinToString(" · "))
                .setContentIntent(openApp(AppDeepLinks.TARGET_ADD_DETECTED, item.id, requestCode = 1))
                .addAction(0, "Add", openApp(AppDeepLinks.TARGET_ADD_DETECTED, item.id, requestCode = 2))
                .addAction(0, "Ignore", ignoreAction(item.id))
        } else {
            val style = NotificationCompat.InboxStyle()
            newOnes.take(5).forEach { item ->
                val sign = if (item.kind == TransactionKind.EXPENSE) "−" else "+"
                style.addLine("$sign${formatMoney(item.amount)}  ${item.merchant ?: item.bankName ?: "Bank"}")
            }
            builder
                .setContentTitle("$pendingCount transactions to review")
                .setContentText("Tap to add them to your expenses")
                .setStyle(style)
                .setNumber(pendingCount)
                .setContentIntent(openApp(AppDeepLinks.TARGET_REVIEW, null, requestCode = 3))
        }
        manager.notify(ID_DETECTED, builder.build())
    }

    @SuppressLint("MissingPermission")
    fun notifyReminder(pendingCount: Int) {
        if (!canNotify()) return
        val builder = baseBuilder(CHANNEL_REMINDER)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPublicVersion(publicVersion(CHANNEL_REMINDER, "Time to update your expenses", "Takes a minute"))
        if (pendingCount > 0) {
            builder
                .setContentTitle("Time to update your expenses")
                .setContentText(if (pendingCount == 1) "1 transaction is waiting for review" else "$pendingCount transactions are waiting for review")
                .setContentIntent(openApp(AppDeepLinks.TARGET_REVIEW, null, requestCode = 4))
                .addAction(0, "Review", openApp(AppDeepLinks.TARGET_REVIEW, null, requestCode = 5))
        } else {
            builder
                .setContentTitle("Did you spend anything today?")
                .setContentText("Cash and small payments don't always send an SMS — add them now")
                .setContentIntent(openApp(AppDeepLinks.TARGET_NEW_ENTRY, null, requestCode = 6))
                .addAction(0, "Add expense", openApp(AppDeepLinks.TARGET_NEW_ENTRY, null, requestCode = 7))
        }
        manager.notify(ID_REMINDER, builder.build())
    }

    fun cancelDetected() = manager.cancel(ID_DETECTED)

    @SuppressLint("MissingPermission")
    fun notifyBudget(status: BudgetStatus, levelPercent: Int) {
        if (!canNotify()) return
        val title = if (levelPercent >= 100) {
            "${status.category.emoji} ${status.category.name} budget exceeded"
        } else {
            "${status.category.emoji} $levelPercent% of ${status.category.name} budget used"
        }
        val text = "${formatMoney(status.spent)} of ${formatMoney(status.limit)} this month"
        post(ID_BUDGET_BASE + status.category.id.hashCode() % 1000, alert(title, text, openApp(AppDeepLinks.TARGET_BUDGETS, null, 10)))
    }

    @SuppressLint("MissingPermission")
    fun notifyBillStatement(bill: BillReminder) {
        if (!canNotify()) return
        val card = listOfNotNull(bill.bankName, bill.cardHint?.let { "••$it" }).joinToString(" ").ifBlank { "Card" }
        val minimum = bill.minimumDue?.let { " (minimum ${formatMoney(it)})" }.orEmpty()
        post(
            ID_BILL_BASE + bill.id.hashCode() % 1000,
            alert("$card bill: ${formatMoney(bill.totalDue)}", "Due ${dueText(bill.dueDate)}$minimum", openApp(AppDeepLinks.TARGET_REVIEW, null, 11)),
        )
    }

    @SuppressLint("MissingPermission")
    fun notifyBillDue(bill: BillReminder, today: LocalDate) {
        if (!canNotify()) return
        val card = listOfNotNull(bill.bankName, bill.cardHint?.let { "••$it" }).joinToString(" ").ifBlank { "Card" }
        val days = java.time.temporal.ChronoUnit.DAYS.between(today, bill.dueDate)
        val whenText = when (days) {
            0L -> "today"
            1L -> "tomorrow"
            else -> "in $days days"
        }
        post(
            ID_BILL_BASE + bill.id.hashCode() % 1000,
            alert(
                "$card bill due $whenText",
                "${formatMoney(bill.totalDue)} due ${dueText(bill.dueDate)}. Pay on time to avoid interest and late fees.",
                openApp(AppDeepLinks.TARGET_REVIEW, null, 12),
            ),
        )
    }

    @SuppressLint("MissingPermission")
    fun notifyRecurringDue(payment: RecurringPayment, today: LocalDate) {
        if (!canNotify()) return
        val whenText = when (payment.nextDueDate) {
            today -> "due today"
            today.plusDays(1) -> "due tomorrow"
            else -> "due ${dueText(payment.nextDueDate)}"
        }
        val add = openTransactionCopy(payment.lastTransactionId, 13 + payment.key.hashCode() % 1000)
        val notification = baseBuilder(CHANNEL_ALERTS)
            .setPublicVersion(publicVersion(CHANNEL_ALERTS, "Payment due", "Unlock to see details"))
            .setContentTitle("${payment.category.emoji} ${payment.title} $whenText")
            .setContentText("Usually ${formatMoney(payment.amount)} from ${payment.account.displayName}. Tap to add it once paid.")
            .setContentIntent(add)
            .addAction(0, "Add it", add)
            .build()
        post(ID_RECURRING_BASE + payment.key.hashCode() % 1000, notification)
    }

    @SuppressLint("MissingPermission")
    fun notifyWeekly(summary: WeeklySummary) {
        if (!canNotify() || summary.count == 0) return
        val change = summary.previousWeekSpent.takeIf { it.isPositive }?.let { prev ->
            val pct = ((summary.spent.minorUnits - prev.minorUnits) * 100 / prev.minorUnits).toInt()
            when {
                pct > 0 -> " · $pct% more than the week before"
                pct < 0 -> " · ${-pct}% less than the week before"
                else -> " · same as the week before"
            }
        }.orEmpty()
        val top = summary.topCategory?.let { "Top: ${it.emoji} ${it.name} ${formatMoney(summary.topCategorySpent)}" }.orEmpty()
        val notification = baseBuilder(CHANNEL_ALERTS)
            .setPublicVersion(publicVersion(CHANNEL_ALERTS, "Your weekly summary", "Unlock to see it"))
            .setContentTitle("Last week you spent ${formatMoney(summary.spent)}")
            .setContentText(top + change)
            .setStyle(NotificationCompat.BigTextStyle().bigText("${summary.count} expenses. $top$change"))
            .setContentIntent(openApp(AppDeepLinks.TARGET_OVERVIEW, null, 14))
            .build()
        post(ID_WEEKLY, notification)
    }

    private fun alert(title: String, text: String, intent: PendingIntent) = baseBuilder(CHANNEL_ALERTS)
        .setPublicVersion(publicVersion(CHANNEL_ALERTS, "Expense Tracker", "Unlock to see details"))
        .setContentTitle(title)
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setContentIntent(intent)
        .build()

    @SuppressLint("MissingPermission")
    private fun post(id: Int, notification: android.app.Notification) = manager.notify(id, notification)

    private fun dueText(date: LocalDate): String = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()).format(date)

    private fun openTransactionCopy(transactionId: String, requestCode: Int): PendingIntent {
        val intent = (context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent()).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AppDeepLinks.EXTRA_TARGET, AppDeepLinks.TARGET_COPY_TRANSACTION)
            putExtra(AppDeepLinks.EXTRA_TRANSACTION_ID, transactionId)
        }
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun baseBuilder(channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_stat_expense)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setAutoCancel(true)
        .setOnlyAlertOnce(true)

    private fun publicVersion(channel: String, title: String, text: String) =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_expense)
            .setContentTitle(title)
            .setContentText(text)
            .build()

    internal fun openApp(target: String, detectedId: String?, requestCode: Int): PendingIntent {
        val intent = (context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent()).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AppDeepLinks.EXTRA_TARGET, target)
            detectedId?.let { putExtra(AppDeepLinks.EXTRA_DETECTED_ID, it) }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun ignoreAction(detectedId: String): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_IGNORE
            putExtra(AppDeepLinks.EXTRA_DETECTED_ID, detectedId)
        }
        return PendingIntent.getBroadcast(context, 8, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun formatMoney(money: Money): String {
        val format = NumberFormat.getCurrencyInstance(Locale.Builder().setLanguage("en").setRegion("IN").build()).apply {
            currency = Currency.getInstance("INR")
            val digits = if (money.minorUnits % 100 == 0L) 0 else 2
            minimumFractionDigits = digits
            maximumFractionDigits = digits
        }
        return format.format(money.toBigDecimal())
    }

    private companion object {
        const val CHANNEL_DETECTED = "detected_transactions"
        const val CHANNEL_REMINDER = "daily_reminder"
        const val CHANNEL_ALERTS = "alerts"
        const val ID_DETECTED = 1001
        const val ID_REMINDER = 1002
        const val ID_WEEKLY = 1003
        const val ID_BUDGET_BASE = 2000
        const val ID_BILL_BASE = 4000
        const val ID_RECURRING_BASE = 6000
    }
}
