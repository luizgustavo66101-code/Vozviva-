package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TranslationDao {

    @Query("SELECT * FROM translations ORDER BY isSaved DESC, timestamp DESC")
    fun getAllTranslations(): Flow<List<TranslationEntity>>

    @Query("SELECT * FROM translations WHERE isSaved = :isSaved ORDER BY timestamp DESC")
    fun getTranslationsBySavedStatus(isSaved: Boolean): Flow<List<TranslationEntity>>

    @Query("SELECT * FROM translations WHERE isSaved = 1 ORDER BY timestamp DESC")
    fun getSavedTranslations(): Flow<List<TranslationEntity>>

    @Query("SELECT * FROM translations WHERE isSaved = 0 ORDER BY timestamp DESC")
    fun getUnsavedTranslations(): Flow<List<TranslationEntity>>

    @Query("SELECT * FROM translations ORDER BY isSaved DESC, timestamp DESC LIMIT :limit")
    fun getRecentTranslations(limit: Int = 50): Flow<List<TranslationEntity>>

    @Query("SELECT * FROM translations WHERE pronunciation IS NULL OR TRIM(pronunciation) = '' ORDER BY isSaved DESC, timestamp DESC")
    suspend fun getTranslationsWithoutPronunciation(): List<TranslationEntity>

    @Query("SELECT * FROM translations ORDER BY isSaved DESC, timestamp DESC")
    suspend fun getAllTranslationsOnce(): List<TranslationEntity>

    @Query("SELECT * FROM translations WHERE isSaved = 1 ORDER BY timestamp DESC")
    suspend fun getSavedTranslationsOnce(): List<TranslationEntity>

    @Query("SELECT * FROM translations WHERE id = :id LIMIT 1")
    suspend fun getByIdOnce(id: Long): TranslationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTranslation(item: TranslationEntity): Long

    @Query("UPDATE translations SET isSaved = :isSaved WHERE id = :id")
    suspend fun updateSavedStatus(id: Long, isSaved: Boolean)

    @Query("UPDATE translations SET pronunciation = :pronunciation WHERE id = :id")
    suspend fun updatePronunciation(id: Long, pronunciation: String)

    @Query("UPDATE translations SET pronunciation = :pronunciation, detectedLanguage = :detectedLanguage, isSaved = :isSaved WHERE id = :id")
    suspend fun updateCloudSyncedFields(
        id: Long,
        pronunciation: String?,
        detectedLanguage: String,
        isSaved: Boolean
    )

    @Query("DELETE FROM translations WHERE isSaved = 0 AND timestamp < :cutoffTimestampMs")
    suspend fun deleteExpiredUnsavedTranslations(cutoffTimestampMs: Long)

    @Query("DELETE FROM translations WHERE isSaved = 0 AND id NOT IN (SELECT id FROM translations WHERE isSaved = 0 ORDER BY timestamp DESC LIMIT :keepCount)")
    suspend fun pruneOldUnsavedTranslations(keepCount: Int = 20)

    @Query("DELETE FROM translations WHERE id NOT IN (SELECT id FROM translations ORDER BY timestamp DESC LIMIT :keepCount)")
    suspend fun pruneOldTranslations(keepCount: Int = 50)

    @Query("DELETE FROM translations WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM translations")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM translations")
    suspend fun getCount(): Int
}
