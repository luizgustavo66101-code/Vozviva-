package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.example.data.learn.*
import com.example.ui.learn.LearnBottomSheet
import com.example.ui.learn.LearnLightboxTarget
import com.example.ui.learn.LearnUiState
import com.example.ui.learn.extractLearnSequencePhrases
import com.example.ui.theme.VozVivaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class LearnBottomSheetUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleFeedItems(): List<LearnFeedItem> {
        val today = LearnEditionSlot.formatDayKey()
        val now = System.currentTimeMillis()
        return listOf(
            LearnFeedItem(
                id = 101L,
                nativeLanguage = "pt-BR",
                targetLanguage = "en-US",
                languagePairKey = "pt-BR->en-US",
                cefrLevel = LearnLevel.BEGINNER,
                editionDayKey = today,
                editionSlot = LearnEditionSlot.AFTERNOON,
                editionSlotKey = "${today}_afternoon",
                topicId = "afternoon_decline_invite",
                blueprintId = LearnBlueprint.DIALOGUE_AND_CONTRAST.id,
                cardKind = LearnCardKind.DIALOGUE,
                orderInEdition = 0,
                payload = LearnCardPayload(
                    headline = "Recusando um convite com educação",
                    targetPhrase = "I'm swamped right now.",
                    phoneticForNative = "Aim suômpt rait náu",
                    ipa = "/aɪm swɑːmpt raɪt naʊ/",
                    nativeTranslation = "Estou atolado agora.",
                    mediaType = LearnMediaType.VISUAL_BOARD,
                    visualBoard = LearnVisualBoardData(
                        format = LearnVisualFormat.DIALOGUE_SCENE,
                        palette = LearnEditorialPalette.EDITORIAL_DARK,
                        badgeLabel = "DIÁLOGO EM CENA",
                        boardTitle = "Convite de última hora",
                        dialogueLines = listOf(
                            LearnDialogueLine("Colega", false, "Grab coffee?", "Gréb cófi?", "", "Vamos tomar um café?"),
                            LearnDialogueLine("Você", true, "I'm swamped right now.", "Aim suômpt rait náu", "", "Estou atolado agora.")
                        )
                    )
                ),
                isSaved = false,
                createdAt = now - 30_000L
            ),
            LearnFeedItem(
                id = 102L,
                nativeLanguage = "pt-BR",
                targetLanguage = "en-US",
                languagePairKey = "pt-BR->en-US",
                cefrLevel = LearnLevel.BEGINNER,
                editionDayKey = today,
                editionSlot = LearnEditionSlot.AFTERNOON,
                editionSlotKey = "${today}_afternoon",
                topicId = "spatial_directions",
                blueprintId = LearnBlueprint.SPATIAL_AND_MINDMAP.id,
                cardKind = LearnCardKind.VOCABULARY,
                orderInEdition = 1,
                payload = LearnCardPayload(
                    headline = "Preposições de lugar no dia a dia",
                    targetPhrase = "Right between the cafés",
                    nativeTranslation = "Bem entre os cafés",
                    mediaType = LearnMediaType.VISUAL_BOARD,
                    visualBoard = LearnVisualBoardData(
                        format = LearnVisualFormat.PREPOSITION_DIAGRAM,
                        palette = LearnEditorialPalette.WARM_CREAM,
                        badgeLabel = "MAPA ESPACIAL",
                        boardTitle = "Onde está o objeto?",
                        rows = listOf(
                            LearnVocabRow("in", "dentro", "in", "/ɪn/", SpatialPose.IN),
                            LearnVocabRow("between", "entre", "bituín", "/bɪˈtwiːn/", SpatialPose.BETWEEN)
                        )
                    )
                ),
                isSaved = true,
                createdAt = now - 20_000L
            ),
            LearnFeedItem(
                id = 103L,
                nativeLanguage = "pt-BR",
                targetLanguage = "en-US",
                languagePairKey = "pt-BR->en-US",
                cefrLevel = LearnLevel.BEGINNER,
                editionDayKey = today,
                editionSlot = LearnEditionSlot.AFTERNOON,
                editionSlotKey = "${today}_afternoon",
                topicId = "afternoon_decline_invite",
                blueprintId = LearnBlueprint.DIALOGUE_AND_CONTRAST.id,
                cardKind = LearnCardKind.CHALLENGE,
                orderInEdition = 2,
                payload = LearnCardPayload(
                    headline = "Qual resposta soa mais natural?",
                    mediaType = LearnMediaType.NONE,
                    quiz = LearnQuizData(
                        question = "Como recusar um convite com simpatia?",
                        options = listOf(
                            "No, I don't want.",
                            "I'd love to, maybe next time!",
                            "Never ask me."
                        ),
                        correctIndex = 1,
                        explanation = "'I'd love to, maybe next time!' mantém cordialidade e soa 100% nativo."
                    )
                ),
                isSaved = false,
                createdAt = now - 10_000L
            )
        )
    }

    @Test
    fun `renders visual boards, slot pill, action pills, and triggers quiz feedback`() {
        var uiState by mutableStateOf(
            LearnUiState(
                nativeLanguage = "pt-BR",
                targetLanguage = "en-US",
                cefrLevel = LearnLevel.BEGINNER,
                feedItems = sampleFeedItems(),
                savedCount = 1
            )
        )
        var practicedItem: LearnFeedItem? = null
        var spokeItemId: Long? = null
        var toggledSaveId: Long? = null

        composeTestRule.setContent {
            VozVivaTheme {
                LearnBottomSheet(
                    state = uiState,
                    onNavigateBack = {},
                    onRefreshEdition = {},
                    onSelectLanguageAndLevel = { _, _, _ -> },
                    onToggleSearch = { uiState = uiState.copy(isSearchActive = !uiState.isSearchActive) },
                    onUpdateSearchQuery = { q -> uiState = uiState.copy(searchQuery = q) },
                    onToggleSavedFilter = { uiState = uiState.copy(showOnlySaved = !uiState.showOnlySaved) },
                    onClearConversation = {},
                    onSpeakItem = { spokeItemId = it.id },
                    onSpeakPhrase = { _, _, _ -> },
                    onToggleSequence = {},
                    onToggleSave = { toggledSaveId = it },
                    onAnswerQuiz = { itemId, selectedIdx ->
                        uiState = uiState.copy(
                            feedItems = uiState.feedItems.map { item ->
                                if (item.id == itemId && item.payload.quiz != null) {
                                    item.copy(
                                        payload = item.payload.copy(
                                            quiz = item.payload.quiz.copy(selectedIndex = selectedIdx)
                                        )
                                    )
                                } else item
                            }
                        )
                    },
                    onRecoverMedia = {},
                    onOpenLightbox = { target -> uiState = uiState.copy(lightboxTarget = target) },
                    onPracticeWithAna = { practicedItem = it },
                    onOpenAnaChat = {},
                    onDismissError = {},
                    onDismissNotice = {}
                )
            }
        }

        // Read-only footer CTA is always visible
        composeTestRule.onNodeWithTag("learn_footer_chat_cta").assertIsDisplayed()

        // Quiz card (last item, auto-scrolled to bottom): answer option 1 and check feedback appears
        composeTestRule.onNodeWithTag("learn_quiz_option_103_1").performClick()
        composeTestRule.onNodeWithTag("learn_quiz_feedback_103").assertIsDisplayed()

        // Scroll slightly down after feedback expansion so bottom action pills are clear of footer
        composeTestRule.onNodeWithTag("learn_feed_list").performTouchInput { swipeUp() }

        // Action pills on quiz card work
        composeTestRule.onNodeWithTag("learn_action_save_103").performClick()
        assertEquals(103L, toggledSaveId)

        composeTestRule.onNodeWithTag("learn_action_practice_103").performClick()
        assertEquals(103L, practicedItem?.id)

        // Scroll up to spatial preposition board and open Lightbox
        composeTestRule.onNodeWithTag("learn_feed_list")
            .performScrollToNode(hasTestTag("learn_feed_card_102"))
        composeTestRule.onNodeWithTag("learn_visual_board_preposition_diagram_102").assertIsDisplayed()
        composeTestRule.onNodeWithTag("learn_board_expand_102").performClick()
        composeTestRule.onNodeWithTag("learn_media_lightbox").assertIsDisplayed()
        composeTestRule.onNodeWithTag("learn_lightbox_close").performClick()

        // Scroll up to dialogue card and tap Ouvir
        composeTestRule.onNodeWithTag("learn_feed_list")
            .performScrollToNode(hasTestTag("learn_feed_card_101"))
        composeTestRule.onNodeWithTag("learn_visual_board_dialogue_scene_101").assertIsDisplayed()
        composeTestRule.onNodeWithTag("learn_action_listen_101").performClick()
        assertEquals(101L, spokeItemId)
    }

    @Test
    fun `inline search filters feed items and clear dialog respects keepSaved checkbox`() {
        var uiState by mutableStateOf(
            LearnUiState(
                feedItems = sampleFeedItems(),
                savedCount = 1
            )
        )
        var clearedKeepSaved: Boolean? = null

        composeTestRule.setContent {
            VozVivaTheme {
                LearnBottomSheet(
                    state = uiState,
                    onNavigateBack = {},
                    onRefreshEdition = {},
                    onSelectLanguageAndLevel = { _, _, _ -> },
                    onToggleSearch = {
                        val next = !uiState.isSearchActive
                        uiState = uiState.copy(isSearchActive = next, searchQuery = if (next) uiState.searchQuery else "")
                    },
                    onUpdateSearchQuery = { q -> uiState = uiState.copy(searchQuery = q) },
                    onToggleSavedFilter = {},
                    onClearConversation = { keepSaved -> clearedKeepSaved = keepSaved },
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

        // Open overflow menu -> Search
        composeTestRule.onNodeWithTag("learn_overflow_button").performClick()
        composeTestRule.onNodeWithTag("learn_menu_search").performClick()
        composeTestRule.onNodeWithTag("learn_search_input").performTextInput("between")

        // Only spatial card 102 matches "between"
        composeTestRule.onNodeWithTag("learn_feed_card_102").assertIsDisplayed()
        composeTestRule.onNodeWithTag("learn_feed_card_103").assertDoesNotExist()

        // Close search and test Clear dialog keeping saved
        composeTestRule.onNodeWithTag("learn_search_close").performClick()
        composeTestRule.onNodeWithTag("learn_overflow_button").performClick()
        composeTestRule.onNodeWithTag("learn_menu_clear").performClick()
        composeTestRule.onNodeWithTag("learn_clear_confirm_button").performClick()
        assertEquals(true, clearedKeepSaved)
    }

    @Test
    fun `extractLearnSequencePhrases maps dialogue and preposition boards accurately`() {
        val items = sampleFeedItems()
        val dialogueSeq = extractLearnSequencePhrases(items[0])
        assertEquals(listOf("Grab coffee?", "I'm swamped right now."), dialogueSeq)

        val prepSeq = extractLearnSequencePhrases(items[1])
        assertEquals(listOf("in", "between"), prepSeq)

        assertNotNull(LearnLightboxTarget.VisualBoard(items[0], items[0].payload.visualBoard!!))
        assertTrue(items[1].isSaved)
        assertFalse(items[0].isSaved)
    }
}
