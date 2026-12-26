package com.example.expensetracking.core.domain.insights

import com.example.expensetracking.core.model.Money
import com.example.expensetracking.core.model.Transaction
import com.example.expensetracking.core.model.TransactionKind
import java.time.LocalDate

/** Finds the expense a refund most likely belongs to. */
object RefundMatcher {

    private const val LOOKBACK_DAYS = 90L

    fun candidates(expenses: List<Transaction>, refundAmount: Money, refundDate: LocalDate): List<Transaction> =
        expenses
            .filter {
                it.kind == TransactionKind.EXPENSE &&
                    it.amount >= refundAmount &&
                    !it.date.isAfter(refundDate) &&
                    !it.date.isBefore(refundDate.minusDays(LOOKBACK_DAYS))
            }
            .sortedWith(compareBy<Transaction> { it.amount != refundAmount }.thenByDescending { it.date })

    /** Best match when the merchant name lines up with what the expense was for. */
    fun bestMatch(expenses: List<Transaction>, merchant: String?, refundAmount: Money, refundDate: LocalDate): Transaction? {
        val words = merchant?.lowercase()?.split(Regex("""[^a-z0-9]+"""))?.filter { it.length >= 3 }.orEmpty()
        if (words.isEmpty()) return null
        return candidates(expenses, refundAmount, refundDate).firstOrNull { expense ->
            val note = expense.note.lowercase()
            words.any { it in note }
        }
    }
}
