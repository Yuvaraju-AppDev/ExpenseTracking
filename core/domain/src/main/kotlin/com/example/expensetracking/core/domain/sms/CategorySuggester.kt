package com.example.expensetracking.core.domain.sms

import com.example.expensetracking.core.model.PaymentChannel
import com.example.expensetracking.core.model.TransactionKind

/**
 * Guesses a default category for a detected transaction from well-known merchant names.
 * Ids are the seeded category ids; the caller drops a guess the user has archived or deleted.
 * What the user actually picked for a merchant before always wins over this list.
 */
object CategorySuggester {

    private val expenseRules: List<Pair<String, Regex>> = listOf(
        "cat_food" to words("swiggy", "zomato", "eatsure", "domino'?s", "pizza", "mcdonald'?s", "kfc", "burger", "starbucks", "cafe", "coffee", "restaurant", "biryani", "bakery", "chai", "dhaba", "food"),
        "cat_grocery" to words("bigbasket", "blinkit", "zepto", "instamart", "dmart", "avenue supermarts", "jiomart", "grofers", "more retail", "reliance fresh", "reliance retail", "grocery", "supermarket", "kirana", "country delight", "milk", "dairy"),
        "cat_transport" to words("uber", "ola", "rapido", "namma yatri", "petrol", "fuel", "hpcl", "bpcl", "iocl", "indian oil", "bharat petroleum", "fastag", "metro", "parking"),
        "cat_bills" to words("electricity", "bescom", "tneb", "tangedco", "msedcl", "tata power", "adani", "airtel", "jio", "vodafone", "bsnl", "broadband", "fibernet", "recharge", "indane", "hp gas", "bharat gas", "water bill", "bbps", "dth", "tata play"),
        "cat_ott" to words("netflix", "hotstar", "prime video", "amazon prime", "spotify", "youtube", "sonyliv", "zee5", "jiocinema", "jiosaavn", "apple\\.com", "google play", "google one"),
        "cat_medicine" to words("pharmacy", "pharma", "apollo", "medplus", "1mg", "pharmeasy", "netmeds", "hospital", "clinic", "diagnostic", "practo", "medical"),
        "cat_trip" to words("irctc", "makemytrip", "goibibo", "cleartrip", "indigo", "air india", "akasa", "spicejet", "redbus", "oyo", "airbnb", "booking\\.com", "yatra", "ixigo"),
        "cat_entertainment" to words("bookmyshow", "pvr", "inox", "cinepolis", "district", "insider"),
        "cat_gym" to words("cult\\.?fit", "cultfit", "gym", "fitness"),
        "cat_personal_care" to words("salon", "urban ?company", "spa", "nykaa", "barber", "parlour"),
        "cat_insurance" to words("insurance", "lic", "policybazaar", "hdfc life", "icici pru", "star health", "acko", "go digit"),
        "cat_due" to words("emi", "loan", "bajaj finance", "nach", "ecs", "credit card bill", "cc bill"),
        "cat_investment" to words("zerodha", "groww", "upstox", "mutual fund", "sip", "nps", "ppf", "indmoney", "kuvera", "smallcase", "iccl", "clearing corp"),
        "cat_rent" to words("rent", "nobroker", "nestaway"),
        "cat_school_fee" to words("school", "college", "university", "tuition", "fees"),
        "cat_clothing" to words("myntra", "ajio", "h&m", "zara", "max fashion", "westside", "pantaloons", "lifestyle", "amazon", "flipkart", "meesho"),
        "cat_gift" to words("donation", "temple", "giveindia", "ketto"),
    )

    private val incomeRules: List<Pair<String, Regex>> = listOf(
        "cat_salary" to words("salary", "sal", "payroll"),
        "cat_interest" to words("interest", "int\\.? ?pd", "dividend"),
        "cat_credit" to words("refund", "reversal", "reversed", "cashback"),
    )

    fun suggest(kind: TransactionKind, merchant: String?, body: String, channel: PaymentChannel): String? {
        val haystack = listOfNotNull(merchant, body).joinToString(" ")
        return when (kind) {
            TransactionKind.EXPENSE -> {
                // Merchant name first: the body also mentions the bank ("HDFC Life" vs "HDFC Bank").
                merchant?.let { m -> expenseRules.firstOrNull { it.second.containsMatchIn(m) }?.first }
                    ?: expenseRules.firstOrNull { it.second.containsMatchIn(haystack) }?.first
                    ?: if (channel == PaymentChannel.ATM) "cat_other" else null
            }
            TransactionKind.INCOME ->
                incomeRules.firstOrNull { it.second.containsMatchIn(haystack) }?.first ?: "cat_credit"
            TransactionKind.TRANSFER -> null
        }
    }

    private fun words(vararg keywords: String) =
        Regex(keywords.joinToString("|", prefix = "\\b(?:", postfix = ")\\b"), RegexOption.IGNORE_CASE)
}
