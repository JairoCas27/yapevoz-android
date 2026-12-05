package com.yapevoz.app.util

import android.content.Context
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat

object PermissionChecks {

    fun hasNotificationAccess(context: Context): Boolean {
        return try {
            NotificationManagerCompat
                .getEnabledListenerPackages(context)
                .contains(context.packageName)
        } catch (_: Exception) {
            false
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        return try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                ?: return false
            powerManager.isIgnoringBatteryOptimizations(context.packageName)
        } catch (_: Exception) {
            false
        }
    }
}
