package com.example.expensetracking.core.automation

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.example.expensetracking.core.domain.sms.BankSmsParser
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** One SMS as the phone stored it. */
data class RawSms(
    val sender: String,
    val body: String,
    /** When the phone received it. */
    val receivedAt: Long,
    /** When the bank's SMS centre sent it (same value in the inbox and in the live broadcast). */
    val sentAt: Long,
)

@Singleton
class SmsInboxReader @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    /**
     * Inbox messages received after [sinceMillis], oldest first. Only business senders are
     * returned; messages from people (phone numbers) are skipped without being kept.
     */
    fun readSince(sinceMillis: Long, maxMessages: Int = 2_000): List<RawSms> {
        if (!hasPermission()) return emptyList()
        val projection = arrayOf(
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.DATE_SENT,
        )
        val result = mutableListOf<RawSms>()
        try {
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                projection,
                "${Telephony.Sms.DATE} > ?",
                arrayOf(sinceMillis.toString()),
                "${Telephony.Sms.DATE} ASC",
            )?.use { cursor ->
                val address = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val body = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val date = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
                val dateSent = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE_SENT)
                while (cursor.moveToNext() && result.size < maxMessages) {
                    val sender = cursor.getString(address) ?: continue
                    if (!BankSmsParser.isBusinessSender(sender)) continue
                    result += RawSms(
                        sender = sender,
                        body = cursor.getString(body).orEmpty(),
                        receivedAt = cursor.getLong(date),
                        sentAt = cursor.getLong(dateSent),
                    )
                }
            }
        } catch (_: SecurityException) {
            // Permission revoked while reading.
        }
        return result
    }
}
