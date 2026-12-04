package com.example.data.mlkit

import com.example.data.model.AvailableLanguages

data class BilateralResolution(
    val sourceLanguage: String,
    val targetLanguage: String,
    val mostRecentForeignLanguage: String,
    val preferredPortugueseLanguage: String,
    val directionChanged: Boolean,
    val foreignLanguageUpdated: Boolean
)

data class BilateralMemoryState(
    val mostRecentForeignLanguage: String,
    val preferredPortugueseLanguage: String
)

object BilateralLanguageResolver {

    const val DEFAULT_PORTUGUESE_LANGUAGE = "pt-BR"
    const val DEFAULT_FOREIGN_LANGUAGE = "en-US"

    fun isPortuguese(code: String?): Boolean {
        if (code.isNullOrBlank()) return false
        return normalizeBaseCode(code) == "pt"
    }

    fun normalizeBaseCode(rawCode: String): String {
        val cleaned = rawCode.trim()
            .replace('_', '-')
            .substringBefore('-')
            .lowercase()

        return when (cleaned) {
            "iw" -> "he"
            "in" -> "id"
            "ji" -> "yi"
            "fil" -> "tl"
            "nb", "nn" -> "no"
            "cmn", "yue", "wuu" -> "zh"
            "zsm" -> "ms"
            else -> cleaned
        }
    }

    fun isSupported(code: String?): Boolean {
        if (code.isNullOrBlank() || code.equals("und", ignoreCase = true)) return false
        val normalizedTag = code.trim().replace('_', '-')
        if (AvailableLanguages.list.any { it.code.equals(normalizedTag, ignoreCase = true) }) {
            return true
        }
        val base = normalizeBaseCode(normalizedTag)
        return AvailableLanguages.list.any { it.baseCode.equals(base, ignoreCase = true) }
    }

    fun resolveSupportedLanguageCode(
        detectedCode: String?,
        preferredVariants: List<String> = emptyList()
    ): String? {
        if (detectedCode.isNullOrBlank() || detectedCode.equals("und", ignoreCase = true)) {
            return null
        }

        val normalizedTag = detectedCode.trim().replace('_', '-')
        val detectedBase = normalizeBaseCode(normalizedTag)

        // Preserve a regional variant already active/selected by the user if it shares the same base code.
        for (preferred in preferredVariants) {
            if (preferred.isBlank()) continue
            if (normalizeBaseCode(preferred) == detectedBase && isSupported(preferred)) {
                return AvailableLanguages.find(preferred).code
            }
        }

        // Exact BCP-47 match in app catalog (e.g., pt-PT, es-MX, zh-TW).
        AvailableLanguages.list.firstOrNull {
            it.code.equals(normalizedTag, ignoreCase = true)
        }?.let { return it.code }

        // Default canonical catalog entry for that base language (popular variants appear first).
        return AvailableLanguages.list.firstOrNull {
            it.baseCode.equals(detectedBase, ignoreCase = true)
        }?.code
    }

    fun resolveDirection(
        detectedCode: String?,
        currentSource: String,
        currentTarget: String,
        lastForeignLanguage: String,
        preferredPortugueseLanguage: String = DEFAULT_PORTUGUESE_LANGUAGE
    ): BilateralResolution {
        val effectivePortuguese = resolveEffectivePortuguese(
            preferredPortugueseLanguage = preferredPortugueseLanguage,
            currentSource = currentSource,
            currentTarget = currentTarget
        )
        val effectiveForeignFallback = resolveEffectiveForeignFallback(
            lastForeignLanguage = lastForeignLanguage,
            currentSource = currentSource,
            currentTarget = currentTarget
        )

        val resolvedDetected = resolveSupportedLanguageCode(
            detectedCode = detectedCode,
            preferredVariants = listOf(
                currentSource,
                currentTarget,
                lastForeignLanguage,
                effectivePortuguese
            )
        )

        if (resolvedDetected == null) {
            return BilateralResolution(
                sourceLanguage = currentSource,
                targetLanguage = currentTarget,
                mostRecentForeignLanguage = effectiveForeignFallback,
                preferredPortugueseLanguage = effectivePortuguese,
                directionChanged = false,
                foreignLanguageUpdated = false
            )
        }

        return if (isPortuguese(resolvedDetected)) {
            val newSource = resolvedDetected
            val newTarget = effectiveForeignFallback
            BilateralResolution(
                sourceLanguage = newSource,
                targetLanguage = newTarget,
                mostRecentForeignLanguage = effectiveForeignFallback,
                preferredPortugueseLanguage = newSource,
                directionChanged = !newSource.equals(currentSource, ignoreCase = true) ||
                    !newTarget.equals(currentTarget, ignoreCase = true),
                foreignLanguageUpdated = false
            )
        } else {
            val newSource = resolvedDetected
            val newTarget = effectivePortuguese
            BilateralResolution(
                sourceLanguage = newSource,
                targetLanguage = newTarget,
                mostRecentForeignLanguage = resolvedDetected,
                preferredPortugueseLanguage = effectivePortuguese,
                directionChanged = !newSource.equals(currentSource, ignoreCase = true) ||
                    !newTarget.equals(currentTarget, ignoreCase = true),
                foreignLanguageUpdated = !resolvedDetected.equals(lastForeignLanguage, ignoreCase = true)
            )
        }
    }

    fun syncMemoryForManualSelection(
        newSource: String,
        newTarget: String,
        currentForeignLanguage: String,
        currentPreferredPortuguese: String
    ): BilateralMemoryState {
        val sourceIsPt = isPortuguese(newSource)
        val targetIsPt = isPortuguese(newTarget)

        val nextPortuguese = when {
            sourceIsPt -> newSource
            targetIsPt -> newTarget
            isPortuguese(currentPreferredPortuguese) -> currentPreferredPortuguese
            else -> DEFAULT_PORTUGUESE_LANGUAGE
        }

        val nextForeign = when {
            sourceIsPt && !targetIsPt && isSupported(newTarget) -> newTarget
            !sourceIsPt && targetIsPt && isSupported(newSource) -> newSource
            !sourceIsPt && !targetIsPt && isSupported(newTarget) -> newTarget
            !isPortuguese(currentForeignLanguage) && isSupported(currentForeignLanguage) -> currentForeignLanguage
            else -> DEFAULT_FOREIGN_LANGUAGE
        }

        return BilateralMemoryState(
            mostRecentForeignLanguage = nextForeign,
            preferredPortugueseLanguage = nextPortuguese
        )
    }

    fun resolveEffectiveForeignFallback(
        lastForeignLanguage: String,
        currentSource: String,
        currentTarget: String
    ): String {
        return when {
            !isPortuguese(lastForeignLanguage) && isSupported(lastForeignLanguage) -> lastForeignLanguage
            !isPortuguese(currentTarget) && isSupported(currentTarget) -> currentTarget
            !isPortuguese(currentSource) && isSupported(currentSource) -> currentSource
            else -> DEFAULT_FOREIGN_LANGUAGE
        }
    }

    fun resolveEffectivePortuguese(
        preferredPortugueseLanguage: String,
        currentSource: String,
        currentTarget: String
    ): String {
        return when {
            isPortuguese(preferredPortugueseLanguage) && isSupported(preferredPortugueseLanguage) -> preferredPortugueseLanguage
            isPortuguese(currentSource) && isSupported(currentSource) -> currentSource
            isPortuguese(currentTarget) && isSupported(currentTarget) -> currentTarget
            else -> DEFAULT_PORTUGUESE_LANGUAGE
        }
    }
}
