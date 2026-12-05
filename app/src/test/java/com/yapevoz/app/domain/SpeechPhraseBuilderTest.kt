package com.yapevoz.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeechPhraseBuilderTest {

    private val namedPayment = DetectedPayment(
        senderName = "Juan Pérez",
        amountCents = 2_550,
        rawText = "Recibiste S/ 25.50 de Juan Pérez"
    )

    private val unknownPayment = DetectedPayment(
        senderName = null,
        amountCents = 2_550,
        rawText = "Recibiste S/ 25.50"
    )

    @Test
    fun `builds a phrase with the sender name`() {
        val phrase = SpeechPhraseBuilder.build(
            payment = namedPayment,
            repeatAnnouncement = false,
            announceWithoutName = true
        )

        assertEquals(
            "Llegó un yapeo de Juan Pérez por veinticinco soles con cincuenta céntimos.",
            phrase
        )
    }

    @Test
    fun `builds a phrase without a name when allowed`() {
        val phrase = SpeechPhraseBuilder.build(
            payment = unknownPayment,
            repeatAnnouncement = false,
            announceWithoutName = true
        )

        assertEquals(
            "Llegó un yapeo por veinticinco soles con cincuenta céntimos.",
            phrase
        )
    }

    @Test
    fun `returns null without a name when not allowed`() {
        val phrase = SpeechPhraseBuilder.build(
            payment = unknownPayment,
            repeatAnnouncement = false,
            announceWithoutName = false
        )

        assertNull(phrase)
    }

    @Test
    fun `builds a compact phrase in business mode`() {
        val phrase = SpeechPhraseBuilder.build(
            payment = namedPayment,
            repeatAnnouncement = false,
            announceWithoutName = true,
            businessMode = true
        )

        assertEquals("Yape de Juan Pérez, veinticinco con cincuenta.", phrase)
    }

    @Test
    fun `repeats the phrase when configured`() {
        val phrase = SpeechPhraseBuilder.build(
            payment = DetectedPayment("Ana", 500, "Recibiste S/ 5 de Ana"),
            repeatAnnouncement = true,
            announceWithoutName = true
        )

        assertEquals(
            "Llegó un yapeo de Ana por cinco soles. " +
                "Llegó un yapeo de Ana por cinco soles.",
            phrase
        )
    }
}
