package com.example.expensetracking.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A transaction found in a bank SMS. Lives in the same SQLCipher-encrypted database
 * as everything else, so the message text is never stored in plain form.
 */
@Entity(
    tableName = "detected_transactions",
    indices = [Index("status"), Index("receivedAt"), Index("referenceNumber")],
)
data class DetectedTransactionEntity(
    /** Fingerprint of the SMS (sender + time + text), so the same SMS is never stored twice. */
    @PrimaryKey val id: String,
    val amountMinor: Long,
    val kind: String,
    val merchant: String?,
    val bankName: String?,
    val accountHint: String?,
    val channel: String,
    val referenceNumber: String?,
    val availableBalanceMinor: Long?,
    val sender: String,
    val messageBody: String,
    val receivedAt: Long,
    val suggestedAccountId: String?,
    val suggestedCategoryId: String?,
    val possibleDuplicate: Boolean,
    /** PENDING, ADDED or DISMISSED. Decided rows are kept so the SMS isn't offered again. */
    val status: String,
    /** The entry created from this detection, once added. */
    val transactionId: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val suggestedToAccountId: String? = null,
    val suggestedRefundOfId: String? = null,
    /** "SMS" or the UPI app's name. */
    val sourceApp: String? = null,
)
