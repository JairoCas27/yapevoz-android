package com.yapevoz.app.data

import android.content.Context

data class AppSettings(
    val voiceEnabled: Boolean = true,
    val volume: Float = 1.0f,
    val speechRate: Float = 1.0f,
    val chimeEnabled: Boolean = true,
    val repeatAnnouncement: Boolean = false,
    val announceWithoutName: Boolean = true,
    val businessMode: Boolean = false,
    val keepAlive: Boolean = true,
    val watchedPackages: String = DEFAULT_PACKAGES
) {
    fun packageSet(): Set<String> {
        return watchedPackages
            .split(',', '\n', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
    }

    companion object {
        const val DEFAULT_PACKAGES =
            "com.bcp.innovacxion.yapeapp,com.bcp.yape,pe.com.bcp.yape"
    }
}

class SettingsRepository(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): AppSettings {
        return AppSettings(
            voiceEnabled = prefs.getBoolean(KEY_VOICE_ENABLED, true),
            volume = prefs.getFloat(KEY_VOLUME, 1.0f).coerceIn(0.1f, 1.0f),
            speechRate = prefs.getFloat(KEY_SPEECH_RATE, 1.0f).coerceIn(0.7f, 1.3f),
            chimeEnabled = prefs.getBoolean(KEY_CHIME, true),
            repeatAnnouncement = prefs.getBoolean(KEY_REPEAT, false),
            announceWithoutName = prefs.getBoolean(KEY_ANNOUNCE_UNKNOWN, true),
            businessMode = prefs.getBoolean(KEY_BUSINESS_MODE, false),
            keepAlive = prefs.getBoolean(KEY_KEEP_ALIVE, true),
            watchedPackages = prefs.getString(KEY_PACKAGES, AppSettings.DEFAULT_PACKAGES)
                ?.takeIf { it.isNotBlank() }
                ?: AppSettings.DEFAULT_PACKAGES
        )
    }

    fun save(settings: AppSettings) {
        prefs.edit()
            .putBoolean(KEY_VOICE_ENABLED, settings.voiceEnabled)
            .putFloat(KEY_VOLUME, settings.volume.coerceIn(0.1f, 1.0f))
            .putFloat(KEY_SPEECH_RATE, settings.speechRate.coerceIn(0.7f, 1.3f))
            .putBoolean(KEY_CHIME, settings.chimeEnabled)
            .putBoolean(KEY_REPEAT, settings.repeatAnnouncement)
            .putBoolean(KEY_ANNOUNCE_UNKNOWN, settings.announceWithoutName)
            .putBoolean(KEY_BUSINESS_MODE, settings.businessMode)
            .putBoolean(KEY_KEEP_ALIVE, settings.keepAlive)
            .putString(KEY_PACKAGES, settings.watchedPackages)
            .apply()
    }

    companion object {
        const val PREFS_NAME = "yapevoz_settings"
        private const val KEY_VOICE_ENABLED = "voice_enabled"
        private const val KEY_VOLUME = "volume"
        private const val KEY_SPEECH_RATE = "speech_rate"
        private const val KEY_CHIME = "chime"
        private const val KEY_REPEAT = "repeat"
        private const val KEY_ANNOUNCE_UNKNOWN = "announce_unknown"
        private const val KEY_BUSINESS_MODE = "business_mode"
        private const val KEY_KEEP_ALIVE = "keep_alive"
        private const val KEY_PACKAGES = "watched_packages"
    }
}
