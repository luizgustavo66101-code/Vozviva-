package com.example.data.local

import com.example.data.model.TranslationItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class TranslationHistoryRepository(
    private val translationDao: TranslationDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {

    companion object {
        const val TEMP_HISTORY_TTL_MS: Long = 24L * 60L * 60L * 1000L

        fun isWithinTemporaryWindow(
            timestampMs: Long,
            nowMs: Long = System.currentTimeMillis()
        ): Boolean = (nowMs - timestampMs) < TEMP_HISTORY_TTL_MS
    }

    val recentTranslations: Flow<List<TranslationItem>> = translationDao.getAllTranslations()
        .map { entities -> entities.map { it.toDomainModel() } }
        .flowOn(ioDispatcher)

    val savedTranslations: Flow<List<TranslationItem>> = translationDao.getSavedTranslations()
        .map { entities -> entities.map { it.toDomainModel() } }
        .flowOn(ioDispatcher)

    val unsavedTranslations: Flow<List<TranslationItem>> = translationDao.getUnsavedTranslations()
        .map { entities -> entities.map { it.toDomainModel() } }
        .flowOn(ioDispatcher)

    fun observeTranslationsBySavedStatus(isSaved: Boolean): Flow<List<TranslationItem>> =
        translationDao.getTranslationsBySavedStatus(isSaved)
            .map { entities -> entities.map { it.toDomainModel() } }
            .flowOn(ioDispatcher)

    suspend fun saveTranslation(
        originalText: String,
        translatedText: String,
        sourceLanguage: String = "auto",
        targetLanguage: String = "en",
        detectedLanguage: String = "Detectado",
        isSaved: Boolean = false,
        pronunciation: String? = null
    ): Long = withContext(ioDispatcher) {
        if (originalText.isBlank() || translatedText.isBlank()) return@withContext -1L
        val nowMs = nowProvider()
        val entity = TranslationEntity(
            originalText = originalText.trim(),
            translatedText = translatedText.trim(),
            pronunciation = pronunciation?.trim()?.takeIf { it.isNotEmpty() },
            sourceLanguage = sourceLanguage,
            targetLanguage = targetLanguage,
            detectedLanguage = detectedLanguage,
            timestamp = nowMs,
            isSaved = isSaved
        )
        val id = translationDao.insertTranslation(entity)
        // Automatically expire temporary (>24h) unsaved items and cap unsaved history, keeping saved items permanent
        translationDao.deleteExpiredUnsavedTranslations(nowMs - TEMP_HISTORY_TTL_MS)
        translationDao.pruneOldUnsavedTranslations(20)
        id
    }

    suspend fun pruneExpiredTemporaryTranslations(nowMs: Long = nowProvider()) = withContext(ioDispatcher) {
        translationDao.deleteExpiredUnsavedTranslations(nowMs - TEMP_HISTORY_TTL_MS)
    }

    suspend fun getTranslationsWithoutPronunciation(): List<TranslationItem> = withContext(ioDispatcher) {
        translationDao.getTranslationsWithoutPronunciation().map { it.toDomainModel() }
    }

    suspend fun updatePronunciation(databaseId: Long, pronunciation: String) = withContext(ioDispatcher) {
        val clean = pronunciation.trim()
        if (databaseId > 0 && clean.isNotEmpty()) {
            translationDao.updatePronunciation(databaseId, clean)
        }
    }

    suspend fun updatePronunciations(pronunciationsById: Map<Long, String>) = withContext(ioDispatcher) {
        pronunciationsById.forEach { (id, text) ->
            val clean = text.trim()
            if (id > 0 && clean.isNotEmpty()) {
                translationDao.updatePronunciation(id, clean)
            }
        }
    }

    suspend fun toggleSaved(databaseId: Long, isSaved: Boolean) = withContext(ioDispatcher) {
        if (databaseId > 0) {
            translationDao.updateSavedStatus(databaseId, isSaved)
            if (!isSaved) {
                val nowMs = nowProvider()
                translationDao.deleteExpiredUnsavedTranslations(nowMs - TEMP_HISTORY_TTL_MS)
                translationDao.pruneOldUnsavedTranslations(20)
            }
        }
    }

    suspend fun deleteById(databaseId: Long) = withContext(ioDispatcher) {
        if (databaseId > 0) {
            translationDao.deleteById(databaseId)
        }
    }

    suspend fun clearAll() = withContext(ioDispatcher) {
        translationDao.clearAll()
    }

    private fun TranslationEntity.toDomainModel(): TranslationItem = TranslationItem(
        id = id.toString(),
        databaseId = id,
        originalText = originalText,
        translatedText = translatedText,
        pronunciation = pronunciation,
        sourceLanguage = sourceLanguage,
        targetLanguage = targetLanguage,
        detectedLanguage = detectedLanguage,
        timestamp = timestamp,
        isSaved = isSaved
    )
}
