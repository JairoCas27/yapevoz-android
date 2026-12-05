package com.yapevoz.app.domain

data class DetectedPayment(
    val senderName: String?,
    val amountCents: Long,
    val rawText: String
)
