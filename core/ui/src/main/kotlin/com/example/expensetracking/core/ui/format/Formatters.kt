package com.example.expensetracking.core.ui.format

import com.example.expensetracking.core.model.Money
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Currency
import java.util.Locale

object MoneyFormatter {
    private val indiaLocale: Locale = Locale.Builder().setLanguage("en").setRegion("IN").build()

    private val formatter = ThreadLocal.withInitial {
        NumberFormat.getCurrencyInstance(indiaLocale).apply { currency = Currency.getInstance("INR") }
    }

    /** ₹1,23,456 or ₹1,234.50 — Indian digit grouping, decimals only when needed. */
    fun format(money: Money, signed: Boolean = false, negative: Boolean = false): String {
        val nf = formatter.get()!!
        val fractionDigits = if (money.minorUnits % 100 == 0L) 0 else 2
        nf.minimumFractionDigits = fractionDigits
        nf.maximumFractionDigits = fractionDigits
        val absolute = nf.format(money.toBigDecimal().abs())
        val isNegative = negative || money.minorUnits < 0
        return when {
            isNegative -> "−$absolute"
            signed && money.isPositive -> "+$absolute"
            else -> absolute
        }
    }
}

object DateFormatter {
    private val monthYear = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
    private val shortMonth = DateTimeFormatter.ofPattern("MMMM", Locale.getDefault())
    private val dayHeader = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault())
    private val dayHeaderWithYear = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.getDefault())
    private val full = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())

    fun month(month: YearMonth, today: LocalDate = LocalDate.now()): String =
        if (month.year == today.year) shortMonth.format(month) else monthYear.format(month)

    fun monthWithYear(month: YearMonth): String = monthYear.format(month)

    fun relativeDay(date: LocalDate, today: LocalDate = LocalDate.now()): String = when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> if (date.year == today.year) dayHeader.format(date) else dayHeaderWithYear.format(date)
    }

    fun full(date: LocalDate): String = full.format(date)
}
