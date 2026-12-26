package com.example.expensetracking.core.domain

import com.example.expensetracking.core.domain.insights.RecurringDetector
import com.example.expensetracking.core.domain.insights.RefundMatcher
import com.example.expensetracking.core.domain.insights.WeeklySummaryCalculator
import com.example.expensetracking.core.domain.sms.BankSmsParser
import com.example.expensetracking.core.domain.sms.BillDueParser
import com.example.expensetracking.core.domain.sms.TransferTarget
import com.example.expensetracking.core.domain.sms.UpiNotificationParser
import com.example.expensetracking.core.domain.usecase.MonthlySummaryCalculator
import com.example.expensetracking.core.model.Account
import com.example.expensetracking.core.model.AccountType
import com.example.expensetracking.core.model.Category
import com.example.expensetracking.core.model.Money
import com.example.expensetracking.core.model.Transaction
import com.example.expensetracking.core.model.TransactionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class InsightsTest {

    private val hdfc = Account("acc_hdfc", "HDFC", AccountType.BANK, "🏦")
    private val card = Account("acc_cc", "Credit card", AccountType.CREDIT_CARD, "💳")
    private val rent = Category("cat_rent", "Rent", "🏠", 0)
    private val ott = Category("cat_ott", "OTT", "📺", 0)
    private val shopping = Category("cat_clothing", "Shopping", "👕", 0)
    private val transfer = Category("cat_transfer", "Transfer", "🔁", 0, TransactionKind.TRANSFER)
    private val salary = Category("cat_salary", "Salary", "💸", 0, TransactionKind.INCOME)

    private var seq = 0
    private fun txn(
        date: String,
        amount: Long,
        category: Category,
        note: String = "",
        kind: TransactionKind = TransactionKind.EXPENSE,
    ) = Transaction(
        id = "t${seq++}", amount = Money(amount * 100), kind = kind, account = hdfc, category = category,
        date = LocalDate.parse(date), note = note, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
        toAccount = if (kind == TransactionKind.TRANSFER) card else null,
    )

    @Test
    fun transfersAndRefundsInSummary() {
        val month = YearMonth.of(2026, 12)
        val list = listOf(
            txn("2026-12-02", 1000, shopping, "Amazon shoes"),
            txn("2026-12-10", 300, shopping, "Amazon refund", kind = TransactionKind.INCOME), // refund
            txn("2026-12-05", 20000, transfer, kind = TransactionKind.TRANSFER), // card bill
            txn("2026-12-01", 50000, salary, kind = TransactionKind.INCOME),
        )
        val summary = MonthlySummaryCalculator.calculate(month, list)
        assertEquals(Money(700_00), summary.totalExpense)
        assertEquals(Money(50000_00), summary.totalIncome)
        assertEquals(Money(700_00), summary.byCategory.single().total)

        // A refund bigger than this month's spending in that category doesn't make spending negative.
        val overRefund = MonthlySummaryCalculator.calculate(
            month,
            list + txn("2026-12-12", 2000, shopping, "Amazon refund 2", kind = TransactionKind.INCOME),
        )
        assertEquals(Money.ZERO, overRefund.totalExpense)
        assertTrue(overRefund.byCategory.isEmpty())
    }

    @Test
    fun detectsMonthlyRent_andIgnoresOneOffs() {
        val list = listOf(
            txn("2026-10-01", 15000, rent, "House rent"),
            txn("2026-11-02", 15000, rent, "House rent"),
            txn("2026-12-01", 15000, rent, "House rent"),
            txn("2026-11-05", 649, ott, "Netflix"),
            txn("2026-12-05", 649, ott, "Netflix"),
            txn("2026-12-12", 2500, shopping, "Shoes"),
        )
        val found = RecurringDetector.detect(list, today = LocalDate.parse("2026-12-26"))
        assertEquals(listOf("Netflix", "House rent").sorted(), found.map { it.title }.sorted())
        val rentItem = found.first { it.title == "House rent" }
        assertEquals(LocalDate.parse("2027-01-01"), rentItem.nextDueDate)
        assertTrue(rentItem.paidThisCycle)
        // Hidden by the user.
        assertTrue(RecurringDetector.detect(list, LocalDate.parse("2026-12-26"), setOf(rentItem.key)).none { it.title == "House rent" })
    }

    @Test
    fun recurringNeedsConsecutiveMonthsAndSimilarDay() {
        val list = listOf(
            txn("2026-09-01", 649, ott, "Netflix"),
            txn("2026-12-20", 649, ott, "Netflix"),
        )
        assertTrue(RecurringDetector.detect(list, LocalDate.parse("2026-12-26")).isEmpty())
    }

    @Test
    fun weeklySummary() {
        val list = listOf(
            txn("2026-12-15", 500, shopping, "A"), // previous week (Mon 14 - Sun 20)
            txn("2026-12-22", 800, shopping, "B"), // last week (Mon 21 - Sun 27) relative to Mon 28
            txn("2026-12-23", 15000, rent, "Rent"),
        )
        val week = WeeklySummaryCalculator.lastWeek(list, LocalDate.parse("2026-12-28"))
        assertEquals(LocalDate.parse("2026-12-21"), week.from)
        assertEquals(Money(15800_00), week.spent)
        assertEquals(Money(500_00), week.previousWeekSpent)
        assertEquals(rent, week.topCategory)
    }

    @Test
    fun refundMatchesMerchant() {
        val list = listOf(
            txn("2026-12-02", 1299, shopping, "Amazon shoes"),
            txn("2026-12-03", 799, shopping, "Myntra shirt"),
        )
        val match = RefundMatcher.bestMatch(list, "AMAZON", Money(1299_00), LocalDate.parse("2026-12-20"))
        assertEquals("Amazon shoes", match?.note)
        assertNull(RefundMatcher.bestMatch(list, "FLIPKART", Money(100_00), LocalDate.parse("2026-12-20")))
    }

    @Test
    fun atmAndCardBillAreTransfers() {
        val atm = BankSmsParser.parse("BZ-SBIINB", "Rs.2000 withdrawn at ATM S1AW000123 from A/c XX1234 on 26-12-26. Avl bal Rs.10000")!!
        assertEquals(TransactionKind.TRANSFER, atm.kind)
        assertEquals(TransferTarget.CASH, atm.transferTarget)

        val bill = BankSmsParser.parse("VM-HDFCBK-S", "Sent Rs.12000.00 From HDFC Bank A/C *1234 To CRED On 26/12/26 Ref 436512345690")!!
        assertEquals(TransactionKind.TRANSFER, bill.kind)
        assertEquals(TransferTarget.CREDIT_CARD, bill.transferTarget)

        val cardSide = BankSmsParser.parse("AD-SBICRD-T", "Payment of Rs 12,000.00 received on your SBI Credit Card ending 5678 on 26-12-26. Thank you.")!!
        assertEquals(TransactionKind.TRANSFER, cardSide.kind)
        assertTrue(cardSide.hintIsDestination)

        // Spending on a card is still an expense.
        val spend = BankSmsParser.parse("AD-SBICRD-T", "Rs.1,499.00 spent on your SBI Credit Card ending 5678 at AMAZON on 26/12/26.")!!
        assertEquals(TransactionKind.EXPENSE, spend.kind)

        val refund = BankSmsParser.parse("AD-AXISBK", "Refund of Rs 799.00 from AMAZON has been credited to your Axis Bank Card XX9876 on 26-12-26.")!!
        assertTrue(refund.isRefund)
    }

    @Test
    fun billDueStatements() {
        val today = LocalDate.parse("2026-12-26")
        val a = BillDueParser.parse("VM-SBICRD-S", "Total Amt Due Rs 12,000, Min Amt Due Rs 600 for card XX5678. Due by 05-Jan-27.", today)
        assertNotNull(a); a!!
        assertEquals(Money(12000_00), a.totalDue)
        assertEquals(Money(600_00), a.minimumDue)
        assertEquals(LocalDate.parse("2027-01-05"), a.dueDate)
        assertEquals("5678", a.cardHint)
        assertEquals("SBI Card", a.bankName)

        val b = BillDueParser.parse("AD-HDFCBK-S", "HDFC Bank Credit Card XX1234 statement: Total due: INR 8,450.50, Minimum due: INR 425.00. Payment due date 12/01/2027.", today)!!
        assertEquals(LocalDate.parse("2027-01-12"), b.dueDate)
        assertEquals(Money(845_050), b.totalDue)

        val c = BillDueParser.parse("JM-AXSBKS-S", "Statement for Axis Bank card ending 4321: Amount due Rs.3,200 payable by Jan 8.", today)!!
        assertEquals(LocalDate.parse("2027-01-08"), c.dueDate)

        assertNull(BillDueParser.parse("AD-SBICRD-T", "Payment of Rs 12,000 received on your card ending 5678. Thank you.", today))
    }

    @Test
    fun upiNotifications() {
        val gpay = "com.google.android.apps.nbu.paisa.user"
        val paid = UpiNotificationParser.parse(gpay, "Payment successful", "₹40 paid to Raju Tea Stall")!!
        assertEquals(Money(40_00), paid.amount)
        assertEquals(TransactionKind.EXPENSE, paid.kind)
        assertEquals("Raju Tea Stall", paid.merchant)

        val received = UpiNotificationParser.parse("com.phonepe.app", "Received ₹500 from Rahul Sharma", null)!!
        assertEquals(TransactionKind.INCOME, received.kind)
        assertEquals("Rahul Sharma", received.merchant)

        val sentYou = UpiNotificationParser.parse("net.one97.paytm", "Anita sent you ₹250", "Tap to see details")!!
        assertEquals(TransactionKind.INCOME, sentYou.kind)
        assertEquals("Anita", sentYou.merchant)

        assertNull(UpiNotificationParser.parse(gpay, "Rahul requested ₹300", "Pay now"))
        assertNull(UpiNotificationParser.parse(gpay, "Payment failed", "₹40 to Raju Tea Stall"))
        assertNull(UpiNotificationParser.parse(gpay, "Bill reminder", "Your electricity bill of ₹1,200 is due"))
        assertFalse(UpiNotificationParser.supportedApps.containsKey("com.whatsapp"))
    }
}
