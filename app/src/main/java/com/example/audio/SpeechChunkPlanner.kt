package com.example.audio

/**
 * Splits medium and long spoken texts on natural sentence boundaries so cloud neural TTS
 * can synthesize and start playing a concise opening chunk first while prefetching subsequent
 * chunks concurrently in the background. Short single-sentence texts stay intact to preserve prosody.
 */
internal object SpeechChunkPlanner {

    internal const val SHORT_TEXT_THRESHOLD_CHARS = 160
    internal const val MIN_OPENING_CHUNK_CHARS = 45
    internal const val MAX_OPENING_CHUNK_CHARS = 150
    internal const val MAX_FOLLOWUP_CHUNK_CHARS = 320
    private const val MIN_CLAUSE_SPLIT_CHARS = 55

    private val SENTENCE_SPLIT_REGEX = Regex("""(?<=[.!?…])\s+|\n+""")
    private val CLAUSE_SPLIT_REGEX = Regex("""(?<=[,;:])\s+""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    fun planChunks(rawText: String): List<String> {
        val clean = rawText.trim().replace(MULTI_SPACE_REGEX, " ")
        if (clean.isBlank()) return emptyList()
        if (clean.length <= SHORT_TEXT_THRESHOLD_CHARS) {
            return listOf(clean)
        }

        val rawSentences = clean
            .split(SENTENCE_SPLIT_REGEX)
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val segments = if (rawSentences.size > 1) {
            rawSentences
        } else {
            val clauseSegments = clean
                .split(CLAUSE_SPLIT_REGEX)
                .map { it.trim() }
                .filter { it.isNotBlank() }
            if (clauseSegments.size > 1 && clauseSegments.first().length >= MIN_CLAUSE_SPLIT_CHARS) {
                clauseSegments
            } else {
                return listOf(clean)
            }
        }

        val chunks = mutableListOf<String>()
        val openingBuilder = StringBuilder()
        var index = 0

        while (index < segments.size) {
            val next = segments[index]
            if (openingBuilder.isEmpty()) {
                openingBuilder.append(next)
                index++
                if (openingBuilder.length >= MIN_OPENING_CHUNK_CHARS) {
                    break
                }
            } else if (openingBuilder.length + 1 + next.length <= MAX_OPENING_CHUNK_CHARS) {
                openingBuilder.append(' ').append(next)
                index++
            } else {
                break
            }
        }
        chunks.add(openingBuilder.toString())

        val currentBuilder = StringBuilder()
        while (index < segments.size) {
            val next = segments[index]
            if (currentBuilder.isEmpty()) {
                currentBuilder.append(next)
            } else if (currentBuilder.length + 1 + next.length <= MAX_FOLLOWUP_CHUNK_CHARS) {
                currentBuilder.append(' ').append(next)
            } else {
                chunks.add(currentBuilder.toString())
                currentBuilder.clear()
                currentBuilder.append(next)
            }
            index++
        }
        if (currentBuilder.isNotEmpty()) {
            chunks.add(currentBuilder.toString())
        }

        return chunks
    }
}
