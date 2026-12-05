package com.yapevoz.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class RawNotificationEntry(
    val timestamp: Long,
    val packageName: String,
    val text: String,
    val detectedCount: Int
)

object RawNotificationStore {

    private const val PREFS_NAME = "yapevoz_raw_logs"
    private const val KEY_LOGS = "logs_v1"
    private const val MAX_RECORDS = 50

    @Synchronized
    fun add(context: Context, packageName: String, text: String, detectedCount: Int) {
        val entry = RawNotificationEntry(
            timestamp = System.currentTimeMillis(),
            packageName = packageName,
            text = text.take(5_000),
            detectedCount = detectedCount
        )

        val entries = all(context).toMutableList()
        entries.add(0, entry)
        while (entries.size > MAX_RECORDS) {
            entries.removeAt(entries.lastIndex)
        }

        val array = JSONArray()
        entries.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("timestamp", item.timestamp)
                    put("packageName", item.packageName)
                    put("text", item.text)
                    put("detectedCount", item.detectedCount)
                }
            )
        }

        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LOGS, array.toString())
            .apply()
    }

    fun all(context: Context): List<RawNotificationEntry> {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_LOGS, null) ?: return emptyList()

        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val timestamp = item.optLong("timestamp", 0L)
                    val text = item.optString("text", "")
                    if (timestamp <= 0L || text.isBlank()) continue
                    add(
                        RawNotificationEntry(
                            timestamp = timestamp,
                            packageName = item.optString("packageName", ""),
                            text = text,
                            detectedCount = item.optInt("detectedCount", 0)
                        )
                    )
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
            .remove(KEY_LOGS)
            .apply()
    }
}
