package com.example

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.learn.LearnBlueprint
import com.example.data.learn.LearnCardKind
import com.example.data.learn.LearnCardPayload
import com.example.data.learn.LearnEditionSlot
import com.example.data.learn.LearnFeedItem
import com.example.data.learn.LearnLevel
import com.example.data.learn.LearnMediaType
import com.example.ui.learn.LearnBottomSheet
import com.example.ui.learn.LearnUiState
import com.example.ui.theme.VozVivaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class LearnChannelInfoUiTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private fun buildRichFeed(count: Int = 10): List<LearnFeedItem> {
        val today = LearnEditionSlot.formatDayKey()
        val now = System.currentTimeMillis()
        return (1..count).map { idx ->
            LearnFeedItem(
                id = 1000L + idx,
                nativeLanguage = "pt-BR",
                targetLanguage = "en-US",
                languagePairKey = "pt-BR->en-US",
                cefrLevel = LearnLevel.BEGINNER,
                editionDayKey = today,
                editionSlot = LearnEditionSlot.AFTERNOON,
                editionSlotKey = "${today}_afternoon",
                topicId = "topic_$idx",
                blueprintId = LearnBlueprint.DIALOGUE_AND_CONTRAST.id,
                cardKind = LearnCardKind.EXPRESSION,
                orderInEdition = idx,
                payload = LearnCardPayload(
                    headline = "Expressão diária número $idx",
                    targetPhrase = "Daily expression number $idx",
                    phoneticForNative = "Dêili ikspréshon $idx",
                    nativeTranslation = "Expressão do dia número $idx",
                    exampleTarget = "We use expression $idx in natural conversation every single morning.",
                    exampleTranslation = "Usamos a expressão $idx em conversas naturais toda manhã.",
                    culturalNote = "Nota cultural de contexto para o item $idx.",
                    mediaType = LearnMediaType.NONE
                ),
                isSaved = idx == 1,
                createdAt = now - (count - idx) * 10_000L
            )
        }
    }

    @Test
    fun tappingAvatarOrChannelNameOpensSameDadosDoCanalAndQuickPillIsRemoved() {
        val uiState = LearnUiState(
            nativeLanguage = "pt-BR",
            targetLanguage = "en-US",
            cefrLevel = LearnLevel.BEGINNER,
            feedItems = buildRichFeed(4),
            savedCount = 1,
            dailyGenerationsUsed = 2,
            dailyGenerationsLimit = 12
        )

        composeTestRule.setContent {
            VozVivaTheme {
                LearnBottomSheet(
                    state = uiState,
                    onNavigateBack = {},
                    onRefreshEdition = {},
                    onSelectLanguageAndLevel = { _, _, _ -> },
                    onToggleSearch = {},
                    onUpdateSearchQuery = {},
                    onToggleSavedFilter = {},
                    onClearConversation = {},
                    onSpeakItem = {},
                    onSpeakPhrase = { _, _, _ -> },
                    onToggleSequence = {},
                    onToggleSave = {},
                    onAnswerQuiz = { _, _ -> },
                    onRecoverMedia = {},
                    onOpenLightbox = {},
                    onPracticeWithAna = {},
                    onOpenAnaChat = {},
                    onDismissError = {},
                    onDismissNotice = {}
                )
            }
        }

        // Top-right quick language pill must no longer be present
        composeTestRule.onNodeWithTag("learn_quick_lang_button").assertDoesNotExist()

        // 1) Tap channel avatar -> opens Dados do canal
        composeTestRule.onNodeWithTag("learn_header_avatar").performClick()
        composeTestRule.onNodeWithTag("learn_channel_info_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("Dados do canal").assertIsDisplayed()
        composeTestRule.onNodeWithTag("learn_info_avatar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("learn_info_title").assertIsDisplayed()
        composeTestRule.onNodeWithText("Canal diário • Voz Viva Aprender").assertIsDisplayed()
        composeTestRule.onNodeWithText("10 de 12 restantes", substring = true)
            .performScrollTo()
            .assertIsDisplayed()

        // Return via top bar back button
        composeTestRule.onNodeWithTag("learn_info_back_button").performClick()
        composeTestRule.onNodeWithTag("learn_feed_list").assertIsDisplayed()

        // 2) Tap channel name area -> opens exact same Dados do canal
        composeTestRule.onNodeWithTag("learn_header_title_area").performClick()
        composeTestRule.onNodeWithTag("learn_channel_info_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("learn_info_description_card").assertIsDisplayed()
    }

    @Test
    fun dadosDoCanalActionsAndSelectorsTriggerRealCallbacks() {
        var uiState by mutableStateOf(
            LearnUiState(
                nativeLanguage = "pt-BR",
                targetLanguage = "en-US",
                cefrLevel = LearnLevel.BEGINNER,
                feedItems = buildRichFeed(3),
                savedCount = 1,
                dailyGenerationsUsed = 1,
                dailyGenerationsLimit = 12
            )
        )
        var refreshCalled = false
        var chatCalled = false
        var savedFilterToggled = false
        var lastAppliedTriple: Triple<String, String, LearnLevel>? = null

        composeTestRule.setContent {
            VozVivaTheme {
                LearnBottomSheet(
                    state = uiState,
                    onNavigateBack = {},
                    onRefreshEdition = { refreshCalled = true },
                    onSelectLanguageAndLevel = { nat, tgt, lvl ->
                        lastAppliedTriple = Triple(nat, tgt, lvl)
                        uiState = uiState.copy(nativeLanguage = nat, targetLanguage = tgt, cefrLevel = lvl)
                    },
                    onToggleSearch = {},
                    onUpdateSearchQuery = {},
                    onToggleSavedFilter = {
                        savedFilterToggled = true
                        uiState = uiState.copy(showOnlySaved = !uiState.showOnlySaved)
                    },
                    onClearConversation = {},
                    onSpeakItem = {},
                    onSpeakPhrase = { _, _, _ -> },
                    onToggleSequence = {},
                    onToggleSave = {},
                    onAnswerQuiz = { _, _ -> },
                    onRecoverMedia = {},
                    onOpenLightbox = {},
                    onPracticeWithAna = {},
                    onOpenAnaChat = { chatCalled = true },
                    onDismissError = {},
                    onDismissNotice = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("learn_header_title_area").performClick()
        composeTestRule.onNodeWithTag("learn_channel_info_screen").assertIsDisplayed()

        // Swap languages
        composeTestRule.onNodeWithTag("learn_info_action_swap").performClick()
        assertEquals(Triple("en-US", "pt-BR", LearnLevel.BEGINNER), lastAppliedTriple)

        // Pick a different target language via target language row
        composeTestRule.onNodeWithTag("learn_info_target_lang_row").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("learn_info_picker_target_es-ES").performClick()
        assertEquals(Triple("en-US", "es-ES", LearnLevel.BEGINNER), lastAppliedTriple)

        // Change CEFR level inside Dados do canal
        composeTestRule.onNodeWithTag("learn_info_level_intermediate").performScrollTo().performClick()
        assertEquals(Triple("en-US", "es-ES", LearnLevel.INTERMEDIATE), lastAppliedTriple)

        // Tap Tutora do canal -> opens Chat Ana
        composeTestRule.onNodeWithTag("learn_info_tutor_card").performScrollTo().performClick()
        assertTrue(chatCalled)

        // Re-open Dados do canal and tap Atualizar -> returns to feed and triggers refresh
        composeTestRule.onNodeWithTag("learn_header_avatar").performClick()
        composeTestRule.onNodeWithTag("learn_info_action_refresh").performClick()
        assertTrue(refreshCalled)
        composeTestRule.onNodeWithTag("learn_feed_list").assertIsDisplayed()

        // Re-open and tap Salvos -> activates saved filter and returns to feed
        composeTestRule.onNodeWithTag("learn_header_avatar").performClick()
        composeTestRule.onNodeWithTag("learn_info_action_saved").performClick()
        assertTrue(savedFilterToggled)
        assertTrue(uiState.showOnlySaved)
    }

    @Test
    fun returningFromDadosDoCanalViaSystemBackPreservesFeedScrollPositionWithoutReloading() {
        val uiState = LearnUiState(
            nativeLanguage = "pt-BR",
            targetLanguage = "en-US",
            cefrLevel = LearnLevel.BEGINNER,
            feedItems = buildRichFeed(10),
            savedCount = 1
        )
        var exitedChannel = false

        composeTestRule.setContent {
            VozVivaTheme {
                LearnBottomSheet(
                    state = uiState,
                    onNavigateBack = { exitedChannel = true },
                    onRefreshEdition = {},
                    onSelectLanguageAndLevel = { _, _, _ -> },
                    onToggleSearch = {},
                    onUpdateSearchQuery = {},
                    onToggleSavedFilter = {},
                    onClearConversation = {},
                    onSpeakItem = {},
                    onSpeakPhrase = { _, _, _ -> },
                    onToggleSequence = {},
                    onToggleSave = {},
                    onAnswerQuiz = { _, _ -> },
                    onRecoverMedia = {},
                    onOpenLightbox = {},
                    onPracticeWithAna = {},
                    onOpenAnaChat = {},
                    onDismissError = {},
                    onDismissNotice = {}
                )
            }
        }

        // Scroll to the very first card (away from bottom)
        composeTestRule.onNodeWithTag("learn_feed_list")
            .performScrollToNode(hasTestTag("learn_feed_card_1001"))
        composeTestRule.onNodeWithTag("learn_feed_card_1001").assertIsDisplayed()

        // Open Dados do canal
        composeTestRule.onNodeWithTag("learn_header_title_area").performClick()
        composeTestRule.onNodeWithTag("learn_channel_info_screen").assertIsDisplayed()

        // Press Android system Back button
        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()

        // Must return to feed (NOT exit channel) AND remain scrolled at card 1001
        assertEquals(false, exitedChannel)
        composeTestRule.onNodeWithTag("learn_feed_list").assertIsDisplayed()
        composeTestRule.onNodeWithTag("learn_feed_card_1001").assertIsDisplayed()
    }
}
