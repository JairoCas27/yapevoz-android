package com.yapevoz.app.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object MoneyFormat {

    fun display(cents: Long): String {
        val safeCents = cents.coerceAtLeast(0)
        val whole = safeCents / 100
        val fraction = (safeCents % 100).toString().padStart(2, '0')
        val grouped = whole.toString()
            .reversed()
            .chunked(3)
            .joinToString(",")
            .reversed()
        return "S/ $grouped.$fraction"
    }
}

object TimeFormat {

    private val locale = Locale("es", "PE")

    fun short(timestamp: Long): String {
        val now = Calendar.getInstance()
        val then = Calendar.getInstance().apply { timeInMillis = timestamp }
        val time = SimpleDateFormat("HH:mm", locale).format(Date(timestamp))
        val sameYear = now.get(Calendar.YEAR) == then.get(Calendar.YEAR)
        val sameDay = sameYear && now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)

        if (sameDay) return "Hoy, $time"

        val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val wasYesterday = yesterday.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
            yesterday.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
        if (wasYesterday) return "Ayer, $time"

        val pattern = if (sameYear) "dd MMM, HH:mm" else "dd MMM yyyy, HH:mm"
        return SimpleDateFormat(pattern, locale).format(Date(timestamp))
    }

    fun full(timestamp: Long): String {
        return SimpleDateFormat("dd/MM/yyyy HH:mm:ss", locale).format(Date(timestamp))
    }
}
