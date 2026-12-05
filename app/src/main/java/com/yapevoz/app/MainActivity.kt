package com.yapevoz.app

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.yapevoz.app.data.AppSettings
import com.yapevoz.app.data.PaymentHistoryStore
import com.yapevoz.app.data.PaymentRecord
import com.yapevoz.app.data.SettingsRepository
import com.yapevoz.app.databinding.ActivityMainBinding
import com.yapevoz.app.databinding.DialogTestBinding
import com.yapevoz.app.databinding.ItemPaymentBinding
import com.yapevoz.app.domain.MoneyFormat
import com.yapevoz.app.domain.SpeechPhraseBuilder
import com.yapevoz.app.domain.TimeFormat
import com.yapevoz.app.domain.YapeParser
import com.yapevoz.app.service.KeepAliveService
import com.yapevoz.app.service.SpeechController
import com.yapevoz.app.ui.DiagnosticActivity
import com.yapevoz.app.ui.HistoryActivity
import com.yapevoz.app.util.PermissionChecks
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var repository: SettingsRepository
    private var settings = AppSettings()

    private var updatingUi = false
    private var receiverRegistered = false
    private var notificationPermissionAsked = false

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(
                this,
                R.string.notification_permission_message,
                Toast.LENGTH_LONG
            ).show()
        }
        refreshStatus()
    }

    private val paymentReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshLastPayment()
            refreshHistory()
            refreshStatus()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        repository = SettingsRepository(this)
        settings = repository.load()

        setupVoiceControls()
        setupActions()
        applySettingsToUi()
    }

    override fun onResume() {
        super.onResume()
        settings = repository.load()
        applySettingsToUi()
        syncKeepAliveService()
        refreshStatus()
        refreshLastPayment()
        refreshHistory()
        requestNotificationPermissionIfNeeded()
    }

    override fun onStart() {
        super.onStart()
        if (!receiverRegistered) {
            ContextCompat.registerReceiver(
                this,
                paymentReceiver,
                IntentFilter(AppConfig.ACTION_PAYMENT_RECEIVED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }
    }

    override fun onStop() {
        if (receiverRegistered) {
            try {
                unregisterReceiver(paymentReceiver)
            } catch (_: Exception) {
                // El receptor ya no estaba registrado.
            }
            receiverRegistered = false
        }
        super.onStop()
    }

    // ---------------------------------------------------------------------
    // Ajustes de voz
    // ---------------------------------------------------------------------

    private fun setupVoiceControls() {
        binding.switchVoice.setOnCheckedChangeListener { _, checked ->
            if (updatingUi) return@setOnCheckedChangeListener
            settings = settings.copy(voiceEnabled = checked)
            repository.save(settings)
            updateVoiceControlsEnabled()
        }

        binding.switchBusinessMode.setOnCheckedChangeListener { _, checked ->
            if (updatingUi) return@setOnCheckedChangeListener
            settings = if (checked) {
                // Preset para negocios: frase corta, sin pitido, sin repetición y 1.3x.
                settings.copy(
                    businessMode = true,
                    chimeEnabled = false,
                    repeatAnnouncement = false,
                    speechRate = 1.3f
                )
            } else {
                settings.copy(businessMode = false)
            }
            repository.save(settings)
            applySettingsToUi()
        }

        binding.switchChime.setOnCheckedChangeListener { _, checked ->
            if (updatingUi) return@setOnCheckedChangeListener
            settings = settings.copy(chimeEnabled = checked)
            repository.save(settings)
        }

        binding.switchRepeat.setOnCheckedChangeListener { _, checked ->
            if (updatingUi) return@setOnCheckedChangeListener
            settings = settings.copy(repeatAnnouncement = checked)
            repository.save(settings)
        }

        binding.switchUnknownName.setOnCheckedChangeListener { _, checked ->
            if (updatingUi) return@setOnCheckedChangeListener
            settings = settings.copy(announceWithoutName = checked)
            repository.save(settings)
        }

        binding.switchKeepAlive.setOnCheckedChangeListener { _, checked ->
            if (updatingUi) return@setOnCheckedChangeListener
            settings = settings.copy(keepAlive = checked)
            repository.save(settings)
            if (checked) {
                KeepAliveService.start(this)
                requestNotificationPermissionIfNeeded()
                Toast.makeText(this, R.string.keepalive_started, Toast.LENGTH_SHORT).show()
            } else {
                KeepAliveService.stop(this)
                Toast.makeText(this, R.string.keepalive_stopped, Toast.LENGTH_SHORT).show()
            }
            refreshStatus()
        }

        binding.sliderVolume.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                val percent = value.roundToInt()
                binding.volumeValue.text = getString(R.string.volume_percent, percent)
                settings = settings.copy(volume = percent / 100f)
                repository.save(settings)
            }
        }

        binding.sliderSpeed.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                val percent = value.roundToInt()
                binding.speedValue.text = getString(R.string.speed_multiplier, percent / 100f)
                settings = settings.copy(speechRate = percent / 100f)
                repository.save(settings)
            }
        }
    }

    private fun applySettingsToUi() {
        updatingUi = true

        binding.switchVoice.isChecked = settings.voiceEnabled
        binding.switchBusinessMode.isChecked = settings.businessMode
        binding.switchChime.isChecked = settings.chimeEnabled
        binding.switchRepeat.isChecked = settings.repeatAnnouncement
        binding.switchUnknownName.isChecked = settings.announceWithoutName
        binding.switchKeepAlive.isChecked = settings.keepAlive

        val volumePercent = snap(settings.volume * 100f, MIN_VOLUME, MAX_VOLUME)
        val speedPercent = snap(settings.speechRate * 100f, MIN_SPEED, MAX_SPEED)

        binding.sliderVolume.value = volumePercent
        binding.sliderSpeed.value = speedPercent
        binding.volumeValue.text = getString(R.string.volume_percent, volumePercent.roundToInt())
        binding.speedValue.text = getString(R.string.speed_multiplier, speedPercent / 100f)

        updatingUi = false
        updateVoiceControlsEnabled()
    }

    private fun updateVoiceControlsEnabled() {
        val enabled = settings.voiceEnabled
        binding.sliderVolume.isEnabled = enabled
        binding.sliderSpeed.isEnabled = enabled
        binding.switchBusinessMode.isEnabled = enabled
        binding.switchChime.isEnabled = enabled
        binding.switchRepeat.isEnabled = enabled
        binding.switchUnknownName.isEnabled = enabled
    }

    private fun snap(raw: Float, min: Int, max: Int): Float {
        val rounded = (raw / 5f).roundToInt() * 5
        return rounded.coerceIn(min, max).toFloat()
    }

    // ---------------------------------------------------------------------
    // Acciones
    // ---------------------------------------------------------------------

    private fun setupActions() {
        binding.btnAccess.setOnClickListener { openNotificationAccessSettings() }
        binding.btnBattery.setOnClickListener { handleBatteryButton() }
        binding.btnTest.setOnClickListener { showTestDialog() }
        binding.btnPackages.setOnClickListener { showPackagesDialog() }
        binding.btnViewHistory.setOnClickListener {
            startActivity(Intent(this, HistoryActivity::class.java))
        }
        binding.btnDiagnostic.setOnClickListener {
            startActivity(Intent(this, DiagnosticActivity::class.java))
        }
        binding.btnOpenYape.setOnClickListener { openYape() }
        binding.btnHelp.setOnClickListener { showHelpDialog() }
    }

    private fun openNotificationAccessSettings() {
        val candidates = listOf(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in candidates) {
            try {
                startActivity(intent)
                return
            } catch (_: Exception) {
                // Se prueba la siguiente opción.
            }
        }
        Toast.makeText(this, R.string.access_settings_unavailable, Toast.LENGTH_LONG).show()
    }

    private fun handleBatteryButton() {
        if (PermissionChecks.isIgnoringBatteryOptimizations(this)) {
            Toast.makeText(this, R.string.battery_already_ok, Toast.LENGTH_SHORT).show()
            return
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.battery_dialog_title)
            .setMessage(R.string.battery_dialog_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.battery_open_settings) { _, _ ->
                openBatterySettings()
            }
            .show()
    }

    private fun openBatterySettings() {
        val candidates = listOf(
            Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:$packageName")
            ),
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        )
        for (intent in candidates) {
            try {
                startActivity(intent)
                return
            } catch (_: Exception) {
                // Se prueba la siguiente opción.
            }
        }
        Toast.makeText(this, R.string.app_details_unavailable, Toast.LENGTH_LONG).show()
    }

    private fun showTestDialog() {
        val dialogBinding = DialogTestBinding.inflate(layoutInflater)
        dialogBinding.textHelp.text = getString(R.string.test_dialog_help)
        dialogBinding.editSample.setText(R.string.test_sample)
        dialogBinding.editSample.setSelection(dialogBinding.editSample.text?.length ?: 0)

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.test_dialog_title)
            .setView(dialogBinding.root)
            .setNegativeButton(R.string.close, null)
            .setPositiveButton(R.string.test_dialog_button, null)
            .create()

        dialog.setOnShowListener {
            val positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            positive.setOnClickListener {
                val text = dialogBinding.editSample.text?.toString().orEmpty()
                val payment = try {
                    YapeParser.parse(text).firstOrNull()
                } catch (_: Exception) {
                    null
                }

                if (payment == null) {
                    dialogBinding.textHelp.setTextColor(
                        ContextCompat.getColor(this, R.color.yape_red)
                    )
                    dialogBinding.textHelp.text = getString(R.string.test_not_detected)
                    return@setOnClickListener
                }

                val name = payment.senderName
                    ?: getString(R.string.last_payment_unknown_name)
                val phrase = SpeechPhraseBuilder.build(
                    payment = payment,
                    repeatAnnouncement = settings.repeatAnnouncement,
                    announceWithoutName = settings.announceWithoutName,
                    businessMode = settings.businessMode
                )

                dialogBinding.textHelp.setTextColor(
                    ContextCompat.getColor(this, R.color.yape_green)
                )
                dialogBinding.textHelp.text = getString(
                    R.string.test_detected,
                    name,
                    MoneyFormat.display(payment.amountCents),
                    phrase ?: getString(R.string.test_no_phrase)
                )

                if (settings.voiceEnabled && phrase != null) {
                    SpeechController.speak(this, phrase, settings)
                }
            }
        }

        dialog.show()
    }

    private fun showPackagesDialog() {
        val dialogBinding = DialogTestBinding.inflate(layoutInflater)
        dialogBinding.textHelp.text = getString(R.string.packages_dialog_help)
        dialogBinding.inputLayout.hint = getString(R.string.packages_input_hint)
        dialogBinding.editSample.setText(
            settings.watchedPackages.replace(',', '\n')
        )

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.packages_dialog_title)
            .setView(dialogBinding.root)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save, null)
            .create()

        dialog.setOnShowListener {
            val positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            positive.setOnClickListener {
                val raw = dialogBinding.editSample.text?.toString().orEmpty()
                val candidates = raw
                    .split(',', '\n', ';')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                val valid = candidates.filter { PACKAGE_NAME_REGEX.matches(it) }

                if (valid.isEmpty()) {
                    settings = settings.copy(watchedPackages = AppSettings.DEFAULT_PACKAGES)
                    repository.save(settings)
                    Toast.makeText(this, R.string.packages_invalid, Toast.LENGTH_LONG).show()
                } else {
                    settings = settings.copy(watchedPackages = valid.joinToString(","))
                    repository.save(settings)
                    Toast.makeText(this, R.string.packages_saved, Toast.LENGTH_SHORT).show()
                }
                dialog.dismiss()
            }
        }

        dialog.show()
    }

    private fun showHelpDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.help_section_title)
            .setMessage(
                getString(R.string.help_steps) + "\n\n" + getString(R.string.help_note)
            )
            .setPositiveButton(R.string.close, null)
            .show()
    }

    private fun openYape() {
        val candidates = LinkedHashSet<String>()
        candidates.addAll(settings.packageSet())
        candidates.addAll(AppSettings.DEFAULT_PACKAGES.split(','))

        for (packageName in candidates) {
            val intent = packageManager.getLaunchIntentForPackage(packageName) ?: continue
            try {
                startActivity(intent)
                return
            } catch (_: Exception) {
                // Se prueba el siguiente paquete.
            }
        }
        Toast.makeText(this, R.string.yape_not_installed, Toast.LENGTH_LONG).show()
    }

    // ---------------------------------------------------------------------
    // Estado y datos
    // ---------------------------------------------------------------------

    private fun syncKeepAliveService() {
        if (settings.keepAlive) {
            if (!KeepAliveService.isRunning) {
                KeepAliveService.start(this)
            }
        } else if (KeepAliveService.isRunning) {
            KeepAliveService.stop(this)
        }
    }

    private fun refreshStatus() {
        val hasAccess = PermissionChecks.hasNotificationAccess(this)
        val ignoringBattery = PermissionChecks.isIgnoringBatteryOptimizations(this)

        val status = when {
            !hasAccess -> Status.ACCESS_MISSING
            !settings.keepAlive -> Status.KEEP_ALIVE_OFF
            !ignoringBattery -> Status.BATTERY_RESTRICTED
            else -> Status.LISTENING
        }

        val (titleRes, detailRes, badgeRes, badgeColorRes, badgeBackgroundRes, dotRes) =
            when (status) {
                Status.LISTENING -> StatusStyle(
                    R.string.status_title_listening,
                    R.string.status_detail_listening,
                    R.string.status_badge_active,
                    R.color.yape_green,
                    R.color.yape_green_soft,
                    R.color.yape_green
                )
                Status.ACCESS_MISSING -> StatusStyle(
                    R.string.status_title_access_missing,
                    R.string.status_detail_access_missing,
                    R.string.status_badge_setup,
                    R.color.yape_red,
                    R.color.yape_red_soft,
                    R.color.yape_red
                )
                Status.KEEP_ALIVE_OFF -> StatusStyle(
                    R.string.status_title_keepalive,
                    R.string.status_detail_keepalive,
                    R.string.status_badge_attention,
                    R.color.yape_amber,
                    R.color.yape_amber_soft,
                    R.color.yape_amber
                )
                Status.BATTERY_RESTRICTED -> StatusStyle(
                    R.string.status_title_battery,
                    R.string.status_detail_battery,
                    R.string.status_badge_attention,
                    R.color.yape_amber,
                    R.color.yape_amber_soft,
                    R.color.yape_amber
                )
            }

        binding.statusTitle.setText(titleRes)
        binding.statusDetail.setText(detailRes)
        binding.statusBadge.setText(badgeRes)
        binding.statusBadge.setTextColor(ContextCompat.getColor(this, badgeColorRes))
        binding.statusBadge.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(this, badgeBackgroundRes)
        )
        binding.statusDot.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(this, dotRes)
        )

        binding.btnAccess.setText(
            if (hasAccess) R.string.action_review_access else R.string.action_activate_access
        )
        binding.btnBattery.setText(
            if (ignoringBattery) R.string.action_battery_ok else R.string.action_battery_restrict
        )
    }

    private fun refreshLastPayment() {
        val last = PaymentHistoryStore.all(this).firstOrNull()
        if (last == null) {
            binding.lastAmount.setText(R.string.last_payment_empty_amount)
            binding.lastName.setText(R.string.last_payment_empty_name)
            binding.lastTime.setText(R.string.last_payment_empty_time)
            return
        }

        binding.lastAmount.text = MoneyFormat.display(last.amountCents)
        binding.lastName.text = last.senderName
            ?: getString(R.string.last_payment_unknown_name)
        binding.lastTime.text = TimeFormat.short(last.timestamp)
    }

    private fun refreshHistory() {
        val records = PaymentHistoryStore.all(this)
        binding.historyContainer.removeAllViews()

        val preview = records.take(HISTORY_PREVIEW_LIMIT)
        preview.forEachIndexed { index, record ->
            if (index > 0) {
                binding.historyContainer.addView(divider())
            }
            binding.historyContainer.addView(paymentRow(record))
        }

        binding.emptyHistory.isVisible = preview.isEmpty()
    }

    private fun paymentRow(record: PaymentRecord): android.view.View {
        val row = ItemPaymentBinding.inflate(layoutInflater, binding.historyContainer, false)
        row.textName.text = record.senderName
            ?: getString(R.string.last_payment_unknown_name)
        row.textTime.text = TimeFormat.short(record.timestamp)
        row.textAmount.text = MoneyFormat.display(record.amountCents)
        return row.root
    }

    private fun divider(): android.view.View {
        return android.view.View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                1
            )
            setBackgroundColor(ContextCompat.getColor(this@MainActivity, R.color.divider))
        }
    }

    // ---------------------------------------------------------------------
    // Permiso de notificaciones (Android 13+)
    // ---------------------------------------------------------------------

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (notificationPermissionAsked) return
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        if (!PermissionChecks.hasNotificationAccess(this)) return

        notificationPermissionAsked = true
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.notification_permission_title)
            .setMessage(R.string.notification_permission_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.accept) { _, _ ->
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            .show()
    }

    private enum class Status {
        LISTENING,
        ACCESS_MISSING,
        KEEP_ALIVE_OFF,
        BATTERY_RESTRICTED
    }

    private data class StatusStyle(
        val title: Int,
        val detail: Int,
        val badge: Int,
        val badgeColor: Int,
        val badgeBackground: Int,
        val dot: Int
    )

    companion object {
        private const val HISTORY_PREVIEW_LIMIT = 3
        private const val MIN_VOLUME = 10
        private const val MAX_VOLUME = 100
        private const val MIN_SPEED = 70
        private const val MAX_SPEED = 130

        private val PACKAGE_NAME_REGEX =
            Regex("""^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$""")
    }
}
