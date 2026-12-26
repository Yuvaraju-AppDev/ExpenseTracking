package com.example.expensetracking.core.automation.receiver

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import com.example.expensetracking.core.automation.SmsImporter
import com.example.expensetracking.core.common.ApplicationScope
import com.example.expensetracking.core.domain.sms.UpiNotificationParser
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Reads payment notifications from UPI apps only (see [UpiNotificationParser.supportedApps]).
 * Every other app's notifications are ignored immediately and never stored.
 * The user grants this in system settings ("Notification access").
 */
@AndroidEntryPoint
class UpiNotificationListener : NotificationListenerService() {

    @Inject lateinit var importer: SmsImporter

    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val appName = appNameFor(sbn.packageName) ?: return
        val notification = sbn.notification ?: return
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (notification.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        val extras = notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()
        scope.launch { importer.importNotification(appName, title, text, sbn.postTime, sbn.packageName) }
    }

    private fun appNameFor(packageName: String): String? {
        UpiNotificationParser.supportedApps[packageName]?.let { return it }
        // Debug builds also accept `adb shell cmd notification post`, so the flow can be tested.
        val debuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        return if (debuggable && packageName == "com.android.shell") "Test (adb)" else null
    }

    companion object {
        fun hasAccess(context: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

        fun component(context: Context) = ComponentName(context, UpiNotificationListener::class.java)
    }
}
