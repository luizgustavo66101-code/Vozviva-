package com.example.ui.learn

import com.example.data.learn.LearnFeedItem
import com.example.data.learn.LearnLevel
import com.example.data.learn.LearnPreferences
import com.example.data.learn.LearnThemeConfig
import com.example.data.learn.LearnVisualBoardData

sealed interface LearnLightboxTarget {
    data class Image(
        val title: String,
        val model: Any,
        val author: String = "",
        val license: String = "",
        val sourceUrl: String = ""
    ) : LearnLightboxTarget

    data class VisualBoard(
        val item: LearnFeedItem,
        val board: LearnVisualBoardData
    ) : LearnLightboxTarget
}

data class LearnUiState(
    val nativeLanguage: String = "pt-BR",
    val targetLanguage: String = "en-US",
    val cefrLevel: LearnLevel = LearnLevel.BEGINNER,
    val themeConfig: LearnThemeConfig = LearnThemeConfig(),
    val feedItems: List<LearnFeedItem> = emptyList(),
    val savedCount: Int = 0,
    val isSearchActive: Boolean = false,
    val searchQuery: String = "",
    val showOnlySaved: Boolean = false,
    val isSyncingEdition: Boolean = false,
    val isManualRefreshing: Boolean = false,
    val recoveringItemIds: Set<Long> = emptySet(),
    val speakingItemId: Long? = null,
    val loadingAudioItemId: Long? = null,
    val activePhraseKey: String? = null,
    val activeSequenceItemId: Long? = null,
    val activeSequenceIndex: Int = -1,
    val audioFallbackNotice: String? = null,
    val errorMessage: String? = null,
    val noticeMessage: String? = null,
    val lightboxTarget: LearnLightboxTarget? = null,
    val dailyGenerationsUsed: Int = 0,
    val dailyGenerationsLimit: Int = LearnPreferences.MAX_DAILY_FEED_GENERATIONS
)
