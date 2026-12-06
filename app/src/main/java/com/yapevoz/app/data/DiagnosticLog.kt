package com.yapevoz.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class DiagnosticEntry(
    val timestamp: Long,
    val message: String
)

/**
 * Registro corto y local de lo que hace la app (notificación recibida, pago
 * detectado, estado de la voz). Sirve para revisar por qué no suena un aviso.
 */
object DiagnosticLog {

    private const val PREFS_NAME = "yapevoz_events"
    private const val KEY_EVENTS = "events_v1"
    private const val MAX_ENTRIES = 120

    @Synchronized
    fun add(context: Context, message: String) {
        val entry = DiagnosticEntry(
            timestamp = System.currentTimeMillis(),
            message = message.take(1_500)
        )
        val entries = all(context).toMutableList()
        entries.add(0, entry)
        while (entries.size > MAX_ENTRIES) {
            entries.removeAt(entries.lastIndex)
        }
        save(context, entries)
    }

    @Synchronized
    fun all(context: Context): List<DiagnosticEntry> {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_EVENTS, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val message = item.optString("message", "")
                    val timestamp = item.optLong("timestamp", 0L)
                    if (message.isNotBlank() && timestamp > 0L) {
                        add(DiagnosticEntry(timestamp, message))
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun clear(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_EVENTS)
            .apply()
    }

    private fun save(context: Context, entries: List<DiagnosticEntry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject().apply {
                    put("timestamp", entry.timestamp)
                    put("message", entry.message)
                }
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_EVENTS, array.toString())
            .apply()
    }
}
