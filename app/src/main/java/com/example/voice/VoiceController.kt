package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.model.SanamLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

private const val TAG = "VoiceController"

data class VoiceEngineState(
    val ttsReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val isListening: Boolean = false,
    val partialTranscript: String = "",
    val micRmsLevel: Float = 0f,
    val speechPulse: Float = 0f,
    val activeVoiceName: String = "SANAM Female Voice",
    val voiceError: String? = null
)

class VoiceController(
    context: Context,
    private val onFinalTranscript: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _state = MutableStateFlow(VoiceEngineState())
    val state: StateFlow<VoiceEngineState> = _state.asStateFlow()

    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var currentLanguage: SanamLanguage = SanamLanguage.ENGLISH
    private var currentSpeechRate: Float = 1.0f
    private var pulseRunnable: Runnable? = null

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                configureVoice(currentLanguage, currentSpeechRate)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        mainHandler.post {
                            _state.value = _state.value.copy(
                                isSpeaking = true,
                                voiceError = null
                            )
                            startSpeechMouthPulse()
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post {
                            stopSpeechMouthPulse()
                            _state.value = _state.value.copy(isSpeaking = false, speechPulse = 0f)
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            stopSpeechMouthPulse()
                            _state.value = _state.value.copy(isSpeaking = false, speechPulse = 0f)
                        }
                    }

                    override fun onRangeStart(
                        utteranceId: String?,
                        start: Int,
                        end: Int,
                        frame: Int
                    ) {
                        // Sync mouth pulse subtly to actual word cadence
                        mainHandler.post {
                            val syllableEnergy = ((end - start).coerceIn(1, 10) / 10f) * 0.5f + 0.5f
                            _state.value = _state.value.copy(speechPulse = syllableEnergy)
                        }
                    }
                })
                _state.value = _state.value.copy(ttsReady = true)
            } else {
                Log.w(TAG, "TextToSpeech init failed with status=$status")
                _state.value = _state.value.copy(
                    ttsReady = false,
                    voiceError = "Text-to-speech engine unavailable on this device."
                )
            }
        }
    }

    private fun startSpeechMouthPulse() {
        stopSpeechMouthPulse()
        var phase = 0f
        val runnable = object : Runnable {
            override fun run() {
                if (!_state.value.isSpeaking) return
                phase += 0.65f
                val wave = ((kotlin.math.sin(phase.toDouble()) + 1.0) / 2.0).toFloat()
                _state.value = _state.value.copy(speechPulse = 0.25f + wave * 0.75f)
                mainHandler.postDelayed(this, 85L)
            }
        }
        pulseRunnable = runnable
        mainHandler.post(runnable)
    }

    private fun stopSpeechMouthPulse() {
        pulseRunnable?.let { mainHandler.removeCallbacks(it) }
        pulseRunnable = null
    }

    fun configureVoice(language: SanamLanguage, speechRate: Float) {
        currentLanguage = language
        currentSpeechRate = speechRate.coerceIn(0.6f, 1.8f)
        val engine = tts ?: return

        val targetLocale = when (language) {
            SanamLanguage.URDU -> Locale("ur", "PK")
            SanamLanguage.ROMAN_URDU -> Locale("en", "IN")
            SanamLanguage.ENGLISH -> Locale.US
        }
        val langResult = engine.setLanguage(targetLocale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.US)
        }

        // Prefer a female voice when exposed by the Android TTS engine
        try {
            val preferredVoices = engine.voices?.filter { voice ->
                val matchesLang = voice.locale.language == targetLocale.language ||
                    voice.locale.language == "en"
                val nameLower = voice.name.lowercase()
                val looksFemale = nameLower.contains("female") ||
                    nameLower.contains("-f-") ||
                    nameLower.contains("sfg") ||
                    nameLower.contains("tpf") ||
                    nameLower.contains("iol") ||
                    nameLower.contains("iob") ||
                    nameLower.contains("khm")
                matchesLang && looksFemale && !voice.isNetworkConnectionRequired
            }
            val chosen = preferredVoices?.firstOrNull()
            if (chosen != null) {
                engine.voice = chosen
                _state.value = _state.value.copy(activeVoiceName = "SANAM Female (${chosen.locale.displayLanguage})")
            } else {
                _state.value = _state.value.copy(activeVoiceName = "SANAM Female Voice")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Voice selection fallback: ${e.message}")
        }

        engine.setPitch(1.08f)
        engine.setSpeechRate(currentSpeechRate)
    }

    fun speak(rawText: String) {
        val cleanText = rawText
            .replace(Regex("[*#`_]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleanText.isBlank()) return
        val engine = tts ?: return
        if (!_state.value.ttsReady) return

        // Stop active speech recognition before speaking to prevent acoustic feedback
        if (_state.value.isListening) {
            stopListening()
        }

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }
        val utteranceId = "sanam_${UUID.randomUUID()}"
        engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
    }

    fun stopSpeaking() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        stopSpeechMouthPulse()
        _state.value = _state.value.copy(isSpeaking = false, speechPulse = 0f)
    }

    fun startListening(language: SanamLanguage) {
        currentLanguage = language
        // Voice interruption support: immediately silence AI TTS when user speaks
        if (_state.value.isSpeaking) {
            stopSpeaking()
        }

        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                _state.value = _state.value.copy(
                    isListening = false,
                    voiceError = "Speech recognition service is unavailable on this device."
                )
                return@post
            }

            try {
                speechRecognizer?.destroy()
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            _state.value = _state.value.copy(
                                isListening = true,
                                partialTranscript = "",
                                voiceError = null
                            )
                        }

                        override fun onBeginningOfSpeech() {}

                        override fun onRmsChanged(rmsdB: Float) {
                            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                            _state.value = _state.value.copy(micRmsLevel = normalized)
                        }

                        override fun onBufferReceived(buffer: ByteArray?) {}

                        override fun onEndOfSpeech() {
                            _state.value = _state.value.copy(isListening = false, micRmsLevel = 0f)
                        }

                        override fun onError(error: Int) {
                            val msg = when (error) {
                                SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error."
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
                                SpeechRecognizer.ERROR_NETWORK,
                                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network required for speech recognition."
                                SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Tap mic and try again."
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
                                else -> "Speech recognition stopped (code $error)."
                            }
                            _state.value = _state.value.copy(
                                isListening = false,
                                micRmsLevel = 0f,
                                voiceError = msg
                            )
                        }

                        override fun onResults(results: Bundle?) {
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            val text = matches?.firstOrNull()?.trim().orEmpty()
                            _state.value = _state.value.copy(
                                isListening = false,
                                micRmsLevel = 0f,
                                partialTranscript = ""
                            )
                            if (text.isNotBlank()) {
                                onFinalTranscript(text)
                            }
                        }

                        override fun onPartialResults(partialResults: Bundle?) {
                            val partial = partialResults
                                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                                .orEmpty()
                            if (partial.isNotBlank()) {
                                _state.value = _state.value.copy(partialTranscript = partial)
                            }
                        }

                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.speechLocaleTag)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                }
                speechRecognizer?.startListening(intent)
                _state.value = _state.value.copy(isListening = true, voiceError = null)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start SpeechRecognizer", e)
                _state.value = _state.value.copy(
                    isListening = false,
                    voiceError = e.localizedMessage ?: "Failed to start voice listener."
                )
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
            } catch (_: Exception) {
            }
            _state.value = _state.value.copy(
                isListening = false,
                micRmsLevel = 0f,
                partialTranscript = ""
            )
        }
    }

    fun clearVoiceError() {
        _state.value = _state.value.copy(voiceError = null)
    }

    fun getVolumeRatio(): Float {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        return (current.toFloat() / max.toFloat()).coerceIn(0f, 1f)
    }

    fun setVolumeRatio(ratio: Float) {
        val clamped = ratio.coerceIn(0f, 1f)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val target = (clamped * max).toInt().coerceIn(0, max)
        try {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot adjust system stream volume: ${e.message}")
        }
    }

    fun release() {
        stopSpeaking()
        mainHandler.post {
            try {
                speechRecognizer?.destroy()
                speechRecognizer = null
            } catch (_: Exception) {
            }
        }
        try {
            tts?.shutdown()
            tts = null
        } catch (_: Exception) {
        }
    }
}
