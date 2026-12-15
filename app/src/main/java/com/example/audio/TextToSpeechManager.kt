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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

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
        private val TOKEN_SPLIT_REGEX = Regex("[^a-z0-9]+")

        private fun voiceNameTokens(voiceName: String): Set<String> =
            voiceName.lowercase(Locale.ROOT)
                .split(TOKEN_SPLIT_REGEX)
                .filter { it.isNotBlank() }
                .toSet()

        internal fun localeCacheKey(locale: Locale): String {
            val lang = locale.language.lowercase(Locale.ROOT)
            val country = locale.country.uppercase(Locale.ROOT)
            return if (country.isBlank()) lang else "$lang-$country"
        }

        internal fun isGenderMatchedVoice(voice: Voice, gender: VoiceGender): Boolean {
            if (gender == VoiceGender.SYSTEM_DEFAULT) return true
            val tokens = voiceNameTokens(voice.name)
            val hasFemaleMarker = tokens.any { token ->
                token == "female" || token == "woman" || token.startsWith("fem") ||
                    token.startsWith("f0") || token.startsWith("f1") ||
                    token == "sfg" || token == "jab"
            }
            val hasMaleMarker = tokens.any { token ->
                token == "male" || token == "man" || token.startsWith("mal") ||
                    token.startsWith("m0") || token.startsWith("m1") ||
                    token == "ptd" || token == "smd"
            }
            return when (gender) {
                VoiceGender.FEMALE -> hasFemaleMarker && !hasMaleMarker
                VoiceGender.MALE -> hasMaleMarker && !hasFemaleMarker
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
            val name = voice.name.lowercase(Locale.ROOT)
            var score = voice.quality * 3

            if (voice.isNetworkConnectionRequired && !networkOnline) {
                score -= 2500
            }
            if (locale.country.isNotBlank()) {
                if (voice.locale.country.equals(locale.country, ignoreCase = true)) {
                    score += 500
                } else if (voice.locale.country.isNotBlank()) {
                    score -= 150
                }
            }

            // Heavily penalize legacy compressed GPS navigation voices (afs = Acoustic Fast Synthesis)
            val isLegacyAfs = name.contains("afs")
            if (isLegacyAfs) {
                score -= 1200
            }

            // Reward modern neural/wavenet and stable local voices so network hiccups don't flip timbre.
            val isLocalOfflineVoice = !voice.isNetworkConnectionRequired && !isLegacyAfs
            if (name.contains("neural") || name.contains("wavenet")) {
                score += if (voice.isNetworkConnectionRequired && !networkOnline) 0 else 450
            } else if (isLocalOfflineVoice) {
                score += 320
            } else if (name.contains("network")) {
                score += if (networkOnline) 220 else -150
            }

            if (name.contains("jab") || name.contains("sfg") || name.contains("ptd")) {
                score += 250
            }

            when (gender) {
                VoiceGender.FEMALE -> {
                    if (isGenderMatchedVoice(voice, VoiceGender.FEMALE)) {
                        score += 500
                    }
                    if (isGenderMatchedVoice(voice, VoiceGender.MALE)) {
                        score -= 800
                    }
                }
                VoiceGender.MALE -> {
                    if (isGenderMatchedVoice(voice, VoiceGender.MALE)) {
                        score += 500
                    }
                    if (isGenderMatchedVoice(voice, VoiceGender.FEMALE)) {
                        score -= 800
                    }
                }
                VoiceGender.SYSTEM_DEFAULT -> Unit
            }

            return score
        }

        internal fun selectDeterministicVoice(
            voices: Collection<Voice>,
            locale: Locale,
            gender: VoiceGender,
            networkOnline: Boolean,
            defaultVoice: Voice? = null,
            pinnedVoiceName: String? = null
        ): Voice? {
            val matchingVoices = voices
                .asSequence()
                .filter { v ->
                    v.locale.language.equals(locale.language, ignoreCase = true) &&
                        (v.features == null || !v.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) &&
                        (!v.isNetworkConnectionRequired || networkOnline)
                }
                .sortedBy { it.name.lowercase(Locale.ROOT) }
                .toList()

            if (matchingVoices.isEmpty()) return null

            if (!pinnedVoiceName.isNullOrBlank()) {
                val pinned = matchingVoices.firstOrNull { it.name == pinnedVoiceName }
                if (pinned != null) {
                    return pinned
                }
            }

            if (gender == VoiceGender.SYSTEM_DEFAULT && defaultVoice != null) {
                val usableDefault = matchingVoices.firstOrNull { it.name == defaultVoice.name }
                if (usableDefault != null) {
                    val countryCompatible = locale.country.isBlank() ||
                        usableDefault.locale.country.equals(locale.country, ignoreCase = true) ||
                        matchingVoices.none { it.locale.country.equals(locale.country, ignoreCase = true) }
                    if (countryCompatible) {
                        return usableDefault
                    }
                }
            }

            return matchingVoices.maxByOrNull { voice ->
                scoreSystemVoice(voice, locale, gender, networkOnline)
            }
        }

        internal fun resolveLocale(languageCode: String): Locale {
            if (languageCode.contains('-')) {
                return Locale.forLanguageTag(languageCode)
            }
            return when (languageCode.lowercase(Locale.ROOT).take(2)) {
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

        internal data class EffectiveSpeechTuning(
            val rate: Float,
            val pitch: Float
        )

        internal fun resolveEffectiveSpeechTuning(
            gender: VoiceGender,
            chosenVoice: Voice?,
            requestedRate: Float,
            requestedPitch: Float
        ): EffectiveSpeechTuning {
            val safeRate = requestedRate.coerceIn(0.5f, 2.0f)
            val safePitch = requestedPitch.coerceIn(0.5f, 1.8f)
            if (gender == VoiceGender.MALE &&
                (chosenVoice == null || !isGenderMatchedVoice(chosenVoice, VoiceGender.MALE))
            ) {
                val calibratedPitch = if (safePitch == 1.0f) 0.86f else safePitch
                val calibratedRate = if (safeRate == 1.0f) 0.98f else safeRate
                return EffectiveSpeechTuning(rate = calibratedRate, pitch = calibratedPitch)
            }
            return EffectiveSpeechTuning(rate = safeRate, pitch = safePitch)
        }
    }

    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var pendingSpeakRequest: PendingSpeakRequest? = null
    private val speakLock = Any()
    private val utteranceSequence = AtomicLong(0L)
    @Volatile
    private var activeUtteranceId: String? = null
    private val pinnedVoiceNames = ConcurrentHashMap<String, String>()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private var currentRate: Float = 1.0f
    private var currentPitch: Float = 1.0f
    private var currentGender: VoiceGender = VoiceGender.FEMALE
    internal var lastSpokenRate: Float? = null
        private set
    internal var lastSpokenPitch: Float? = null
        private set

    var onBeforeSpeak: (() -> Boolean)? = null
    var onPlaybackFinished: (() -> Unit)? = null
    var onErrorOccurred: ((String) -> Unit)? = null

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
            pinnedVoiceNames.clear()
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
                    if (utteranceId != null && utteranceId != activeUtteranceId) return
                    _isSpeaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                    if (utteranceId != null && utteranceId != activeUtteranceId) return
                    activeUtteranceId = null
                    _isSpeaking.value = false
                    onPlaybackFinished?.invoke()
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (utteranceId != null && utteranceId != activeUtteranceId) return
                    activeUtteranceId = null
                    _isSpeaking.value = false
                    onPlaybackFinished?.invoke()
                    onErrorOccurred?.invoke("Não foi possível reproduzir o áudio no aparelho.")
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    if (utteranceId != null && utteranceId != activeUtteranceId) return
                    activeUtteranceId = null
                    _isSpeaking.value = false
                    onPlaybackFinished?.invoke()
                    onErrorOccurred?.invoke("Não foi possível reproduzir o áudio no aparelho (código $errorCode).")
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    if (utteranceId != null && utteranceId != activeUtteranceId) return
                    activeUtteranceId = null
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
            val hadPending = pendingSpeakRequest != null
            pendingSpeakRequest = null
            Log.w(TAG, "TTS initialization failed with status: $status")
            if (hadPending) {
                onErrorOccurred?.invoke("Motor de voz do aparelho indisponível.")
            }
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
        synchronized(speakLock) {
            if (!isInitialized) {
                pendingSpeakRequest = PendingSpeakRequest(text, languageCode, rate, pitch, gender)
                return
            }
            if (onBeforeSpeak?.invoke() == false) return
            lastSpokenRate = rate
            lastSpokenPitch = pitch

            val locale = resolveLocale(languageCode)

            try {
                val chosenVoice = applyBestVoiceForGender(locale, gender)
                if (chosenVoice == null) {
                    val langResult = tts?.setLanguage(locale)
                    if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                        langResult == TextToSpeech.LANG_NOT_SUPPORTED
                    ) {
                        activeUtteranceId = null
                        _isSpeaking.value = false
                        onPlaybackFinished?.invoke()
                        onErrorOccurred?.invoke("Pacote de voz para este idioma não está instalado no aparelho.")
                        return
                    }
                }

                val tuning = resolveEffectiveSpeechTuning(
                    gender = gender,
                    chosenVoice = chosenVoice,
                    requestedRate = rate,
                    requestedPitch = pitch
                )

                tts?.setSpeechRate(tuning.rate)
                tts?.setPitch(tuning.pitch)

                val utteranceId = "utterance_${utteranceSequence.incrementAndGet()}"
                activeUtteranceId = utteranceId
                val speakStatus = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                if (speakStatus != TextToSpeech.SUCCESS) {
                    activeUtteranceId = null
                    _isSpeaking.value = false
                    onPlaybackFinished?.invoke()
                    onErrorOccurred?.invoke("Não foi possível reproduzir o áudio no aparelho.")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error speaking text", e)
                activeUtteranceId = null
                _isSpeaking.value = false
                onPlaybackFinished?.invoke()
                onErrorOccurred?.invoke("Não foi possível reproduzir o áudio no aparelho.")
            }
        }
    }

    private fun applyBestVoiceForGender(locale: Locale, gender: VoiceGender): Voice? {
        return try {
            val voices = tts?.voices ?: return null
            val online = isNetworkAvailable()
            val cacheKey = "${localeCacheKey(locale)}_${gender.name}"
            val pinnedName = pinnedVoiceNames[cacheKey]
            val chosenVoice = selectDeterministicVoice(
                voices = voices,
                locale = locale,
                gender = gender,
                networkOnline = online,
                defaultVoice = tts?.defaultVoice,
                pinnedVoiceName = pinnedName
            )

            if (chosenVoice != null) {
                pinnedVoiceNames[cacheKey] = chosenVoice.name
                tts?.language = chosenVoice.locale ?: locale
                tts?.voice = chosenVoice
                Log.d(
                    TAG,
                    "Pinned TTS voice: ${chosenVoice.name} (quality=${chosenVoice.quality}, locale=${chosenVoice.locale}) for key=$cacheKey"
                )
            }
            chosenVoice
        } catch (e: Exception) {
            Log.w(TAG, "Failed to apply deterministic voice for gender $gender", e)
            null
        }
    }

    fun stop() {
        synchronized(speakLock) {
            pendingSpeakRequest = null
            activeUtteranceId = null
            try {
                tts?.stop()
                _isSpeaking.value = false
            } catch (e: Exception) {
                Log.w(TAG, "Error stopping TTS", e)
            } finally {
                onPlaybackFinished?.invoke()
            }
        }
    }

    fun shutdown() {
        synchronized(speakLock) {
            pendingSpeakRequest = null
            activeUtteranceId = null
            pinnedVoiceNames.clear()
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
                onErrorOccurred = null
            }
        }
    }
}
