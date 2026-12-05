package com.yapevoz.app.service

import android.app.Notification
import android.content.ComponentName
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.yapevoz.app.AppConfig
import com.yapevoz.app.data.AppSettings
import com.yapevoz.app.data.PaymentHistoryStore
import com.yapevoz.app.data.RawNotificationStore
import com.yapevoz.app.data.SettingsRepository
import com.yapevoz.app.domain.SpeechPhraseBuilder
import com.yapevoz.app.domain.YapeParser

class YapeNotificationListenerService : NotificationListenerService() {

    private lateinit var settingsRepository: SettingsRepository

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn ?: return
        try {
            handleNotification(notification)
        } catch (throwable: Throwable) {
            Log.e(AppConfig.LOG_TAG, "Error procesando una notificación", throwable)
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        try {
            requestRebind(ComponentName(this, YapeNotificationListenerService::class.java))
        } catch (exception: Exception) {
            Log.w(AppConfig.LOG_TAG, "No se pudo reconectar el listener", exception)
        }
    }

    private fun handleNotification(sbn: StatusBarNotification) {
        val settings = settingsRepository.load()
        val watchedPackages = settings.packageSet().ifEmpty {
            AppSettings.DEFAULT_PACKAGES.split(',').toSet()
        }
        if (sbn.packageName !in watchedPackages) return

        if (sbn.isOngoing) return
        if (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val now = System.currentTimeMillis()
        val postTime = sbn.postTime
        if (postTime > 0L && (postTime < now - FRESHNESS_MS || postTime > now + 10_000L)) {
            return
        }

        val text = NotificationTextExtractor.extract(sbn)
        if (text.isBlank()) return

        val payments = try {
            YapeParser.parse(text)
        } catch (exception: Exception) {
            Log.e(AppConfig.LOG_TAG, "Error en el analizador", exception)
            emptyList()
        }

        RawNotificationStore.add(this, sbn.packageName, text, payments.size)
        sendBroadcast(
            Intent(AppConfig.ACTION_RAW_LOG_UPDATED).setPackage(packageName)
        )

        if (payments.isEmpty()) {
            Log.d(AppConfig.LOG_TAG, "Notificación de Yape sin pago detectado (${sbn.packageName})")
            return
        }

        for (payment in payments) {
            val dedupeKey = buildString {
                append(sbn.packageName)
                append('|')
                append(payment.senderName.orEmpty().lowercase())
                append('|')
                append(payment.amountCents)
            }
            if (NotificationDeduplicator.isDuplicate(dedupeKey, DEDUPE_WINDOW_MS)) {
                continue
            }

            PaymentHistoryStore.add(this, payment, sbn.packageName)
            sendBroadcast(
                Intent(AppConfig.ACTION_PAYMENT_RECEIVED).setPackage(packageName)
            )

            if (!settings.voiceEnabled) continue

            val phrase = SpeechPhraseBuilder.build(
                payment = payment,
                repeatAnnouncement = settings.repeatAnnouncement,
                announceWithoutName = settings.announceWithoutName
            ) ?: continue

            Log.i(AppConfig.LOG_TAG, "Aviso de voz: $phrase")
            SpeechController.speak(this, phrase, settings)
        }
    }

    companion object {
        private const val FRESHNESS_MS = 5 * 60 * 1000L
        private const val DEDUPE_WINDOW_MS = 10_000L
    }
}
