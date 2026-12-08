package com.example.data.mlkit

import android.util.Log
import com.google.mlkit.nl.languageid.IdentifiedLanguage
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.languageid.LanguageIdentifier
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume

class LanguageDetectionManager {

    companion object {
        private const val TAG = "LanguageDetectionMgr"
        private const val BASE_CONFIDENCE_THRESHOLD = 0.50f
        private const val SHORT_TEXT_LETTER_THRESHOLD = 12
        private const val SHORT_TEXT_CONFIDENCE_THRESHOLD = 0.62f
        private const val DISTINCT_SCRIPT_CONFIDENCE_THRESHOLD = 0.45f
        private const val PT_ES_DISAMBIGUATION_MARGIN = 0.18f

        private val AMBIGUOUS_UNIVERSAL_TOKENS = setOf(
            "ok", "okay", "hmm", "hum", "uhum", "aham", "mhm",
            "haha", "hehe", "kkk", "rs", "lol", "oh", "ah", "eh"
        )

        private val PORTUGUESE_DIACRITIC_MARKERS = Regex("[ãõç]")
        private val PORTUGUESE_COMMON_WORDS = Regex(
            "\\b(não|sim|você|vocês|obrigado|obrigada|tudo|bem|olá|oi|bom|boa|noite|tarde|amanhã|também|estou|está|quero|preciso|falar)\\b",
            RegexOption.IGNORE_CASE
        )

        fun containsDistinctNonLatinScript(text: String): Boolean {
            return text.any { ch ->
                val block = Character.UnicodeBlock.of(ch)
                block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
                    block == Character.UnicodeBlock.HIRAGANA ||
                    block == Character.UnicodeBlock.KATAKANA ||
                    block == Character.UnicodeBlock.HANGUL_SYLLABLES ||
                    block == Character.UnicodeBlock.CYRILLIC ||
                    block == Character.UnicodeBlock.ARABIC ||
                    block == Character.UnicodeBlock.HEBREW ||
                    block == Character.UnicodeBlock.DEVANAGARI ||
                    block == Character.UnicodeBlock.THAI ||
                    block == Character.UnicodeBlock.GREEK ||
                    block == Character.UnicodeBlock.BENGALI ||
                    block == Character.UnicodeBlock.TAMIL ||
                    block == Character.UnicodeBlock.TELUGU ||
                    block == Character.UnicodeBlock.KANNADA ||
                    block == Character.UnicodeBlock.GUJARATI ||
                    block == Character.UnicodeBlock.GEORGIAN
            }
        }
    }

    private var identifier: LanguageIdentifier? = null

    private fun getOrCreateIdentifier(): LanguageIdentifier? {
        identifier?.let { return it }
        return try {
            val options = LanguageIdentificationOptions.Builder()
                .setConfidenceThreshold(BASE_CONFIDENCE_THRESHOLD)
                .build()
            LanguageIdentification.getClient(options).also { identifier = it }
        } catch (t: Throwable) {
            Log.w(TAG, "ML Kit LanguageIdentification unavailable in this environment", t)
            null
        }
    }

    suspend fun identifyLanguage(
        text: String,
        recognizerHintTag: String? = null,
        preferredLanguages: Set<String> = emptySet()
    ): String? {
        val cleanText = text.trim()
        val letterCount = cleanText.count { it.isLetter() }
        if (cleanText.length < 2 || letterCount < 2) {
            return null
        }

        val normalizedLower = cleanText.lowercase(Locale.ROOT)
        if (normalizedLower in AMBIGUOUS_UNIVERSAL_TOKENS) {
            return null
        }

        val candidates = queryPossibleLanguages(cleanText)
        val supportedCandidates = candidates.filter {
            !it.languageTag.equals("und", ignoreCase = true) &&
                BilateralLanguageResolver.isSupported(it.languageTag)
        }

        if (supportedCandidates.isNotEmpty()) {
            val picked = pickBestCandidate(
                cleanText = cleanText,
                letterCount = letterCount,
                candidates = supportedCandidates,
                recognizerHintTag = recognizerHintTag,
                preferredLanguages = preferredLanguages
            )
            if (picked != null) {
                return picked
            }
        }

        // Fall back to Android 14+ SpeechRecognizer acoustic language hint when available and supported.
        if (!recognizerHintTag.isNullOrBlank() &&
            letterCount >= 3 &&
            BilateralLanguageResolver.isSupported(recognizerHintTag)
        ) {
            return recognizerHintTag
        }

        return null
    }

    internal fun pickBestCandidate(
        cleanText: String,
        letterCount: Int,
        candidates: List<IdentifiedLanguage>,
        recognizerHintTag: String?,
        preferredLanguages: Set<String> = emptySet()
    ): String? {
        if (candidates.isEmpty()) return null
        val top = candidates.first()
        val topBase = BilateralLanguageResolver.normalizeBaseCode(top.languageTag)
        val hintBase = recognizerHintTag?.takeIf { it.isNotBlank() }
            ?.let { BilateralLanguageResolver.normalizeBaseCode(it) }
        val preferredBaseCodes = preferredLanguages
            .mapNotNull { tag ->
                tag.takeIf { it.isNotBlank() && !BilateralLanguageResolver.isAutoDetect(it) }
                    ?.let { BilateralLanguageResolver.normalizeBaseCode(it) }
            }
            .toSet()

        // Disambiguate closely scored Portuguese vs Spanish/Galician short phrases using PT orthography.
        val ptCandidate = candidates.firstOrNull {
            BilateralLanguageResolver.normalizeBaseCode(it.languageTag) == "pt"
        }
        val esOrGlCandidate = candidates.firstOrNull {
            val base = BilateralLanguageResolver.normalizeBaseCode(it.languageTag)
            base == "es" || base == "gl"
        }
        if (ptCandidate != null && esOrGlCandidate != null &&
            (topBase == "es" || topBase == "gl") &&
            (esOrGlCandidate.confidence - ptCandidate.confidence) <= PT_ES_DISAMBIGUATION_MARGIN
        ) {
            val lower = cleanText.lowercase(Locale.ROOT)
            if (PORTUGUESE_DIACRITIC_MARKERS.containsMatchIn(lower) ||
                PORTUGUESE_COMMON_WORDS.containsMatchIn(lower)
            ) {
                return ptCandidate.languageTag
            }
        }

        // Bias close Latin-script ties toward an active conversation pair candidate.
        if (preferredBaseCodes.isNotEmpty() &&
            !containsDistinctNonLatinScript(cleanText) &&
            topBase !in preferredBaseCodes
        ) {
            val preferredCandidate = candidates
                .filter { BilateralLanguageResolver.normalizeBaseCode(it.languageTag) in preferredBaseCodes }
                .maxByOrNull { it.confidence }
            if (preferredCandidate != null) {
                val preferredBase = BilateralLanguageResolver.normalizeBaseCode(preferredCandidate.languageTag)
                val confidenceGap = top.confidence - preferredCandidate.confidence
                val maxAllowedGap = when {
                    hintBase == preferredBase -> 0.24f
                    letterCount < 20 -> 0.22f
                    else -> 0.16f
                }
                if (preferredCandidate.confidence >= 0.36f && confidenceGap <= maxAllowedGap) {
                    return preferredCandidate.languageTag
                }
            }
        }

        val matchesPreferred = topBase in preferredBaseCodes
        val requiredThreshold = when {
            containsDistinctNonLatinScript(cleanText) -> DISTINCT_SCRIPT_CONFIDENCE_THRESHOLD
            hintBase != null && hintBase == topBase -> 0.40f
            matchesPreferred && hintBase == topBase -> 0.38f
            matchesPreferred && letterCount < SHORT_TEXT_LETTER_THRESHOLD -> 0.46f
            matchesPreferred -> 0.42f
            letterCount < SHORT_TEXT_LETTER_THRESHOLD -> SHORT_TEXT_CONFIDENCE_THRESHOLD
            else -> BASE_CONFIDENCE_THRESHOLD
        }

        return if (top.confidence >= requiredThreshold) top.languageTag else null
    }

    private suspend fun queryPossibleLanguages(text: String): List<IdentifiedLanguage> {
        val client = getOrCreateIdentifier() ?: return emptyList()
        return try {
            suspendCancellableCoroutine { cont ->
                client.identifyPossibleLanguages(text)
                    .addOnSuccessListener { results ->
                        if (cont.isActive) cont.resume(results ?: emptyList())
                    }
                    .addOnFailureListener { err ->
                        Log.w(TAG, "Language identification failed", err)
                        if (cont.isActive) cont.resume(emptyList())
                    }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Exception invoking ML Kit language identification", t)
            emptyList()
        }
    }

    fun close() {
        try {
            identifier?.close()
        } catch (t: Throwable) {
            Log.w(TAG, "Error closing LanguageIdentifier", t)
        } finally {
            identifier = null
        }
    }
}
