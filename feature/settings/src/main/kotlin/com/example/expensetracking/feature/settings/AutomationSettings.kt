package com.example.expensetracking.feature.settings

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.expensetracking.core.model.ReminderTime
import com.example.expensetracking.core.model.UserPreferences
import com.example.expensetracking.core.ui.component.SectionHeader
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Runtime-permission state and launchers for the automation settings. */
internal class AutomationPermissions(
    val hasSms: Boolean,
    val hasNotifications: Boolean,
    val hasNotificationAccess: Boolean,
    val openNotificationAccessSettings: () -> Unit,
    val requestSmsThenEnable: () -> Unit,
    val requestNotificationsThen: (then: () -> Unit) -> Unit,
    private val deniedDialog: @Composable () -> Unit,
) {
    @Composable
    fun DeniedDialogIfNeeded() = deniedDialog()
}

/** The listener lives in core:automation; referenced by name so this feature doesn't depend on it. */
private const val LISTENER_CLASS = "com.example.expensetracking.core.automation.receiver.UpiNotificationListener"

private fun Context.hasNotificationAccess(): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)

private fun Context.granted(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

private val notificationPermission: String? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.POST_NOTIFICATIONS else null

@Composable
internal fun rememberAutomationPermissions(onIntent: (SettingsIntent) -> Unit): AutomationPermissions {
    val context = LocalContext.current
    var hasSms by remember { mutableStateOf(context.granted(Manifest.permission.READ_SMS)) }
    var hasNotifications by remember { mutableStateOf(notificationPermission?.let(context::granted) ?: true) }
    var hasNotificationAccess by remember { mutableStateOf(context.hasNotificationAccess()) }
    var deniedMessage by remember { mutableStateOf<String?>(null) }
    var afterNotificationResult by remember { mutableStateOf<(() -> Unit)?>(null) }

    // The user may change permissions in system settings and come back.
    LifecycleResumeEffect(Unit) {
        hasSms = context.granted(Manifest.permission.READ_SMS)
        hasNotifications = notificationPermission?.let(context::granted) ?: true
        hasNotificationAccess = context.hasNotificationAccess()
        onPauseOrDispose { }
    }

    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        hasSms = context.granted(Manifest.permission.READ_SMS)
        hasNotifications = notificationPermission?.let(context::granted) ?: true
        if (result[Manifest.permission.READ_SMS] == true) {
            onIntent(SettingsIntent.SmsDetectionChanged(true))
        } else {
            deniedMessage = "SMS access is needed to find your bank alerts. Only messages from banks are " +
                "used; personal messages and OTPs are skipped, and nothing leaves your phone."
        }
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasNotifications = granted
        if (!granted) deniedMessage = "Without notification permission the app can't alert you or remind you."
        afterNotificationResult?.invoke()
        afterNotificationResult = null
    }

    return AutomationPermissions(
        hasSms = hasSms,
        hasNotifications = hasNotifications,
        hasNotificationAccess = hasNotificationAccess,
        openNotificationAccessSettings = {
            val component = ComponentName(context.packageName, LISTENER_CLASS).flattenToString()
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component)
            } else {
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            }
            runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        },
        requestSmsThenEnable = {
            if (context.granted(Manifest.permission.READ_SMS)) {
                onIntent(SettingsIntent.SmsDetectionChanged(true))
            } else {
                smsLauncher.launch(
                    listOfNotNull(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS, notificationPermission)
                        .toTypedArray(),
                )
            }
        },
        requestNotificationsThen = { then ->
            if (notificationPermission == null || context.granted(notificationPermission)) {
                then()
            } else {
                afterNotificationResult = then
                notificationLauncher.launch(notificationPermission)
            }
        },
        deniedDialog = {
            deniedMessage?.let { message ->
                AlertDialog(
                    onDismissRequest = { deniedMessage = null },
                    title = { Text("Permission needed") },
                    text = {
                        Text(
                            "$message\n\nIf you said no earlier, allow it from App info → Permissions. " +
                                "For apps installed from an APK, Android may first ask you to tap ⋮ → " +
                                "\"Allow restricted settings\" on the App info screen.",
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            deniedMessage = null
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }) { Text("Open App info") }
                    },
                    dismissButton = { TextButton(onClick = { deniedMessage = null }) { Text("Not now") } },
                )
            }
        },
    )
}

private val reminderFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

@Composable
internal fun AutomationSection(
    prefs: UserPreferences,
    permissions: AutomationPermissions,
    onIntent: (SettingsIntent) -> Unit,
    canPinWidget: Boolean = false,
) {
    SectionHeader("Automatic tracking")

    val toggleSms: (Boolean) -> Unit = { enable ->
        if (enable) permissions.requestSmsThenEnable() else onIntent(SettingsIntent.SmsDetectionChanged(false))
    }
    ListItem(
        headlineContent = { Text("Detect bank SMS") },
        supportingContent = {
            Text("Bank debit and credit alerts are listed under \"To review\" so you can add them with one tap. Read on this phone only.")
        },
        trailingContent = { Switch(checked = prefs.smsDetectionEnabled, onCheckedChange = toggleSms) },
        modifier = Modifier.clickable { toggleSms(!prefs.smsDetectionEnabled) },
    )
    if (prefs.smsDetectionEnabled && !permissions.hasSms) {
        WarningItem("SMS permission is off — tap to allow") { permissions.requestSmsThenEnable() }
    }
    if (prefs.smsDetectionEnabled) {
        val toggleNotify: (Boolean) -> Unit = { enable ->
            if (enable) {
                permissions.requestNotificationsThen { onIntent(SettingsIntent.DetectionNotificationsChanged(true)) }
            } else {
                onIntent(SettingsIntent.DetectionNotificationsChanged(false))
            }
        }
        ListItem(
            headlineContent = { Text("Notify me right after a payment") },
            supportingContent = { Text("With Add and Ignore buttons. Amounts are hidden on the lock screen.") },
            trailingContent = { Switch(checked = prefs.detectionNotificationsEnabled, onCheckedChange = toggleNotify) },
            modifier = Modifier.clickable { toggleNotify(!prefs.detectionNotificationsEnabled) },
        )
    }

    val toggleUpi: (Boolean) -> Unit = { enable ->
        onIntent(SettingsIntent.UpiNotificationsChanged(enable))
        if (enable && !permissions.hasNotificationAccess) permissions.openNotificationAccessSettings()
    }
    ListItem(
        headlineContent = { Text("Read UPI app notifications") },
        supportingContent = {
            Text(
                "Google Pay, PhonePe, Paytm, BHIM… \"Paid ₹40 to…\" alerts. Catches small payments that banks " +
                    "may stop sending SMS for (₹500 and under, from Jan 2027). Only these apps are read.",
            )
        },
        trailingContent = { Switch(checked = prefs.upiNotificationDetectionEnabled, onCheckedChange = toggleUpi) },
        modifier = Modifier.clickable { toggleUpi(!prefs.upiNotificationDetectionEnabled) },
    )
    if (prefs.upiNotificationDetectionEnabled && !permissions.hasNotificationAccess) {
        WarningItem("Notification access is off — tap to allow") { permissions.openNotificationAccessSettings() }
    }

    val toggleReminder: (Boolean) -> Unit = { enable ->
        if (enable) {
            permissions.requestNotificationsThen { onIntent(SettingsIntent.DailyReminderChanged(true)) }
        } else {
            onIntent(SettingsIntent.DailyReminderChanged(false))
        }
    }
    ListItem(
        headlineContent = { Text("Daily reminder") },
        supportingContent = { Text("Pick a time when you're usually free. Catches cash spends and small payments that send no SMS.") },
        trailingContent = { Switch(checked = prefs.dailyReminderEnabled, onCheckedChange = toggleReminder) },
        modifier = Modifier.clickable { toggleReminder(!prefs.dailyReminderEnabled) },
    )
    if (prefs.dailyReminderEnabled) {
        ListItem(
            headlineContent = { Text("Reminder time") },
            supportingContent = { Text("Every day at " + reminderFormat.format(LocalTime.of(prefs.reminderTime.hour, prefs.reminderTime.minute))) },
            modifier = Modifier.clickable { onIntent(SettingsIntent.ReminderTimePickerVisibility(true)) },
        )
    }
    if (!permissions.hasNotifications) {
        WarningItem("Notifications are off — tap to allow") { permissions.requestNotificationsThen { } }
    }

    SectionHeader("Alerts")
    AlertSwitch("Budget alerts", "At 80% and 100% of a category's monthly budget", prefs.budgetAlertsEnabled) {
        onIntent(SettingsIntent.BudgetAlertsChanged(it))
    }
    AlertSwitch("Card bill reminders", "From statement SMS: 3 days before, the day before and on the due date", prefs.billRemindersEnabled) {
        onIntent(SettingsIntent.BillRemindersChanged(it))
    }
    AlertSwitch("Recurring payment reminders", "Rent, EMI, OTT… the day before they're due", prefs.recurringRemindersEnabled) {
        onIntent(SettingsIntent.RecurringRemindersChanged(it))
    }
    AlertSwitch("Weekly summary", "Every Monday: what you spent last week", prefs.weeklySummaryEnabled) {
        onIntent(SettingsIntent.WeeklySummaryChanged(it))
    }

    SectionHeader("Home-screen widget")
    if (canPinWidget) {
        ListItem(
            headlineContent = { Text("Add widget to home screen") },
            supportingContent = { Text("Add an expense straight from your home screen. The widget shows no amounts or history") },
            modifier = Modifier.clickable { onIntent(SettingsIntent.AddWidgetToHomeScreen) },
        )
    }
}

@Composable
private fun AlertSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
        modifier = Modifier.clickable { onChange(!checked) },
    )
}

@Composable
private fun WarningItem(text: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(text) },
        leadingContent = { Icon(Icons.Filled.Warning, contentDescription = null) },
        colors = ListItemDefaults.colors(
            headlineColor = MaterialTheme.colorScheme.error,
            leadingIconColor = MaterialTheme.colorScheme.error,
        ),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReminderTimeDialog(initial: ReminderTime, onConfirm: (ReminderTime) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val pickerState = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = DateFormat.is24HourFormat(context),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remind me at") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                TimePicker(state = pickerState)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(ReminderTime(pickerState.hour, pickerState.minute)) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
