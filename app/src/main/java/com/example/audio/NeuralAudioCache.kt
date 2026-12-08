package com.example.audio

import java.util.Locale

/**
 * Bounded in-memory LRU cache for processed neural PCM16 audio payloads.
 * Enables instant replay when the user listens again to the same message,
 * translation, dictionary phrase, or voice preview without re-querying cloud TTS.
 */
class NeuralAudioCache(
    maxSizeBytes: Int = DEFAULT_MAX_SIZE_BYTES
) {

    companion object {
        internal const val DEFAULT_MAX_SIZE_BYTES = 12 * 1024 * 1024 // ~4 minutes of 24kHz mono PCM16
        private val MULTI_SPACE_REGEX = Regex("""\s+""")

        internal fun buildCacheKey(voiceName: String, text: String): String {
            val normalizedVoice = voiceName.trim().lowercase(Locale.ROOT)
            val normalizedText = text.trim().replace(MULTI_SPACE_REGEX, " ")
            return "$normalizedVoice|$normalizedText"
        }

        internal fun combinePcmChunks(chunks: List<ProcessedPcmAudio>): ProcessedPcmAudio? {
            if (chunks.isEmpty()) return null
            if (chunks.size == 1) return chunks.first()
            val sampleRate = chunks.first().sampleRateHz
            val channels = chunks.first().channelCount
            if (chunks.any { it.sampleRateHz != sampleRate || it.channelCount != channels }) {
                return null
            }
            var totalBytesLong = 0L
            var totalDurationMs = 0L
            for (chunk in chunks) {
                totalBytesLong += chunk.pcm16Bytes.size
                totalDurationMs += chunk.durationMs
            }
            if (totalBytesLong <= 0L || totalBytesLong > DEFAULT_MAX_SIZE_BYTES / 2) {
                return null
            }
            val combined = ByteArray(totalBytesLong.toInt())
            var offset = 0
            for (chunk in chunks) {
                System.arraycopy(chunk.pcm16Bytes, 0, combined, offset, chunk.pcm16Bytes.size)
                offset += chunk.pcm16Bytes.size
            }
            return ProcessedPcmAudio(
                pcm16Bytes = combined,
                sampleRateHz = sampleRate,
                channelCount = channels,
                durationMs = totalDurationMs
            )
        }
    }

    private val capacityBytes = maxSizeBytes.coerceAtLeast(1024)
    private val lock = Any()
    private val entries = LinkedHashMap<String, ProcessedPcmAudio>(16, 0.75f, true)
    private var currentBytes = 0

    fun get(voiceName: String, text: String): ProcessedPcmAudio? {
        if (text.isBlank()) return null
        val key = buildCacheKey(voiceName, text)
        synchronized(lock) {
            return entries[key]
        }
    }

    fun put(voiceName: String, text: String, audio: ProcessedPcmAudio) {
        if (text.isBlank() || audio.pcm16Bytes.isEmpty()) return
        val size = audio.pcm16Bytes.size
        if (size > capacityBytes / 2) return
        val key = buildCacheKey(voiceName, text)
        synchronized(lock) {
            entries.remove(key)?.let { previous ->
                currentBytes -= previous.pcm16Bytes.size
            }
            entries[key] = audio
            currentBytes += size
            val iterator = entries.entries.iterator()
            while (currentBytes > capacityBytes && iterator.hasNext()) {
                val eldest = iterator.next()
                currentBytes -= eldest.value.pcm16Bytes.size
                iterator.remove()
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            entries.clear()
            currentBytes = 0
        }
    }
}
