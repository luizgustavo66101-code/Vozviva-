package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.log10
import kotlin.math.sqrt

data class RecorderBufferSnapshot(
    val isRecording: Boolean = false,
    val bufferCount: Long = 0L,
    val lastReadBytes: Int = 0,
    val lastRmsAmplitude: Float = 0f,
    val lastBufferTimestampMs: Long = 0L,
    val lastActivitySource: String = "IDLE",
    val bufferedChunks: Int = 0,
    val discardedChunks: Long = 0L,
    val isBottleneckActive: Boolean = false,
    val healthLevel: AudioBufferHealthLevel = AudioBufferHealthLevel.HEALTHY,
    val healthScore: Int = 100,
    val activeSampleRateHz: Int = LiveAudioRecorder.SAMPLE_RATE
)

class LiveAudioRecorder {

    companion object {
        private const val TAG = "LiveAudioRecorder"
        const val SAMPLE_RATE = 16000
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        private const val CHUNK_SIZE_BYTES = 3200 // 100ms at 16kHz 16-bit mono
        private const val SILENCE_THRESHOLD = 0.012f
        private const val SILENCE_DURATION_THRESHOLD_MS = 3500L
        private const val MAX_CONSECUTIVE_ZERO_READS = 50
    }

    @Volatile
    private var activeAudioRecord: AudioRecord? = null
    private var recordJob: Job? = null
    private var dispatchJob: Job? = null
    private val stateLock = Any()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    val audioBufferCache = CircularAudioBufferManager(
        name = "MicCaptureCache",
        maxChunks = 40,
        maxCapacityBytes = 128_000,
        bottleneckDrainLatencyMs = 250L,
        bottleneckStallWindowMs = 450L
    )
    val cacheStats: StateFlow<CircularAudioBufferStats> = audioBufferCache.stats

    val healthMonitor = AdaptiveSampleRateHealthMonitor(
        name = "MicCaptureHealth",
        baseSampleRateHz = SAMPLE_RATE
    )
    val healthState: StateFlow<AudioBufferHealthState> = healthMonitor.state

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _decibels = MutableStateFlow(0)
    val decibels: StateFlow<Int> = _decibels.asStateFlow()

    private val _isSilentInput = MutableStateFlow(false)
    val isSilentInput: StateFlow<Boolean> = _isSilentInput.asStateFlow()

    private val _bufferSnapshot = MutableStateFlow(RecorderBufferSnapshot())
    val bufferSnapshot: StateFlow<RecorderBufferSnapshot> = _bufferSnapshot.asStateFlow()

    private var silenceStartTime = 0L

    var onAudioChunk: ((ByteArray) -> Unit)? = null
    var onSampledAudioChunk: ((pcmBytes: ByteArray, sampleRateHz: Int) -> Unit)? = null
    var onErrorOccurred: ((String) -> Unit)? = null

    fun reportDownstreamQueuePressure(queuedBytes: Long) {
        if (!_isRecording.value) return
        val updatedHealth = healthMonitor.evaluate(audioBufferCache.stats.value, externalQueueBytes = queuedBytes)
        _bufferSnapshot.update { prev ->
            prev.copy(
                healthLevel = updatedHealth.healthLevel,
                healthScore = updatedHealth.healthScore,
                activeSampleRateHz = updatedHealth.activeSampleRateHz
            )
        }
    }

    fun reportDownstreamBottleneck(detail: String, queuedBytes: Long = 128L * 1024L) {
        if (!_isRecording.value) return
        audioBufferCache.reportExternalBottleneck(detail)
        val cacheSnap = audioBufferCache.stats.value
        val updatedHealth = healthMonitor.evaluate(cacheSnap, externalQueueBytes = queuedBytes)
        _bufferSnapshot.update { prev ->
            prev.copy(
                bufferedChunks = cacheSnap.bufferedChunks,
                discardedChunks = cacheSnap.discardedChunks,
                isBottleneckActive = cacheSnap.isBottleneckActive,
                healthLevel = updatedHealth.healthLevel,
                healthScore = updatedHealth.healthScore,
                activeSampleRateHz = updatedHealth.activeSampleRateHz
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun startStreaming() {
        val minBufferSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
        if (minBufferSize <= 0) {
            Log.e(TAG, "AudioRecord.getMinBufferSize returned invalid size: $minBufferSize")
            _isRecording.value = false
            onErrorOccurred?.invoke("Configuração de microfone incompatível com este dispositivo.")
            return
        }
        val bufferSize = (minBufferSize * 2).coerceAtLeast(CHUNK_SIZE_BYTES * 2)

        synchronized(stateLock) {
            if (_isRecording.value) return

            val previousRecordJob = recordJob
            val previousDispatchJob = dispatchJob
            audioBufferCache.reset()
            healthMonitor.reset()
            _isRecording.value = true
            _isSilentInput.value = false
            silenceStartTime = System.currentTimeMillis()
            _bufferSnapshot.value = RecorderBufferSnapshot(
                isRecording = true,
                bufferCount = 0L,
                lastReadBytes = 0,
                lastRmsAmplitude = 0f,
                lastBufferTimestampMs = SystemClock.elapsedRealtime(),
                lastActivitySource = "AudioRecord.starting",
                bufferedChunks = 0,
                discardedChunks = 0L,
                isBottleneckActive = false,
                healthLevel = AudioBufferHealthLevel.HEALTHY,
                healthScore = 100,
                activeSampleRateHz = SAMPLE_RATE
            )

            dispatchJob = scope.launch {
                previousDispatchJob?.cancelAndJoin()
                while (isActive && _isRecording.value) {
                    val nextFrame = try {
                        runInterruptible(Dispatchers.IO) {
                            audioBufferCache.pollBlocking(100L)
                        }
                    } catch (_: InterruptedException) {
                        break
                    }
                    if (nextFrame == null) {
                        val idleHealth = healthMonitor.evaluate(audioBufferCache.stats.value)
                        _bufferSnapshot.update { prev ->
                            prev.copy(
                                healthLevel = idleHealth.healthLevel,
                                healthScore = idleHealth.healthScore,
                                activeSampleRateHz = idleHealth.activeSampleRateHz
                            )
                        }
                        continue
                    }

                    val (chunkSampleRateHz, pcmPayload) = PcmSampleRateFrameCodec.decode(nextFrame, SAMPLE_RATE)
                    val startedAt = SystemClock.elapsedRealtime()
                    try {
                        val sampledHandler = onSampledAudioChunk
                        if (sampledHandler != null) {
                            sampledHandler.invoke(pcmPayload, chunkSampleRateHz)
                        } else {
                            onAudioChunk?.invoke(pcmPayload)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        Log.w(TAG, "Downstream onAudioChunk error: ${t.message}")
                    } finally {
                        val drainDuration = SystemClock.elapsedRealtime() - startedAt
                        audioBufferCache.recordConsumerDrain(drainDuration)
                        val drainHealth = healthMonitor.evaluate(audioBufferCache.stats.value)
                        val cacheSnap = audioBufferCache.stats.value
                        _bufferSnapshot.update { prev ->
                            prev.copy(
                                bufferedChunks = cacheSnap.bufferedChunks,
                                discardedChunks = cacheSnap.discardedChunks,
                                isBottleneckActive = cacheSnap.isBottleneckActive,
                                healthLevel = drainHealth.healthLevel,
                                healthScore = drainHealth.healthScore,
                                activeSampleRateHz = drainHealth.activeSampleRateHz
                            )
                        }
                    }
                }
            }

            recordJob = scope.launch {
                previousRecordJob?.cancelAndJoin()
                if (!isActive || !_isRecording.value) return@launch

                var localRecord: AudioRecord? = null
                var failureMessage: String? = null
                try {
                    localRecord = AudioRecord(
                        MediaRecorder.AudioSource.MIC,
                        SAMPLE_RATE,
                        CHANNEL_CONFIG,
                        AUDIO_FORMAT,
                        bufferSize
                    )

                    if (localRecord.state != AudioRecord.STATE_INITIALIZED) {
                        Log.e(TAG, "AudioRecord not initialized (state=${localRecord.state})")
                        failureMessage = "Não foi possível inicializar o microfone."
                        return@launch
                    }

                    synchronized(stateLock) {
                        if (!_isRecording.value) {
                            return@launch
                        }
                        activeAudioRecord = localRecord
                    }

                    localRecord.startRecording()
                    if (localRecord.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                        Log.e(TAG, "AudioRecord failed to enter RECORDSTATE_RECORDING (state=${localRecord.recordingState})")
                        failureMessage = "Não foi possível iniciar a captura do microfone."
                        return@launch
                    }
                    _bufferSnapshot.update {
                        it.copy(
                            isRecording = true,
                            lastBufferTimestampMs = SystemClock.elapsedRealtime(),
                            lastActivitySource = "AudioRecord.startRecording"
                        )
                    }

                    val buffer = ByteArray(CHUNK_SIZE_BYTES)
                    val shortBuffer = ShortArray(CHUNK_SIZE_BYTES / 2)
                    var consecutiveZeroReads = 0

                    while (isActive && _isRecording.value) {
                        val readBytes = localRecord.read(buffer, 0, buffer.size)
                        if (readBytes < 0) {
                            Log.e(TAG, "AudioRecord.read failed with error code: $readBytes")
                            failureMessage = "A captura de áudio foi interrompida pelo sistema ($readBytes)."
                            break
                        } else if (readBytes == 0) {
                            consecutiveZeroReads++
                            if (consecutiveZeroReads >= MAX_CONSECUTIVE_ZERO_READS) {
                                Log.e(TAG, "AudioRecord stalled with $consecutiveZeroReads consecutive zero-byte reads")
                                failureMessage = "O microfone parou de responder."
                                break
                            }
                            delay(10)
                        } else {
                            consecutiveZeroReads = 0
                            var currentRms = 0f
                            val sampleCount = readBytes / 2
                            if (sampleCount > 0) {
                                ByteBuffer.wrap(buffer, 0, sampleCount * 2)
                                    .order(ByteOrder.LITTLE_ENDIAN)
                                    .asShortBuffer()
                                    .get(shortBuffer, 0, sampleCount)
                                var sumSquare = 0.0
                                for (i in 0 until sampleCount) {
                                    val sample = shortBuffer[i].toDouble()
                                    sumSquare += sample * sample
                                }
                                val rms = (sqrt(sumSquare / sampleCount) / 32768.0).toFloat().coerceIn(0f, 1f)
                                currentRms = rms
                                _amplitude.value = rms

                                // Calculate visual decibels (0 to 80 dB)
                                val db = ((20 * log10(rms.coerceAtLeast(0.0001f))) + 80).toInt().coerceIn(0, 80)
                                _decibels.value = db

                                val now = System.currentTimeMillis()
                                if (rms < SILENCE_THRESHOLD) {
                                    if (now - silenceStartTime >= SILENCE_DURATION_THRESHOLD_MS) {
                                        _isSilentInput.value = true
                                    }
                                } else {
                                    silenceStartTime = now
                                    _isSilentInput.value = false
                                }
                            }

                            // Evaluate real-time buffer health and dynamically adapt sample rate (16kHz / 12kHz / 8kHz)
                            val preHealth = healthMonitor.evaluate(audioBufferCache.stats.value)
                            val rawChunk = buffer.copyOf(readBytes)
                            val resampledChunk = PcmResampler.resamplePcm16Mono(
                                pcmBytes = rawChunk,
                                sourceRateHz = SAMPLE_RATE,
                                targetRateHz = preHealth.activeSampleRateHz
                            )
                            val encodedFrame = PcmSampleRateFrameCodec.encode(
                                sampleRateHz = preHealth.activeSampleRateHz,
                                pcmBytes = resampledChunk
                            )

                            // Push non-blocking into circular ring cache; oldest chunks are auto-evicted on bottleneck
                            audioBufferCache.enqueue(encodedFrame)
                            val cacheSnapshot = audioBufferCache.stats.value
                            val postHealth = healthMonitor.evaluate(cacheSnapshot)

                            _bufferSnapshot.update { prev ->
                                prev.copy(
                                    isRecording = true,
                                    bufferCount = prev.bufferCount + 1L,
                                    lastReadBytes = resampledChunk.size,
                                    lastRmsAmplitude = currentRms,
                                    lastBufferTimestampMs = SystemClock.elapsedRealtime(),
                                    lastActivitySource = "AudioRecord.read(${postHealth.activeSampleRateHz}Hz)",
                                    bufferedChunks = cacheSnapshot.bufferedChunks,
                                    discardedChunks = cacheSnapshot.discardedChunks,
                                    isBottleneckActive = cacheSnapshot.isBottleneckActive,
                                    healthLevel = postHealth.healthLevel,
                                    healthScore = postHealth.healthScore,
                                    activeSampleRateHz = postHealth.activeSampleRateHz
                                )
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Error in live audio recorder loop: ${e.message}", e)
                    if (_isRecording.value) {
                        failureMessage = "Erro na captura do microfone: ${e.localizedMessage ?: "Falha de áudio"}"
                    }
                } finally {
                    synchronized(stateLock) {
                        if (activeAudioRecord === localRecord) {
                            activeAudioRecord = null
                        }
                    }
                    try {
                        if (localRecord?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                            localRecord.stop()
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Error stopping localRecord: ${e.message}")
                    }
                    try {
                        localRecord?.release()
                    } catch (e: Exception) {
                        Log.w(TAG, "Error releasing localRecord: ${e.message}")
                    }

                    val currentJob = coroutineContext[Job]
                    if (failureMessage != null) {
                        val dispatchToCancel: Job?
                        val shouldNotify = synchronized(stateLock) {
                            val wasRecording = _isRecording.value
                            _isRecording.value = false
                            _amplitude.value = 0f
                            _decibels.value = 0
                            _isSilentInput.value = false
                            dispatchToCancel = if (recordJob === currentJob) dispatchJob else null
                            val cacheSnap = audioBufferCache.stats.value
                            _bufferSnapshot.update {
                                it.copy(
                                    isRecording = false,
                                    lastRmsAmplitude = 0f,
                                    lastActivitySource = "ERROR",
                                    bufferedChunks = 0,
                                    discardedChunks = cacheSnap.discardedChunks,
                                    isBottleneckActive = false
                                )
                            }
                            wasRecording
                        }
                        audioBufferCache.clearBufferedOnly()
                        healthMonitor.reset()
                        dispatchToCancel?.cancel()
                        if (shouldNotify) {
                            onErrorOccurred?.invoke(failureMessage!!)
                        }
                    } else {
                        val dispatchToCancel: Job? = synchronized(stateLock) {
                            if (recordJob === currentJob && _isRecording.value) {
                                _isRecording.value = false
                                _amplitude.value = 0f
                                _decibels.value = 0
                                _isSilentInput.value = false
                                val cacheSnap = audioBufferCache.stats.value
                                _bufferSnapshot.update {
                                    it.copy(
                                        isRecording = false,
                                        lastRmsAmplitude = 0f,
                                        lastActivitySource = "IDLE",
                                        bufferedChunks = 0,
                                        discardedChunks = cacheSnap.discardedChunks,
                                        isBottleneckActive = false,
                                        healthLevel = AudioBufferHealthLevel.HEALTHY,
                                        healthScore = 100,
                                        activeSampleRateHz = SAMPLE_RATE
                                    )
                                }
                                dispatchJob
                            } else {
                                null
                            }
                        }
                        if (dispatchToCancel != null) {
                            audioBufferCache.clearBufferedOnly()
                            healthMonitor.reset()
                            dispatchToCancel.cancel()
                        }
                    }
                }
            }
        }
    }

    fun stopStreaming() {
        val jobToCancel: Job?
        val dispatchToCancel: Job?
        val recordToStop: AudioRecord?
        synchronized(stateLock) {
            _isRecording.value = false
            _amplitude.value = 0f
            _decibels.value = 0
            _isSilentInput.value = false
            val cacheSnap = audioBufferCache.stats.value
            _bufferSnapshot.update {
                it.copy(
                    isRecording = false,
                    lastRmsAmplitude = 0f,
                    lastActivitySource = "IDLE",
                    bufferedChunks = 0,
                    discardedChunks = cacheSnap.discardedChunks,
                    isBottleneckActive = false,
                    healthLevel = AudioBufferHealthLevel.HEALTHY,
                    healthScore = 100,
                    activeSampleRateHz = SAMPLE_RATE
                )
            }
            // Keep job references intact so a rapid follow-up startStreaming() still cancelAndJoin()s
            // the previous AudioRecord.stop()/release() before opening a new AudioRecord.
            jobToCancel = recordJob
            dispatchToCancel = dispatchJob
            recordToStop = activeAudioRecord
        }

        audioBufferCache.clearBufferedOnly()
        healthMonitor.reset()
        try {
            if (recordToStop?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                recordToStop.stop()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping audioRecord: ${e.message}")
        }
        jobToCancel?.cancel()
        dispatchToCancel?.cancel()
    }

    fun release() {
        stopStreaming()
        synchronized(stateLock) {
            recordJob = null
            dispatchJob = null
        }
        onAudioChunk = null
        onSampledAudioChunk = null
        onErrorOccurred = null
        scope.cancel()
    }
}
