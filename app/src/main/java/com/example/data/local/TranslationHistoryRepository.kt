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

    suspend fun getAllTranslationsOnce(): List<TranslationItem> = withContext(ioDispatcher) {
        translationDao.getAllTranslationsOnce().map { it.toDomainModel() }
    }

    suspend fun getSavedTranslationsOnce(): List<TranslationItem> = withContext(ioDispatcher) {
        translationDao.getSavedTranslationsOnce().map { it.toDomainModel() }
    }

    suspend fun getByIdOnce(databaseId: Long): TranslationItem? = withContext(ioDispatcher) {
        if (databaseId <= 0L) null else translationDao.getByIdOnce(databaseId)?.toDomainModel()
    }

    suspend fun upsertSavedFromCloud(
        originalText: String,
        translatedText: String,
        pronunciation: String?,
        sourceLanguage: String,
        targetLanguage: String,
        detectedLanguage: String,
        timestampMs: Long,
        matchesDocId: (TranslationItem) -> Boolean
    ): Long = withContext(ioDispatcher) {
        val cleanOrig = originalText.trim()
        val cleanTrans = translatedText.trim()
        if (cleanOrig.isEmpty() || cleanTrans.isEmpty()) return@withContext -1L
        val cleanPron = pronunciation?.trim()?.takeIf { it.isNotEmpty() }
        val cleanDetected = detectedLanguage.trim().ifBlank { "Detectado" }

        val existing = translationDao.getAllTranslationsOnce()
            .map { it.toDomainModel() }
            .firstOrNull(matchesDocId)

        if (existing != null) {
            val resolvedPron = cleanPron ?: existing.pronunciation
            val resolvedDetected = cleanDetected.ifBlank { existing.detectedLanguage }
            if (!existing.isSaved || resolvedPron != existing.pronunciation || resolvedDetected != existing.detectedLanguage) {
                translationDao.updateCloudSyncedFields(
                    id = existing.databaseId,
                    pronunciation = resolvedPron,
                    detectedLanguage = resolvedDetected,
                    isSaved = true
                )
            }
            return@withContext existing.databaseId
        }

        translationDao.insertTranslation(
            TranslationEntity(
                originalText = cleanOrig,
                translatedText = cleanTrans,
                pronunciation = cleanPron,
                sourceLanguage = sourceLanguage.ifBlank { "auto" },
                targetLanguage = targetLanguage.ifBlank { "en" },
                detectedLanguage = cleanDetected,
                timestamp = timestampMs.takeIf { it > 0L } ?: nowProvider(),
                isSaved = true
            )
        )
    }

    suspend fun deleteSavedByMatcher(matchesDocId: (TranslationItem) -> Boolean): List<Long> =
        withContext(ioDispatcher) {
            val matching = translationDao.getSavedTranslationsOnce()
                .map { it.toDomainModel() }
                .filter(matchesDocId)
            matching.forEach { translationDao.deleteById(it.databaseId) }
            matching.map { it.databaseId }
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
