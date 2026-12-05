package com.yapevoz.app.domain

object SpeechPhraseBuilder {

    fun build(
        payment: DetectedPayment,
        repeatAnnouncement: Boolean,
        announceWithoutName: Boolean
    ): String? {
        val amount = NumberToSpanish.amountInWords(payment.amountCents)
        val name = payment.senderName?.trim()?.takeIf { it.isNotEmpty() }

        val phrase = when {
            name != null -> "Llegó un yapeo de $name por $amount."
            announceWithoutName -> "Llegó un yapeo por $amount."
            else -> return null
        }

        return if (repeatAnnouncement) "$phrase $phrase" else phrase
    }
}
