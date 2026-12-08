package com.example.audio

import android.content.Context
import android.media.AudioAttributes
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
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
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
    private val onBeforeStartAudio: () -> Unit = {},
    private val audioCache: NeuralAudioCache = NeuralAudioCache()
) {
    companion object {
        private const val TAG = "ChatbotVoicePlayer"
        private const val PREFETCH_CONCURRENCY = 2

        internal fun scoreFemaleVoice(
            voice: Voice,
            preferredLocale: Locale = Locale.forLanguageTag("pt-BR"),
            networkOnline: Boolean = true
        ): Int {
            val name = voice.name.lowercase()
            var score = voice.quality * 3

            if (voice.isNetworkConnectionRequired && !networkOnline) {
                score -= 2500
            }
            if (preferredLocale.country.isNotBlank()) {
                if (voice.locale.country.equals(preferredLocale.country, ignoreCase = true)) {
                    score += 250
                } else if (voice.locale.country.isNotBlank()) {
                    score -= 60
                }
            }
            if (name.contains("afs")) {
                score -= 1200
            }
            if (name.contains("network") || name.contains("neural") || name.contains("wavenet")) {
                score += if (voice.isNetworkConnectionRequired && !networkOnline) 0 else 400
            }
            if (name.contains("jab") || name.contains("sfg")) {
                score += 250
            }
            val tokens = name.split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }.toSet()
            val hasFemaleMarker = tokens.any {
                it == "female" || it == "woman" || it.startsWith("fem") ||
                    it.startsWith("f0") || it.startsWith("f1") || it == "sfg" || it == "jab"
            }
            val hasMaleMarker = tokens.any {
                it == "male" || it == "man" || it.startsWith("mal") ||
                    it.startsWith("m0") || it.startsWith("m1") || it == "ptd" || it == "smd"
            }
            if (hasFemaleMarker && !hasMaleMarker) {
                score += 500
            }
            if (hasMaleMarker && !hasFemaleMarker) {
                score -= 800
            }
            return score
        }

        internal fun isExplicitlyMaleVoice(voice: Voice): Boolean {
            val tokens = voice.name.lowercase(Locale.ROOT)
                .split(Regex("[^a-z0-9]+"))
                .filter { it.isNotBlank() }
                .toSet()
            val hasFemaleMarker = tokens.any {
                it == "female" || it == "woman" || it.startsWith("fem") ||
                    it.startsWith("f0") || it.startsWith("f1")
            }
            if (hasFemaleMarker) return false
            return tokens.any {
                it == "male" || it == "man" || it.startsWith("mal") ||
                    it.startsWith("m0") || it.startsWith("m1") || it == "ptd" || it == "smd"
            }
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
                    try {
                        localTts?.setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                    } catch (_: Throwable) {
                    }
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
                // 1. Instant cached neural replay (works even if connectivity momentarily drops).
                audioCache.get(FirebaseChatbotNeuralTtsService.FEMALE_VOICE_NAME, spokenText)?.let { cached ->
                    playProcessedNeuralAudio(messageId, cached)
                    return@launch
                }

                if (isNetworkAvailable()) {
                    val chunks = SpeechChunkPlanner.planChunks(spokenText)
                    val firstChunk = if (chunks.isNotEmpty()) {
                        synthesizeAndProcessChunk(chunks.first())
                    } else {
                        null
                    }
                    if (firstChunk != null) {
                        if (chunks.size == 1) {
                            audioCache.put(
                                FirebaseChatbotNeuralTtsService.FEMALE_VOICE_NAME,
                                spokenText,
                                firstChunk
                            )
                            playProcessedNeuralAudio(messageId, firstChunk)
                            return@launch
                        }

                        val completedAll = playChunkedNeuralAudio(
                            messageId = messageId,
                            fullSpokenText = spokenText,
                            chunks = chunks,
                            firstChunk = firstChunk,
                            languageCode = languageCode
                        )
                        if (completedAll) {
                            return@launch
                        }
                    } else {
                        Log.w(
                            TAG,
                            "Neural chatbot TTS unavailable/invalid; falling back to local female voice"
                        )
                    }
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

    private suspend fun synthesizeAndProcessChunk(chunkText: String): ProcessedPcmAudio? {
        audioCache.get(FirebaseChatbotNeuralTtsService.FEMALE_VOICE_NAME, chunkText)?.let {
            return it
        }
        val neuralResult = neuralTtsService.synthesizeFemaleSpeech(chunkText)
        val synthesized = neuralResult.getOrNull() ?: return null
        val processed = withContext(Dispatchers.Default) {
            ChatbotAudioDspProcessor.processEncodedPayload(
                bytes = synthesized.rawBytes,
                mimeType = synthesized.mimeType
            )
        }
        if (processed != null && processed.pcm16Bytes.isNotEmpty()) {
            audioCache.put(
                FirebaseChatbotNeuralTtsService.FEMALE_VOICE_NAME,
                chunkText,
                processed
            )
            return processed
        }
        return null
    }

    private suspend fun playChunkedNeuralAudio(
        messageId: String,
        fullSpokenText: String,
        chunks: List<String>,
        firstChunk: ProcessedPcmAudio,
        languageCode: String
    ): Boolean {
        val focusGranted = audioFocusHelper.requestPlaybackFocus()
        if (!focusGranted) {
            _audioState.update {
                it.copy(
                    synthesizingMessageId = null,
                    playingMessageId = null,
                    errorMessage = appContext.getString(R.string.chatbot_tts_error)
                )
            }
            return true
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

        val processedChunks = arrayOfNulls<ProcessedPcmAudio>(chunks.size)
        processedChunks[0] = firstChunk
        var completedChunks = 0

        try {
            completedChunks = coroutineScope {
                val semaphore = Semaphore(PREFETCH_CONCURRENCY)
                val prefetchJobs: List<Deferred<ProcessedPcmAudio?>> = (1 until chunks.size).map { idx ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            synthesizeAndProcessChunk(chunks[idx])
                        }
                    }
                }

                val override = neuralAudioPlaybackOverride
                if (override != null) {
                    override(messageId, firstChunk)
                    var count = 1
                    for (idx in 1 until chunks.size) {
                        val nextAudio = prefetchJobs[idx - 1].await()
                        if (nextAudio == null || nextAudio.pcm16Bytes.isEmpty()) {
                            break
                        }
                        processedChunks[idx] = nextAudio
                        override(messageId, nextAudio)
                        count++
                    }
                    count
                } else {
                    withContext(Dispatchers.IO) {
                        NaturalPcmTrackPlayer.playChunkStream(
                            initialChunk = firstChunk,
                            totalChunks = chunks.size,
                            speechRate = 1.0f,
                            onTrackLifecycle = { track -> activeAudioTrack = track }
                        ) { chunkIndex ->
                            val nextAudio = prefetchJobs[chunkIndex - 1].await()
                            if (nextAudio != null && nextAudio.pcm16Bytes.isNotEmpty()) {
                                processedChunks[chunkIndex] = nextAudio
                            }
                            nextAudio
                        }
                    }
                }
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

        if (completedChunks >= chunks.size) {
            val allProcessed = processedChunks.filterNotNull()
            if (allProcessed.size == chunks.size) {
                NeuralAudioCache.combinePcmChunks(allProcessed)?.let { combined ->
                    audioCache.put(
                        FirebaseChatbotNeuralTtsService.FEMALE_VOICE_NAME,
                        fullSpokenText,
                        combined
                    )
                }
            }
            return true
        }

        // Partial chunk failure: smoothly finish remaining sentences via local female TTS.
        val remainingText = chunks.drop(completedChunks).joinToString(" ")
        if (remainingText.isNotBlank()) {
            startLocalFemaleFallback(messageId, remainingText, languageCode)
        }
        return true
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
        NaturalPcmTrackPlayer.play(audio = audio, speechRate = 1.0f) { track ->
            activeAudioTrack = track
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
            val online = isNetworkAvailable()
            val installedInLang = voices.filter { v ->
                v.locale.language.equals(locale.language, ignoreCase = true) &&
                    (v.features == null || !v.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) &&
                    (!v.isNetworkConnectionRequired || online) &&
                    !isExplicitlyMaleVoice(v)
            }
            if (installedInLang.isEmpty()) return null
            installedInLang.maxByOrNull { scoreFemaleVoice(it, locale, online) }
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
