package com.example.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class TextToSpeechManager(private val context: Context) : TextToSpeech.OnInitListener {

    companion object {
        private const val TAG = "TextToSpeechManager"
    }

    private var tts: TextToSpeech? = null
    private var isInitialized = false

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private var currentRate: Float = 1.0f
    private var currentPitch: Float = 1.0f
    private var currentGender: VoiceGender = VoiceGender.FEMALE

    var onBeforeSpeak: (() -> Boolean)? = null
    var onPlaybackFinished: (() -> Unit)? = null

    init {
        try {
            tts = TextToSpeech(context.applicationContext, this)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize TTS", t)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isInitialized = true
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                    onPlaybackFinished?.invoke()
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                    onPlaybackFinished?.invoke()
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    _isSpeaking.value = false
                    onPlaybackFinished?.invoke()
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    _isSpeaking.value = false
                    onPlaybackFinished?.invoke()
                }
            })
        } else {
            Log.w(TAG, "TTS initialization failed with status: $status")
        }
    }

    fun setSpeechRate(rate: Float) {
        currentRate = rate.coerceIn(0.5f, 2.0f)
        try {
            tts?.setSpeechRate(currentRate)
        } catch (e: Exception) {
            Log.w(TAG, "Error setting speech rate", e)
        }
    }

    fun setPitch(pitch: Float) {
        currentPitch = pitch.coerceIn(0.5f, 1.5f)
        try {
            tts?.setPitch(currentPitch)
        } catch (e: Exception) {
            Log.w(TAG, "Error setting pitch", e)
        }
    }

    fun setVoiceGender(gender: VoiceGender) {
        currentGender = gender
    }

    fun getVoiceGender(): VoiceGender = currentGender

    fun speak(
        text: String,
        languageCode: String,
        rate: Float = currentRate,
        pitch: Float = currentPitch,
        gender: VoiceGender = currentGender
    ) {
        if (!isInitialized || text.isBlank()) return
        if (onBeforeSpeak?.invoke() == false) return

        val locale = if (languageCode.contains('-')) {
            Locale.forLanguageTag(languageCode)
        } else {
            val cleanLang = languageCode.lowercase().take(2)
            when (cleanLang) {
                "pt" -> Locale.forLanguageTag("pt-BR")
                "en" -> Locale.US
                "es" -> Locale.forLanguageTag("es-ES")
                "fr" -> Locale.FRANCE
                "de" -> Locale.GERMANY
                "it" -> Locale.ITALY
                "ja" -> Locale.JAPAN
                else -> Locale.forLanguageTag(languageCode)
            }
        }

        try {
            tts?.language = locale

            // Attempt to choose an installed voice by gender filter
            applyBestVoiceForGender(locale, gender)

            // Harmonic acoustic calibration:
            // Helena (Female): pitch 1.05x, rate 1.02x (smooth, natural feminine acoustic without metallic artifacts)
            // Lucas (Male): pitch 0.90x, rate 0.98x (grounded, resonant masculine presence)
            // System Default: neutral pitch 1.0x, rate 1.0x
            val (effectivePitch, effectiveRate) = when (gender) {
                VoiceGender.FEMALE -> Pair((pitch * 1.05f).coerceIn(0.5f, 1.8f), (rate * 1.02f).coerceIn(0.5f, 2.0f))
                VoiceGender.MALE -> Pair((pitch * 0.90f).coerceIn(0.5f, 1.8f), (rate * 0.98f).coerceIn(0.5f, 2.0f))
                VoiceGender.SYSTEM_DEFAULT -> Pair(pitch.coerceIn(0.5f, 1.8f), rate.coerceIn(0.5f, 2.0f))
            }

            tts?.setSpeechRate(effectiveRate)
            tts?.setPitch(effectivePitch)
            val utteranceId = "utterance_${System.currentTimeMillis()}"
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        } catch (e: Exception) {
            Log.e(TAG, "Error speaking text", e)
            onPlaybackFinished?.invoke()
        }
    }

    private fun applyBestVoiceForGender(locale: Locale, gender: VoiceGender) {
        try {
            val voices = tts?.voices ?: return
            val matchingVoices = voices.filter { v ->
                v.locale.language.equals(locale.language, ignoreCase = true) &&
                    (v.features == null || !v.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))
            }
            if (matchingVoices.isEmpty()) return

            fun scoreVoice(v: Voice, isFemaleTarget: Boolean): Int {
                val name = v.name.lowercase()
                var score = v.quality * 2 // Weight Android voice quality

                // Heavily penalize legacy compressed GPS navigation voices (afs = Acoustic Fast Synthesis)
                if (name.contains("afs")) {
                    score -= 1000
                }

                // Reward modern neural, network, or high-definition speech synthesis
                if (name.contains("network") || name.contains("neural") || name.contains("wavenet")) {
                    score += 400
                }
                if (name.contains("jab") || name.contains("sfg") || name.contains("ptd")) {
                    score += 250
                }

                if (isFemaleTarget) {
                    if (name.contains("female") || name.contains("woman") || name.contains("-fem") ||
                        name.contains("f0") || name.contains("f1") || name.contains("sfg") || name.contains("jab")
                    ) {
                        score += 500
                    }
                    if (name.contains("male") || name.contains("man") || name.contains("-mal") || name.contains("m0")) {
                        score -= 800
                    }
                } else {
                    if (name.contains("male") || name.contains("man") || name.contains("-mal") ||
                        name.contains("m0") || name.contains("m1") || name.contains("ptd") || name.contains("smd")
                    ) {
                        score += 500
                    }
                    if (name.contains("female") || name.contains("woman") || name.contains("-fem") || name.contains("f0")) {
                        score -= 800
                    }
                }
                return score
            }

            val chosenVoice: Voice? = when (gender) {
                VoiceGender.FEMALE -> {
                    // Pick the highest scoring natural female voice, strictly avoiding afs GPS artifacts
                    matchingVoices.maxByOrNull { scoreVoice(it, isFemaleTarget = true) }
                        ?: matchingVoices.firstOrNull { v ->
                            val n = v.name.lowercase()
                            !n.contains("afs") && (n.contains("female") || n.contains("woman") || n.contains("-fem"))
                        }
                        ?: tts?.defaultVoice
                        ?: matchingVoices.firstOrNull()
                }
                VoiceGender.MALE -> {
                    matchingVoices.maxByOrNull { scoreVoice(it, isFemaleTarget = false) }
                        ?: matchingVoices.firstOrNull { v ->
                            val n = v.name.lowercase()
                            !n.contains("afs") && (n.contains("male") || n.contains("man") || n.contains("-mal"))
                        }
                        ?: tts?.defaultVoice
                        ?: matchingVoices.lastOrNull()
                }
                VoiceGender.SYSTEM_DEFAULT -> {
                    tts?.defaultVoice ?: matchingVoices.firstOrNull()
                }
            }

            if (chosenVoice != null) {
                tts?.voice = chosenVoice
                Log.d(TAG, "Selected TTS voice: ${chosenVoice.name} (quality: ${chosenVoice.quality}) for gender $gender")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to apply voice matching gender $gender", e)
        }
    }

    fun stop() {
        try {
            tts?.stop()
            _isSpeaking.value = false
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping TTS", e)
        } finally {
            onPlaybackFinished?.invoke()
        }
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
            tts = null
            _isSpeaking.value = false
        } catch (e: Exception) {
            Log.w(TAG, "Error shutting down TTS", e)
        } finally {
            onPlaybackFinished?.invoke()
            onBeforeSpeak = null
            onPlaybackFinished = null
        }
    }
}
