package com.example.data.mlkit

import com.example.data.model.AvailableLanguages
import java.util.Locale

data class InitialLanguagePair(
    val sourceLanguage: String,
    val targetLanguage: String,
    val anchorLanguage: String,
    val partnerLanguage: String
)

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

object SystemLanguageResolver {

    fun resolveInitialPair(locale: Locale = Locale.getDefault()): InitialLanguagePair {
        val rawLang = locale.language.trim()
        val rawCountry = locale.country.trim()
        val candidateTag = when {
            rawLang.isBlank() -> ""
            rawCountry.isNotBlank() -> "$rawLang-$rawCountry"
            else -> rawLang
        }

        val anchor = BilateralLanguageResolver.resolveSupportedLanguageCode(
            detectedCode = candidateTag.ifBlank { null }
        ) ?: BilateralLanguageResolver.DEFAULT_FOREIGN_LANGUAGE

        val anchorBase = BilateralLanguageResolver.normalizeBaseCode(anchor)
        val partner = when (anchorBase) {
            "en" -> "es-ES"
            else -> BilateralLanguageResolver.DEFAULT_FOREIGN_LANGUAGE
        }

        return InitialLanguagePair(
            sourceLanguage = anchor,
            targetLanguage = partner,
            anchorLanguage = anchor,
            partnerLanguage = partner
        )
    }
}

object BilateralLanguageResolver {

    const val DEFAULT_PORTUGUESE_LANGUAGE = "pt-BR"
    const val DEFAULT_FOREIGN_LANGUAGE = "en-US"
    const val DEFAULT_ENGLISH_PARTNER_LANGUAGE = "es-ES"

    fun resolveInitialPair(locale: Locale = Locale.getDefault()): InitialLanguagePair =
        SystemLanguageResolver.resolveInitialPair(locale)

    fun isPortuguese(code: String?): Boolean {
        if (code.isNullOrBlank()) return false
        return normalizeBaseCode(code) == "pt"
    }

    fun isAutoDetect(code: String?): Boolean {
        if (code.isNullOrBlank()) return false
        return code.trim().equals(AvailableLanguages.AUTO_DETECT_LANGUAGE_CODE, ignoreCase = true)
    }

    fun isSameBaseLanguage(first: String?, second: String?): Boolean {
        if (first.isNullOrBlank() || second.isNullOrBlank()) return false
        return normalizeBaseCode(first) == normalizeBaseCode(second)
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
        if (code.isNullOrBlank() ||
            code.equals("und", ignoreCase = true) ||
            isAutoDetect(code)
        ) return false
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
        if (detectedCode.isNullOrBlank() ||
            detectedCode.equals("und", ignoreCase = true) ||
            isAutoDetect(detectedCode)
        ) {
            return null
        }

        val normalizedTag = detectedCode.trim().replace('_', '-')
        val detectedBase = normalizeBaseCode(normalizedTag)

        // Preserve a regional variant already active/selected by the user if it shares the same base code.
        for (preferred in preferredVariants) {
            if (preferred.isBlank() || isAutoDetect(preferred)) continue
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
        val effectiveAnchor = resolveEffectiveAnchor(
            preferredAnchorLanguage = preferredPortugueseLanguage,
            currentSource = currentSource,
            currentTarget = currentTarget
        )
        val effectivePartnerFallback = resolveEffectivePartnerFallback(
            anchorLanguage = effectiveAnchor,
            lastPartnerLanguage = lastForeignLanguage,
            currentSource = currentSource,
            currentTarget = currentTarget
        )

        val resolvedDetected = resolveSupportedLanguageCode(
            detectedCode = detectedCode,
            preferredVariants = listOf(
                currentSource,
                currentTarget,
                lastForeignLanguage,
                effectiveAnchor
            )
        )

        if (resolvedDetected == null) {
            return BilateralResolution(
                sourceLanguage = currentSource,
                targetLanguage = currentTarget,
                mostRecentForeignLanguage = effectivePartnerFallback,
                preferredPortugueseLanguage = effectiveAnchor,
                directionChanged = false,
                foreignLanguageUpdated = false
            )
        }

        return if (isSameBaseLanguage(resolvedDetected, effectiveAnchor)) {
            val newSource = resolvedDetected
            val newTarget = effectivePartnerFallback
            BilateralResolution(
                sourceLanguage = newSource,
                targetLanguage = newTarget,
                mostRecentForeignLanguage = effectivePartnerFallback,
                preferredPortugueseLanguage = newSource,
                directionChanged = !newSource.equals(currentSource, ignoreCase = true) ||
                    !newTarget.equals(currentTarget, ignoreCase = true),
                foreignLanguageUpdated = false
            )
        } else {
            val newSource = resolvedDetected
            val newTarget = effectiveAnchor
            BilateralResolution(
                sourceLanguage = newSource,
                targetLanguage = newTarget,
                mostRecentForeignLanguage = resolvedDetected,
                preferredPortugueseLanguage = effectiveAnchor,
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
        val validCurrentAnchor = if (isSupported(currentPreferredPortuguese)) {
            AvailableLanguages.find(currentPreferredPortuguese).code
        } else if (isSupported(newTarget)) {
            AvailableLanguages.find(newTarget).code
        } else {
            DEFAULT_PORTUGUESE_LANGUAGE
        }

        if (isAutoDetect(newSource)) {
            val nextAnchor = if (isSupported(newTarget)) {
                AvailableLanguages.find(newTarget).code
            } else {
                validCurrentAnchor
            }
            val nextPartner = if (isSupported(currentForeignLanguage) &&
                !isSameBaseLanguage(currentForeignLanguage, nextAnchor)
            ) {
                AvailableLanguages.find(currentForeignLanguage).code
            } else {
                defaultPartnerForAnchor(nextAnchor)
            }
            return BilateralMemoryState(
                mostRecentForeignLanguage = nextPartner,
                preferredPortugueseLanguage = nextAnchor
            )
        }

        val sourceMatchesAnchor = isSameBaseLanguage(newSource, validCurrentAnchor)
        val targetMatchesAnchor = isSameBaseLanguage(newTarget, validCurrentAnchor)

        val nextAnchor = when {
            sourceMatchesAnchor && isSupported(newSource) -> AvailableLanguages.find(newSource).code
            targetMatchesAnchor && isSupported(newTarget) -> AvailableLanguages.find(newTarget).code
            else -> validCurrentAnchor
        }

        val nextPartner = when {
            sourceMatchesAnchor && !targetMatchesAnchor && isSupported(newTarget) ->
                AvailableLanguages.find(newTarget).code
            !sourceMatchesAnchor && targetMatchesAnchor && isSupported(newSource) ->
                AvailableLanguages.find(newSource).code
            !sourceMatchesAnchor && !targetMatchesAnchor && isSupported(newTarget) &&
                !isSameBaseLanguage(newTarget, nextAnchor) ->
                AvailableLanguages.find(newTarget).code
            isSupported(currentForeignLanguage) && !isSameBaseLanguage(currentForeignLanguage, nextAnchor) ->
                AvailableLanguages.find(currentForeignLanguage).code
            else -> defaultPartnerForAnchor(nextAnchor)
        }

        return BilateralMemoryState(
            mostRecentForeignLanguage = nextPartner,
            preferredPortugueseLanguage = nextAnchor
        )
    }

    fun resolveEffectivePartnerFallback(
        anchorLanguage: String,
        lastPartnerLanguage: String,
        currentSource: String,
        currentTarget: String
    ): String {
        val anchorBase = normalizeBaseCode(anchorLanguage)
        return when {
            isSupported(lastPartnerLanguage) && normalizeBaseCode(lastPartnerLanguage) != anchorBase ->
                AvailableLanguages.find(lastPartnerLanguage).code
            isSupported(currentTarget) && normalizeBaseCode(currentTarget) != anchorBase ->
                AvailableLanguages.find(currentTarget).code
            isSupported(currentSource) && normalizeBaseCode(currentSource) != anchorBase ->
                AvailableLanguages.find(currentSource).code
            else -> defaultPartnerForAnchor(anchorLanguage)
        }
    }

    fun resolveEffectiveForeignFallback(
        lastForeignLanguage: String,
        currentSource: String,
        currentTarget: String,
        anchorLanguage: String = DEFAULT_PORTUGUESE_LANGUAGE
    ): String = resolveEffectivePartnerFallback(
        anchorLanguage = anchorLanguage,
        lastPartnerLanguage = lastForeignLanguage,
        currentSource = currentSource,
        currentTarget = currentTarget
    )

    fun resolveEffectiveAnchor(
        preferredAnchorLanguage: String,
        currentSource: String,
        currentTarget: String
    ): String {
        return when {
            isSupported(preferredAnchorLanguage) -> AvailableLanguages.find(preferredAnchorLanguage).code
            isSupported(currentSource) -> AvailableLanguages.find(currentSource).code
            isSupported(currentTarget) -> AvailableLanguages.find(currentTarget).code
            else -> DEFAULT_PORTUGUESE_LANGUAGE
        }
    }

    fun resolveEffectivePortuguese(
        preferredPortugueseLanguage: String,
        currentSource: String,
        currentTarget: String
    ): String = resolveEffectiveAnchor(
        preferredAnchorLanguage = preferredPortugueseLanguage,
        currentSource = currentSource,
        currentTarget = currentTarget
    )

    fun defaultPartnerForAnchor(anchorLanguage: String): String {
        return if (normalizeBaseCode(anchorLanguage) == "en") {
            DEFAULT_ENGLISH_PARTNER_LANGUAGE
        } else {
            DEFAULT_FOREIGN_LANGUAGE
        }
    }
}
