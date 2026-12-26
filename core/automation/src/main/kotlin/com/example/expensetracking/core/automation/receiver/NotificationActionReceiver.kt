package com.example.expensetracking.core.automation.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.expensetracking.core.automation.AppDeepLinks
import com.example.expensetracking.core.automation.TransactionNotifier
import com.example.expensetracking.core.common.ApplicationScope
import com.example.expensetracking.core.domain.repository.DetectedTransactionRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/** "Ignore" button on a detected-transaction notification, without opening the app. */
@AndroidEntryPoint
class NotificationActionReceiver : BroadcastReceiver() {

    @Inject lateinit var repository: DetectedTransactionRepository

    @Inject lateinit var notifier: TransactionNotifier

    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_IGNORE) return
        val id = intent.getStringExtra(AppDeepLinks.EXTRA_DETECTED_ID) ?: return
        val pending = goAsync()
        scope.launch {
            try {
                repository.dismiss(id)
                notifier.cancelDetected()
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_IGNORE = "com.example.expensetracking.action.IGNORE_DETECTED"
    }
}
