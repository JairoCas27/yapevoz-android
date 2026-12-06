package com.yapevoz.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YapeParserTest {

    @Test
    fun `parses the real Yape notification format`() {
        val payments = YapeParser.parse("Recibiste S/ 25.50 de Juan Pérez")

        assertEquals(1, payments.size)
        assertEquals("Juan Pérez", payments[0].senderName)
        assertEquals(2_550L, payments[0].amountCents)
    }

    @Test
    fun `parses big text with commerce and date`() {
        val text = "Recibiste S/ 25.50 de Juan Pérez\n" +
            "Comercio: Mi Tienda\n" +
            "Fecha: 26/09/2025 15:30"

        val payments = YapeParser.parse(text)

        assertEquals(1, payments.size)
        assertEquals("Juan Pérez", payments[0].senderName)
        assertEquals(2_550L, payments[0].amountCents)
    }

    @Test
    fun `parses names with accents`() {
        val payment = YapeParser.parse("Recibiste S/ 8.00 de José Luis Núñez").single()

        assertEquals("José Luis Núñez", payment.senderName)
        assertEquals(800L, payment.amountCents)
    }

    @Test
    fun `parses uppercase notifications`() {
        val payment = YapeParser.parse("RECIBISTE S/ 5 DE JUAN PEREZ").single()

        assertEquals("Juan Perez", payment.senderName)
        assertEquals(500L, payment.amountCents)
    }

    @Test
    fun `parses amounts with dollar style thousands and decimals`() {
        assertEquals(
            123_456L,
            YapeParser.parse("Recibiste S/ 1,234.56 de Ana Torres").single().amountCents
        )
        assertEquals(
            123_456L,
            YapeParser.parse("Recibiste S/ 1.234,56 de Ana Torres").single().amountCents
        )
    }

    @Test
    fun `parses amounts written with soles`() {
        val payment = YapeParser.parse("Recibiste 25 soles de Juan").single()

        assertEquals("Juan", payment.senderName)
        assertEquals(2_500L, payment.amountCents)
    }

    @Test
    fun `parses small amounts`() {
        val payment = YapeParser.parse("Recibiste S/ 0.50 de Ana").single()

        assertEquals("Ana", payment.senderName)
        assertEquals(50L, payment.amountCents)
    }

    @Test
    fun `keeps payment without sender name`() {
        val payment = YapeParser.parse("Recibiste S/ 15.00").single()

        assertNull(payment.senderName)
        assertEquals(1_500L, payment.amountCents)
    }

    @Test
    fun `parses alternative incoming phrasings`() {
        val yapeo = YapeParser.parse("Yapeo recibido de Rosa Quispe S/ 30").single()
        assertEquals("Rosa Quispe", yapeo.senderName)
        assertEquals(3_000L, yapeo.amountCents)

        val teYapeo = YapeParser.parse("Te yapeó María García S/ 10").single()
        assertEquals("María García", teYapeo.senderName)
        assertEquals(1_000L, teYapeo.amountCents)

        val exclamation = YapeParser.parse("¡Yapeo recibido! María García te yapeó S/ 10")
            .single()
        assertEquals("María García", exclamation.senderName)
        assertEquals(1_000L, exclamation.amountCents)

        val transitive = YapeParser.parse("Te transfirió S/ 10 Juan Pérez").single()
        assertEquals("Juan Pérez", transitive.senderName)
        assertEquals(1_000L, transitive.amountCents)

        val withPor = YapeParser.parse("Recibiste un yapeo de José Luis por S/ 8.00")
            .single()
        assertEquals("José Luis", withPor.senderName)
        assertEquals(800L, withPor.amountCents)

        val teLlego = YapeParser.parse("Te llegó S/ 10 de Ana").single()
        assertEquals("Ana", teLlego.senderName)
        assertEquals(1_000L, teLlego.amountCents)
    }

    @Test
    fun `does not repeat a payment when text and big text contain the same amount`() {
        val text = "Yape\n" +
            "Recibiste S/ 25.50\n" +
            "Recibiste S/ 25.50 de Juan Pérez\n" +
            "Comercio: Mi Tienda\n" +
            "Fecha: 26/09/2025 15:30"

        val payments = YapeParser.parse(text)

        assertEquals(1, payments.size)
        assertEquals("Juan Pérez", payments[0].senderName)
        assertEquals(2_550L, payments[0].amountCents)
    }

    @Test
    fun `parses several payments in one notification`() {
        val payments = YapeParser.parse(
            "Recibiste S/ 5 de Ana\nRecibiste S/ 7 de Luis"
        )

        assertEquals(2, payments.size)
        assertEquals("Ana", payments[0].senderName)
        assertEquals(500L, payments[0].amountCents)
        assertEquals("Luis", payments[1].senderName)
        assertEquals(700L, payments[1].amountCents)
    }

    @Test
    fun `rejects outgoing payments`() {
        assertTrue(YapeParser.parse("Yapeaste S/ 20 a Pedro").isEmpty())
        assertTrue(YapeParser.parse("Enviaste S/ 20 a Pedro").isEmpty())
        assertTrue(YapeParser.parse("Pagaste S/ 20 en la tienda").isEmpty())
        assertTrue(YapeParser.parse("Transferiste S/ 20 a Pedro").isEmpty())
    }

    @Test
    fun `rejects errors and pending payments`() {
        assertTrue(
            YapeParser.parse("Recibiste S/ 20 de Pedro pero el pago está pendiente").isEmpty()
        )
        assertTrue(
            YapeParser.parse("Recibiste S/ 20 de Pedro. Error al confirmar").isEmpty()
        )
        assertTrue(
            YapeParser.parse("No se pudo recibir el yapeo de Pedro").isEmpty()
        )
        assertTrue(
            YapeParser.parse("Yapeo rechazado por saldo insuficiente").isEmpty()
        )
    }

    @Test
    fun `finds the name even when the title is prepended`() {
        val payment = YapeParser.parse("Yape\nJuan Pérez te yapeó S/ 10").single()

        assertEquals("Juan Pérez", payment.senderName)
        assertEquals(1_000L, payment.amountCents)
    }

    @Test
    fun `parses new business wording`() {
        val payment = YapeParser.parse("¡Nuevo yapeo! Rosa Quispe te yapeó S/ 12.50")
            .single()

        assertEquals("Rosa Quispe", payment.senderName)
        assertEquals(1_250L, payment.amountCents)
    }

    @Test
    fun `lenient mode accepts a payment without the usual phrase`() {
        val payment = YapeParser.parse("Yape\nAna Torres\nS/ 9.90", lenient = true).single()

        assertEquals("Ana Torres", payment.senderName)
        assertEquals(990L, payment.amountCents)
    }

    @Test
    fun `lenient mode still rejects balance and promotions`() {
        assertTrue(
            YapeParser.parse("Tu saldo disponible es S/ 100.00", lenient = true).isEmpty()
        )
        assertTrue(
            YapeParser.parse("Promoción: gana S/ 50.00", lenient = true).isEmpty()
        )
    }

    @Test
    fun `uses the title as name when the text has none`() {
        assertEquals("María García", YapeParser.nameFromTitle("María García"))
        assertNull(YapeParser.nameFromTitle("Yape"))
        assertNull(YapeParser.nameFromTitle(null))
    }

    @Test
    fun `rejects notifications without an amount`() {
        assertTrue(YapeParser.parse("Recibiste un yapeo de Juan").isEmpty())
        assertTrue(YapeParser.parse("Yape").isEmpty())
        assertTrue(YapeParser.parse("").isEmpty())
        assertTrue(YapeParser.parse("   ").isEmpty())
    }
}
