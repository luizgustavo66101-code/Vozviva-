package com.example.data.input

import java.util.Locale

object SmartInputTextProcessor {

    private val MULTI_SPACE_REGEX = Regex("[ \\t]{2,}")
    private val SPACE_BEFORE_PUNCTUATION_REGEX = Regex("\\s+([,.;:?!])")
    private val MISSING_SPACE_AFTER_PUNCTUATION_REGEX = Regex("([,;?!])(\\p{L})")
    private val CONSECUTIVE_DUPLICATE_WORD_REGEX = Regex(
        "(?i)\\b([\\p{L}][\\p{L}'\\-]*)(\\s+\\1)+\\b"
    )
    private val TIME_HRS_REGEX = Regex("(?i)\\b(\\d{1,2})\\s*(?:hrs?|horas)\\b")
    private val TIME_H_MIN_REGEX = Regex("(?i)\\b(\\d{1,2})h(\\d{2})\\b")
    private val SENTENCE_SPLIT_PUNCTUATION = setOf('.', '!', '?', '…', '\n')

    private fun isCjkChar(ch: Char): Boolean {
        val block = Character.UnicodeBlock.of(ch)
        return block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
            block == Character.UnicodeBlock.HIRAGANA ||
            block == Character.UnicodeBlock.KATAKANA ||
            block == Character.UnicodeBlock.HANGUL_SYLLABLES
    }

    /**
     * Preserves existing typed or previously dictated draft text and appends a spoken segment
     * smoothly without overwriting prior content.
     */
    fun appendDictationSegment(
        existingDraft: String,
        spokenSegment: String
    ): String {
        val cleanBase = existingDraft.trimEnd()
        val cleanSegment = normalizeDictatedSegment(spokenSegment)
        if (cleanBase.isBlank()) return cleanSegment
        if (cleanSegment.isBlank()) return existingDraft

        val lastBaseChar = cleanBase.last()
        val firstSegChar = cleanSegment.first()

        val startsWithPunctuation = firstSegChar in setOf(',', '.', ';', ':', '?', '!', '…', ')')
        val bothCjk = isCjkChar(lastBaseChar) && isCjkChar(firstSegChar)

        val separator = when {
            startsWithPunctuation || bothCjk -> ""
            lastBaseChar == '\n' -> ""
            else -> " "
        }

        val adjustedSegment = if (lastBaseChar in SENTENCE_SPLIT_PUNCTUATION && firstSegChar.isLowerCase()) {
            firstSegChar.uppercaseChar() + cleanSegment.drop(1)
        } else {
            cleanSegment
        }

        return "$cleanBase$separator$adjustedSegment"
    }

    /**
     * Lightly normalizes a spoken transcript segment (collapses double spaces, removes space
     * before punctuation, capitalizes after internal sentence boundaries) without forcing
     * arbitrary terminal periods on short phrases.
     */
    fun normalizeDictatedSegment(rawSegment: String): String {
        val trimmed = rawSegment.trim()
        if (trimmed.isEmpty()) return ""
        return trimmed
            .replace(MULTI_SPACE_REGEX, " ")
            .replace(SPACE_BEFORE_PUNCTUATION_REGEX, "$1")
    }

    /**
     * Performs zero-cost offline text hygiene checks (consecutive repeated words, spacing before
     * or after punctuation, sentence-start capitalization, and simple time normalization).
     * Never mutates caller state automatically; returns a preview result for explicit approval.
     */
    fun analyzeLocalHygiene(
        rawText: String,
        languageCode: String = "pt-BR"
    ): LocalTextHygieneResult {
        val original = rawText.trim()
        if (original.isEmpty()) {
            return LocalTextHygieneResult(
                originalText = rawText,
                cleanedText = rawText
            )
        }

        var working = original
        var duplicateCount = 0
        var spacingPunctFixes = 0
        var timeNormalizations = 0

        // 1. Consecutive duplicate words ("eu eu quero" -> "eu quero")
        working = CONSECUTIVE_DUPLICATE_WORD_REGEX.replace(working) { match ->
            duplicateCount++
            match.groupValues[1]
        }

        // 2. Multiple horizontal spaces
        val afterSpaces = working.replace(MULTI_SPACE_REGEX, " ")
        if (afterSpaces != working) {
            spacingPunctFixes++
            working = afterSpaces
        }

        // 3. Stray spaces before punctuation ("olá , tudo bem ?" -> "olá, tudo bem?")
        val afterBeforePunct = working.replace(SPACE_BEFORE_PUNCTUATION_REGEX, "$1")
        if (afterBeforePunct != working) {
            spacingPunctFixes++
            working = afterBeforePunct
        }

        // 4. Missing space after punctuation followed by letter ("olá,tudo" -> "olá, tudo")
        val afterMissingSpace = working.replace(MISSING_SPACE_AFTER_PUNCTUATION_REGEX, "$1 $2")
        if (afterMissingSpace != working) {
            spacingPunctFixes++
            working = afterMissingSpace
        }

        // 5. Simple hour normalization (e.g. "14h30" -> "14:30", "14 hrs" -> "14h")
        val afterCompactTime = TIME_H_MIN_REGEX.replace(working) { match ->
            val hour = match.groupValues[1].toIntOrNull()
            val minute = match.groupValues[2].toIntOrNull()
            if (hour != null && minute != null && hour in 0..23 && minute in 0..59) {
                timeNormalizations++
                String.format(Locale.ROOT, "%02d:%02d", hour, minute)
            } else {
                match.value
            }
        }
        working = afterCompactTime

        val isPortugueseOrSpanish = languageCode.startsWith("pt", ignoreCase = true) ||
            languageCode.startsWith("es", ignoreCase = true)
        if (isPortugueseOrSpanish) {
            working = TIME_HRS_REGEX.replace(working) { match ->
                val hour = match.groupValues[1].toIntOrNull()
                if (hour != null && hour in 0..23) {
                    timeNormalizations++
                    "${hour}h"
                } else {
                    match.value
                }
            }
        }

        // 6. Capitalize sentence starts
        val (capitalized, capFixes) = capitalizeSentenceStarts(working)
        working = capitalized

        val badges = buildList {
            if (duplicateCount > 0) {
                add(
                    if (duplicateCount == 1) "1 palavra repetida"
                    else "$duplicateCount palavras repetidas"
                )
            }
            if (spacingPunctFixes > 0) add("Espaços e pontuação")
            if (capFixes > 0) add("Maiúsculas")
            if (timeNormalizations > 0) add("Horários")
        }

        return LocalTextHygieneResult(
            originalText = original,
            cleanedText = working,
            duplicateWordsFound = duplicateCount,
            spacingOrPunctuationFixes = spacingPunctFixes,
            capitalizationFixes = capFixes,
            dateOrTimeNormalizations = timeNormalizations,
            summaryBadges = badges
        )
    }

    internal fun capitalizeSentenceStarts(text: String): Pair<String, Int> {
        if (text.isEmpty()) return text to 0
        val chars = text.toCharArray()
        var fixes = 0
        var expectUpper = true

        for (i in chars.indices) {
            val ch = chars[i]
            if (expectUpper) {
                if (ch.isLetter()) {
                    if (ch.isLowerCase()) {
                        chars[i] = ch.uppercaseChar()
                        fixes++
                    }
                    expectUpper = false
                } else if (ch.isDigit()) {
                    expectUpper = false
                }
            } else if (ch == '.' || ch == '!' || ch == '?' || ch == '\n' || ch == '…') {
                expectUpper = true
            }
        }
        return String(chars) to fixes
    }

    fun formatDurationMmSs(durationMs: Long): String {
        val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
        val minutes = totalSec / 60L
        val seconds = totalSec % 60L
        return String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
    }
}
