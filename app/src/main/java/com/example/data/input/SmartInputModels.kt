package com.example.data.input

import android.graphics.Bitmap

enum class DictationStatus {
    IDLE,
    LISTENING,
    PAUSED
}

sealed interface SmartInputAttachment {
    val id: String
    val displayName: String
    val sizeBytes: Long

    data class ImageAttachment(
        override val id: String,
        override val displayName: String,
        override val sizeBytes: Long,
        val bitmap: Bitmap,
        val widthPx: Int,
        val heightPx: Int
    ) : SmartInputAttachment

    data class AudioAttachment(
        override val id: String,
        override val displayName: String,
        override val sizeBytes: Long,
        val filePath: String,
        val mimeType: String,
        val durationMs: Long
    ) : SmartInputAttachment
}

data class LocalTextHygieneResult(
    val originalText: String,
    val cleanedText: String,
    val duplicateWordsFound: Int = 0,
    val spacingOrPunctuationFixes: Int = 0,
    val capitalizationFixes: Int = 0,
    val dateOrTimeNormalizations: Int = 0,
    val summaryBadges: List<String> = emptyList()
) {
    val hasImprovements: Boolean
        get() = cleanedText != originalText &&
            (duplicateWordsFound > 0 ||
                spacingOrPunctuationFixes > 0 ||
                capitalizationFixes > 0 ||
                dateOrTimeNormalizations > 0)
}

data class SmartInputReviewResult(
    val originalText: String,
    val correctedText: String,
    val reformulatedText: String? = null,
    val changeSummary: String,
    val isAiGenerated: Boolean,
    val badges: List<String> = emptyList()
) {
    val hasChanges: Boolean
        get() = correctedText.trim() != originalText.trim() ||
            (!reformulatedText.isNullOrBlank() && reformulatedText.trim() != originalText.trim())
}

data class SmartInputReviewUiState(
    val isReviewing: Boolean = false,
    val result: SmartInputReviewResult? = null,
    val errorMessage: String? = null
)

data class AudioClipRecordingState(
    val isRecording: Boolean = false,
    val durationMs: Long = 0L,
    val amplitude: Float = 0f,
    val errorMessage: String? = null
)
