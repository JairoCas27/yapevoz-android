package com.yapevoz.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.yapevoz.app.R
import com.yapevoz.app.data.RawNotificationEntry
import com.yapevoz.app.data.RawNotificationStore
import com.yapevoz.app.databinding.ActivityDiagnosticBinding
import com.yapevoz.app.databinding.ItemRawNotificationBinding
import com.yapevoz.app.domain.TimeFormat

class DiagnosticActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDiagnosticBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDiagnosticBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.btnCopy.setOnClickListener { copyLogs() }
        binding.btnClearLogs.setOnClickListener { confirmClear() }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val entries = RawNotificationStore.all(this)

        binding.logsContainer.removeAllViews()
        entries.forEach { entry ->
            binding.logsContainer.addView(logRow(entry))
        }

        binding.emptyLogs.isVisible = entries.isEmpty()
        binding.btnCopy.isEnabled = entries.isNotEmpty()
        binding.btnClearLogs.isEnabled = entries.isNotEmpty()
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

    private fun copyLogs() {
        val entries = RawNotificationStore.all(this)
        if (entries.isEmpty()) {
            Toast.makeText(this, R.string.diagnostic_empty, Toast.LENGTH_SHORT).show()
            return
        }

        val text = buildString {
            appendLine("YapeVoz - Diagnóstico de notificaciones")
            appendLine()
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
                refresh()
                Toast.makeText(this, R.string.diagnostic_cleared, Toast.LENGTH_SHORT).show()
            }
            .show()
    }
}
