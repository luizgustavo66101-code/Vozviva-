package com.example.data.local

import com.example.data.ai.OfflinePhoneticPronunciationEngine
import com.example.data.dictionary.DictionaryPhraseItem
import com.example.data.dictionary.PhraseCategory
import com.example.data.model.AvailableLanguages
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class CustomDictionaryRepository(
    private val customDictionaryDao: CustomDictionaryDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    val customPhrases: Flow<List<DictionaryPhraseItem>> = customDictionaryDao.getAllCustomPhrases()
        .map { entities -> entities.map { it.toDictionaryPhraseItem() } }
        .flowOn(ioDispatcher)

    suspend fun addPhraseIfNotExists(
        originalText: String,
        translatedText: String,
        pronunciation: String?,
        sourceLanguage: String,
        targetLanguage: String
    ): Long = withContext(ioDispatcher) {
        val cleanOrig = originalText.trim()
        val cleanTrans = translatedText.trim()
        if (cleanOrig.isEmpty() || cleanTrans.isEmpty()) return@withContext -1L

        val existing = customDictionaryDao.findByPair(cleanOrig, cleanTrans)
        if (existing != null) return@withContext existing.id

        val targetInfo = AvailableLanguages.find(targetLanguage)
        val resolvedPronunciation = pronunciation?.trim()?.takeIf { it.isNotEmpty() }
            ?: OfflinePhoneticPronunciationEngine.generate(cleanTrans, targetInfo.code)

        customDictionaryDao.insertCustomPhrase(
            CustomDictionaryEntity(
                originalText = cleanOrig,
                translatedText = cleanTrans,
                pronunciation = resolvedPronunciation,
                sourceLanguage = sourceLanguage,
                targetLanguage = targetLanguage,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteById(customDatabaseId: Long) = withContext(ioDispatcher) {
        if (customDatabaseId > 0) {
            customDictionaryDao.deleteById(customDatabaseId)
        }
    }

    suspend fun clearAll() = withContext(ioDispatcher) {
        customDictionaryDao.clearAll()
    }

    suspend fun getAllOnce(): List<CustomDictionaryEntity> = withContext(ioDispatcher) {
        customDictionaryDao.getAllCustomPhrasesOnce()
    }

    suspend fun getByIdOnce(id: Long): CustomDictionaryEntity? = withContext(ioDispatcher) {
        if (id <= 0L) null else customDictionaryDao.getByIdOnce(id)
    }

    suspend fun upsertFromCloud(
        originalText: String,
        translatedText: String,
        pronunciation: String,
        sourceLanguage: String,
        targetLanguage: String,
        createdAtMs: Long
    ): Long = withContext(ioDispatcher) {
        val cleanOrig = originalText.trim()
        val cleanTrans = translatedText.trim()
        if (cleanOrig.isEmpty() || cleanTrans.isEmpty()) return@withContext -1L

        val existing = customDictionaryDao.findByPair(cleanOrig, cleanTrans)
        val cleanPron = pronunciation.trim()
        if (existing != null) {
            if (cleanPron.isNotEmpty() && existing.pronunciation != cleanPron) {
                customDictionaryDao.updatePronunciation(existing.id, cleanPron)
            }
            return@withContext existing.id
        }

        val targetInfo = AvailableLanguages.find(targetLanguage)
        val resolvedPron = cleanPron.ifBlank {
            OfflinePhoneticPronunciationEngine.generate(cleanTrans, targetInfo.code)
        }
        customDictionaryDao.insertCustomPhrase(
            CustomDictionaryEntity(
                originalText = cleanOrig,
                translatedText = cleanTrans,
                pronunciation = resolvedPron,
                sourceLanguage = sourceLanguage.ifBlank { "pt-BR" },
                targetLanguage = targetLanguage.ifBlank { "en-US" },
                createdAt = createdAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteByMatcher(matchesDocId: (CustomDictionaryEntity) -> Boolean) =
        withContext(ioDispatcher) {
            customDictionaryDao.getAllCustomPhrasesOnce()
                .filter(matchesDocId)
                .forEach { customDictionaryDao.deleteById(it.id) }
        }

    private fun CustomDictionaryEntity.toDictionaryPhraseItem(): DictionaryPhraseItem =
        DictionaryPhraseItem(
            id = "custom_$id",
            rank = 0,
            category = PhraseCategory.DAILY,
            sourceLanguage = sourceLanguage,
            targetLanguage = targetLanguage,
            originalText = originalText,
            translatedText = translatedText,
            pronunciation = pronunciation,
            isSaved = false,
            isTranslatingOffline = false,
            isUserAdded = true,
            customDatabaseId = id
        )
}
