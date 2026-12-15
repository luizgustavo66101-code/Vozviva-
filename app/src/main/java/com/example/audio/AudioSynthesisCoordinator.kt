package com.example.audio

import android.content.Context
import android.media.AudioTrack
import android.util.Log
import com.example.data.ai.ChatbotNeuralTtsService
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

class AudioSynthesisCoordinator(
    private val context: Context,
    private val systemTts: TextToSpeechManager,
    val sherpaModelManager: SherpaModelManager,
    private val neuralTtsService: ChatbotNeuralTtsService = FirebaseChatbotNeuralTtsService(),
    private val isNetworkAvailable: () -> Boolean = { true },
    private val onBeforeStartNeuralAudio: () -> Boolean = { true },
    private val onNeuralAudioFinished: () -> Unit = {},
    private val audioCache: NeuralAudioCache = NeuralAudioCache()
) {

    companion object {
        private const val TAG = "AudioSynthesisCoordinator"
        private const val PREFETCH_CONCURRENCY = 2
    }

    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    private val _ttsEngine = MutableStateFlow(TtsEngine.NATURAL_NEURAL)
    val ttsEngine: StateFlow<TtsEngine> = _ttsEngine.asStateFlow()

    private val _voiceGender = MutableStateFlow(VoiceGender.FEMALE)
    val voiceGender: StateFlow<VoiceGender> = _voiceGender.asStateFlow()

    private val _isNeuralSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = combine(_isNeuralSpeaking, systemTts.isSpeaking) { neural, system ->
        neural || system
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = false
    )

    internal var neuralAudioPlaybackOverride: (
        suspend (text: String, voiceName: String, audio: ProcessedPcmAudio) -> Unit
    )? = null

    private var activeNeuralJob: Job? = null
    private var activeNeuralTrack: AudioTrack? = null

    private var speechRate: Float = 1.0f
    private var speechPitch: Float = 1.0f
    private var selectedModelId: String = "vits-piper-pt_BR-leticia"

    fun setVoiceGender(gender: VoiceGender) {
        _voiceGender.value = gender
        systemTts.setVoiceGender(gender)
        Log.i(TAG, "Voice gender preference set to: $gender")
    }

    fun getVoiceGender(): VoiceGender = _voiceGender.value

    fun setSpeechRate(rate: Float) {
        speechRate = rate.coerceIn(0.5f, 2.0f)
        systemTts.setSpeechRate(speechRate)
    }

    fun setSpeechPitch(pitch: Float) {
        speechPitch = pitch.coerceIn(0.5f, 1.5f)
        systemTts.setPitch(speechPitch)
    }

    fun getSpeechRate(): Float = speechRate
    fun getSpeechPitch(): Float = speechPitch

    fun setSelectedModelId(modelId: String) {
        selectedModelId = modelId
        Log.i(TAG, "Selected legacy voice model id: $modelId")
    }

    fun getSelectedModelId(): String = selectedModelId

    @Suppress("DEPRECATION")
    fun setTtsEngine(engine: TtsEngine) {
        val normalized = if (engine == TtsEngine.SHERPA_ONNX_VITS) {
            TtsEngine.NATURAL_NEURAL
        } else {
            engine
        }
        _ttsEngine.value = normalized
        Log.i(TAG, "TTS Engine set to: $normalized")
    }

    @Suppress("DEPRECATION")
    fun speak(
        text: String,
        languageCode: String,
        explicitGender: VoiceGender? = null,
        onNotice: ((String) -> Unit)? = null
    ) {
        if (text.isBlank()) return
        val targetGender = explicitGender ?: _voiceGender.value

        // Explicit "Padrão do Sistema" persona always uses Android's configured default system voice.
        if (_ttsEngine.value == TtsEngine.SYSTEM_DEFAULT || targetGender == VoiceGender.SYSTEM_DEFAULT) {
            stopNeuralOnly()
            systemTts.speak(text, languageCode, rate = speechRate, pitch = speechPitch, gender = targetGender)
            return
        }

        // NATURAL_NEURAL (or legacy SHERPA_ONNX_VITS): try Firebase AI Logic Studio voices (Aoede / Charon)
        // when online, with seamless fallback to the improved Android System TTS when offline/unavailable.
        val voiceName = when (targetGender) {
            VoiceGender.MALE -> FirebaseChatbotNeuralTtsService.MALE_VOICE_NAME
            VoiceGender.FEMALE -> FirebaseChatbotNeuralTtsService.FEMALE_VOICE_NAME
            VoiceGender.SYSTEM_DEFAULT -> FirebaseChatbotNeuralTtsService.FEMALE_VOICE_NAME
        }

        stop()

        activeNeuralJob = scope.launch {
            // 1. Instant replay from bounded LRU cache (works even offline).
            audioCache.get(voiceName, text)?.let { cached ->
                try {
                    _isNeuralSpeaking.value = true
                    if (!onBeforeStartNeuralAudio()) {
                        _isNeuralSpeaking.value = false
                        return@launch
                    }
                    playSingleNeuralBuffer(text, voiceName, cached)
                } catch (e: CancellationException) {
                    _isNeuralSpeaking.value = false
                    onNeuralAudioFinished()
                    throw e
                }
                return@launch
            }

            if (!isNetworkAvailable()) {
                val personaLabel = if (targetGender == VoiceGender.MALE) "Lucas" else "Helena"
                onNotice?.invoke("Sem conexão — usando voz $personaLabel do aparelho.")
                systemTts.speak(text, languageCode, rate = speechRate, pitch = speechPitch, gender = targetGender)
                return@launch
            }

            try {
                _isNeuralSpeaking.value = true
                val chunks = SpeechChunkPlanner.planChunks(text)
                val firstChunk = if (chunks.isNotEmpty()) {
                    synthesizeAndProcessChunk(chunks.first(), voiceName)
                } else {
                    null
                }

                if (firstChunk == null) {
                    Log.w(
                        TAG,
                        "Natural neural TTS unavailable for $voiceName; falling back to system TTS"
                    )
                    _isNeuralSpeaking.value = false
                    onNotice?.invoke("Voz natural indisponível agora — usando voz do aparelho.")
                    systemTts.speak(text, languageCode, rate = speechRate, pitch = speechPitch, gender = targetGender)
                    return@launch
                }

                if (!onBeforeStartNeuralAudio()) {
                    _isNeuralSpeaking.value = false
                    return@launch
                }

                if (chunks.size == 1) {
                    audioCache.put(voiceName, text, firstChunk)
                    playSingleNeuralBuffer(text, voiceName, firstChunk)
                    return@launch
                }

                val processedChunks = arrayOfNulls<ProcessedPcmAudio>(chunks.size)
                processedChunks[0] = firstChunk
                val completedChunks: Int

                try {
                    completedChunks = coroutineScope {
                        val semaphore = Semaphore(PREFETCH_CONCURRENCY)
                        val prefetchJobs: List<Deferred<ProcessedPcmAudio?>> = (1 until chunks.size).map { idx ->
                            async(Dispatchers.IO) {
                                semaphore.withPermit {
                                    synthesizeAndProcessChunk(chunks[idx], voiceName)
                                }
                            }
                        }

                        val override = neuralAudioPlaybackOverride
                        if (override != null) {
                            override(chunks.first(), voiceName, firstChunk)
                            var count = 1
                            for (idx in 1 until chunks.size) {
                                val nextAudio = prefetchJobs[idx - 1].await()
                                if (nextAudio == null || nextAudio.pcm16Bytes.isEmpty()) {
                                    break
                                }
                                processedChunks[idx] = nextAudio
                                override(chunks[idx], voiceName, nextAudio)
                                count++
                            }
                            count
                        } else {
                            withContext(Dispatchers.IO) {
                                NaturalPcmTrackPlayer.playChunkStream(
                                    initialChunk = firstChunk,
                                    totalChunks = chunks.size,
                                    speechRate = speechRate,
                                    onTrackLifecycle = { track -> activeNeuralTrack = track }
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
                    _isNeuralSpeaking.value = false
                    onNeuralAudioFinished()
                }

                if (completedChunks >= chunks.size) {
                    val allProcessed = processedChunks.filterNotNull()
                    if (allProcessed.size == chunks.size) {
                        NeuralAudioCache.combinePcmChunks(allProcessed)?.let { combined ->
                            audioCache.put(voiceName, text, combined)
                        }
                    }
                } else {
                    val remainingText = chunks.drop(completedChunks).joinToString(" ")
                    if (remainingText.isNotBlank()) {
                        onNotice?.invoke("Voz natural indisponível agora — usando voz do aparelho.")
                        systemTts.speak(
                            remainingText,
                            languageCode,
                            rate = speechRate,
                            pitch = speechPitch,
                            gender = targetGender
                        )
                    }
                }
            } catch (e: CancellationException) {
                if (_isNeuralSpeaking.value) {
                    _isNeuralSpeaking.value = false
                    onNeuralAudioFinished()
                }
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Natural neural playback failed; falling back to system TTS", t)
                if (_isNeuralSpeaking.value) {
                    _isNeuralSpeaking.value = false
                    onNeuralAudioFinished()
                }
                onNotice?.invoke("Voz natural indisponível agora — usando voz do aparelho.")
                systemTts.speak(text, languageCode, rate = speechRate, pitch = speechPitch, gender = targetGender)
            }
        }
    }

    private suspend fun synthesizeAndProcessChunk(
        chunkText: String,
        voiceName: String
    ): ProcessedPcmAudio? {
        audioCache.get(voiceName, chunkText)?.let { return it }
        val result = neuralTtsService.synthesizeSpeech(chunkText, voiceName)
        val synthesized = result.getOrNull() ?: return null
        val processed = withContext(Dispatchers.Default) {
            ChatbotAudioDspProcessor.processEncodedPayload(
                bytes = synthesized.rawBytes,
                mimeType = synthesized.mimeType
            )
        }
        if (processed != null && processed.pcm16Bytes.isNotEmpty()) {
            audioCache.put(voiceName, chunkText, processed)
            return processed
        }
        return null
    }

    private suspend fun playSingleNeuralBuffer(
        text: String,
        voiceName: String,
        audio: ProcessedPcmAudio
    ) {
        val override = neuralAudioPlaybackOverride
        if (override != null) {
            try {
                override(text, voiceName, audio)
            } finally {
                _isNeuralSpeaking.value = false
                onNeuralAudioFinished()
            }
            return
        }

        try {
            withContext(Dispatchers.IO) {
                NaturalPcmTrackPlayer.play(
                    audio = audio,
                    speechRate = speechRate
                ) { track ->
                    activeNeuralTrack = track
                }
            }
        } finally {
            _isNeuralSpeaking.value = false
            onNeuralAudioFinished()
        }
    }

    fun previewPersona(gender: VoiceGender) {
        val sampleText = when (gender) {
            VoiceGender.FEMALE ->
                "Olá! Eu sou a Helena, sua voz feminina. Meu tom é suave, natural e expressivo para ler suas traduções."
            VoiceGender.MALE ->
                "Olá! Eu sou o Lucas, sua voz masculina. Meu tom é firme, claro e natural para traduzir em tempo real."
            VoiceGender.SYSTEM_DEFAULT ->
                "Esta é a voz padrão configurada no seu smartphone Android."
        }
        speak(sampleText, "pt-BR", explicitGender = gender)
    }

    fun previewVoice(model: SherpaVoiceModel) {
        Log.i(TAG, "Playing sample preview for ${model.name} (${model.speaker})")
        speak(model.previewSampleText, model.languageCode, explicitGender = model.gender)
    }

    private fun stopNeuralOnly() {
        activeNeuralJob?.cancel()
        activeNeuralJob = null
        activeNeuralTrack?.let { track ->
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
        activeNeuralTrack = null
        if (_isNeuralSpeaking.value) {
            _isNeuralSpeaking.value = false
            onNeuralAudioFinished()
        }
    }

    fun stop() {
        stopNeuralOnly()
        systemTts.stop()
    }

    fun shutdown() {
        stop()
        scope.cancel()
        systemTts.shutdown()
    }
}
