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
 * Appends 40ms of trailing digital silence and drains via playbackHeadPosition so the
 * final syllable is never clipped by hardware buffer release.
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

        val effectiveRate = speechRate.coerceIn(0.5f, 2.0f)
        if (effectiveRate != 1.0f) {
            try {
                track.playbackParams = PlaybackParams().setSpeed(effectiveRate)
            } catch (_: Throwable) {
                // Keep default playback rate cleanly if hardware/driver rejects PlaybackParams.
            }
        }

        onTrackLifecycle(track)
        try {
            track.play()

            val audioBytes = audio.pcm16Bytes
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

            val trailingSilenceSamples = ((audio.sampleRateHz * TRAILING_SILENCE_MS) / 1000L)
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

            val totalFrames = (audioBytes.size + silenceOffset) / 2
            val maxDrainMs = (((bufferSize.toLong() * 1000L) / (audio.sampleRateHz * 2L)) / effectiveRate)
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
        } finally {
            onTrackLifecycle(null)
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
}
