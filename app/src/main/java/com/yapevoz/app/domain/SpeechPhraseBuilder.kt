package com.yapevoz.app.domain

object SpeechPhraseBuilder {

    fun build(
        payment: DetectedPayment,
        repeatAnnouncement: Boolean,
        announceWithoutName: Boolean,
        businessMode: Boolean = false
    ): String? {
        val name = payment.senderName?.trim()?.takeIf { it.isNotEmpty() }

        val phrase = if (businessMode) {
            val amount = NumberToSpanish.amountInWordsCompact(payment.amountCents)
            when {
                name != null -> "Yape de $name, $amount."
                announceWithoutName -> "Yape, $amount."
                else -> return null
            }
        } else {
            val amount = NumberToSpanish.amountInWords(payment.amountCents)
            when {
                name != null -> "Llegó un yapeo de $name por $amount."
                announceWithoutName -> "Llegó un yapeo por $amount."
                else -> return null
            }
        }

        return if (repeatAnnouncement) "$phrase $phrase" else phrase
    }
}
