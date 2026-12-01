package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "translations")
data class TranslationEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val originalText: String,
    val translatedText: String,
    val pronunciation: String? = null,
    val sourceLanguage: String = "auto",
    val targetLanguage: String = "en",
    val detectedLanguage: String = "Detectado",
    val timestamp: Long = System.currentTimeMillis(),
    val isSaved: Boolean = false
)
