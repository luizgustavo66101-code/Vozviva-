package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class TextToSpeechManager(
    private val context: Context,
    private val isNetworkAvailable: () -> Boolean = { true }
) : TextToSpeech.OnInitListener {

    private data class PendingSpeakRequest(
        val text: String,
        val languageCode: String,
        val rate: Float,
        val pitch: Float,
        val gender: VoiceGender
    )

    companion object {
        private const val TAG = "TextToSpeechManager"

        internal fun isGenderMatchedVoice(voice: Voice, gender: VoiceGender): Boolean {
            if (gender == VoiceGender.SYSTEM_DEFAULT) return true
            val name = voice.name.lowercase()
            return when (gender) {
                VoiceGender.FEMALE ->
                    name.contains("female") || name.contains("woman") || name.contains("-fem") ||
                        name.contains("f0") || name.contains("f1") || name.contains("sfg") || name.contains("jab")
                VoiceGender.MALE ->
                    name.contains("male") || name.contains("man") || name.contains("-mal") ||
                        name.contains("m0") || name.contains("m1") || name.contains("ptd") || name.contains("smd")
                VoiceGender.SYSTEM_DEFAULT -> true
            }
        }

        internal fun scoreSystemVoice(
            voice: Voice,
            locale: Locale,
            gender: VoiceGender,
            networkOnline: Boolean = true
        ): Int {
            if (voice.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true) {
                return Int.MIN_VALUE / 2
            }
            val name = voice.name.lowercase()
            var score = voice.quality * 3

            if (voice.isNetworkConnectionRequired && !networkOnline) {
                score -= 2500
            }
            if (locale.country.isNotBlank()) {
                if (voice.locale.country.equals(locale.country, ignoreCase = true)) {
                    score += 300
                } else if (voice.locale.country.isNotBlank()) {
                    score -= 60
                }
            }

            // Heavily penalize legacy compressed GPS navigation voices (afs = Acoustic Fast Synthesis)
            if (name.contains("afs")) {
                score -= 1200
            }

            // Reward modern neural, network (when online), or high-definition local synthesis
            if (name.contains("neural") || name.contains("wavenet")) {
                score += if (voice.isNetworkConnectionRequired && !networkOnline) 0 else 450
            } else if (name.contains("network")) {
                score += if (networkOnline) 350 else -150
            } else if (name.contains("local")) {
                score += 180
            }

            if (name.contains("jab") || name.contains("sfg") || name.contains("ptd")) {
                score += 250
            }

            when (gender) {
                VoiceGender.FEMALE -> {
                    if (isGenderMatchedVoice(voice, VoiceGender.FEMALE)) {
                        score += 500
                    }
                    if (name.contains("male") || name.contains("man") || name.contains("-mal") ||
                        name.contains("m0") || name.contains("m1") || name.contains("ptd") || name.contains("smd")
                    ) {
                        score -= 800
                    }
                }
                VoiceGender.MALE -> {
                    if (isGenderMatchedVoice(voice, VoiceGender.MALE)) {
                        score += 500
                    }
                    if (name.contains("female") || name.contains("woman") || name.contains("-fem") ||
                        name.contains("f0") || name.contains("f1") || name.contains("sfg") || name.contains("jab")
                    ) {
                        score -= 800
                    }
                }
                VoiceGender.SYSTEM_DEFAULT -> Unit
            }

            return score
        }

        internal fun resolveLocale(languageCode: String): Locale {
            if (languageCode.contains('-')) {
                return Locale.forLanguageTag(languageCode)
            }
            return when (languageCode.lowercase().take(2)) {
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
    }

    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var pendingSpeakRequest: PendingSpeakRequest? = null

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
            try {
                tts?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
            } catch (t: Throwable) {
                Log.w(TAG, "Unable to set TTS audio attributes", t)
            }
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

            pendingSpeakRequest?.let { pending ->
                pendingSpeakRequest = null
                speak(
                    text = pending.text,
                    languageCode = pending.languageCode,
                    rate = pending.rate,
                    pitch = pending.pitch,
                    gender = pending.gender
                )
            }
        } else {
            pendingSpeakRequest = null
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
        if (text.isBlank()) return
        if (!isInitialized) {
            pendingSpeakRequest = PendingSpeakRequest(text, languageCode, rate, pitch, gender)
            return
        }
        if (onBeforeSpeak?.invoke() == false) return

        val locale = resolveLocale(languageCode)

        try {
            tts?.language = locale
            val matchedNativeGender = applyBestVoiceForGender(locale, gender)

            // Respect native voice timbre cleanly when a voice of the chosen gender was matched;
            // only apply a subtle pitch nudge as fallback when the device lacks a matching timbre.
            val effectiveRate = rate.coerceIn(0.5f, 2.0f)
            val effectivePitch = if (matchedNativeGender || gender == VoiceGender.SYSTEM_DEFAULT) {
                pitch.coerceIn(0.5f, 1.8f)
            } else {
                when (gender) {
                    VoiceGender.FEMALE -> (pitch * 1.03f).coerceIn(0.5f, 1.8f)
                    VoiceGender.MALE -> (pitch * 0.94f).coerceIn(0.5f, 1.8f)
                    VoiceGender.SYSTEM_DEFAULT -> pitch.coerceIn(0.5f, 1.8f)
                }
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

    private fun applyBestVoiceForGender(locale: Locale, gender: VoiceGender): Boolean {
        return try {
            val voices = tts?.voices ?: return false
            val online = isNetworkAvailable()
            val matchingVoices = voices.filter { v ->
                v.locale.language.equals(locale.language, ignoreCase = true) &&
                    (v.features == null || !v.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) &&
                    (!v.isNetworkConnectionRequired || online)
            }
            if (matchingVoices.isEmpty()) return false

            val chosenVoice: Voice? = when (gender) {
                VoiceGender.FEMALE, VoiceGender.MALE -> {
                    matchingVoices.maxByOrNull { scoreSystemVoice(it, locale, gender, online) }
                        ?: tts?.defaultVoice
                        ?: matchingVoices.firstOrNull()
                }
                VoiceGender.SYSTEM_DEFAULT -> {
                    tts?.defaultVoice ?: matchingVoices.firstOrNull()
                }
            }

            if (chosenVoice != null) {
                tts?.voice = chosenVoice
                Log.d(
                    TAG,
                    "Selected TTS voice: ${chosenVoice.name} (quality=${chosenVoice.quality}, locale=${chosenVoice.locale}) for gender=$gender"
                )
                isGenderMatchedVoice(chosenVoice, gender)
            } else {
                false
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to apply voice matching gender $gender", e)
            false
        }
    }

    fun stop() {
        pendingSpeakRequest = null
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
        pendingSpeakRequest = null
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
