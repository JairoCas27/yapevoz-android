package com.yapevoz.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {

    @Test
    fun `formats money with two decimals`() {
        assertEquals("S/ 0.00", MoneyFormat.display(0))
        assertEquals("S/ 0.05", MoneyFormat.display(5))
        assertEquals("S/ 1.00", MoneyFormat.display(100))
        assertEquals("S/ 25.50", MoneyFormat.display(2_550))
        assertEquals("S/ 1,234.56", MoneyFormat.display(123_456))
    }

    @Test
    fun `never shows negative money`() {
        assertEquals("S/ 0.00", MoneyFormat.display(-100))
    }
}
