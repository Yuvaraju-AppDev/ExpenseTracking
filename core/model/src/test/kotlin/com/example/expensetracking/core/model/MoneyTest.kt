package com.example.expensetracking.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {

    @Test
    fun `parses whole and decimal amounts into paise`() {
        assertEquals(Money(150_000), Money.parseOrNull("1500"))
        assertEquals(Money(125_050), Money.parseOrNull("1,250.50"))
        assertEquals(Money(50), Money.parseOrNull("0.5"))
        assertEquals(Money(50), Money.parseOrNull(".5"))
    }

    @Test
    fun `rejects invalid amounts`() {
        assertNull(Money.parseOrNull(""))
        assertNull(Money.parseOrNull("."))
        assertNull(Money.parseOrNull("abc"))
        assertNull(Money.parseOrNull("-10"))
        assertNull(Money.parseOrNull("1.234"))
        assertNull(Money.parseOrNull("99999999999"))
    }

    @Test
    fun `editable string drops trailing zero decimals`() {
        assertEquals("1500", Money(150_000).toEditableString())
        assertEquals("1250.50", Money(125_050).toEditableString())
    }

    @Test
    fun `amount input sanitizer`() {
        assertEquals("", AmountInput.sanitize(""))
        assertEquals("12", AmountInput.sanitize("012"))
        assertEquals("0.5", AmountInput.sanitize(".5"))
        assertEquals("12.34", AmountInput.sanitize("12.34"))
        assertEquals("1200", AmountInput.sanitize("1,200"))
        assertNull(AmountInput.sanitize("12.345"))
        assertNull(AmountInput.sanitize("1.2.3"))
        assertNull(AmountInput.sanitize("12a"))
        assertNull(AmountInput.sanitize("1234567890"))
    }
}
