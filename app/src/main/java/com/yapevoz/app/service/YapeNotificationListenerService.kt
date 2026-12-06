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
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class YapeNotificationListenerService : NotificationListenerService() {

    private lateinit var settingsRepository: SettingsRepository
    private val notificationExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
    }

    override fun onDestroy() {
        isConnected = false
        notificationExecutor.shutdown()
        super.onDestroy()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        isConnected = true
        Log.i(AppConfig.LOG_TAG, "Listener de notificaciones conectado")
        // Prepara el motor de voz antes del primer yapeo para no perder el primero.
        SpeechController.warmUp(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn ?: return
        // Las ráfagas de yapeos se procesan en orden, sin bloquear el hilo principal.
        notificationExecutor.execute {
            try {
                handleNotification(notification)
            } catch (throwable: Throwable) {
                Log.e(AppConfig.LOG_TAG, "Error procesando una notificación", throwable)
            }
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        isConnected = false
        Log.w(AppConfig.LOG_TAG, "Listener de notificaciones desconectado")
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

        payments.forEachIndexed { index, payment ->
            // La huella incluye la notificación original (key, hora y texto) y el pago
            // dentro de ella. Así dos clientes distintos con el mismo nombre y monto
            // no se descartan, pero una reentrega de la misma notificación sí.
            val dedupeKey = buildString {
                append(sbn.packageName)
                append('|')
                append(sbn.key)
                append('|')
                append(sbn.postTime)
                append('|')
                append(text.hashCode())
                append('|')
                append(index)
                append('|')
                append(payment.senderName.orEmpty().lowercase())
                append('|')
                append(payment.amountCents)
            }
            if (NotificationDeduplicator.isDuplicate(this, dedupeKey, DEDUPE_WINDOW_MS)) {
                return@forEachIndexed
            }

            PaymentHistoryStore.add(this, payment, sbn.packageName)
            sendBroadcast(
                Intent(AppConfig.ACTION_PAYMENT_RECEIVED).setPackage(packageName)
            )

            if (!settings.voiceEnabled) return@forEachIndexed

            val phrase = SpeechPhraseBuilder.build(
                payment = payment,
                repeatAnnouncement = settings.repeatAnnouncement,
                announceWithoutName = settings.announceWithoutName,
                businessMode = settings.businessMode
            ) ?: return@forEachIndexed

            Log.i(AppConfig.LOG_TAG, "Aviso de voz: $phrase")
            SpeechController.speak(this, phrase, settings)
        }
    }

    companion object {
        private const val FRESHNESS_MS = 5 * 60 * 1000L

        // La huella identifica la notificación exacta, así que basta una ventana
        // corta para descartar reentregas. Una ventana larga podría silenciar un
        // yapeo nuevo si Yape reutiliza la misma notificación.
        private const val DEDUPE_WINDOW_MS = 60_000L

        @Volatile
        var isConnected: Boolean = false
            private set
    }
}
