package com.yapevoz.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.yapevoz.app.AppConfig
import com.yapevoz.app.MainActivity
import com.yapevoz.app.R
import com.yapevoz.app.data.SettingsRepository

class KeepAliveService : Service() {

    private val watchdogHandler = Handler(Looper.getMainLooper())
    private val listenerWatchdog = object : Runnable {
        override fun run() {
            try {
                // Si MIUI u otro fabricante mató el listener sin avisar, se pide
                // la reconexión. Android la ignora si el acceso ya está activo.
                NotificationListenerService.requestRebind(
                    ComponentName(
                        this@KeepAliveService,
                        YapeNotificationListenerService::class.java
                    )
                )
            } catch (exception: Exception) {
                Log.w(AppConfig.LOG_TAG, "No se pudo verificar el listener", exception)
            }
            watchdogHandler.postDelayed(this, LISTENER_CHECK_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()

        try {
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isRunning = true
            watchdogHandler.removeCallbacks(listenerWatchdog)
            watchdogHandler.postDelayed(listenerWatchdog, LISTENER_CHECK_MS)
        } catch (throwable: Throwable) {
            Log.e(AppConfig.LOG_TAG, "No se pudo iniciar el servicio en primer plano", throwable)
            isRunning = false
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            val repository = SettingsRepository(this)
            repository.save(repository.load().copy(keepAlive = false))
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        watchdogHandler.removeCallbacks(listenerWatchdog)
        isRunning = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_service_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_service_description)
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): android.app.Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, KeepAliveService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.keepalive_notification_title))
            .setContentText(getString(R.string.keepalive_notification_text))
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(
                R.drawable.ic_notification,
                getString(R.string.keepalive_notification_stop),
                stopIntent
            )
            .build()
    }

    companion object {
        const val ACTION_STOP = "com.yapevoz.app.action.STOP_KEEPALIVE"

        private const val CHANNEL_ID = "yapevoz_service"
        private const val NOTIFICATION_ID = 1001
        private const val LISTENER_CHECK_MS = 60_000L

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, KeepAliveService::class.java)
                )
            } catch (throwable: Throwable) {
                Log.e(AppConfig.LOG_TAG, "No se pudo arrancar el servicio", throwable)
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, KeepAliveService::class.java))
            } catch (throwable: Throwable) {
                Log.e(AppConfig.LOG_TAG, "No se pudo detener el servicio", throwable)
            }
        }
    }
}
