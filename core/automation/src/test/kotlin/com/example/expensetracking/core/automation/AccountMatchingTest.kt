package com.example.expensetracking.core.automation

import com.example.expensetracking.core.domain.sms.BankSmsParser
import com.example.expensetracking.core.model.Account
import com.example.expensetracking.core.model.AccountType
import com.example.expensetracking.core.model.ReminderTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId

class AccountMatchingTest {

    private val accounts = listOf(
        Account("acc_sbi", "SBI", AccountType.BANK, "🏦"),
        Account("acc_hdfc", "HDFC", AccountType.BANK, "🏦"),
        Account("acc_icici", "ICICI", AccountType.BANK, "🏦", lastFourDigits = "0123"),
        Account("acc_cc", "Credit card", AccountType.CREDIT_CARD, "💳"),
        Account("acc_cash", "Hand cash", AccountType.CASH, "💵"),
    )

    private fun match(sender: String, body: String) =
        SmsImporter.matchAccount(BankSmsParser.parse(sender, body)!!, body, accounts)

    @Test
    fun lastDigitsWin() {
        assertEquals("acc_icici", match("AX-ICICIT-S", "ICICI Bank Acct XX123 debited for Rs 99.00 on 26-Dec-26; ZOMATO credited. UPI:436512345680."))
    }

    @Test
    fun bankNameWhenNoDigitsSaved() {
        assertEquals("acc_hdfc", match("VM-HDFCBK-S", "Sent Rs.250.00 From HDFC Bank A/C *1234 To SWIGGY On 26/12/26 Ref 436512345678"))
    }

    @Test
    fun creditCardSpendGoesToCardAccount() {
        assertEquals("acc_cc", match("AD-SBICRD-T", "Rs.1,499.00 spent on your SBI Credit Card ending 5678 at AMAZON on 26/12/26."))
    }

    @Test
    fun unknownBankHasNoSuggestion() {
        assertNull(match("VK-KOTAKB", "Your A/c XX9999 is debited with INR 1,500.00 on 26-12-26. Info: IMPS/P2A/436512345681/RAHUL"))
    }

    @Test
    fun reminderDelay() {
        val zone = ZoneId.of("Asia/Kolkata")
        fun delayAt(isoLocal: String, time: ReminderTime): Duration =
            AutomationScheduler.delayUntil(LocalDateTime.parse(isoLocal).atZone(zone), time)
        assertEquals(Duration.ofHours(3), delayAt("2026-12-26T18:00:00", ReminderTime(21, 0)))
        // Already past today -> tomorrow.
        assertEquals(Duration.ofHours(23), delayAt("2026-12-26T22:00:00", ReminderTime(21, 0)))
        // Exactly at the time (the worker itself) -> tomorrow, never twice the same day.
        assertEquals(Duration.ofDays(1), delayAt("2026-12-26T21:00:00", ReminderTime(21, 0)))
    }
}
