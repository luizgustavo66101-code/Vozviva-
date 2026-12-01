package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class LiveAudioTrackPlayer {

    companion object {
        private const val TAG = "LiveAudioTrackPlayer"
        const val SAMPLE_RATE = 24000 // Gemini Live outputs 24kHz PCM
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_OUT_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        private const val IDLE_DRAIN_TIMEOUT_MS = 80L
        private const val PLAYBACK_POLL_WAIT_MS = 250L
    }

    private var audioTrack: AudioTrack? = null
    private val playbackBufferCache = CircularAudioBufferManager(
        name = "PlaybackCache",
        maxChunks = 80,
        maxCapacityBytes = 256 * 1024,
        bottleneckDrainLatencyMs = 350L,
        bottleneckStallWindowMs = 600L
    )
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var playbackJob: Job? = null

    var onBeforePlayback: (() -> Boolean)? = null
    var onPlaybackIdle: (() -> Unit)? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    init {
        startPlaybackLoop()
    }

    private fun ensureAudioTrack(): AudioTrack? {
        audioTrack?.let { return it }
        return try {
            val minBufferSize = AudioTrack.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
            if (minBufferSize <= 0) {
                Log.w(TAG, "AudioTrack.getMinBufferSize unavailable ($minBufferSize)")
                return null
            }
            val bufferSize = (minBufferSize * 4).coerceAtLeast(8192)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(CHANNEL_CONFIG)
                        .setEncoding(AUDIO_FORMAT)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            if (track.state != AudioTrack.STATE_INITIALIZED) {
                Log.w(TAG, "AudioTrack did not enter STATE_INITIALIZED")
                track.release()
                return null
            }

            track.play()
            audioTrack = track
            track
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize AudioTrack safely: ${t.message}", t)
            null
        }
    }

    private fun writeChunkSafely(chunk: ByteArray) {
        try {
            val track = ensureAudioTrack()
            if (track != null) {
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    track.play()
                }
                track.write(chunk, 0, chunk.size)
            }
        } catch (t: Throwable) {
            Log.e(TAG, "AudioTrack write error: ${t.message}")
        }
    }

    private fun startPlaybackLoop() {
        playbackJob = scope.launch {
            while (isActive) {
                val firstChunk = try {
                    runInterruptible(Dispatchers.IO) {
                        playbackBufferCache.pollBlocking(PLAYBACK_POLL_WAIT_MS)
                    }
                } catch (_: InterruptedException) {
                    break
                } ?: continue

                if (firstChunk.isNotEmpty()) {
                    val focusGranted = onBeforePlayback?.invoke() ?: true
                    if (!focusGranted) {
                        playbackBufferCache.clearBufferedOnly()
                        _isSpeaking.value = false
                        continue
                    }

                    _isSpeaking.value = true
                    val firstStart = SystemClock.elapsedRealtime()
                    writeChunkSafely(firstChunk)
                    playbackBufferCache.recordConsumerDrain(SystemClock.elapsedRealtime() - firstStart)

                    while (isActive) {
                        val nextChunk = try {
                            runInterruptible(Dispatchers.IO) {
                                playbackBufferCache.pollBlocking(IDLE_DRAIN_TIMEOUT_MS)
                            }
                        } catch (_: InterruptedException) {
                            break
                        } ?: break

                        if (nextChunk.isNotEmpty()) {
                            val chunkStart = SystemClock.elapsedRealtime()
                            writeChunkSafely(nextChunk)
                            playbackBufferCache.recordConsumerDrain(SystemClock.elapsedRealtime() - chunkStart)
                        }
                    }

                    if (_isSpeaking.value) {
                        _isSpeaking.value = false
                        onPlaybackIdle?.invoke()
                    }
                }
            }
        }
    }

    fun enqueueAudioChunk(pcmChunk: ByteArray) {
        if (pcmChunk.isNotEmpty() && scope.isActive) {
            playbackBufferCache.enqueue(pcmChunk)
        }
    }

    fun stop() {
        playbackBufferCache.clearBufferedOnly()
        try {
            audioTrack?.pause()
            audioTrack?.flush()
        } catch (t: Throwable) {
            Log.e(TAG, "Error stopping audioTrack: ${t.message}")
        }
        if (_isSpeaking.value) {
            _isSpeaking.value = false
        }
        onPlaybackIdle?.invoke()
    }

    fun release() {
        playbackJob?.cancel()
        playbackJob = null
        scope.cancel()
        playbackBufferCache.reset()
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (t: Throwable) {
            Log.e(TAG, "Error releasing audioTrack: ${t.message}")
        } finally {
            audioTrack = null
        }
        _isSpeaking.value = false
        onPlaybackIdle?.invoke()
        onBeforePlayback = null
        onPlaybackIdle = null
    }
}
