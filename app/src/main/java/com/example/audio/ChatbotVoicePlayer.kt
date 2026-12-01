package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.R
import com.example.data.ai.ChatbotNeuralTtsService
import com.example.data.ai.ChatbotSpeechSanitizer
import com.example.data.ai.FirebaseChatbotNeuralTtsService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.util.Locale

data class ChatbotAudioState(
    val synthesizingMessageId: String? = null,
    val playingMessageId: String? = null,
    val isUsingLocalFallback: Boolean = false,
    val noticeMessage: String? = null,
    val errorMessage: String? = null
)

sealed interface ChatbotLocalFallbackOutcome {
    data object Started : ChatbotLocalFallbackOutcome
    data object NoFemaleVoiceAvailable : ChatbotLocalFallbackOutcome
    data class Failed(val reason: String? = null) : ChatbotLocalFallbackOutcome
}

/**
 * Dedicated exclusive audio player for the AI Chatbot.
 * Uses neural feminine TTS + DSP conditioning when online, falling back seamlessly to an
 * isolated device female TextToSpeech voice when offline/unavailable, without ever modifying
 * global Voice/Chat/Settings voice selectors.
 */
class ChatbotVoicePlayer(
    context: Context,
    private val neuralTtsService: ChatbotNeuralTtsService = FirebaseChatbotNeuralTtsService(),
    private val isNetworkAvailable: () -> Boolean = { true },
    private val onBeforeStartAudio: () -> Unit = {}
) {
    companion object {
        private const val TAG = "ChatbotVoicePlayer"
        private const val WRITE_CHUNK_BYTES = 4096

        internal fun scoreFemaleVoice(voice: Voice): Int {
            val name = voice.name.lowercase()
            var score = voice.quality * 2

            if (name.contains("afs")) {
                score -= 1000
            }
            if (name.contains("network") || name.contains("neural") || name.contains("wavenet")) {
                score += 400
            }
            if (name.contains("jab") || name.contains("sfg")) {
                score += 250
            }
            if (name.contains("female") || name.contains("woman") || name.contains("-fem") ||
                name.contains("f0") || name.contains("f1") || name.contains("sfg") || name.contains("jab")
            ) {
                score += 500
            }
            if (name.contains("male") || name.contains("man") || name.contains("-mal") ||
                name.contains("m0") || name.contains("m1") || name.contains("ptd") || name.contains("smd")
            ) {
                score -= 800
            }
            return score
        }

        internal fun isExplicitlyMaleVoice(voice: Voice): Boolean {
            val name = voice.name.lowercase()
            val hasFemaleMarker = name.contains("female") || name.contains("woman") ||
                name.contains("-fem") || name.contains("f0") || name.contains("f1")
            if (hasFemaleMarker) return false
            return name.contains("male") || name.contains("man") ||
                name.contains("-mal") || name.contains("m0") || name.contains("m1") ||
                name.contains("ptd") || name.contains("smd")
        }
    }

    private val appContext: Context = context.applicationContext ?: context
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    private val _audioState = MutableStateFlow(ChatbotAudioState())
    val audioState: StateFlow<ChatbotAudioState> = _audioState.asStateFlow()

    internal var localFemaleFallbackOverride: (
        suspend (spokenText: String, languageCode: String, onFinished: () -> Unit) -> ChatbotLocalFallbackOutcome
    )? = null

    internal var neuralAudioPlaybackOverride: (
        suspend (messageId: String, audio: ProcessedPcmAudio) -> Unit
    )? = null

    private var activePlaybackJob: Job? = null
    private var activeAudioTrack: AudioTrack? = null
    private var activeLocalFallbackPlaying: Boolean = false
    private var localTts: TextToSpeech? = null
    private var isLocalTtsReady: Boolean = false
    private var localUtteranceFinishedCallback: (() -> Unit)? = null

    private val audioFocusHelper = AudioFocusAndNoisyHelper(appContext) {
        stop()
    }

    init {
        initIsolatedLocalTts()
    }

    private fun initIsolatedLocalTts() {
        try {
            localTts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    isLocalTtsReady = true
                    localTts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}

                        override fun onDone(utteranceId: String?) {
                            scope.launch {
                                activeLocalFallbackPlaying = false
                                audioFocusHelper.abandonPlaybackFocus()
                                _audioState.update {
                                    it.copy(
                                        synthesizingMessageId = null,
                                        playingMessageId = null
                                    )
                                }
                                localUtteranceFinishedCallback?.invoke()
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            handleLocalTtsFailure()
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            handleLocalTtsFailure()
                        }

                        override fun onStop(utteranceId: String?, interrupted: Boolean) {
                            scope.launch {
                                activeLocalFallbackPlaying = false
                                audioFocusHelper.abandonPlaybackFocus()
                                _audioState.update {
                                    it.copy(
                                        synthesizingMessageId = null,
                                        playingMessageId = null
                                    )
                                }
                            }
                        }
                    })
                } else {
                    Log.w(TAG, "Isolated chatbot local TTS failed init ($status)")
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to instantiate isolated local TTS", t)
        }
    }

    private fun handleLocalTtsFailure() {
        scope.launch {
            val wasPlaying = activeLocalFallbackPlaying
            activeLocalFallbackPlaying = false
            audioFocusHelper.abandonPlaybackFocus()
            _audioState.update {
                it.copy(
                    synthesizingMessageId = null,
                    playingMessageId = null,
                    errorMessage = if (wasPlaying) appContext.getString(R.string.chatbot_tts_error) else it.errorMessage
                )
            }
        }
    }

    fun togglePlayback(messageId: String, rawMarkdownText: String, languageCode: String) {
        val current = _audioState.value
        if (current.synthesizingMessageId == messageId || current.playingMessageId == messageId) {
            stop()
            return
        }

        val spokenText = ChatbotSpeechSanitizer.prepareForSpeech(rawMarkdownText)
        if (spokenText.isBlank()) {
            _audioState.update {
                it.copy(
                    errorMessage = appContext.getString(R.string.chatbot_tts_error),
                    noticeMessage = null
                )
            }
            return
        }

        stopInternal(clearMessages = true)
        onBeforeStartAudio()

        activePlaybackJob = scope.launch {
            _audioState.value = ChatbotAudioState(
                synthesizingMessageId = messageId,
                playingMessageId = null,
                isUsingLocalFallback = false,
                noticeMessage = null,
                errorMessage = null
            )

            try {
                if (isNetworkAvailable()) {
                    val neuralResult = neuralTtsService.synthesizeFemaleSpeech(spokenText)
                    val synthesized = neuralResult.getOrNull()
                    if (synthesized != null) {
                        val processed = withContext(Dispatchers.Default) {
                            ChatbotAudioDspProcessor.processEncodedPayload(
                                bytes = synthesized.rawBytes,
                                mimeType = synthesized.mimeType
                            )
                        }
                        if (processed != null && processed.pcm16Bytes.isNotEmpty()) {
                            playProcessedNeuralAudio(messageId, processed)
                            return@launch
                        }
                    }
                    Log.w(
                        TAG,
                        "Neural chatbot TTS unavailable/invalid; falling back to local female voice",
                        neuralResult.exceptionOrNull()
                    )
                }

                // Offline or neural TTS unavailable -> dedicated local female TTS fallback.
                startLocalFemaleFallback(messageId, spokenText, languageCode)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e(TAG, "Chatbot audio playback failed unexpectedly", t)
                audioFocusHelper.abandonPlaybackFocus()
                _audioState.update {
                    it.copy(
                        synthesizingMessageId = null,
                        playingMessageId = null,
                        errorMessage = appContext.getString(R.string.chatbot_tts_error)
                    )
                }
            }
        }
    }

    private suspend fun playProcessedNeuralAudio(messageId: String, audio: ProcessedPcmAudio) {
        val focusGranted = audioFocusHelper.requestPlaybackFocus()
        if (!focusGranted) {
            _audioState.update {
                it.copy(
                    synthesizingMessageId = null,
                    playingMessageId = null,
                    errorMessage = appContext.getString(R.string.chatbot_tts_error)
                )
            }
            return
        }

        _audioState.update {
            it.copy(
                synthesizingMessageId = null,
                playingMessageId = messageId,
                isUsingLocalFallback = false,
                noticeMessage = null,
                errorMessage = null
            )
        }

        val override = neuralAudioPlaybackOverride
        if (override != null) {
            try {
                override(messageId, audio)
            } finally {
                audioFocusHelper.abandonPlaybackFocus()
                _audioState.update { state ->
                    if (state.playingMessageId == messageId) {
                        state.copy(playingMessageId = null, synthesizingMessageId = null)
                    } else {
                        state
                    }
                }
            }
            return
        }

        try {
            withContext(Dispatchers.IO) {
                writePcmToAudioTrack(audio)
            }
        } finally {
            audioFocusHelper.abandonPlaybackFocus()
            _audioState.update { state ->
                if (state.playingMessageId == messageId) {
                    state.copy(playingMessageId = null, synthesizingMessageId = null)
                } else {
                    state
                }
            }
        }
    }

    private suspend fun writePcmToAudioTrack(audio: ProcessedPcmAudio) {
        val channelMask = AudioFormat.CHANNEL_OUT_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = AudioTrack.getMinBufferSize(audio.sampleRateHz, channelMask, encoding)
        if (minBuf <= 0) {
            throw IllegalStateException("AudioTrack.getMinBufferSize failed ($minBuf)")
        }
        val bufferSize = (minBuf * 2).coerceAtLeast(8192)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(audio.sampleRateHz)
                    .setChannelMask(channelMask)
                    .setEncoding(encoding)
                    .build()
            )
            .setBufferSizeInBytes(bufferSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            throw IllegalStateException("AudioTrack failed to initialize")
        }

        activeAudioTrack = track
        try {
            track.play()
            val bytes = audio.pcm16Bytes
            var offset = 0
            while (offset < bytes.size) {
                val chunkLen = (bytes.size - offset).coerceAtMost(WRITE_CHUNK_BYTES)
                val written = runInterruptible(Dispatchers.IO) {
                    track.write(bytes, offset, chunkLen)
                }
                if (written < 0) {
                    throw IllegalStateException("AudioTrack write failed ($written)")
                }
                offset += written
            }
            // Allow queued hardware frames to finish playing cleanly while remaining cancellable.
            val tailDrainMs = ((bufferSize.toLong() * 500L) / (audio.sampleRateHz * 2L)).coerceIn(80L, 450L)
            kotlinx.coroutines.delay(tailDrainMs)
        } finally {
            if (activeAudioTrack === track) {
                activeAudioTrack = null
            }
            try {
                track.pause()
                track.flush()
            } catch (_: Throwable) {
            }
            try {
                track.release()
            } catch (_: Throwable) {
            }
        }
    }

    private suspend fun startLocalFemaleFallback(
        messageId: String,
        spokenText: String,
        languageCode: String
    ) {
        val fallbackNotice = appContext.getString(R.string.chatbot_tts_fallback_notice)
        val focusGranted = audioFocusHelper.requestPlaybackFocus()
        if (!focusGranted) {
            _audioState.update {
                it.copy(
                    synthesizingMessageId = null,
                    playingMessageId = null,
                    errorMessage = appContext.getString(R.string.chatbot_tts_error)
                )
            }
            return
        }

        val override = localFemaleFallbackOverride
        if (override != null) {
            val outcome = override(spokenText, languageCode) {
                audioFocusHelper.abandonPlaybackFocus()
                _audioState.update { state ->
                    if (state.playingMessageId == messageId) {
                        state.copy(playingMessageId = null, synthesizingMessageId = null)
                    } else {
                        state
                    }
                }
            }
            when (outcome) {
                ChatbotLocalFallbackOutcome.Started -> {
                    activeLocalFallbackPlaying = true
                    _audioState.update {
                        it.copy(
                            synthesizingMessageId = null,
                            playingMessageId = messageId,
                            isUsingLocalFallback = true,
                            noticeMessage = fallbackNotice,
                            errorMessage = null
                        )
                    }
                }
                ChatbotLocalFallbackOutcome.NoFemaleVoiceAvailable -> {
                    audioFocusHelper.abandonPlaybackFocus()
                    _audioState.update {
                        it.copy(
                            synthesizingMessageId = null,
                            playingMessageId = null,
                            isUsingLocalFallback = false,
                            noticeMessage = null,
                            errorMessage = appContext.getString(R.string.chatbot_tts_unavailable_error)
                        )
                    }
                }
                is ChatbotLocalFallbackOutcome.Failed -> {
                    audioFocusHelper.abandonPlaybackFocus()
                    _audioState.update {
                        it.copy(
                            synthesizingMessageId = null,
                            playingMessageId = null,
                            errorMessage = outcome.reason ?: appContext.getString(R.string.chatbot_tts_error)
                        )
                    }
                }
            }
            return
        }

        val tts = localTts
        if (tts == null || !isLocalTtsReady) {
            audioFocusHelper.abandonPlaybackFocus()
            _audioState.update {
                it.copy(
                    synthesizingMessageId = null,
                    playingMessageId = null,
                    errorMessage = appContext.getString(R.string.chatbot_tts_unavailable_error)
                )
            }
            return
        }

        val locale = resolveLocale(languageCode)
        val femaleVoice = selectInstalledFemaleVoice(tts, locale)
        if (femaleVoice == null) {
            audioFocusHelper.abandonPlaybackFocus()
            _audioState.update {
                it.copy(
                    synthesizingMessageId = null,
                    playingMessageId = null,
                    isUsingLocalFallback = false,
                    noticeMessage = null,
                    errorMessage = appContext.getString(R.string.chatbot_tts_unavailable_error)
                )
            }
            return
        }

        try {
            tts.language = locale
            tts.voice = femaleVoice
            // Neutral pitch & speed to preserve natural timbre of the installed female voice.
            tts.setPitch(1.0f)
            tts.setSpeechRate(1.0f)
            activeLocalFallbackPlaying = true
            _audioState.update {
                it.copy(
                    synthesizingMessageId = null,
                    playingMessageId = messageId,
                    isUsingLocalFallback = true,
                    noticeMessage = fallbackNotice,
                    errorMessage = null
                )
            }
            val utteranceId = "chatbot_local_${System.currentTimeMillis()}"
            val result = tts.speak(spokenText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            if (result != TextToSpeech.SUCCESS) {
                activeLocalFallbackPlaying = false
                audioFocusHelper.abandonPlaybackFocus()
                _audioState.update {
                    it.copy(
                        synthesizingMessageId = null,
                        playingMessageId = null,
                        errorMessage = appContext.getString(R.string.chatbot_tts_error)
                    )
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Local female TTS speak failed", t)
            activeLocalFallbackPlaying = false
            audioFocusHelper.abandonPlaybackFocus()
            _audioState.update {
                it.copy(
                    synthesizingMessageId = null,
                    playingMessageId = null,
                    errorMessage = appContext.getString(R.string.chatbot_tts_error)
                )
            }
        }
    }

    private fun selectInstalledFemaleVoice(tts: TextToSpeech, locale: Locale): Voice? {
        return try {
            val voices = tts.voices ?: return null
            val installedInLang = voices.filter { v ->
                v.locale.language.equals(locale.language, ignoreCase = true) &&
                    (v.features == null || !v.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) &&
                    !isExplicitlyMaleVoice(v)
            }
            if (installedInLang.isEmpty()) return null
            installedInLang.maxByOrNull { scoreFemaleVoice(it) }
        } catch (t: Throwable) {
            Log.w(TAG, "Error querying installed TTS voices", t)
            null
        }
    }

    private fun resolveLocale(languageCode: String): Locale {
        if (languageCode.contains('-')) return Locale.forLanguageTag(languageCode)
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

    fun clearNoticesAndErrors() {
        _audioState.update {
            it.copy(noticeMessage = null, errorMessage = null)
        }
    }

    fun stop() {
        stopInternal(clearMessages = false)
    }

    private fun stopInternal(clearMessages: Boolean) {
        activePlaybackJob?.cancel()
        activePlaybackJob = null
        activeAudioTrack?.let { track ->
            try {
                track.pause()
                track.flush()
            } catch (_: Throwable) {
            }
            try {
                track.release()
            } catch (_: Throwable) {
            }
        }
        activeAudioTrack = null
        activeLocalFallbackPlaying = false
        try {
            localTts?.stop()
        } catch (_: Throwable) {
        }
        audioFocusHelper.abandonPlaybackFocus()
        _audioState.update { state ->
            state.copy(
                synthesizingMessageId = null,
                playingMessageId = null,
                noticeMessage = if (clearMessages) null else state.noticeMessage,
                errorMessage = if (clearMessages) null else state.errorMessage
            )
        }
    }

    fun onBackgrounded() {
        stop()
    }

    fun release() {
        stopInternal(clearMessages = true)
        scope.cancel()
        audioFocusHelper.release()
        try {
            localTts?.shutdown()
        } catch (_: Throwable) {
        }
        localTts = null
        isLocalTtsReady = false
    }
}
