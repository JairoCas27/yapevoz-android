package com.yapevoz.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class NumberToSpanishTest {

    @Test
    fun `converts simple numbers`() {
        assertEquals("cero", NumberToSpanish.toWords(0))
        assertEquals("uno", NumberToSpanish.toWords(1))
        assertEquals("quince", NumberToSpanish.toWords(15))
        assertEquals("veintiuno", NumberToSpanish.toWords(21))
        assertEquals("treinta", NumberToSpanish.toWords(30))
        assertEquals("treinta y uno", NumberToSpanish.toWords(31))
        assertEquals("noventa y nueve", NumberToSpanish.toWords(99))
    }

    @Test
    fun `converts hundreds`() {
        assertEquals("cien", NumberToSpanish.toWords(100))
        assertEquals("ciento uno", NumberToSpanish.toWords(101))
        assertEquals("quinientos", NumberToSpanish.toWords(500))
        assertEquals("novecientos noventa y nueve", NumberToSpanish.toWords(999))
    }

    @Test
    fun `converts thousands`() {
        assertEquals("mil", NumberToSpanish.toWords(1_000))
        assertEquals("mil uno", NumberToSpanish.toWords(1_001))
        assertEquals("veintiún mil", NumberToSpanish.toWords(21_000))
        assertEquals("ciento un mil", NumberToSpanish.toWords(101_000))
    }

    @Test
    fun `converts millions`() {
        assertEquals("un millón", NumberToSpanish.toWords(1_000_000))
        assertEquals("dos millones", NumberToSpanish.toWords(2_000_000))
    }

    @Test
    fun `converts amounts in soles and cents`() {
        assertEquals("cero soles", NumberToSpanish.amountInWords(0))
        assertEquals("un sol", NumberToSpanish.amountInWords(100))
        assertEquals("un sol con un céntimo", NumberToSpanish.amountInWords(101))
        assertEquals("un sol con cincuenta céntimos", NumberToSpanish.amountInWords(150))
        assertEquals(
            "veinticinco soles con cincuenta céntimos",
            NumberToSpanish.amountInWords(2_550)
        )
        assertEquals("veintiún soles", NumberToSpanish.amountInWords(2_100))
        assertEquals("mil soles", NumberToSpanish.amountInWords(100_000))
        assertEquals("un millón de soles", NumberToSpanish.amountInWords(100_000_000))
    }

    @Test
    fun `only uses cents when there are no soles`() {
        assertEquals("cincuenta céntimos", NumberToSpanish.amountInWords(50))
        assertEquals("un céntimo", NumberToSpanish.amountInWords(1))
    }
}
