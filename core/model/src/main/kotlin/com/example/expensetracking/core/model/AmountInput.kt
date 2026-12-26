package com.example.expensetracking.core.model

/**
 * Keeps an amount text field well-formed while the user types:
 * digits only, at most one decimal point, at most 2 decimals and 9 integer digits.
 */
object AmountInput {
    private const val MAX_INTEGER_DIGITS = 9
    private const val MAX_DECIMALS = 2

    /** Returns the sanitized text, or null if the change should be rejected. */
    fun sanitize(raw: String): String? {
        val text = raw.replace(",", "").trim()
        if (text.isEmpty()) return ""
        if (text.any { !it.isDigit() && it != '.' }) return null
        if (text.count { it == '.' } > 1) return null

        val integerPart = text.substringBefore('.')
        val decimalPart = if ('.' in text) text.substringAfter('.') else null

        if (integerPart.length > MAX_INTEGER_DIGITS) return null
        if (decimalPart != null && decimalPart.length > MAX_DECIMALS) return null

        // Drop redundant leading zeros: "007" -> "7", but keep "0.5".
        val normalizedInteger = integerPart.trimStart('0').ifEmpty { if (integerPart.isEmpty()) "" else "0" }
        val prefix = if (normalizedInteger.isEmpty() && decimalPart != null) "0" else normalizedInteger
        return if (decimalPart != null) "$prefix.$decimalPart" else prefix
    }
}
