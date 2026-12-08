package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runInterruptible

/**
 * Shared click-free PCM16 AudioTrack playback helper used by neural studio voice players.
 * Supports single-buffer playback and continuous multi-chunk streaming over one AudioTrack
 * without teardown gaps, appending 40ms trailing silence before draining playbackHeadPosition.
 */
internal object NaturalPcmTrackPlayer {

    private const val WRITE_CHUNK_BYTES = 4096
    private const val TRAILING_SILENCE_MS = 40L
    private const val DRAIN_POLL_MS = 20L

    suspend fun play(
        audio: ProcessedPcmAudio,
        speechRate: Float = 1.0f,
        onTrackLifecycle: (AudioTrack?) -> Unit
    ) {
        playChunkStream(
            initialChunk = audio,
            totalChunks = 1,
            speechRate = speechRate,
            onTrackLifecycle = onTrackLifecycle,
            fetchChunk = { null }
        )
    }

    /**
     * Streams [totalChunks] chunks seamlessly over a single [AudioTrack] starting immediately with
     * [initialChunk] (index 0). Returns the number of chunks successfully played (equal to
     * [totalChunks] if all succeeded, or the failing chunk index so callers can handle partial fallback).
     */
    suspend fun playChunkStream(
        initialChunk: ProcessedPcmAudio,
        totalChunks: Int,
        speechRate: Float = 1.0f,
        onTrackLifecycle: (AudioTrack?) -> Unit,
        fetchChunk: suspend (Int) -> ProcessedPcmAudio?
    ): Int {
        val effectiveRate = speechRate.coerceIn(0.5f, 2.0f)
        var activeSampleRate = initialChunk.sampleRateHz
        var bufferSize = computeBufferSize(activeSampleRate)
        var track = buildAndStartTrack(activeSampleRate, bufferSize, effectiveRate)
        var totalWrittenFrames = 0

        onTrackLifecycle(track)
        try {
            totalWrittenFrames += writePcmBytes(track, initialChunk.pcm16Bytes)

            var completedChunks = 1
            for (index in 1 until totalChunks) {
                if (!currentCoroutineContext().isActive) {
                    return completedChunks
                }
                val nextChunk = fetchChunk(index)
                if (nextChunk == null || nextChunk.pcm16Bytes.isEmpty()) {
                    drainAndReleaseTrack(track, activeSampleRate, bufferSize, totalWrittenFrames, effectiveRate)
                    onTrackLifecycle(null)
                    return completedChunks
                }

                if (nextChunk.sampleRateHz != activeSampleRate) {
                    drainAndReleaseTrack(track, activeSampleRate, bufferSize, totalWrittenFrames, effectiveRate)
                    activeSampleRate = nextChunk.sampleRateHz
                    bufferSize = computeBufferSize(activeSampleRate)
                    track = buildAndStartTrack(activeSampleRate, bufferSize, effectiveRate)
                    totalWrittenFrames = 0
                    onTrackLifecycle(track)
                }

                totalWrittenFrames += writePcmBytes(track, nextChunk.pcm16Bytes)
                completedChunks++
            }

            drainAndReleaseTrack(track, activeSampleRate, bufferSize, totalWrittenFrames, effectiveRate)
            onTrackLifecycle(null)
            return completedChunks
        } finally {
            onTrackLifecycle(null)
            safeReleaseTrack(track)
        }
    }

    private fun computeBufferSize(sampleRateHz: Int): Int {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            throw IllegalStateException("AudioTrack.getMinBufferSize failed ($minBuf)")
        }
        return (minBuf * 2).coerceAtLeast(8192)
    }

    private fun buildAndStartTrack(
        sampleRateHz: Int,
        bufferSize: Int,
        effectiveRate: Float
    ): AudioTrack {
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRateHz)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build()
            )
            .setBufferSizeInBytes(bufferSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            throw IllegalStateException("AudioTrack failed to initialize")
        }

        if (effectiveRate != 1.0f) {
            try {
                track.playbackParams = PlaybackParams().setSpeed(effectiveRate)
            } catch (_: Throwable) {
                // Keep default playback rate cleanly if hardware/driver rejects PlaybackParams.
            }
        }

        track.play()
        return track
    }

    private suspend fun writePcmBytes(track: AudioTrack, audioBytes: ByteArray): Int {
        var offset = 0
        while (offset < audioBytes.size) {
            val chunkLen = (audioBytes.size - offset).coerceAtMost(WRITE_CHUNK_BYTES)
            val written = runInterruptible(Dispatchers.IO) {
                track.write(audioBytes, offset, chunkLen)
            }
            if (written < 0) {
                throw IllegalStateException("AudioTrack write failed ($written)")
            }
            offset += written
        }
        return offset / 2
    }

    private suspend fun drainAndReleaseTrack(
        track: AudioTrack,
        sampleRateHz: Int,
        bufferSize: Int,
        writtenFrames: Int,
        effectiveRate: Float
    ) {
        val trailingSilenceSamples = ((sampleRateHz * TRAILING_SILENCE_MS) / 1000L)
            .toInt()
            .coerceAtLeast(1)
        val trailingSilence = ByteArray(trailingSilenceSamples * 2)
        var silenceOffset = 0
        while (silenceOffset < trailingSilence.size) {
            val chunkLen = (trailingSilence.size - silenceOffset).coerceAtMost(WRITE_CHUNK_BYTES)
            val written = runInterruptible(Dispatchers.IO) {
                track.write(trailingSilence, silenceOffset, chunkLen)
            }
            if (written <= 0) break
            silenceOffset += written
        }

        val totalFrames = writtenFrames + (silenceOffset / 2)
        val maxDrainMs = (((bufferSize.toLong() * 1000L) / (sampleRateHz * 2L)) / effectiveRate)
            .toLong()
            .coerceIn(140L, 700L) + 120L
        val drainStartMs = System.currentTimeMillis()
        while (currentCoroutineContext().isActive) {
            val playedFrames = try {
                track.playbackHeadPosition
            } catch (_: Throwable) {
                totalFrames
            }
            if (playedFrames >= totalFrames) break
            if (System.currentTimeMillis() - drainStartMs >= maxDrainMs) break
            delay(DRAIN_POLL_MS)
        }

        safeReleaseTrack(track)
    }

    private fun safeReleaseTrack(track: AudioTrack) {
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
