package com.example.expensetracking.core.domain.insights

import com.example.expensetracking.core.model.RecurringPayment
import com.example.expensetracking.core.model.Transaction
import com.example.expensetracking.core.model.TransactionKind
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

/**
 * Finds payments that repeat every month on about the same day for about the same amount:
 * rent, EMIs, OTT, SIPs, school fees... Pure function over your own history.
 */
object RecurringDetector {

    private const val MAX_DAY_SPREAD = 5
    private const val MAX_AMOUNT_CHANGE = 0.2
    private const val STILL_ACTIVE_DAYS = 45L

    fun detect(
        transactions: List<Transaction>,
        today: LocalDate,
        hiddenKeys: Set<String> = emptySet(),
    ): List<RecurringPayment> =
        transactions
            .filter { it.kind == TransactionKind.EXPENSE }
            .groupBy(::keyOf)
            .filterKeys { it !in hiddenKeys }
            .mapNotNull { (key, items) -> toRecurring(key, items, today) }
            .sortedBy { it.nextDueDate }

    fun keyOf(t: Transaction): String {
        val what = normalize(t.note)
        return if (what.isNotEmpty()) "${t.category.id}|$what" else "${t.category.id}|₹${t.amount.minorUnits}"
    }

    private fun normalize(note: String): String =
        note.lowercase().replace(Regex("""[^a-z\s]"""), " ").replace(Regex("""\s+"""), " ").trim()

    private fun toRecurring(key: String, items: List<Transaction>, today: LocalDate): RecurringPayment? {
        // One occurrence per month: the latest of that month.
        val perMonth = items
            .groupBy { YearMonth.from(it.date) }
            .mapValues { (_, list) -> list.maxBy { it.date } }
            .toSortedMap()
        if (perMonth.size < 2) return null

        val months = perMonth.keys.toList()
        val lastMonth = months.last()
        if (months[months.size - 2] != lastMonth.minusMonths(1)) return null

        val recent = perMonth.values.toList().takeLast(4)
        val latest = recent.last()
        if (latest.date.isBefore(today.minusDays(STILL_ACTIVE_DAYS))) return null

        val amount = latest.amount
        val amountsClose = recent.all {
            abs(it.amount.minorUnits - amount.minorUnits) <= amount.minorUnits * MAX_AMOUNT_CHANGE
        }
        if (!amountsClose) return null

        val days = recent.map { it.date.dayOfMonth }.sorted()
        val day = days[days.size / 2]
        if (days.any { abs(it - day) > MAX_DAY_SPREAD }) return null

        val nextMonth = YearMonth.from(latest.date).plusMonths(1)
        val nextDue = nextMonth.atDay(minOf(day, nextMonth.lengthOfMonth()))
        return RecurringPayment(
            key = key,
            title = latest.note.ifBlank { latest.category.name },
            category = latest.category,
            account = latest.account,
            kind = latest.kind,
            amount = amount,
            dayOfMonth = day,
            lastDate = latest.date,
            nextDueDate = nextDue,
            monthsSeen = perMonth.size,
            lastTransactionId = latest.id,
            paidThisCycle = YearMonth.from(latest.date) == YearMonth.from(today),
        )
    }
}
