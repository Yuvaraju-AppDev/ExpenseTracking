package com.example.expensetracking.core.domain.sms

import com.example.expensetracking.core.model.Money
import com.example.expensetracking.core.model.PaymentChannel
import com.example.expensetracking.core.model.TransactionKind

/** What a bank SMS says happened. */
data class ParsedSms(
    val amount: Money,
    val kind: TransactionKind,
    val merchant: String?,
    val bankName: String?,
    val accountHint: String?,
    val channel: PaymentChannel,
    val referenceNumber: String?,
    val availableBalance: Money?,
    /** Set for transfers: where the money went. */
    val transferTarget: TransferTarget? = null,
    /** The account digits in the SMS are the destination (a card receiving a bill payment). */
    val hintIsDestination: Boolean = false,
    /** A refund or reversal of an earlier payment. */
    val isRefund: Boolean = false,
)

enum class TransferTarget { CASH, CREDIT_CARD }

/**
 * Reads Indian bank / card / UPI transaction alerts. Runs entirely on the phone.
 *
 * It is deliberately strict: an SMS is only accepted when it has a transaction verb
 * ("debited", "spent", "credited"...), an amount, and a bank-style detail (masked account,
 * card, UPI or reference number), and comes from a business sender id (not a phone number).
 * OTPs, payment requests, reminders, failed payments and offers are rejected, so personal
 * messages never end up in the app.
 */
object BankSmsParser {

    private val OPTIONS = setOf(RegexOption.IGNORE_CASE)

    private const val NUMBER = """([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    private const val CURRENCY = """(?:rs\.?|inr|₹)"""

    private val currencyAmount = Regex("""$CURRENCY\s*$NUMBER""", OPTIONS)
    private val verbAmount = Regex(
        """(?:debited|credited|deducted|withdrawn|spent|paid|sent|received)\s+(?:by|for|with|of)?\s*$CURRENCY?\s*$NUMBER""",
        OPTIONS,
    )
    private val balanceBefore = Regex(
        """(?:bal(?:ance)?|limit|avl|avail(?:able)?|outstanding|due)[^0-9]{0,12}$""",
        OPTIONS,
    )
    private val balance = Regex(
        """(?:avl|avail(?:able)?|a/c|clr|total|net)?\.?\s*bal(?:ance)?\.?\s*(?:is|:|-)?\s*$CURRENCY\s*$NUMBER""",
        OPTIONS,
    )

    private val debitWords = Regex(
        """\b(?:debited|debit|spent|paid|sent|withdrawn|withdrawal|deducted|purchase|purchased|txn of|used (?:for|at)|transferred to|dr\.?)\b""",
        OPTIONS,
    )
    private val creditWords = Regex(
        """\b(?:credited|credit(?:ed)? to|received|deposited|refund(?:ed)?|reversed|reversal|cashback|cr\.?)\b""",
        OPTIONS,
    )

    private val rejectWords = Regex(
        listOf(
            """\botp\b""", "one time password", "verification code", "do not share",
            "will be debited", "will be deducted", "to be debited", "is scheduled", "scheduled for",
            "has requested", "requested money", "payment request", "collect request", "request of",
            "due on", "due by", "due date", "min(?:imum)? amt due", "min(?:imum)? amount due", "total (?:amt|amount) due",
            """\bfailed\b""", """\bdeclined\b""", "unsuccessful", "could not be", "not processed", "has been blocked",
            "pre-?approved", "loan offer", "eligible for", "apply now", "get up ?to",
        ).joinToString("|"),
        OPTIONS,
    )

    private val maskedAccount = Regex("""(?:[x*•#]{2,}|\.{2,})\s?(\d{3,6})\b""", OPTIONS)
    private val accountWithDigits = Regex(
        """(?:a/?c|acct|account|card)\s*(?:no\.?|number)?\s*(?:ending|ending with|ending in|end with)?\s*[:\-]?\s*[x*•#.]*\s*(\d{3,6})\b""",
        OPTIONS,
    )
    private val bankDetail = Regex("""\b(?:a/?c|acct|account|card|upi|vpa|imps|neft|rtgs|ref|utr|txn)\b""", OPTIONS)

    private val reference = Regex(
        """(?:ref(?:erence)?\.?\s*(?:no\.?|number|id)?|utr(?:\s*no\.?)?|rrn|upi(?:\s*ref)?(?:\s*no\.?)?|txn\s*(?:id|no\.?))\s*[:.\-]?\s*([A-Za-z0-9]*\d[A-Za-z0-9]{5,})""",
        OPTIONS,
    )

    private val vpa = Regex("""\b([a-z0-9._\-]{2,}@[a-z]{2,})\b""", OPTIONS)
    private const val NAME = """([A-Za-z0-9][A-Za-z0-9 &.'_\-/]{1,40}?)"""
    private const val NAME_END = """(?=\s+on\b|\s+via\b|\s+using\b|\s+from\b|\s+(?:has|have|is|was|been)\b|\s+ref|\s+upi|\s+txn|\s+avl|\s*[.;,(]|\s+-|\s*$)"""
    private const val NOT_ACCOUNT = """(?!your\b|a/?c\b|acct\b|account\b)"""
    private val atMerchant = Regex("""\bat\s+$NAME$NAME_END""", OPTIONS)
    private val trfTo = Regex("""\btrf to\s+$NAME$NAME_END""", OPTIONS)
    private val toMerchant = Regex("""\bto\s+$NOT_ACCOUNT$NAME$NAME_END""", OPTIONS)
    private val payeeCredited = Regex("""[;,]\s*$NAME\s+credited""", OPTIONS)
    private val info = Regex("""\binfo[:\s]+$NAME$NAME_END""", OPTIONS)
    private val fromBy = Regex("""\b(?:from|by)\s+$NOT_ACCOUNT$NAME$NAME_END""", OPTIONS)
    private val expenseMerchantPatterns = listOf(atMerchant, trfTo, toMerchant, payeeCredited, info, fromBy)
    private val incomeMerchantPatterns = listOf(fromBy, info, atMerchant, toMerchant)
    private val merchantNoise = Regex(
        """^(?:a/?c|acct|account|card|your|xx|mob|bank|you|the|neft|imps|upi|rtgs|net ?banking|hdfc bank a/?c)\b""",
        OPTIONS,
    )

    /**
     * Sender-id codes -> bank. Checked in order, so more specific codes come first
     * ("SBICRD" is SBI Card, not SBI). Codes from the banks' own fraud-awareness pages:
     * HDFC: HDFCBK / HDFCBN. SBI: SBIINB, SBIPSG, SBICRD (also SBIBNK, SBIYONO, CBSSBI).
     * Axis: AXSBKS / AXSBKT / AXISMRP (older AXISBK / AXISMR). Others are common DLT headers.
     */
    private val bankCodes = linkedMapOf(
        "SBICRD" to "SBI Card", "SBMSMS" to "SBI Card", "CBSSBI" to "SBI", "ATMSBI" to "SBI", "SBI" to "SBI",
        "HDFCBK" to "HDFC", "HDFCBN" to "HDFC", "HDFC" to "HDFC",
        "ICICIB" to "ICICI", "ICICIT" to "ICICI", "ICICI" to "ICICI",
        "AXSBK" to "Axis", "AXISBK" to "Axis", "AXISMR" to "Axis", "AXIS" to "Axis",
        "KOTAK" to "Kotak", "KMBL" to "Kotak",
        "PNB" to "PNB", "BOBTXN" to "Bank of Baroda", "BOBSMS" to "Bank of Baroda", "BOBCRD" to "BOBCARD",
        "CANBNK" to "Canara", "CANARA" to "Canara", "UNIONB" to "Union Bank", "UBOI" to "Union Bank",
        "IDFCFB" to "IDFC First", "IDFC" to "IDFC First", "YESBNK" to "Yes Bank", "YESBK" to "Yes Bank",
        "INDUSB" to "IndusInd", "INDUS" to "IndusInd", "FEDBNK" to "Federal", "FEDERAL" to "Federal",
        "AUBANK" to "AU", "AUSFB" to "AU", "AMEX" to "Amex", "SCBANK" to "Standard Chartered",
        "CITI" to "Citi", "IDBI" to "IDBI", "HSBC" to "HSBC", "RBLBNK" to "RBL", "RBLCRD" to "RBL",
        "BOIIND" to "Bank of India", "CENTBK" to "Central Bank", "IOBCHN" to "IOB", "IOBANK" to "IOB",
        "INDBNK" to "Indian Bank", "UCOBNK" to "UCO", "JKBANK" to "J&K Bank",
        "ONECRD" to "OneCard", "SLCEIT" to "Slice", "AIRBNK" to "Airtel Payments", "JIOPBK" to "Jio Payments",
        "PAYTMB" to "Paytm", "FASTAG" to "FASTag",
    )

    /** Business senders look like "VM-HDFCBK", "AD-SBIINB-T" or "HDFCBK", never like a phone number. */
    fun isBusinessSender(sender: String): Boolean {
        val s = sender.trim()
        return s.any { it.isLetter() } && !s.removePrefix("+").all { it.isDigit() || it == ' ' }
    }

    /**
     * Since May 2025 TRAI's DLT system appends a category to every business header:
     * -T transactional, -S service, -G government, -P promotional. Bank alerts are never -P.
     */
    fun isPromotionalSender(sender: String): Boolean = sender.trim().uppercase().endsWith("-P")

    /** Paying a credit-card bill from a bank account (directly, via CRED, BillDesk...). */
    private val cardBillPayment = Regex(
        """\b(?:credit\s*card|cc)\s*(?:bill\s*)?(?:payment|pymt|repayment)\b|\btowards\s+(?:your\s+)?(?:\w+\s+){0,2}credit\s*card\b|\bcard\s*bill\b|\bto\s+cred\b|\bcred\s*club\b|\bcredclub\b""",
        OPTIONS,
    )

    /** The card side of the same bill payment ("Payment of Rs 5,000 received on your credit card"). */
    private val cardPaymentReceived = Regex(
        """(?:payment|pymt).{0,40}\breceived\b.{0,40}\bcard\b|\breceived\b.{0,20}\bpayment\b.{0,60}\bcard\b|thank you for (?:the |your )?payment.{0,60}\bcard\b""",
        OPTIONS,
    )

    private val refundWords = Regex("""\b(?:refund(?:ed)?|reversal|reversed)\b""", OPTIONS)

    fun parse(sender: String, body: String): ParsedSms? {
        if (!isBusinessSender(sender) || isPromotionalSender(sender)) return null
        val text = body.replace(Regex("""\s+"""), " ").trim()
        if (text.isEmpty() || rejectWords.containsMatchIn(text)) return null

        val debit = debitWords.find(text)
        val credit = creditWords.find(text)
        val cardPayment = cardPaymentReceived.containsMatchIn(text)
        // When both appear ("A/c debited ...; SHOP credited") the first one describes your account.
        val kind = when {
            cardPayment -> TransactionKind.TRANSFER
            debit != null && (credit == null || debit.range.first <= credit.range.first) -> TransactionKind.EXPENSE
            credit != null -> TransactionKind.INCOME
            else -> return null
        }

        val amount = findAmount(text) ?: return null
        val accountHint = (maskedAccount.find(text) ?: accountWithDigits.find(text))
            ?.groupValues?.get(1)?.takeLast(4)
        if (accountHint == null && !bankDetail.containsMatchIn(text)) return null

        val channel = channelOf(text)
        // Moving your own money is not spending: ATM cash and card-bill payments become transfers.
        val target = when {
            cardPayment -> TransferTarget.CREDIT_CARD
            kind == TransactionKind.EXPENSE && channel == PaymentChannel.ATM -> TransferTarget.CASH
            kind == TransactionKind.EXPENSE && cardBillPayment.containsMatchIn(text) -> TransferTarget.CREDIT_CARD
            else -> null
        }
        val finalKind = if (target != null) TransactionKind.TRANSFER else kind

        return ParsedSms(
            amount = amount,
            kind = finalKind,
            merchant = if (target == TransferTarget.CASH) null else findMerchant(text, kind),
            bankName = bankFromSender(sender) ?: bankFromText(text),
            accountHint = accountHint,
            channel = channel,
            transferTarget = target,
            hintIsDestination = cardPayment,
            isRefund = finalKind == TransactionKind.INCOME && refundWords.containsMatchIn(text),
            referenceNumber = reference.find(text)?.groupValues?.get(1)?.uppercase(),
            availableBalance = balance.find(text)?.groupValues?.get(1)?.let(Money::parseOrNull),
        )
    }

    private fun findAmount(text: String): Money? {
        verbAmount.find(text)?.groupValues?.get(1)?.let(::toMoney)?.let { return it }
        return currencyAmount.findAll(text)
            .filterNot { balanceBefore.containsMatchIn(text.substring(0, it.range.first)) }
            .firstNotNullOfOrNull { toMoney(it.groupValues[1]) }
    }

    private fun toMoney(raw: String): Money? = Money.parseOrNull(raw.trimEnd('.', ','))?.takeIf { it.isPositive }

    private fun findMerchant(text: String, kind: TransactionKind): String? {
        vpa.find(text)?.let { return it.groupValues[1].lowercase() }
        val patterns = if (kind == TransactionKind.INCOME) incomeMerchantPatterns else expenseMerchantPatterns
        for (pattern in patterns) {
            val candidate = pattern.findAll(text)
                .map { cleanMerchant(it.groupValues[1]) }
                .firstOrNull { it != null }
            if (candidate != null) return candidate
        }
        return null
    }

    private fun cleanMerchant(raw: String): String? {
        // UPI "Info" fields look like UPI/P2M/123456/SWIGGY — keep the readable part.
        val segment = raw.split('/').lastOrNull { part -> part.any { it.isLetter() } } ?: return null
        val name = segment.trim().trim('-', '.', ',', '\'', ' ').replace(Regex("""\s+"""), " ")
        if (name.length < 2 || name.none { it.isLetter() } || merchantNoise.containsMatchIn(name)) return null
        if (Regex("""\b(?:rs|inr|on|dated?)\b""", OPTIONS).containsMatchIn(name)) return null
        return name.take(40)
    }

    /** Bank name from the sender id, or failing that from the text. */
    fun bankNameFor(sender: String, text: String): String? = bankFromSender(sender) ?: bankFromText(text)

    private fun bankFromSender(sender: String): String? {
        val code = sender.uppercase().split('-').maxByOrNull { it.length } ?: return null
        return bankCodes.entries.firstOrNull { code.startsWith(it.key) || code.contains(it.key) }?.value
    }

    private fun bankFromText(text: String): String? {
        val upper = text.uppercase()
        return bankCodes.entries.firstOrNull { (code, _) ->
            code.length >= 3 && Regex("""\b$code\b""").containsMatchIn(upper)
        }?.value
    }

    private fun channelOf(text: String): PaymentChannel {
        val t = text.lowercase()
        return when {
            "atm" in t || "cash withdrawal" in t || "withdrawn" in t -> PaymentChannel.ATM
            "upi" in t || "vpa" in t -> PaymentChannel.UPI
            "card" in t || "pos" in t || "spent" in t -> PaymentChannel.CARD
            "neft" in t || "imps" in t || "rtgs" in t || "net banking" in t || "netbanking" in t -> PaymentChannel.NET_BANKING
            else -> PaymentChannel.OTHER
        }
    }
}
