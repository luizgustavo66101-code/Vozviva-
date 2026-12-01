package com.example.data.dictionary

import com.example.data.ai.OfflinePhoneticPronunciationEngine
import com.example.data.mlkit.MlKitTranslationManager
import com.example.data.model.AvailableLanguages
import com.example.data.model.TranslationItem
import kotlinx.coroutines.CancellationException
import java.util.concurrent.ConcurrentHashMap

class PhrasebookRepository(
    private val mlKitManager: MlKitTranslationManager,
    private val entries: List<PhrasebookEntry> = PhrasebookCatalog.allEntries
) {
    private val translationCache = ConcurrentHashMap<String, String>()

    internal var prepareModelFn: suspend (source: String, target: String) -> Result<Unit> = { src, tgt ->
        mlKitManager.prepareModel(src, tgt)
    }
    internal var translateFn: suspend (text: String, source: String, target: String) -> Result<String> = { text, src, tgt ->
        mlKitManager.translate(text, src, tgt)
    }

    fun isBuiltInPair(sourceLanguage: String, targetLanguage: String): Boolean {
        val srcBase = MlKitTranslationManager.normalizeLanguageCode(sourceLanguage)
        val tgtBase = MlKitTranslationManager.normalizeLanguageCode(targetLanguage)
        return srcBase in PhrasebookCatalog.builtInLanguageCodes &&
            tgtBase in PhrasebookCatalog.builtInLanguageCodes
    }

    fun buildSnapshot(
        sourceLanguage: String,
        targetLanguage: String,
        savedHistoryItems: List<TranslationItem>,
        customUserPhrases: List<DictionaryPhraseItem> = emptyList()
    ): List<DictionaryPhraseItem> {
        val srcBase = MlKitTranslationManager.normalizeLanguageCode(sourceLanguage)
        val tgtBase = MlKitTranslationManager.normalizeLanguageCode(targetLanguage)

        val savedSignatures = savedHistoryItems
            .asSequence()
            .filter { it.isSaved }
            .map { dictionaryPairSignature(it.originalText, it.translatedText) }
            .toHashSet()

        val catalogItems = entries.map { entry ->
            val resolvedOriginal = resolveTextSync(entry, srcBase)
            val resolvedTarget = resolveTextSync(entry, tgtBase)
            val isTargetBuiltInOrCached = tgtBase in PhrasebookCatalog.builtInLanguageCodes ||
                srcBase == tgtBase ||
                translationCache.containsKey(cacheKey(entry.id, tgtBase))
            val isSourceBuiltInOrCached = srcBase in PhrasebookCatalog.builtInLanguageCodes ||
                translationCache.containsKey(cacheKey(entry.id, srcBase))

            val finalTargetText = resolvedTarget ?: (entry.translations["en"] ?: entry.translations["pt"].orEmpty())
            val finalOriginalText = resolvedOriginal ?: (entry.translations["en"] ?: entry.translations["pt"].orEmpty())

            val pronunciation = if (isTargetBuiltInOrCached && finalTargetText.isNotBlank()) {
                OfflinePhoneticPronunciationEngine.generate(
                    translatedText = finalTargetText,
                    targetLanguageCode = targetLanguage
                )
            } else {
                ""
            }

            DictionaryPhraseItem(
                id = entry.id,
                rank = entry.rank,
                category = entry.category,
                sourceLanguage = sourceLanguage,
                targetLanguage = targetLanguage,
                originalText = finalOriginalText,
                translatedText = finalTargetText,
                pronunciation = pronunciation,
                isSaved = savedSignatures.contains(dictionaryPairSignature(finalOriginalText, finalTargetText)),
                isTranslatingOffline = !(isTargetBuiltInOrCached && isSourceBuiltInOrCached)
            )
        }

        if (customUserPhrases.isEmpty()) return catalogItems

        val syncedCustom = customUserPhrases.map { custom ->
            custom.copy(
                isSaved = savedSignatures.contains(dictionaryPairSignature(custom.originalText, custom.translatedText))
            )
        }
        val top20 = catalogItems.filter { it.isTop20 }
        val remaining = catalogItems.filter { !it.isTop20 }
        return top20 + syncedCustom + remaining
    }

    /**
     * Ensures non-built-in languages are translated offline via ML Kit in priority order
     * (Top 20 first, then the remaining entries), invoking [onBatchUpdated] after each chunk.
     */
    suspend fun prepareTranslationsForPair(
        sourceLanguage: String,
        targetLanguage: String,
        onBatchUpdated: () -> Unit
    ): Result<Unit> {
        return try {
            val srcBase = MlKitTranslationManager.normalizeLanguageCode(sourceLanguage)
            val tgtBase = MlKitTranslationManager.normalizeLanguageCode(targetLanguage)
            val neededLanguages = listOf(srcBase, tgtBase)
                .distinct()
                .filter { it.isNotBlank() && it !in PhrasebookCatalog.builtInLanguageCodes }

            if (neededLanguages.isEmpty()) return Result.success(Unit)

            // Prepare ML Kit models using English as pivot (built-in high-accuracy pivot)
            for (lang in neededLanguages) {
                prepareModelFn("en", lang).getOrElse { err ->
                    if (err is CancellationException) throw err
                    val langName = AvailableLanguages.find(lang).displayName
                    throw IllegalStateException("Baixe o pacote offline de $langName para traduzir o Dicionário.", err)
                }
            }

            // Prioritize Top 20 phrases first so top cards appear immediately, then process remaining phrases in batches
            val pendingEntries = entries.filter { entry ->
                neededLanguages.any { lang -> !translationCache.containsKey(cacheKey(entry.id, lang)) }
            }
            if (pendingEntries.isEmpty()) return Result.success(Unit)

            pendingEntries.chunked(20).forEach { chunk ->
                chunk.forEach { entry ->
                    val pivotText = entry.translations["en"] ?: entry.translations["pt"].orEmpty()
                    if (pivotText.isNotBlank()) {
                        neededLanguages.forEach { lang ->
                            val key = cacheKey(entry.id, lang)
                            if (!translationCache.containsKey(key)) {
                                val translateResult = translateFn(pivotText, "en", lang)
                                translateResult.exceptionOrNull()?.let { err ->
                                    if (err is CancellationException) throw err
                                }
                                val translated = translateResult.getOrNull()
                                if (!translated.isNullOrBlank()) {
                                    translationCache[key] = translated.trim()
                                }
                            }
                        }
                    }
                }
                onBatchUpdated()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun resolveTextSync(entry: PhrasebookEntry, baseLang: String): String? {
        entry.translations[baseLang]?.let { return it }
        return translationCache[cacheKey(entry.id, baseLang)]
    }

    private fun cacheKey(entryId: String, baseLang: String): String = "$entryId::$baseLang"

    private fun signature(original: String, translated: String): String =
        "${original.trim().lowercase()}||${translated.trim().lowercase()}"
}
