package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomDictionaryDao {

    @Query("SELECT * FROM custom_dictionary_phrases ORDER BY createdAt DESC, id DESC")
    fun getAllCustomPhrases(): Flow<List<CustomDictionaryEntity>>

    @Query(
        "SELECT * FROM custom_dictionary_phrases " +
            "WHERE LOWER(TRIM(originalText)) = LOWER(TRIM(:originalText)) " +
            "AND LOWER(TRIM(translatedText)) = LOWER(TRIM(:translatedText)) " +
            "LIMIT 1"
    )
    suspend fun findByPair(originalText: String, translatedText: String): CustomDictionaryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomPhrase(item: CustomDictionaryEntity): Long

    @Query("DELETE FROM custom_dictionary_phrases WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM custom_dictionary_phrases")
    suspend fun clearAll()
}
