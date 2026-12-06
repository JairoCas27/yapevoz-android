package com.yapevoz.app.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import android.widget.Toast
import com.yapevoz.app.AppConfig
import com.yapevoz.app.R
import com.yapevoz.app.data.AppSettings
import com.yapevoz.app.data.DiagnosticLog
import java.util.ArrayDeque
import java.util.Locale

/**
 * Cola de voz compartida. Mantiene un solo motor TTS y habla un pago a la vez.
 */
object SpeechController {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val queue = ArrayDeque<Job>()

    private var engine: TextToSpeech? = null
    private var initializing = false
    private var ready = false
    private var speaking = false
    private var appContext: Context? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var toneGenerator: ToneGenerator? = null
    private var currentUtteranceId: String? = null
    private var watchdog: Runnable? = null

    @Volatile
    private var status: String = "Sin iniciar"

    fun statusText(): String = status

    private data class Job(
        val text: String,
        val settings: AppSettings,
        val attempts: Int = 0
    )

    fun speak(context: Context, text: String, settings: AppSettings) {
        if (text.isBlank()) return
        val application = context.applicationContext
        mainHandler.post {
            appContext = application
            queue.addLast(Job(text, settings))
            ensureInitialized(application)
            pump()
        }
    }

    /**
     * Inicializa el motor de voz con anticipación. Así el primer yapeo se
     * escucha de inmediato y no se pierde mientras el motor arranca.
     */
    fun warmUp(context: Context) {
        val application = context.applicationContext
        mainHandler.post {
            appContext = application
            ensureInitialized(application)
        }
    }

    private fun ensureInitialized(context: Context) {
        if (engine != null || initializing) return

        initializing = true
        status = "Iniciando motor de voz…"
        val created = try {
            TextToSpeech(context) { result ->
                mainHandler.post { handleInitialized(result) }
            }
        } catch (throwable: Throwable) {
            initializing = false
            status = "No se pudo crear el motor de voz: ${throwable.message.orEmpty()}"
            DiagnosticLog.add(context, status)
            Log.e(AppConfig.LOG_TAG, status, throwable)
            return
        }
        created.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) {
                mainHandler.post { finishCurrent(utteranceId) }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post { finishCurrent(utteranceId) }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                mainHandler.post { finishCurrent(utteranceId) }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                mainHandler.post { finishCurrent(utteranceId) }
            }
        })
        engine = created
    }

    private fun handleInitialized(result: Int) {
        initializing = false
        if (result != TextToSpeech.SUCCESS) {
            Log.e(AppConfig.LOG_TAG, "No se pudo iniciar TextToSpeech: $result")
            status = "Error al iniciar el motor de voz (código $result)"
            ready = false
            try {
                engine?.shutdown()
            } catch (_: Exception) {
                // Nada que hacer.
            }
            engine = null
            cancelWatchdog()
            currentUtteranceId = null
            queue.clear()
            appContext?.let {
                DiagnosticLog.add(it, status)
                Toast.makeText(it, R.string.speech_unavailable, Toast.LENGTH_LONG).show()
            }
            return
        }

        ready = true

        try {
            engine?.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
        } catch (exception: Exception) {
            Log.w(AppConfig.LOG_TAG, "No se pudieron fijar los atributos de audio", exception)
        }

        configureLanguage()
        status = "Listo: ${engine?.voice?.name ?: "voz por defecto"}"
        appContext?.let { DiagnosticLog.add(it, "Motor de voz listo (${status.removePrefix("Listo: ")})") }
        pump()
    }

    private fun configureLanguage() {
        val tts = engine ?: return

        val candidates = listOf(
            Locale("es", "PE"),
            Locale("es", "US"),
            Locale("es", "MX"),
            Locale("es", "ES"),
            Locale("es")
        )

        var languageSet = false
        for (locale in candidates) {
            try {
                val availability = tts.isLanguageAvailable(locale)
                if (availability >= TextToSpeech.LANG_AVAILABLE) {
                    val result = tts.setLanguage(locale)
                    if (result >= TextToSpeech.LANG_AVAILABLE) {
                        languageSet = true
                        break
                    }
                }
            } catch (exception: Exception) {
                Log.w(AppConfig.LOG_TAG, "Idioma no disponible: $locale", exception)
            }
        }

        if (!languageSet) {
            Log.w(AppConfig.LOG_TAG, "No se encontró una voz en español; se usará la voz por defecto")
        }

        try {
            // Solo voces locales: la app no usa Internet y una voz en línea puede
            // quedar muda si el teléfono no tiene datos en ese momento.
            val bestVoice = tts.voices
                ?.filter {
                    it.locale.language.equals("es", ignoreCase = true) &&
                        !it.isNetworkConnectionRequired
                }
                ?.maxByOrNull { it.quality }
            if (bestVoice != null) {
                tts.voice = bestVoice
            } else {
                Log.w(AppConfig.LOG_TAG, "No hay voces locales en español; se usa la voz por defecto")
            }
        } catch (exception: Exception) {
            Log.w(AppConfig.LOG_TAG, "No se pudo elegir una voz en español", exception)
        }

        tts.setPitch(1.0f)
    }

    private fun pump() {
        if (!ready || speaking) return
        val job = queue.pollFirst() ?: return
        val tts = engine
        if (tts == null) {
            ready = false
            appContext?.let { ensureInitialized(it) }
            return
        }

        speaking = true
        acquireWakeLock()
        requestAudioFocus()

        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
            putFloat(
                TextToSpeech.Engine.KEY_PARAM_VOLUME,
                job.settings.volume.coerceIn(0.1f, 1.0f)
            )
        }

        tts.setSpeechRate(job.settings.speechRate.coerceIn(0.7f, 1.3f))
        val utteranceId = "yapevoz-${System.nanoTime()}"
        currentUtteranceId = utteranceId

        val speakNow = {
            if (!speaking || currentUtteranceId != utteranceId) {
                Unit
            } else {
                val result = tts.speak(job.text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
                if (result != TextToSpeech.SUCCESS) {
                    Log.e(AppConfig.LOG_TAG, "speak() devolvió $result; se reinicia el motor")
                    appContext?.let {
                        DiagnosticLog.add(it, "El motor de voz rechazó el aviso (código $result)")
                    }
                    // Reintenta el mismo aviso una vez con un motor nuevo.
                    if (job.attempts < 1) {
                        queue.addFirst(job.copy(attempts = job.attempts + 1))
                    }
                    rebuildEngine()
                    finishCurrent(utteranceId)
                } else {
                    status = "Diciendo: ${job.text.take(70)}"
                    scheduleWatchdog(utteranceId, job.text, job.settings.speechRate)
                }
            }
        }

        if (job.settings.chimeEnabled) {
            playChime()
            mainHandler.postDelayed({ if (speaking) speakNow() }, 380L)
        } else {
            speakNow()
        }
    }

    private fun rebuildEngine() {
        try {
            engine?.shutdown()
        } catch (_: Exception) {
            // Nada que hacer.
        }
        engine = null
        ready = false
        initializing = false
        status = "Reiniciando motor de voz…"
        appContext?.let {
            DiagnosticLog.add(it, status)
            ensureInitialized(it)
        }
    }

    private fun finishCurrent(utteranceId: String? = null) {
        if (utteranceId != null && utteranceId != currentUtteranceId) return
        cancelWatchdog()
        currentUtteranceId = null
        if (!speaking) return
        speaking = false
        abandonAudioFocus()
        releaseWakeLock()
        if (queue.isNotEmpty()) {
            pump()
        }
    }

    /**
     * Si el motor de voz no entrega onDone (fallo típico de algunos TTS), libera
     * la cola para que un pago no deje bloqueados todos los siguientes.
     */
    private fun scheduleWatchdog(utteranceId: String, text: String, speechRate: Float) {
        cancelWatchdog()
        val rate = speechRate.coerceIn(0.7f, 1.3f)
        val estimated = (text.length * 110L / rate).toLong() + 5_000L
        val timeout = estimated.coerceIn(8_000L, 45_000L)
        val runnable = Runnable {
            if (currentUtteranceId != utteranceId) return@Runnable
            Log.w(AppConfig.LOG_TAG, "El motor de voz no terminó a tiempo; se continúa la cola")
            appContext?.let {
                DiagnosticLog.add(it, "La voz no confirmó el final; se continúa con el siguiente pago")
            }
            try {
                engine?.stop()
            } catch (_: Exception) {
                // Nada que hacer.
            }
            finishCurrent(utteranceId)
        }
        watchdog = runnable
        mainHandler.postDelayed(runnable, timeout)
    }

    private fun cancelWatchdog() {
        watchdog?.let { mainHandler.removeCallbacks(it) }
        watchdog = null
    }

    private fun playChime() {
        try {
            toneGenerator?.release()
            val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 70)
            toneGenerator = tone
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
            mainHandler.postDelayed({
                try {
                    tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 140)
                } catch (_: Exception) {
                    // El tono ya terminó.
                }
            }, 150L)
            mainHandler.postDelayed({
                try {
                    tone.release()
                } catch (_: Exception) {
                    // Nada que hacer.
                }
                if (toneGenerator === tone) {
                    toneGenerator = null
                }
            }, 700L)
        } catch (exception: Exception) {
            Log.w(AppConfig.LOG_TAG, "No se pudo reproducir el pitido", exception)
        }
    }

    private fun acquireWakeLock() {
        val context = appContext ?: return
        try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                ?: return
            @Suppress("WakelockTimeout")
            val lock = powerManager
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "YapeVoz:speech")
                .apply {
                    setReferenceCounted(false)
                    acquire(20_000L)
                }
            wakeLock = lock
        } catch (exception: Exception) {
            Log.w(AppConfig.LOG_TAG, "No se pudo adquirir el wake lock", exception)
        }
    }

    private fun releaseWakeLock() {
        try {
            val lock = wakeLock
            if (lock != null && lock.isHeld) {
                lock.release()
            }
        } catch (_: Exception) {
            // Nada que hacer.
        }
        wakeLock = null
    }

    private fun requestAudioFocus() {
        val context = appContext ?: return
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return
        try {
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val request = AudioFocusRequest.Builder(
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
            )
                .setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener { }
                .setWillPauseWhenDucked(false)
                .build()
            audioManager.requestAudioFocus(request)
            audioFocusRequest = request
        } catch (exception: Exception) {
            Log.w(AppConfig.LOG_TAG, "No se pudo pedir foco de audio", exception)
        }
    }

    private fun abandonAudioFocus() {
        val context = appContext
        val request = audioFocusRequest
        if (context != null && request != null) {
            try {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                audioManager?.abandonAudioFocusRequest(request)
            } catch (_: Exception) {
                // Nada que hacer.
            }
        }
        audioFocusRequest = null
    }
}
