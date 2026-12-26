package com.example.expensetracking.core.model

/** Where the money came from — the "From" column of the sheet (SBI, HDFC, CC, Hand cash...). */
data class Account(
    val id: String,
    val name: String,
    val type: AccountType,
    val emoji: String,
    /** Optional last 4 digits of the card/account to tell similar accounts apart. Never the full number. */
    val lastFourDigits: String? = null,
    val isArchived: Boolean = false,
) {
    val displayName: String
        get() = if (lastFourDigits.isNullOrBlank()) name else "$name ••$lastFourDigits"
}

enum class AccountType(val label: String, val defaultEmoji: String) {
    BANK("Bank account", "🏦"),
    CREDIT_CARD("Credit card", "💳"),
    CASH("Cash", "💵"),
    WALLET("UPI / Wallet", "👛"),
}
