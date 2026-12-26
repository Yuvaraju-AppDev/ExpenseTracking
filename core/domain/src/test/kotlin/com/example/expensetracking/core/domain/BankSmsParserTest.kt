package com.example.expensetracking.core.domain

import com.example.expensetracking.core.domain.sms.BankSmsParser
import com.example.expensetracking.core.domain.sms.CategorySuggester
import com.example.expensetracking.core.model.Money
import com.example.expensetracking.core.model.PaymentChannel
import com.example.expensetracking.core.model.TransactionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Sample messages follow the formats Indian banks use; numbers and names are made up. */
class BankSmsParserTest {

    @Test
    fun hdfcUpiSent() {
        val p = BankSmsParser.parse(
            "VM-HDFCBK-S",
            "Sent Rs.250.00\nFrom HDFC Bank A/C *1234\nTo SWIGGY\nOn 26/12/26\nRef 436512345678\nNot You?\nCall 18002586161/SMS BLOCK UPI to 7308080808",
        )
        assertNotNull(p); p!!
        assertEquals(Money(25_000), p.amount)
        assertEquals(TransactionKind.EXPENSE, p.kind)
        assertEquals("SWIGGY", p.merchant)
        assertEquals("1234", p.accountHint)
        assertEquals("HDFC", p.bankName)
        assertEquals("436512345678", p.referenceNumber)
        assertEquals(PaymentChannel.UPI, p.channel)
        assertEquals("cat_food", CategorySuggester.suggest(p.kind, p.merchant, "", p.channel))
    }

    @Test
    fun sbiUpiDebit() {
        val p = BankSmsParser.parse(
            "JD-SBIUPI-S",
            "Dear UPI user A/C X1234 debited by 20.0 on date 26Dec26 trf to CHAI POINT Refno 436512345679. If not u? call 1800111109. -SBI",
        )!!
        assertEquals(Money(2_000), p.amount)
        assertEquals(TransactionKind.EXPENSE, p.kind)
        assertEquals("CHAI POINT", p.merchant)
        assertEquals("1234", p.accountHint)
        assertEquals("SBI", p.bankName)
        assertEquals("436512345679", p.referenceNumber)
    }

    @Test
    fun iciciDebitWherePayeeIsCredited() {
        val p = BankSmsParser.parse(
            "AX-ICICIT-S",
            "ICICI Bank Acct XX123 debited for Rs 1,250.50 on 26-Dec-26; ZOMATO credited. UPI:436512345680. Call 18002662 for dispute. SMS BLOCK 123 to 9215676766.",
        )!!
        assertEquals(Money(125_050), p.amount)
        assertEquals(TransactionKind.EXPENSE, p.kind)
        assertEquals("ZOMATO", p.merchant)
        assertEquals("123", p.accountHint)
        assertEquals("ICICI", p.bankName)
        assertEquals("436512345680", p.referenceNumber)
    }

    @Test
    fun cardSpendWithBalance() {
        val p = BankSmsParser.parse(
            "AD-HDFCBK",
            "Rs.499.00 spent on HDFC Bank Card x5678 at NETFLIX on 2026-12-26:10:15:00.Avl bal:Rs.45,000.00.Not you? Call 18002586161",
        )!!
        assertEquals(Money(49_900), p.amount)
        assertEquals("NETFLIX", p.merchant)
        assertEquals("5678", p.accountHint)
        assertEquals(PaymentChannel.CARD, p.channel)
        assertEquals(Money(4_500_000), p.availableBalance)
        assertEquals("cat_ott", CategorySuggester.suggest(p.kind, p.merchant, "", p.channel))
    }

    @Test
    fun salaryCredit() {
        val body = "Dear Customer, INR 85,000.00 credited to your A/c No XX1234 on 26-12-2026 through NEFT with UTR CITIN26123456789 by ACME TECHNOLOGIES PVT LTD, INFO: SALARY DEC. Avl Bal INR 1,20,500.00"
        val p = BankSmsParser.parse("VM-HDFCBK", body)!!
        assertEquals(Money(8_500_000), p.amount)
        assertEquals(TransactionKind.INCOME, p.kind)
        assertEquals("ACME TECHNOLOGIES PVT LTD", p.merchant)
        assertEquals("CITIN26123456789", p.referenceNumber)
        assertEquals("cat_salary", CategorySuggester.suggest(p.kind, p.merchant, body, p.channel))
    }

    @Test
    fun upiCreditFromVpa() {
        val p = BankSmsParser.parse(
            "BP-SBIINB",
            "Your A/C XXXXX1234 has been credited by Rs.500.00 on 26/12/26 by VPA rahul.k@okaxis (UPI Ref No 436512345682). -SBI",
        )!!
        assertEquals(Money(50_000), p.amount)
        assertEquals(TransactionKind.INCOME, p.kind)
        assertEquals("rahul.k@okaxis", p.merchant)
        assertEquals("1234", p.accountHint)
    }

    @Test
    fun impsDebitUsesInfoField() {
        val p = BankSmsParser.parse(
            "VK-KOTAKB",
            "Your A/c XX1234 is debited with INR 1,500.00 on 26-12-26 by NEFT/IMPS. Info: IMPS/P2A/436512345681/RAHUL SHARMA. Avl Bal INR 10,000.00",
        )!!
        assertEquals(Money(150_000), p.amount)
        assertEquals("RAHUL SHARMA", p.merchant)
        assertEquals("Kotak", p.bankName)
        assertEquals(PaymentChannel.NET_BANKING, p.channel)
    }

    @Test
    fun atmWithdrawal() {
        val p = BankSmsParser.parse(
            "BZ-SBIINB",
            "Rs.2000 withdrawn at ATM S1AW000123 from A/c XX1234 on 26-12-26. Avl bal Rs.10000",
        )!!
        assertEquals(Money(200_000), p.amount)
        // Cash moved from the bank to your wallet: a transfer, not spending.
        assertEquals(TransactionKind.TRANSFER, p.kind)
        assertEquals(PaymentChannel.ATM, p.channel)
    }

    @Test
    fun refundIsIncome() {
        val p = BankSmsParser.parse(
            "AD-AXISBK",
            "Refund of Rs 799.00 from AMAZON has been credited to your Axis Bank Card XX9876 on 26-12-26.",
        )!!
        assertEquals(TransactionKind.INCOME, p.kind)
        assertEquals(Money(79_900), p.amount)
        assertEquals("Axis", p.bankName)
        assertEquals("AMAZON", p.merchant)
    }

    @Test
    fun rejectsNonTransactions() {
        val rejected = listOf(
            "VM-HDFCBK" to "123456 is your OTP for txn of Rs 2,000 at AMAZON on HDFC Bank card xx1234. Do not share.",
            "VM-GPAYIN" to "Rahul has requested money from you. Rs 500 on Google Pay UPI.",
            "+919876543210" to "Sent Rs 500 to your a/c xx1234, check pls",
            "AD-HDFCBK" to "Get up to Rs 5000 cashback on your HDFC Bank credit card. Apply now!",
            "VM-ICICIB" to "Your a/c XX1234 will be debited with Rs 999 on 01-Jan-27 towards NACH mandate.",
            "VM-SBICRD" to "Total Amt Due Rs 12,000, Min Amt Due Rs 600 for card XX5678. Due by 05-Jan.",
            "VM-AXISBK" to "Txn of Rs 450 on card XX1234 has failed due to incorrect PIN.",
            "VM-AMAZON" to "Your order of Rs 1,299 has been shipped.",
            // DLT promotional suffix: never a transaction alert, even if it looks like one.
            "VM-HDFCBK-P" to "Rs 500 credited to your a/c XX1234 as cashback! Shop more with HDFC Bank",
        )
        rejected.forEach { (sender, body) ->
            assertNull("Should reject: $body", BankSmsParser.parse(sender, body))
        }
    }

    @Test
    fun axisDltTransactionalHeader() {
        val p = BankSmsParser.parse(
            "JM-AXSBKT-T",
            "INR 3,200.00 debited from A/c no. XX4321 on 26-12-26 at 18:20:11 IST. UPI/P2M/436512345683/BLINKIT. Not you? SMS BLOCKUPI to 919951860002",
        )!!
        assertEquals("Axis", p.bankName)
        assertEquals(Money(320_000), p.amount)
        assertEquals("4321", p.accountHint)
    }

    @Test
    fun sbiCardIsNotSbiBank() {
        val p = BankSmsParser.parse(
            "AD-SBICRD-T",
            "Rs.1,499.00 spent on your SBI Credit Card ending 5678 at AMAZON on 26/12/26. Trxn. not done by you? Report at sbicard.com/Dispute",
        )!!
        assertEquals("SBI Card", p.bankName)
        assertEquals("5678", p.accountHint)
        assertEquals("AMAZON", p.merchant)
    }
}
