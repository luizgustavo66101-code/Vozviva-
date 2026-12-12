package com.example.data.learn

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(
    tableName = "learn_feed_items",
    indices = [
        Index(value = ["languagePairKey", "createdAt"]),
        Index(value = ["languagePairKey", "editionSlotKey"]),
        Index(value = ["isSaved", "createdAt"])
    ]
)
data class LearnFeedEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val nativeLanguage: String,
    val targetLanguage: String,
    val languagePairKey: String,
    val cefrLevel: String,
    val editionDayKey: String,
    val editionSlot: String,
    val editionSlotKey: String,
    val topicId: String,
    val blueprintId: String,
    val cardKind: String,
    val orderInEdition: Int,
    val payloadJson: String,
    val isSaved: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface LearnFeedDao {
    @Query(
        "SELECT * FROM learn_feed_items WHERE languagePairKey = :pairKey " +
            "ORDER BY createdAt ASC, orderInEdition ASC, id ASC"
    )
    fun observeFeedForPair(pairKey: String): Flow<List<LearnFeedEntity>>

    @Query(
        "SELECT * FROM learn_feed_items WHERE languagePairKey = :pairKey " +
            "ORDER BY createdAt DESC, orderInEdition ASC, id DESC LIMIT :limit"
    )
    suspend fun getRecentItemsForPairOnce(pairKey: String, limit: Int = 60): List<LearnFeedEntity>

    @Query("SELECT * FROM learn_feed_items WHERE id = :id LIMIT 1")
    suspend fun getByIdOnce(id: Long): LearnFeedEntity?

    @Query(
        "SELECT * FROM learn_feed_items WHERE isSaved = 1 AND languagePairKey = :pairKey " +
            "ORDER BY createdAt DESC, id DESC"
    )
    fun observeSavedForPair(pairKey: String): Flow<List<LearnFeedEntity>>

    @Query("SELECT * FROM learn_feed_items WHERE isSaved = 1 ORDER BY createdAt DESC, id DESC")
    fun observeAllSaved(): Flow<List<LearnFeedEntity>>

    @Query(
        "SELECT COUNT(*) FROM learn_feed_items " +
            "WHERE languagePairKey = :pairKey AND editionSlotKey = :editionSlotKey"
    )
    suspend fun countForEditionSlot(pairKey: String, editionSlotKey: String): Int

    @Query("SELECT COUNT(*) FROM learn_feed_items WHERE languagePairKey = :pairKey")
    suspend fun countForPair(pairKey: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<LearnFeedEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: LearnFeedEntity): Long

    @Query("UPDATE learn_feed_items SET isSaved = :saved WHERE id = :itemId")
    suspend fun setSaved(itemId: Long, saved: Boolean)

    @Query("UPDATE learn_feed_items SET payloadJson = :payloadJson WHERE id = :itemId")
    suspend fun updatePayloadJson(itemId: Long, payloadJson: String)

    @Query("DELETE FROM learn_feed_items WHERE isSaved = 0 AND createdAt < :cutoffMs")
    suspend fun pruneExpiredUnsaved(cutoffMs: Long): Int

    @Query("DELETE FROM learn_feed_items WHERE languagePairKey = :pairKey AND isSaved = 0")
    suspend fun clearUnsavedForPair(pairKey: String)

    @Query("DELETE FROM learn_feed_items WHERE languagePairKey = :pairKey")
    suspend fun clearAllForPair(pairKey: String)

    @Query("DELETE FROM learn_feed_items")
    suspend fun clearAll()
}

class LearnFeedRepository(
    private val dao: LearnFeedDao,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    companion object {
        const val RETENTION_MS = 7L * 24L * 60L * 60L * 1000L // 7 days offline cache for unsaved items
        const val MAX_RECENT_PHRASES_FOR_PROMPT = 45
    }

    fun observeFeed(nativeLanguage: String, targetLanguage: String): Flow<List<LearnFeedItem>> {
        val pairKey = buildLearnLanguagePairKey(nativeLanguage, targetLanguage)
        return dao.observeFeedForPair(pairKey).map { entities -> entities.map { it.toDomain() } }
    }

    fun observeSavedForPair(nativeLanguage: String, targetLanguage: String): Flow<List<LearnFeedItem>> {
        val pairKey = buildLearnLanguagePairKey(nativeLanguage, targetLanguage)
        return dao.observeSavedForPair(pairKey).map { entities -> entities.map { it.toDomain() } }
    }

    fun observeAllSaved(): Flow<List<LearnFeedItem>> {
        return dao.observeAllSaved().map { entities -> entities.map { it.toDomain() } }
    }

    suspend fun getByIdOnce(id: Long): LearnFeedItem? = dao.getByIdOnce(id)?.toDomain()

    suspend fun hasEditionSlot(
        nativeLanguage: String,
        targetLanguage: String,
        editionSlotKey: String
    ): Boolean {
        val pairKey = buildLearnLanguagePairKey(nativeLanguage, targetLanguage)
        return dao.countForEditionSlot(pairKey, editionSlotKey) > 0
    }

    suspend fun hasAnyItems(nativeLanguage: String, targetLanguage: String): Boolean {
        val pairKey = buildLearnLanguagePairKey(nativeLanguage, targetLanguage)
        return dao.countForPair(pairKey) > 0
    }

    suspend fun insertEditionItems(items: List<LearnFeedItem>): List<Long> {
        if (items.isEmpty()) return emptyList()
        return dao.insertAll(items.map { it.toEntity() })
    }

    suspend fun setSaved(itemId: Long, saved: Boolean) {
        dao.setSaved(itemId, saved)
    }

    suspend fun updatePayload(itemId: Long, payload: LearnCardPayload) {
        dao.updatePayloadJson(itemId, payload.toJsonString())
    }

    suspend fun recordQuizSelection(itemId: Long, selectedIndex: Int): LearnFeedItem? {
        val existing = dao.getByIdOnce(itemId)?.toDomain() ?: return null
        val quiz = existing.payload.quiz ?: return existing
        if (selectedIndex !in quiz.options.indices) return existing
        val updatedPayload = existing.payload.copy(
            quiz = quiz.copy(selectedIndex = selectedIndex)
        )
        dao.updatePayloadJson(itemId, updatedPayload.toJsonString())
        return existing.copy(payload = updatedPayload)
    }

    suspend fun pruneExpiredCache(nowMs: Long = nowProvider()): Int {
        val cutoff = nowMs - RETENTION_MS
        return dao.pruneExpiredUnsaved(cutoff)
    }

    suspend fun clearConversation(
        nativeLanguage: String,
        targetLanguage: String,
        keepSaved: Boolean
    ) {
        val pairKey = buildLearnLanguagePairKey(nativeLanguage, targetLanguage)
        if (keepSaved) {
            dao.clearUnsavedForPair(pairKey)
        } else {
            dao.clearAllForPair(pairKey)
        }
    }

    suspend fun clearAll() {
        dao.clearAll()
    }

    suspend fun getRecentPhrasesForAntiRepetition(
        nativeLanguage: String,
        targetLanguage: String,
        maxPhrases: Int = MAX_RECENT_PHRASES_FOR_PROMPT
    ): List<String> {
        val pairKey = buildLearnLanguagePairKey(nativeLanguage, targetLanguage)
        val recentEntities = dao.getRecentItemsForPairOnce(pairKey, limit = 60)
        val collected = LinkedHashSet<String>()
        for (entity in recentEntities) {
            val payload = LearnCardPayload.fromJsonString(entity.payloadJson)
            if (payload.targetPhrase.isNotBlank()) collected.add(payload.targetPhrase.trim())
            if (payload.exampleTarget.isNotBlank()) collected.add(payload.exampleTarget.trim())
            payload.visualBoard?.contrastPairs?.forEach { pair ->
                if (pair.naturalText.isNotBlank()) collected.add(pair.naturalText.trim())
            }
            payload.visualBoard?.rows?.forEach { row ->
                if (row.term.isNotBlank()) collected.add(row.term.trim())
            }
            if (collected.size >= maxPhrases) break
        }
        return collected.take(maxPhrases)
    }

    suspend fun getRecentPhotoUrls(
        nativeLanguage: String,
        targetLanguage: String,
        limit: Int = 50
    ): Set<String> {
        val pairKey = buildLearnLanguagePairKey(nativeLanguage, targetLanguage)
        return dao.getRecentItemsForPairOnce(pairKey, limit = limit)
            .mapNotNull { LearnCardPayload.fromJsonString(it.payloadJson).photo?.imageUrl }
            .filter { it.isNotBlank() }
            .toSet()
    }

    private fun LearnFeedEntity.toDomain(): LearnFeedItem = LearnFeedItem(
        id = id,
        nativeLanguage = nativeLanguage,
        targetLanguage = targetLanguage,
        languagePairKey = languagePairKey,
        cefrLevel = LearnLevel.fromStorage(cefrLevel),
        editionDayKey = editionDayKey,
        editionSlot = LearnEditionSlot.fromStorage(editionSlot),
        editionSlotKey = editionSlotKey,
        topicId = topicId,
        blueprintId = blueprintId,
        cardKind = LearnCardKind.fromStorage(cardKind),
        orderInEdition = orderInEdition,
        payload = LearnCardPayload.fromJsonString(payloadJson),
        isSaved = isSaved,
        createdAt = createdAt
    )

    private fun LearnFeedItem.toEntity(): LearnFeedEntity = LearnFeedEntity(
        id = id,
        nativeLanguage = nativeLanguage,
        targetLanguage = targetLanguage,
        languagePairKey = languagePairKey,
        cefrLevel = cefrLevel.code,
        editionDayKey = editionDayKey,
        editionSlot = editionSlot.id,
        editionSlotKey = editionSlotKey,
        topicId = topicId,
        blueprintId = blueprintId,
        cardKind = cardKind.name,
        orderInEdition = orderInEdition,
        payloadJson = payload.toJsonString(),
        isSaved = isSaved,
        createdAt = createdAt
    )
}
