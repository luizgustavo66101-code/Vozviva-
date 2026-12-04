package com.example.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.math.tanh

data class DecodedPcmAudio(
    val samples: ShortArray,
    val sampleRateHz: Int,
    val channelCount: Int
)

data class ProcessedPcmAudio(
    val pcm16Bytes: ByteArray,
    val sampleRateHz: Int,
    val channelCount: Int,
    val durationMs: Long
)

/**
 * Pure-Kotlin PCM decoder and minimal mathematical speech conditioner for the AI Chatbot voice:
 * 1. Parses WAV (RIFF) headers or raw L16 PCM payloads safely, rejecting corrupt/empty buffers.
 * 2. Removes significant DC offset to prevent bias clicks.
 * 3. Applies targeted gentle smoothing strictly on high-ZCR sibilance frames to avoid metallic edges.
 * 4. Normalizes headroom safely with soft limiting and 12ms linear fade-in/fade-out envelopes.
 */
object ChatbotAudioDspProcessor {

    internal const val DEFAULT_SAMPLE_RATE_HZ = 24_000
    internal const val TARGET_PEAK = 0.88f
    internal const val DC_OFFSET_THRESHOLD = 0.002f
    internal const val FADE_DURATION_MS = 12

    fun processEncodedPayload(bytes: ByteArray, mimeType: String?): ProcessedPcmAudio? {
        val decoded = decodeAudioPayload(bytes, mimeType) ?: return null
        return processForNaturalVoice(
            samples = decoded.samples,
            sampleRateHz = decoded.sampleRateHz,
            channelCount = decoded.channelCount
        )
    }

    fun decodeAudioPayload(bytes: ByteArray, mimeType: String?): DecodedPcmAudio? {
        if (bytes.size < 2) return null

        val hasRiffPrefix = bytes.size >= 4 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()

        if (hasRiffPrefix) {
            val isCompleteHeaderSignature = bytes.size >= 44 &&
                bytes[8] == 'W'.code.toByte() &&
                bytes[9] == 'A'.code.toByte() &&
                bytes[10] == 'V'.code.toByte() &&
                bytes[11] == 'E'.code.toByte()
            return if (isCompleteHeaderSignature) decodeWavPcm16(bytes) else null
        }

        // Raw PCM L16 must have an even byte length (16-bit samples).
        if (bytes.size % 2 != 0) return null
        val sampleRate = parseSampleRateFromMimeType(mimeType) ?: DEFAULT_SAMPLE_RATE_HZ
        if (sampleRate !in 8_000..96_000) return null

        val samples = decodeLittleEndianShorts(bytes, offset = 0, byteLength = bytes.size)
        if (samples.isEmpty()) return null
        return DecodedPcmAudio(
            samples = samples,
            sampleRateHz = sampleRate,
            channelCount = 1
        )
    }

    fun processForNaturalVoice(
        samples: ShortArray,
        sampleRateHz: Int,
        channelCount: Int = 1
    ): ProcessedPcmAudio? {
        if (samples.isEmpty() || sampleRateHz !in 8_000..96_000 || channelCount !in 1..2) {
            return null
        }

        val monoSamples = if (channelCount == 2) {
            downmixStereoToMono(samples)
        } else {
            samples
        }
        if (monoSamples.isEmpty()) return null

        val floatAudio = FloatArray(monoSamples.size) { i ->
            monoSamples[i] / 32768f
        }

        removeSignificantDcOffset(floatAudio)
        applyTargetedSibilanceSmoothing(floatAudio, sampleRateHz)
        normalizeAndSoftLimit(floatAudio)
        applyFadeEnvelope(floatAudio, sampleRateHz)

        val pcmBytes = ByteArray(floatAudio.size * 2)
        val buffer = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (sample in floatAudio) {
            val quantized = (sample.coerceIn(-1f, 1f) * 32767f).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
            buffer.putShort(quantized)
        }

        val durationMs = (floatAudio.size.toLong() * 1000L) / sampleRateHz.toLong()
        return ProcessedPcmAudio(
            pcm16Bytes = pcmBytes,
            sampleRateHz = sampleRateHz,
            channelCount = 1,
            durationMs = durationMs
        )
    }

    internal fun removeSignificantDcOffset(audio: FloatArray) {
        if (audio.isEmpty()) return
        var sum = 0.0
        for (sample in audio) {
            sum += sample
        }
        val mean = (sum / audio.size).toFloat()
        if (abs(mean) > DC_OFFSET_THRESHOLD) {
            for (i in audio.indices) {
                audio[i] = (audio[i] - mean).coerceIn(-1.2f, 1.2f)
            }
        }
    }

    internal fun applyTargetedSibilanceSmoothing(audio: FloatArray, sampleRateHz: Int) {
        if (audio.size < 6) return
        val frameSize = (sampleRateHz / 100).coerceIn(64, 512) // ~10ms window
        val original = audio.copyOf()

        var start = 0
        while (start < original.size) {
            val end = (start + frameSize).coerceAtMost(original.size)
            val len = end - start
            if (len >= 4) {
                var zeroCrossings = 0
                var sumSq = 0.0
                for (i in start until end) {
                    val s = original[i]
                    sumSq += (s * s)
                    if (i > start) {
                        val prev = original[i - 1]
                        if ((prev >= 0f && s < 0f) || (prev < 0f && s >= 0f)) {
                            zeroCrossings++
                        }
                    }
                }
                val zcr = zeroCrossings.toFloat() / (len - 1).toFloat()
                val rms = sqrt(sumSq / len.toDouble()).toFloat()

                // Target only harsh sibilant energy bursts without damping vowels/consonants.
                if (zcr > 0.42f && rms > 0.03f) {
                    val loopStart = max(1, start)
                    val loopEnd = end.coerceAtMost(original.size - 1)
                    for (i in loopStart until loopEnd) {
                        audio[i] = (0.20f * original[i - 1]) +
                            (0.60f * original[i]) +
                            (0.20f * original[i + 1])
                    }
                }
            }
            start = end
        }
    }

    internal fun normalizeAndSoftLimit(audio: FloatArray) {
        if (audio.isEmpty()) return
        var peak = 0f
        for (sample in audio) {
            val a = abs(sample)
            if (a > peak) peak = a
        }

        val gain = if (peak > 0.045f) {
            (TARGET_PEAK / peak).coerceIn(0.5f, 4.5f)
        } else {
            1.0f
        }

        val softThreshold = 0.94f
        for (i in audio.indices) {
            val scaled = audio[i] * gain
            val magnitude = abs(scaled)
            audio[i] = if (magnitude <= softThreshold) {
                scaled
            } else {
                val excess = (magnitude - softThreshold) / 0.06f
                val limited = softThreshold + 0.055f * tanh(excess.toDouble()).toFloat()
                if (scaled >= 0f) limited else -limited
            }
        }
    }

    internal fun applyFadeEnvelope(audio: FloatArray, sampleRateHz: Int) {
        if (audio.isEmpty()) return
        val desiredFade = (sampleRateHz * FADE_DURATION_MS) / 1000
        val fadeSamples = desiredFade.coerceAtMost(audio.size / 4).coerceAtLeast(1)

        for (i in 0 until fadeSamples) {
            val gainIn = (i + 1).toFloat() / fadeSamples.toFloat()
            audio[i] *= gainIn

            val tailIdx = audio.size - 1 - i
            audio[tailIdx] *= gainIn
        }
    }

    private fun decodeWavPcm16(bytes: ByteArray): DecodedPcmAudio? {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var offset = 12
        var audioFormat = 1
        var channels = 1
        var sampleRate = DEFAULT_SAMPLE_RATE_HZ
        var bitsPerSample = 16
        var foundFmt = false

        while (offset + 8 <= bytes.size) {
            val chunkId = String(bytes, offset, 4, Charsets.US_ASCII)
            val chunkSize = buffer.getInt(offset + 4)
            if (chunkSize < 0) return null
            val payloadOffset = offset + 8
            if (payloadOffset + chunkSize > bytes.size) return null

            when (chunkId) {
                "fmt " -> {
                    if (chunkSize < 16) return null
                    audioFormat = buffer.getShort(payloadOffset).toInt() and 0xFFFF
                    channels = buffer.getShort(payloadOffset + 2).toInt() and 0xFFFF
                    sampleRate = buffer.getInt(payloadOffset + 4)
                    bitsPerSample = buffer.getShort(payloadOffset + 14).toInt() and 0xFFFF
                    foundFmt = true
                }
                "data" -> {
                    if (!foundFmt || audioFormat != 1 || bitsPerSample != 16 || channels !in 1..2) {
                        return null
                    }
                    if (chunkSize == 0 || chunkSize % (2 * channels) != 0) {
                        return null
                    }
                    val samples = decodeLittleEndianShorts(bytes, payloadOffset, chunkSize)
                    return DecodedPcmAudio(
                        samples = samples,
                        sampleRateHz = sampleRate,
                        channelCount = channels
                    )
                }
            }

            // WAV chunks are word-aligned (padded to even byte boundary)
            val paddedSize = chunkSize + (chunkSize and 1)
            offset = payloadOffset + paddedSize
        }

        return null
    }

    private fun decodeLittleEndianShorts(bytes: ByteArray, offset: Int, byteLength: Int): ShortArray {
        val count = byteLength / 2
        val out = ShortArray(count)
        val buffer = ByteBuffer.wrap(bytes, offset, byteLength).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until count) {
            out[i] = buffer.short
        }
        return out
    }

    private fun downmixStereoToMono(samples: ShortArray): ShortArray {
        val monoCount = samples.size / 2
        val mono = ShortArray(monoCount)
        for (i in 0 until monoCount) {
            val left = samples[i * 2].toInt()
            val right = samples[i * 2 + 1].toInt()
            mono[i] = ((left + right) / 2).toShort()
        }
        return mono
    }

    internal fun parseSampleRateFromMimeType(mimeType: String?): Int? {
        if (mimeType.isNullOrBlank()) return null
        val match = Regex("""rate\s*=\s*(\d{4,6})""", RegexOption.IGNORE_CASE).find(mimeType)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()
    }
}
