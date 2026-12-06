package com.yapevoz.app.service

import android.app.Notification
import android.content.Context
import android.os.Bundle
import android.service.notification.StatusBarNotification
import android.util.Log
import com.yapevoz.app.AppConfig
import org.json.JSONArray
import org.json.JSONObject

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
            add(extras.getCharSequence(Notification.EXTRA_INFO_TEXT))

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

    /** Título de la notificación, por si algunas versiones de Yape ponen ahí el nombre. */
    fun extractTitle(sbn: StatusBarNotification): String? {
        return try {
            val extras = sbn.notification.extras
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)
                ?: extras.getCharSequence(Notification.EXTRA_TITLE_BIG)
                ?: extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            title?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }
}

object NotificationDeduplicator {

    private const val PREFS_NAME = "yapevoz_dedupe"
    private const val KEY_SEEN = "seen_v1"
    private const val MAX_KEYS = 400
    private const val PRUNE_AFTER_MS = 15 * 60 * 1000L

    /**
     * Guarda las huellas en disco para que un reinicio del servicio no vuelva a
     * anunciar pagos que ya se avisaron. La ventana es amplia a propósito: la
     * huella identifica la notificación exacta, no solo el nombre y el monto.
     */
    @Synchronized
    fun isDuplicate(context: Context, key: String, windowMs: Long): Boolean {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val seen = load(prefs)

        val iterator = seen.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (now - entry.value > PRUNE_AFTER_MS) {
                iterator.remove()
            }
        }

        val previous = seen[key]
        if (previous != null && now - previous < windowMs) {
            save(prefs, seen)
            return true
        }

        seen[key] = now
        while (seen.size > MAX_KEYS) {
            val oldest = seen.entries.minByOrNull { it.value } ?: break
            seen.remove(oldest.key)
        }
        save(prefs, seen)
        return false
    }

    private fun load(prefs: android.content.SharedPreferences): LinkedHashMap<String, Long> {
        val result = LinkedHashMap<String, Long>()
        val raw = prefs.getString(KEY_SEEN, null) ?: return result
        return try {
            val array = JSONArray(raw)
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val key = item.optString("key", "")
                val timestamp = item.optLong("timestamp", 0L)
                if (key.isNotBlank() && timestamp > 0L) {
                    result[key] = timestamp
                }
            }
            result
        } catch (_: Exception) {
            result
        }
    }

    private fun save(
        prefs: android.content.SharedPreferences,
        seen: Map<String, Long>
    ) {
        val array = JSONArray()
        seen.forEach { (key, timestamp) ->
            array.put(
                JSONObject().apply {
                    put("key", key)
                    put("timestamp", timestamp)
                }
            )
        }
        prefs.edit()
            .putString(KEY_SEEN, array.toString())
            .commit()
    }
}
