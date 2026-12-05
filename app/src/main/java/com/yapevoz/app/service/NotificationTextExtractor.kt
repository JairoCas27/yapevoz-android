package com.yapevoz.app.service

import android.app.Notification
import android.os.Bundle
import android.service.notification.StatusBarNotification
import android.util.Log
import com.yapevoz.app.AppConfig

object NotificationTextExtractor {

    fun extract(sbn: StatusBarNotification): String {
        return try {
            val extras = sbn.notification.extras
            val parts = linkedSetOf<String>()

            fun add(value: CharSequence?) {
                val text = value?.toString()?.trim().orEmpty()
                if (text.isNotEmpty()) {
                    parts.add(text)
                }
            }

            add(extras.getCharSequence(Notification.EXTRA_TITLE))
            add(extras.getCharSequence(Notification.EXTRA_TITLE_BIG))
            add(extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE))
            add(extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
            add(extras.getCharSequence(Notification.EXTRA_TEXT))
            add(extras.getCharSequence(Notification.EXTRA_BIG_TEXT))
            add(extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT))

            extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { add(it) }

            // En notificaciones de estilo mensaje solo interesa el último mensaje,
            // para no volver a leer pagos antiguos que siguen en el historial.
            @Suppress("DEPRECATION")
            val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
            val lastMessage = messages?.lastOrNull() as? Bundle
            if (lastMessage != null) {
                add(lastMessage.getCharSequence("text"))
            }

            val collected = parts.toList()
            collected
                .filter { value ->
                    collected.none { other ->
                        other.length > value.length &&
                            other.contains(value, ignoreCase = true)
                    }
                }
                .joinToString("\n")
        } catch (exception: Exception) {
            Log.w(AppConfig.LOG_TAG, "No se pudo extraer el texto de la notificación", exception)
            ""
        }
    }
}

object NotificationDeduplicator {

    private const val MAX_KEYS = 150
    private const val PRUNE_AFTER_MS = 120_000L

    private val seen = LinkedHashMap<String, Long>()

    @Synchronized
    fun isDuplicate(key: String, windowMs: Long): Boolean {
        val now = System.currentTimeMillis()

        val iterator = seen.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (now - entry.value > PRUNE_AFTER_MS) {
                iterator.remove()
            }
        }

        val previous = seen[key]
        if (previous != null && now - previous < windowMs) {
            return true
        }

        seen[key] = now
        while (seen.size > MAX_KEYS) {
            val oldest = seen.entries.firstOrNull() ?: break
            seen.remove(oldest.key)
        }
        return false
    }
}
