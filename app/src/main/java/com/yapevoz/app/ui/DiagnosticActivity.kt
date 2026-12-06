package com.yapevoz.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.yapevoz.app.R
import com.yapevoz.app.data.DiagnosticEntry
import com.yapevoz.app.data.DiagnosticLog
import com.yapevoz.app.data.RawNotificationEntry
import com.yapevoz.app.data.RawNotificationStore
import com.yapevoz.app.data.SettingsRepository
import com.yapevoz.app.databinding.ActivityDiagnosticBinding
import com.yapevoz.app.databinding.ItemRawNotificationBinding
import com.yapevoz.app.domain.DetectedPayment
import com.yapevoz.app.domain.SpeechPhraseBuilder
import com.yapevoz.app.domain.TimeFormat
import com.yapevoz.app.service.SpeechController
import com.yapevoz.app.service.YapeNotificationListenerService
import com.yapevoz.app.util.PermissionChecks

class DiagnosticActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDiagnosticBinding
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDiagnosticBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.btnCopy.setOnClickListener { copyLogs() }
        binding.btnClearLogs.setOnClickListener { confirmClear() }
        binding.btnReconnect.setOnClickListener { reconnectListener() }
        binding.btnTestVoice.setOnClickListener { testVoice() }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        refreshSystemStatus()
        refreshEvents()

        val entries = RawNotificationStore.all(this)
        binding.logsContainer.removeAllViews()
        entries.forEach { entry ->
            binding.logsContainer.addView(logRow(entry))
        }

        binding.emptyLogs.isVisible = entries.isEmpty()
        binding.btnCopy.isEnabled = entries.isNotEmpty()
        binding.btnClearLogs.isEnabled = entries.isNotEmpty()
    }

    private fun refreshSystemStatus() {
        val hasAccess = PermissionChecks.hasNotificationAccess(this)
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val volumePercent = audioManager?.let {
            val max = it.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (max > 0) it.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max else 0
        } ?: 0
        val packages = SettingsRepository(this).load().packageSet().joinToString(", ")
            .ifBlank { getString(R.string.diagnostic_status_none) }

        binding.systemStatus.text = buildString {
            appendLine(
                getString(
                    R.string.diagnostic_status_access,
                    onOff(hasAccess)
                )
            )
            appendLine(
                getString(
                    R.string.diagnostic_status_listener,
                    onOff(YapeNotificationListenerService.isConnected)
                )
            )
            appendLine(
                getString(
                    R.string.diagnostic_status_speech,
                    SpeechController.statusText()
                )
            )
            appendLine(
                getString(
                    R.string.diagnostic_status_volume,
                    volumePercent
                )
            )
            append(
                getString(
                    R.string.diagnostic_status_packages,
                    packages
                )
            )
        }
    }

    private fun onOff(value: Boolean): String {
        return getString(if (value) R.string.diagnostic_on else R.string.diagnostic_off)
    }

    private fun refreshEvents() {
        val events = DiagnosticLog.all(this)
        binding.eventsContainer.removeAllViews()
        events.forEach { entry ->
            binding.eventsContainer.addView(eventRow(entry))
        }
        binding.emptyEvents.isVisible = events.isEmpty()
    }

    private fun eventRow(entry: DiagnosticEntry): android.view.View {
        return TextView(this).apply {
            text = "${TimeFormat.full(entry.timestamp)}  ·  ${entry.message}"
            setTextColor(ContextCompat.getColor(this@DiagnosticActivity, R.color.text_secondary))
            textSize = 12f
            setPadding(0, dp(5), 0, dp(5))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
    }

    private fun logRow(entry: RawNotificationEntry): android.view.View {
        val row = ItemRawNotificationBinding.inflate(layoutInflater, binding.logsContainer, false)
        val detected = entry.detectedCount > 0

        row.textStatus.text = if (detected) {
            getString(R.string.diagnostic_detected, entry.detectedCount)
        } else {
            getString(R.string.diagnostic_not_detected)
        }
        row.textStatus.setTextColor(
            ContextCompat.getColor(
                this,
                if (detected) R.color.yape_green else R.color.yape_red
            )
        )
        row.textTime.text = TimeFormat.full(entry.timestamp)
        row.textPackage.text = entry.packageName
        row.textRaw.text = entry.text
        return row.root
    }

    private fun reconnectListener() {
        try {
            NotificationListenerService.requestRebind(
                ComponentName(this, YapeNotificationListenerService::class.java)
            )
            DiagnosticLog.add(this, "Reconexión del listener solicitada desde Diagnóstico")
            Toast.makeText(this, R.string.diagnostic_reconnect_sent, Toast.LENGTH_SHORT).show()
        } catch (exception: Exception) {
            DiagnosticLog.add(
                this,
                "No se pudo reconectar el listener: ${exception.message.orEmpty()}"
            )
            Toast.makeText(this, R.string.diagnostic_reconnect_failed, Toast.LENGTH_LONG).show()
        }
        mainHandler.postDelayed({ refresh() }, 800L)
    }

    private fun testVoice() {
        val settings = SettingsRepository(this).load()
        val payment = DetectedPayment(
            senderName = getString(R.string.diagnostic_test_name),
            amountCents = 1_000L,
            rawText = ""
        )
        val phrase = SpeechPhraseBuilder.build(
            payment = payment,
            repeatAnnouncement = settings.repeatAnnouncement,
            announceWithoutName = settings.announceWithoutName,
            businessMode = settings.businessMode
        ) ?: getString(R.string.diagnostic_test_phrase).also {
            DiagnosticLog.add(this, "Prueba de voz sin frase; se usa la frase de ejemplo")
        }

        DiagnosticLog.add(this, "Prueba de voz: $phrase")
        SpeechController.speak(this, phrase, settings.copy(voiceEnabled = true))
        Toast.makeText(this, R.string.diagnostic_test_started, Toast.LENGTH_SHORT).show()
        mainHandler.postDelayed({ refresh() }, 1_500L)
    }

    private fun copyLogs() {
        val entries = RawNotificationStore.all(this)
        val events = DiagnosticLog.all(this)
        if (entries.isEmpty() && events.isEmpty()) {
            Toast.makeText(this, R.string.diagnostic_empty, Toast.LENGTH_SHORT).show()
            return
        }

        val text = buildString {
            appendLine("YapeVoz - Diagnóstico de notificaciones")
            appendLine()
            appendLine("Estado del sistema")
            appendLine(binding.systemStatus.text)
            appendLine()
            appendLine("Eventos recientes")
            events.forEach { entry ->
                append(TimeFormat.full(entry.timestamp))
                append(" · ")
                appendLine(entry.message)
            }
            appendLine()
            appendLine("Notificaciones capturadas")
            entries.forEach { entry ->
                append("Fecha: ")
                appendLine(TimeFormat.full(entry.timestamp))
                append("Paquete: ")
                appendLine(entry.packageName)
                append("Pagos detectados: ")
                appendLine(entry.detectedCount)
                appendLine(entry.text)
                appendLine()
                appendLine("-----")
            }
        }

        val clipboard = getSystemService(ClipboardManager::class.java)
        if (clipboard == null) {
            Toast.makeText(this, R.string.unknown_error, Toast.LENGTH_SHORT).show()
            return
        }

        clipboard.setPrimaryClip(
            ClipData.newPlainText(getString(R.string.app_name), text)
        )
        Toast.makeText(this, R.string.diagnostic_copied, Toast.LENGTH_SHORT).show()
    }

    private fun confirmClear() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.diagnostic_clear_confirm_title)
            .setMessage(R.string.diagnostic_clear_confirm_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.action_clear_logs) { _, _ ->
                RawNotificationStore.clear(this)
                DiagnosticLog.clear(this)
                refresh()
                Toast.makeText(this, R.string.diagnostic_cleared, Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }
}
