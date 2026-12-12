package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import com.example.data.local.ChannelPhraseEntry
import com.example.data.local.ChannelPostItem
import com.example.data.local.ChannelPostPayload
import com.example.data.local.ChannelPostType
import com.example.data.local.ChannelUiState
import com.example.data.local.ChannelVideoInfo
import com.example.ui.components.LanguageChannelScreen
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
class LanguageChannelScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun samplePosts(): List<ChannelPostItem> {
        val now = 1_765_480_000_000L
        return listOf(
            ChannelPostItem(
                id = 1L,
                channelLanguage = "en-US",
                postType = ChannelPostType.DIALOGUE_SCENE,
                title = "Recusando um convite de última hora",
                payload = ChannelPostPayload(
                    levelLabel = "A1–A2",
                    badgeLabel = "DIÁLOGO EM CENA",
                    cardTitle = "Recusando um convite de última hora",
                    sectionTitle = "COMO RECUSAR UM CONVITE COM EDUCAÇÃO",
                    entries = listOf(
                        ChannelPhraseEntry("Hey, do you want to grab some coffee?", "Ei, quer tomar um café?", "Rei...", "Colega", false),
                        ChannelPhraseEntry("I'd love to, but I'm swamped right now.", "Eu adoraria, mas estou atolado.", "Aid lâv tu...", "Você", true)
                    ),
                    focusPhrase = ChannelPhraseEntry("I'd love to, but I'm swamped right now.", "Eu adoraria, mas estou atolado.", "Aid lâv tu..."),
                    pronunciationTip = "Atenção ao som de swamped."
                ),
                caption = "",
                mediaSizeLabel = "",
                isMediaLoaded = true,
                userReactionEmoji = "❤️",
                isStarred = false,
                dayKey = "seed_v2",
                createdAt = now - 3600_000L
            ),
            ChannelPostItem(
                id = 2L,
                channelLanguage = "en-US",
                postType = ChannelPostType.NATURAL_VS_LITERAL,
                title = "Tradução literal vs. Como nativos falam",
                payload = ChannelPostPayload(
                    levelLabel = "A1–A2",
                    badgeLabel = "NATURAL × LITERAL",
                    cardTitle = "Tradução literal vs. Como nativos falam",
                    sectionTitle = "EVITE SOAR GROSSEIRO AO DIZER 'NÃO'",
                    entries = listOf(
                        ChannelPhraseEntry(
                            targetPhrase = "I'll pass on this one.",
                            portugueseMeaning = "Vou deixar passar dessa vez.",
                            phoneticGuide = "Ail pés on dis uân",
                            literalAvoid = "I don't want this.",
                            literalAvoidNote = "Soa duro demais"
                        )
                    ),
                    focusPhrase = ChannelPhraseEntry("I'll pass on this one.", "Vou deixar passar dessa vez.", "Ail pés on dis uân")
                ),
                caption = "",
                mediaSizeLabel = "",
                isMediaLoaded = true,
                userReactionEmoji = null,
                isStarred = false,
                dayKey = "seed_v2",
                createdAt = now - 1800_000L
            ),
            ChannelPostItem(
                id = 3L,
                channelLanguage = "en-US",
                postType = ChannelPostType.VIDEO_PRONUNCIATION,
                title = "How to pronounce offer (CORRECTLY)",
                payload = ChannelPostPayload(
                    levelLabel = "A2–B1",
                    badgeLabel = "VÍDEO • PRONÚNCIA",
                    cardTitle = "How to pronounce offer (CORRECTLY)",
                    sectionTitle = "TREINO DE RITMO",
                    focusPhrase = ChannelPhraseEntry("I appreciate the thought, but I can't.", "Agradeço a intenção, mas não posso."),
                    videoInfo = ChannelVideoInfo(
                        title = "How to pronounce offer (CORRECTLY)",
                        channelName = "YouTube • Pronúncia guiada",
                        durationLabel = "10:38",
                        focusWord = "offer",
                        ipaLabel = "/ˈɔː.fər/",
                        searchQuery = "how to pronounce offer english"
                    )
                ),
                caption = "",
                mediaSizeLabel = "",
                isMediaLoaded = true,
                userReactionEmoji = null,
                isStarred = false,
                dayKey = "seed_v2",
                createdAt = now
            )
        )
    }

    @Test
    fun `renders navy header, Professora Ana attribution, dialogue tap-to-speak, sequence play, and Conversar com a Ana footer`() {
        var spokenText: String? = null
        var sequencePostId: Long? = null
        var openedAnaChat = false
        var practicedPostId: Long? = null

        val uiState = ChannelUiState(
            activeChannelLanguage = "en-US",
            posts = samplePosts()
        )

        composeTestRule.setContent {
            VozVivaTheme {
                LanguageChannelScreen(
                    state = uiState,
                    onSelectChannelLanguage = {},
                    onRequestNewPost = {},
                    onSelectPost = {},
                    onToggleReaction = { _, _ -> },
                    onOpenReactionSheet = {},
                    onToggleStar = {},
                    onSavePostToDictionary = {},
                    onSpeakPhrase = { _, text, _ -> spokenText = text },
                    onToggleSpeakPost = {},
                    onToggleSpeakSequence = { post -> sequencePostId = post.id },
                    onOpenFullscreenCard = {},
                    onPracticeWithAna = { post -> practicedPostId = post.id },
                    onOpenAnaChat = { openedAnaChat = true },
                    onToggleFilterStarred = {},
                    onDismissError = {},
                    onDismissNotice = {},
                    onNavigateBack = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("language_channel_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("INGLÊS 24H POR DIA").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("~ Professora Ana")[0].assertIsDisplayed()

        // Tap individual phrase bubble inside Dialogue card
        composeTestRule.onNodeWithTag("channel_phrase_tap_1_0").performClick()
        assertEquals("Hey, do you want to grab some coffee?", spokenText)

        // Tap sequence play button
        composeTestRule.onNodeWithTag("channel_sequence_btn_1").performClick()
        assertEquals(1L, sequencePostId)

        // Tap Practice with Ana action on post 1
        composeTestRule.onNodeWithTag("channel_feed_list")
            .performScrollToNode(hasTestTag("channel_post_practice_1"))
        composeTestRule.onNodeWithTag("channel_post_practice_1").performClick()
        assertEquals(1L, practicedPostId)

        // Tap footer Conversar com a Ana CTA
        composeTestRule.onNodeWithTag("channel_chat_with_ana_button").performClick()
        assertTrue(openedAnaChat)
    }

    @Test
    fun `tapping Natural vs Literal card opens interactive fullscreen lightbox and tapping item speaks`() {
        var spokenText: String? = null
        var state by mutableStateOf(
            ChannelUiState(
                activeChannelLanguage = "en-US",
                posts = samplePosts()
            )
        )

        composeTestRule.setContent {
            VozVivaTheme {
                LanguageChannelScreen(
                    state = state,
                    onSelectChannelLanguage = {},
                    onRequestNewPost = {},
                    onSelectPost = {},
                    onToggleReaction = { _, _ -> },
                    onOpenReactionSheet = {},
                    onToggleStar = {},
                    onSavePostToDictionary = {},
                    onSpeakPhrase = { _, text, _ -> spokenText = text },
                    onToggleSpeakPost = {},
                    onToggleSpeakSequence = {},
                    onOpenFullscreenCard = { id -> state = state.copy(fullscreenCardPostId = id) },
                    onPracticeWithAna = {},
                    onOpenAnaChat = {},
                    onToggleFilterStarred = {},
                    onDismissError = {},
                    onDismissNotice = {},
                    onNavigateBack = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("channel_feed_list")
            .performScrollToNode(hasTestTag("channel_post_bubble_2"))
        composeTestRule.onNodeWithTag("channel_natural_expand_2").performClick()
        composeTestRule.onNodeWithTag("channel_natural_fullscreen_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithText("Toque em qualquer item do quadro para ouvir a pronúncia.").assertIsDisplayed()
        composeTestRule.onNodeWithTag("channel_natural_fullscreen_item_2_0").performClick()
        assertEquals("I'll pass on this one.", spokenText)
    }

    @Test
    fun `long press shows contextual selection bar and floating emoji reaction bar`() {
        var state by mutableStateOf(
            ChannelUiState(
                activeChannelLanguage = "en-US",
                posts = samplePosts()
            )
        )
        var reactedEmoji: String? = null

        composeTestRule.setContent {
            VozVivaTheme {
                LanguageChannelScreen(
                    state = state,
                    onSelectChannelLanguage = {},
                    onRequestNewPost = {},
                    onSelectPost = { id -> state = state.copy(selectedPostId = id) },
                    onToggleReaction = { _, emoji ->
                        reactedEmoji = emoji
                        state = state.copy(selectedPostId = null)
                    },
                    onOpenReactionSheet = {},
                    onToggleStar = {},
                    onSavePostToDictionary = {},
                    onSpeakPhrase = { _, _, _ -> },
                    onToggleSpeakPost = {},
                    onToggleSpeakSequence = {},
                    onOpenFullscreenCard = {},
                    onPracticeWithAna = {},
                    onOpenAnaChat = {},
                    onToggleFilterStarred = {},
                    onDismissError = {},
                    onDismissNotice = {},
                    onNavigateBack = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("channel_post_bubble_1")
            .performTouchInput { longClick() }

        composeTestRule.onNodeWithTag("channel_selection_top_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("channel_quick_reaction_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("channel_react_emoji_👍").performClick()

        assertEquals("👍", reactedEmoji)
    }

    @Test
    fun `in-channel flag language switcher opens and selects another language`() {
        var selectedLanguage: String? = null
        val uiState = ChannelUiState(
            activeChannelLanguage = "en-US",
            posts = samplePosts()
        )

        composeTestRule.setContent {
            VozVivaTheme {
                LanguageChannelScreen(
                    state = uiState,
                    onSelectChannelLanguage = { selectedLanguage = it },
                    onRequestNewPost = {},
                    onSelectPost = {},
                    onToggleReaction = { _, _ -> },
                    onOpenReactionSheet = {},
                    onToggleStar = {},
                    onSavePostToDictionary = {},
                    onSpeakPhrase = { _, _, _ -> },
                    onToggleSpeakPost = {},
                    onToggleSpeakSequence = {},
                    onOpenFullscreenCard = {},
                    onPracticeWithAna = {},
                    onOpenAnaChat = {},
                    onToggleFilterStarred = {},
                    onDismissError = {},
                    onDismissNotice = {},
                    onNavigateBack = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("channel_switch_language_button").performClick()
        composeTestRule.onNodeWithTag("channel_language_switcher_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("channel_lang_option_es").performClick()

        assertTrue("Selected language should be Spanish", selectedLanguage?.startsWith("es") == true)
    }
}
