package com.yapevoz.app.data

import android.content.Context
import com.yapevoz.app.domain.DetectedPayment
import org.json.JSONArray
import org.json.JSONObject

data class PaymentRecord(
    val id: Long,
    val timestamp: Long,
    val senderName: String?,
    val amountCents: Long,
    val rawText: String,
    val packageName: String
)

object PaymentHistoryStore {

    private const val PREFS_NAME = "yapevoz_history"
    private const val KEY_PAYMENTS = "payments_v1"
    private const val MAX_RECORDS = 300

    @Synchronized
    fun add(context: Context, payment: DetectedPayment, packageName: String): PaymentRecord {
        val now = System.currentTimeMillis()
        val record = PaymentRecord(
            id = now,
            timestamp = now,
            senderName = payment.senderName,
            amountCents = payment.amountCents,
            rawText = payment.rawText.take(4_000),
            packageName = packageName
        )

        val records = all(context).toMutableList()
        records.add(0, record)
        while (records.size > MAX_RECORDS) {
            records.removeAt(records.lastIndex)
        }
        write(context, records)
        return record
    }

    fun all(context: Context): List<PaymentRecord> {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PAYMENTS, null) ?: return emptyList()

        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val record = fromJson(item) ?: continue
                    add(record)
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
            .remove(KEY_PAYMENTS)
            .apply()
    }

    private fun write(context: Context, records: List<PaymentRecord>) {
        val array = JSONArray()
        records.forEach { array.put(toJson(it)) }

        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PAYMENTS, array.toString())
            .apply()
    }

    private fun toJson(record: PaymentRecord): JSONObject {
        return JSONObject().apply {
            put("id", record.id)
            put("timestamp", record.timestamp)
            put("senderName", record.senderName ?: "")
            put("amountCents", record.amountCents)
            put("rawText", record.rawText)
            put("packageName", record.packageName)
        }
    }

    private fun fromJson(json: JSONObject): PaymentRecord? {
        val timestamp = json.optLong("timestamp", 0L)
        val amountCents = json.optLong("amountCents", 0L)
        if (timestamp <= 0L || amountCents <= 0L) return null

        val name = json.optString("senderName", "")
            .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }

        return PaymentRecord(
            id = json.optLong("id", timestamp),
            timestamp = timestamp,
            senderName = name,
            amountCents = amountCents,
            rawText = json.optString("rawText", ""),
            packageName = json.optString("packageName", "")
        )
    }
}
