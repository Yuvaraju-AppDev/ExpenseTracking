package com.example.expensetracking.core.domain

import com.example.expensetracking.core.domain.usecase.MonthlySummaryCalculator
import com.example.expensetracking.core.model.Account
import com.example.expensetracking.core.model.AccountType
import com.example.expensetracking.core.model.Category
import com.example.expensetracking.core.model.Money
import com.example.expensetracking.core.model.Transaction
import com.example.expensetracking.core.model.TransactionKind
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class MonthlySummaryCalculatorTest {

    private val sbi = Account("sbi", "SBI", AccountType.BANK, "🏦")
    private val cash = Account("cash", "Hand cash", AccountType.CASH, "💵")
    private val food = Category("food", "Food", "🍔", 0xFF000000)
    private val rent = Category("rent", "Rent", "🏠", 0xFF000000)
    private val salary = Category("salary", "Salary", "💰", 0xFF000000, TransactionKind.INCOME)

    private fun txn(id: String, rupees: Long, kind: TransactionKind, account: Account, category: Category) =
        Transaction(
            id = id,
            amount = Money(rupees * 100),
            kind = kind,
            account = account,
            category = category,
            date = LocalDate.of(2026, 12, 1),
            note = "",
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )

    @Test
    fun `totals, category shares and account split`() {
        val summary = MonthlySummaryCalculator.calculate(
            YearMonth.of(2026, 12),
            listOf(
                txn("1", 300, TransactionKind.EXPENSE, sbi, food),
                txn("2", 100, TransactionKind.EXPENSE, cash, food),
                txn("3", 600, TransactionKind.EXPENSE, sbi, rent),
                txn("4", 5000, TransactionKind.INCOME, sbi, salary),
            ),
        )

        assertEquals(Money(1000_00), summary.totalExpense)
        assertEquals(Money(5000_00), summary.totalIncome)
        assertEquals(Money(4000_00), summary.net)
        assertEquals(4, summary.transactionCount)

        // Income is excluded from the category breakdown; sorted by amount.
        assertEquals(listOf("rent", "food"), summary.byCategory.map { it.category.id })
        assertEquals(0.6f, summary.byCategory[0].share, 0.0001f)
        assertEquals(0.4f, summary.byCategory[1].share, 0.0001f)

        val sbiTotal = summary.byAccount.first { it.account.id == "sbi" }
        assertEquals(Money(900_00), sbiTotal.spent)
        assertEquals(Money(5000_00), sbiTotal.received)
    }

    @Test
    fun `empty month`() {
        val summary = MonthlySummaryCalculator.calculate(YearMonth.of(2026, 12), emptyList())
        assertEquals(Money.ZERO, summary.totalExpense)
        assertEquals(emptyList<Any>(), summary.byCategory)
    }
}
