package com.example.expensetracking.core.model

import java.time.Instant

/**
 * A payment or credit found in a bank SMS, waiting for the user to add it to their
 * expenses (or ignore it). Nothing is added to the totals until the user confirms.
 */
data class DetectedTransaction(
    val id: String,
    val amount: Money,
    val kind: TransactionKind,
    /** Who was paid / who paid, as written in the SMS ("SWIGGY", "rahul@okaxis"). */
    val merchant: String?,
    /** Bank name worked out from the sender id or the text ("HDFC"). */
    val bankName: String?,
    /** Last digits of the account or card mentioned in the SMS. */
    val accountHint: String?,
    val channel: PaymentChannel,
    val referenceNumber: String?,
    /** "Avl bal" from the SMS, if the bank included it. */
    val availableBalance: Money?,
    val sender: String,
    val messageBody: String,
    val receivedAt: Instant,
    /** Which app or SMS this came from, for display ("SMS", "Google Pay"). */
    val sourceApp: String? = null,
    val suggestedAccountId: String?,
    val suggestedCategoryId: String?,
    /** Transfers: where the money went (cash for ATM, the card for a card bill). */
    val suggestedToAccountId: String? = null,
    /** Refunds: the expense this credit gives money back for. */
    val suggestedRefundOfId: String? = null,
    /** A transaction with the same amount around the same day already exists. */
    val possibleDuplicate: Boolean,
    val status: DetectionStatus,
)

enum class DetectionStatus { PENDING, ADDED, DISMISSED }

enum class PaymentChannel(val label: String) {
    UPI("UPI"),
    CARD("Card"),
    ATM("ATM"),
    NET_BANKING("Net banking"),
    OTHER("Bank"),
}
