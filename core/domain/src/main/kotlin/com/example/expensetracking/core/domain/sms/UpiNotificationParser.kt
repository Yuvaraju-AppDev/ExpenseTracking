package com.example.expensetracking.core.domain.sms

import com.example.expensetracking.core.model.Money
import com.example.expensetracking.core.model.PaymentChannel
import com.example.expensetracking.core.model.TransactionKind

/**
 * Reads "Paid ₹40 to Tea Stall" / "₹500 received from Rahul" style notifications posted by
 * UPI apps. Useful because from 2027 banks may skip SMS for payments of ₹500 or less.
 * The apps don't document their notification text, so matching is deliberately loose on
 * wording but strict on structure (an amount + paid/sent/received), and rejects requests,
 * reminders, offers and failures.
 */
object UpiNotificationParser {

    /** Package name -> display name. Only these apps are ever read. */
    val supportedApps: Map<String, String> = linkedMapOf(
        "com.google.android.apps.nbu.paisa.user" to "Google Pay",
        "com.phonepe.app" to "PhonePe",
        "net.one97.paytm" to "Paytm",
        "in.org.npci.upiapp" to "BHIM",
        "in.amazon.mShop.android.shopping" to "Amazon Pay",
        "com.dreamplug.androidapp" to "CRED",
        "com.mobikwik_new" to "MobiKwik",
        "money.super.payments" to "super.money",
        "com.naviapp" to "Navi",
        "com.myairtelapp" to "Airtel Thanks",
    )

    private val OPTIONS = setOf(RegexOption.IGNORE_CASE)
    private const val CUR = """(?:₹|rs\.?|inr)"""
    private const val NUM = """([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    private const val NAME = """([A-Za-z0-9][A-Za-z0-9 &.'@_\-]{1,40}?)"""
    private const val END = """(?=\s*[.,!|•\n]|\s+(?:on|via|using|successfully|is|was|has)\b|\s*$)"""

    private val reject = Regex(
        listOf(
            "request", "requested", "reminder", "remind", "offer", "win ", "won ", "reward", "scratch",
            "failed", "declined", "pending", "expired", "unsuccessful", "due", "recharge now", "pay now",
            "collect", "cashback up to", "upto", "limit",
        ).joinToString("|"),
        OPTIONS,
    )

    private val paidTo = listOf(
        Regex("""(?:you\s+)?(?:paid|sent)\s+$CUR\s*$NUM\s+(?:to|at)\s+$NAME$END""", OPTIONS),
        Regex("""$CUR\s*$NUM\s+(?:paid|sent)\s+(?:to|at)\s+$NAME$END""", OPTIONS),
        Regex("""payment\s+of\s+$CUR\s*$NUM\s+(?:to|at)\s+$NAME$END""", OPTIONS),
        Regex("""(?:paid|sent)\s+$CUR\s*$NUM()""", OPTIONS),
    )
    private val receivedFrom = listOf(
        Regex("""(?:received|credited)\s+$CUR\s*$NUM(?:\s+from\s+$NAME$END)?""", OPTIONS),
        Regex("""$CUR\s*$NUM\s+(?:received|credited)(?:\s+from\s+$NAME$END)?""", OPTIONS),
        Regex("""$NAME\s+(?:sent|paid)\s+you\s+$CUR\s*$NUM""", OPTIONS),
    )

    fun parse(packageName: String, title: String?, text: String?): ParsedSms? {
        val content = listOfNotNull(title, text).joinToString(". ").replace(Regex("""\s+"""), " ").trim()
        if (content.isEmpty() || reject.containsMatchIn(content)) return null

        for ((index, pattern) in receivedFrom.withIndex()) {
            val m = pattern.find(content) ?: continue
            // The "NAME sent you ₹X" form has the name first.
            val (amountText, name) = if (index == 2) m.groupValues[2] to m.groupValues[1] else m.groupValues[1] to m.groupValues.getOrNull(2)
            val amount = money(amountText) ?: continue
            return result(amount, TransactionKind.INCOME, name)
        }
        for (pattern in paidTo) {
            val m = pattern.find(content) ?: continue
            val amount = money(m.groupValues[1]) ?: continue
            return result(amount, TransactionKind.EXPENSE, m.groupValues.getOrNull(2))
        }
        return null
    }

    private fun result(amount: Money, kind: TransactionKind, name: String?) = ParsedSms(
        amount = amount,
        kind = kind,
        merchant = name?.trim()?.trim('.', ',')?.takeIf { n -> n.length >= 2 && n.any { it.isLetter() } },
        bankName = null,
        accountHint = null,
        channel = PaymentChannel.UPI,
        referenceNumber = null,
        availableBalance = null,
    )

    private fun money(raw: String): Money? = Money.parseOrNull(raw.trimEnd('.', ','))?.takeIf { it.isPositive }
}
