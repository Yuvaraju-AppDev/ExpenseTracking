package com.example.expensetracking.core.model

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * An amount of money stored in minor units (paise for INR).
 *
 * Money is never stored as Float/Double: 0.1 + 0.2 != 0.3 in floating point,
 * which is unacceptable for financial data.
 */
@JvmInline
value class Money(val minorUnits: Long) : Comparable<Money> {

    operator fun plus(other: Money): Money = Money(Math.addExact(minorUnits, other.minorUnits))
    operator fun minus(other: Money): Money = Money(Math.subtractExact(minorUnits, other.minorUnits))
    operator fun unaryMinus(): Money = Money(-minorUnits)
    override fun compareTo(other: Money): Int = minorUnits.compareTo(other.minorUnits)

    val isZero: Boolean get() = minorUnits == 0L
    val isPositive: Boolean get() = minorUnits > 0L

    /** Major units as an exact decimal, e.g. 12345 paise -> 123.45 */
    fun toBigDecimal(): BigDecimal = BigDecimal.valueOf(minorUnits, SCALE)

    /** Plain editable text with no grouping, e.g. "1234.5" -> "1234.50", "1200" -> "1200". */
    fun toEditableString(): String {
        val value = toBigDecimal()
        return if (minorUnits % 100 == 0L) value.setScale(0, RoundingMode.UNNECESSARY).toPlainString()
        else value.toPlainString()
    }

    companion object {
        const val SCALE = 2
        val ZERO = Money(0)

        /** Largest amount accepted from user input: 99,99,99,999.99 */
        val MAX_INPUT = Money(99_99_99_999_99L)

        /**
         * Parses user input like "1,250.5" into [Money]. Returns null for blank,
         * malformed, negative or more-than-2-decimals input.
         */
        fun parseOrNull(input: String): Money? {
            val cleaned = input.trim().replace(",", "")
            if (cleaned.isEmpty() || cleaned == ".") return null
            return try {
                val decimal = BigDecimal(cleaned)
                if (decimal.signum() < 0) return null
                val minor = decimal.setScale(SCALE, RoundingMode.UNNECESSARY).unscaledValue().longValueExact()
                Money(minor).takeIf { it <= MAX_INPUT }
            } catch (_: NumberFormatException) {
                null
            } catch (_: ArithmeticException) {
                null
            }
        }
    }
}

fun Iterable<Money>.sum(): Money = fold(Money.ZERO) { acc, money -> acc + money }

inline fun <T> Iterable<T>.sumOfMoney(selector: (T) -> Money): Money =
    fold(Money.ZERO) { acc, item -> acc + selector(item) }
