package com.example.expensetracking.core.automation.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.example.expensetracking.core.automation.RawSms
import com.example.expensetracking.core.automation.SmsImporter
import com.example.expensetracking.core.common.ApplicationScope
import com.example.expensetracking.core.domain.sms.BankSmsParser
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Picks up a bank alert the moment it arrives, so the "add it?" notification shows right after
 * paying. The SMS text is handled in memory only; it is never put into WorkManager's database.
 */
@AndroidEntryPoint
class SmsReceiver : BroadcastReceiver() {

    @Inject lateinit var importer: SmsImporter

    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)?.filterNotNull().orEmpty()
        val now = System.currentTimeMillis()
        // A long SMS arrives as several parts from the same sender.
        val messages = parts
            .groupBy { it.originatingAddress.orEmpty() }
            .filterKeys { BankSmsParser.isBusinessSender(it) }
            .map { (sender, pieces) ->
                RawSms(
                    sender = sender,
                    body = pieces.joinToString("") { it.messageBody.orEmpty() },
                    receivedAt = now,
                    sentAt = pieces.first().timestampMillis,
                )
            }
        if (messages.isEmpty()) return

        val pending = goAsync()
        scope.launch {
            try {
                importer.importIncoming(messages)
            } finally {
                pending.finish()
            }
        }
    }
}
