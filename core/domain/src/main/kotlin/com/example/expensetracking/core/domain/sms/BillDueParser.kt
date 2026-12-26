package com.example.expensetracking.core.domain.sms

import com.example.expensetracking.core.model.Money
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/** A credit-card statement: "Total Amt Due Rs 12,000, Min Amt Due Rs 600 ... Due by 05-Jan-27". */
data class ParsedBill(
    val totalDue: Money,
    val minimumDue: Money?,
    val dueDate: LocalDate,
    val bankName: String?,
    val cardHint: String?,
)

object BillDueParser {

    private val OPTIONS = setOf(RegexOption.IGNORE_CASE)
    private const val CUR = """(?:rs\.?|inr|₹)"""
    private const val NUM = """([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""

    private val total = Regex(
        """(?:total|tot\.?|statement)\s*(?:amt\.?|amount|bal(?:ance)?)?\s*(?:due|outstanding)\s*(?:is|:|of|-)?\s*$CUR\s*$NUM""" +
            """|(?:amt\.?|amount)\s*due\s*(?:is|:|of|-)?\s*$CUR\s*$NUM""",
        OPTIONS,
    )
    private val minimum = Regex("""min(?:imum)?\.?\s*(?:amt\.?|amount)?\s*due\s*(?:is|:|of|-)?\s*$CUR\s*$NUM""", OPTIONS)
    private val dueKeyword = Regex("""(?:due\s*(?:date|by|on)|pay\s*by|payable\s*by|due)\s*(?:is|:|-)?\s*""", OPTIONS)
    private val numericDate = Regex("""^(\d{1,2})[-/.](\d{1,2})[-/.](\d{2,4})""")
    private val dayMonthName = Regex("""^(\d{1,2})(?:st|nd|rd|th)?[-/ .]?([A-Za-z]{3,9})[-/ .,']*(\d{2,4})?""")
    private val monthNameDay = Regex("""^([A-Za-z]{3,9})\s+(\d{1,2})(?:st|nd|rd|th)?,?\s*(\d{4})?""")
    private val paidAlready = Regex("""\b(?:payment|pymt)\b.{0,40}\b(?:received|successful)\b|thank you for (?:the |your )?payment""", OPTIONS)

    fun parse(sender: String, body: String, receivedOn: LocalDate): ParsedBill? {
        if (!BankSmsParser.isBusinessSender(sender) || BankSmsParser.isPromotionalSender(sender)) return null
        val text = body.replace(Regex("""\s+"""), " ").trim()
        if (paidAlready.containsMatchIn(text)) return null
        val totalMatch = total.find(text) ?: return null
        val totalDue = (totalMatch.groupValues[1].ifEmpty { totalMatch.groupValues[2] }).let(::money) ?: return null
        val dueDate = findDueDate(text, receivedOn) ?: return null
        return ParsedBill(
            totalDue = totalDue,
            minimumDue = minimum.find(text)?.groupValues?.get(1)?.let(::money),
            dueDate = dueDate,
            bankName = BankSmsParser.bankNameFor(sender, text),
            cardHint = Regex("""(?:[x*•#]{2,}|ending\s*(?:with|in)?\s*)(\d{4})\b""", OPTIONS).find(text)?.groupValues?.get(1),
        )
    }

    private fun money(raw: String): Money? = Money.parseOrNull(raw.trimEnd('.', ','))?.takeIf { it.isPositive }

    private fun findDueDate(text: String, receivedOn: LocalDate): LocalDate? =
        dueKeyword.findAll(text).firstNotNullOfOrNull { keyword ->
            parseDate(text.substring(keyword.range.last + 1).trimStart(), receivedOn)
        }

    internal fun parseDate(start: String, receivedOn: LocalDate): LocalDate? {
        numericDate.find(start)?.let { m ->
            return build(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3], receivedOn)
        }
        dayMonthName.find(start)?.let { m ->
            val month = monthOf(m.groupValues[2]) ?: return@let
            return build(m.groupValues[1].toInt(), month, m.groupValues[3], receivedOn)
        }
        monthNameDay.find(start)?.let { m ->
            val month = monthOf(m.groupValues[1]) ?: return@let
            return build(m.groupValues[2].toInt(), month, m.groupValues[3], receivedOn)
        }
        return null
    }

    private fun monthOf(name: String): Int? {
        val n = name.lowercase().take(3)
        return Month.entries.firstOrNull { it.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).lowercase() == n }?.value
    }

    private fun build(day: Int, month: Int, yearText: String, receivedOn: LocalDate): LocalDate? {
        if (month !in 1..12 || day !in 1..31) return null
        val year = when {
            yearText.length == 4 -> yearText.toInt()
            yearText.length == 2 -> 2000 + yearText.toInt()
            else -> receivedOn.year
        }
        val date = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: return null
        // No year written and the date already passed: it is next year's (statement in Dec, due in Jan).
        return if (yearText.isEmpty() && date.isBefore(receivedOn.minusDays(7))) date.plusYears(1) else date
    }
}
