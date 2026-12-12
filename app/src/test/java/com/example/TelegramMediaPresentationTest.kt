package com.example

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import com.example.data.learn.LearnBlueprint
import com.example.data.learn.LearnCardKind
import com.example.data.learn.LearnCardPayload
import com.example.data.learn.LearnEditionSlot
import com.example.data.learn.LearnEditorialPalette
import com.example.data.learn.LearnFeedItem
import com.example.data.learn.LearnLevel
import com.example.data.learn.LearnMediaType
import com.example.data.learn.LearnPhotoAttribution
import com.example.data.learn.LearnThemeConfig
import com.example.data.learn.LearnVideoMeta
import com.example.data.learn.LearnVisualBoardData
import com.example.data.learn.LearnVisualFormat
import com.example.data.learn.LearnVocabRow
import com.example.ui.learn.LearnFeedMessageBubble
import com.example.ui.learn.LearnLightboxTarget
import com.example.ui.learn.LearnThemeCatalog
import com.example.ui.learn.calculateTelegramMediaSize
import com.example.ui.learn.isTelegramFullBleedMediaPost
import com.example.ui.theme.VozVivaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class TelegramMediaPresentationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun calculateTelegramMediaSize_preserves16x9LandscapeProportion() {
        val dims = calculateTelegramMediaSize(
            availableWidthPx = 1080f,
            intrinsicWidthPx = 1920f,
            intrinsicHeightPx = 1080f,
            density = 3f
        )
        assertEquals(1080f, dims.displayWidthPx, 0.5f)
        assertEquals(607.5f, dims.displayHeightPx, 0.5f)
        assertFalse(dims.isSmallMedia)
        assertFalse(dims.requiresCrop)
    }

    @Test
    fun calculateTelegramMediaSize_preservesSquare1x1Proportion() {
        val dims = calculateTelegramMediaSize(
            availableWidthPx = 1080f,
            intrinsicWidthPx = 1200f,
            intrinsicHeightPx = 1200f,
            density = 3f
        )
        assertEquals(1080f, dims.displayWidthPx, 0.5f)
        assertEquals(1080f, dims.displayHeightPx, 0.5f)
        assertFalse(dims.isSmallMedia)
        assertFalse(dims.requiresCrop)
    }

    @Test
    fun calculateTelegramMediaSize_preservesPortraitWithinLimitAndClampsExtremeTall() {
        val balancedPortrait = calculateTelegramMediaSize(
            availableWidthPx = 900f,
            intrinsicWidthPx = 1200f,
            intrinsicHeightPx = 1500f,
            density = 3f
        )
        assertEquals(900f, balancedPortrait.displayWidthPx, 0.5f)
        assertEquals(1125f, balancedPortrait.displayHeightPx, 0.5f)
        assertFalse(balancedPortrait.requiresCrop)

        val extremeTall = calculateTelegramMediaSize(
            availableWidthPx = 1080f,
            intrinsicWidthPx = 1080f,
            intrinsicHeightPx = 3000f,
            density = 3f
        )
        assertEquals(1080f, extremeTall.displayWidthPx, 0.5f)
        assertEquals(1260f, extremeTall.displayHeightPx, 0.5f) // 420dp * 3f
        assertTrue(extremeTall.requiresCrop)
    }

    @Test
    fun calculateTelegramMediaSize_clampsUltraWideBannerToMinimumHeight() {
        val dims = calculateTelegramMediaSize(
            availableWidthPx = 1080f,
            intrinsicWidthPx = 2400f,
            intrinsicHeightPx = 400f,
            density = 3f
        )
        assertEquals(1080f, dims.displayWidthPx, 0.5f)
        assertEquals(420f, dims.displayHeightPx, 0.5f) // 140dp * 3f
        assertFalse(dims.isSmallMedia)
        assertTrue(dims.requiresCrop)
    }

    @Test
    fun calculateTelegramMediaSize_neverUpscalesSmallImages() {
        val smallDims = calculateTelegramMediaSize(
            availableWidthPx = 1080f,
            intrinsicWidthPx = 160f,
            intrinsicHeightPx = 120f,
            density = 3f
        )
        assertEquals(160f, smallDims.displayWidthPx, 0.5f)
        assertEquals(120f, smallDims.displayHeightPx, 0.5f)
        assertTrue(smallDims.isSmallMedia)
        assertFalse(smallDims.requiresCrop)

        val narrowTallSmall = calculateTelegramMediaSize(
            availableWidthPx = 1080f,
            intrinsicWidthPx = 300f,
            intrinsicHeightPx = 2000f,
            density = 3f
        )
        assertTrue(narrowTallSmall.isSmallMedia)
        assertEquals(1260f, narrowTallSmall.displayHeightPx, 0.5f)
        assertEquals(189f, narrowTallSmall.displayWidthPx, 0.5f)
        assertFalse(narrowTallSmall.requiresCrop)
    }

    @Test
    fun isTelegramFullBleedMediaPost_matchesOnlyPhotoVideoAndExistingAiImage() {
        val photoItem = sampleWikimediaPhotoItem()
        val videoItem = sampleYouTubeVideoItem()
        val boardItem = sampleVisualBoardItem()

        assertTrue(photoItem.isTelegramFullBleedMediaPost())
        assertTrue(videoItem.isTelegramFullBleedMediaPost())
        assertFalse(boardItem.isTelegramFullBleedMediaPost())
    }

    @Test
    fun wikimediaPhotoBubble_removesFooterBarShowsTopRightLinkAndOpensLightbox() {
        val item = sampleWikimediaPhotoItem()
        var openedLightbox: LearnLightboxTarget? = null
        val theme = LearnThemeCatalog.resolve(LearnThemeConfig())

        composeTestRule.setContent {
            VozVivaTheme {
                LearnFeedMessageBubble(
                    item = item,
                    showSenderHeader = true,
                    theme = theme,
                    isSpeakingItem = false,
                    isLoadingAudio = false,
                    isRecoveringMedia = false,
                    activePhraseKey = null,
                    isSequencePlaying = false,
                    activeSequenceIndex = -1,
                    onSpeakItem = {},
                    onSpeakPhrase = { _, _ -> },
                    onToggleSequence = {},
                    onToggleSave = {},
                    onAnswerQuiz = {},
                    onRecoverMedia = {},
                    onOpenLightbox = { openedLightbox = it },
                    onPracticeWithAna = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("learn_photo_card_201").assertIsDisplayed()
        composeTestRule.onNodeWithTag("learn_photo_external_201").assertIsDisplayed()
        composeTestRule.onNodeWithText("Café da manhã em Londres").assertIsDisplayed()
        composeTestRule.onNodeWithText("Could I get a flat white, please?", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Posso pedir um flat white, por favor?", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("learn_action_listen_201").assertIsDisplayed()
        composeTestRule.onNodeWithTag("learn_action_save_201").assertIsDisplayed()

        // Old separate attribution footer bar must not be rendered inside the bubble
        composeTestRule.onNodeWithText("Fonte", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("CC BY-SA 4.0", substring = true).assertDoesNotExist()

        // Tapping photo opens Lightbox with full Wikimedia attribution preserved
        composeTestRule.onNodeWithTag("learn_photo_card_201").performTouchInput {
            click(Offset(24f, 24f))
        }
        assertTrue(openedLightbox is LearnLightboxTarget.Image)
        val imgTarget = openedLightbox as LearnLightboxTarget.Image
        assertEquals("Jane Photographer", imgTarget.author)
        assertEquals("CC BY-SA 4.0", imgTarget.license)
    }

    @Test
    fun youtubeVideoBubble_removesBannerAndFooterBarShowsTopRightLinkAndPreservesBody() {
        val item = sampleYouTubeVideoItem()
        val theme = LearnThemeCatalog.resolve(LearnThemeConfig())

        composeTestRule.setContent {
            VozVivaTheme {
                LearnFeedMessageBubble(
                    item = item,
                    showSenderHeader = false,
                    theme = theme,
                    isSpeakingItem = false,
                    isLoadingAudio = false,
                    isRecoveringMedia = false,
                    activePhraseKey = null,
                    isSequencePlaying = false,
                    activeSequenceIndex = -1,
                    onSpeakItem = {},
                    onSpeakPhrase = { _, _ -> },
                    onToggleSequence = {},
                    onToggleSave = {},
                    onAnswerQuiz = {},
                    onRecoverMedia = {},
                    onOpenLightbox = {},
                    onPracticeWithAna = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("learn_video_card_202").assertIsDisplayed()
        composeTestRule.onNodeWithTag("learn_video_external_202").assertIsDisplayed()
        composeTestRule.onNodeWithText("3:42").assertIsDisplayed()
        composeTestRule.onNodeWithText("Entonação natural em perguntas").assertIsDisplayed()
        composeTestRule.onNodeWithText("How's it going today?", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("learn_action_listen_202").assertIsDisplayed()

        // Old heavy overlay badge & separate shaded footer must not exist
        composeTestRule.onNodeWithText("PRONÚNCIA EM VÍDEO").assertDoesNotExist()
        composeTestRule.onNodeWithText("BUSCA YOUTUBE").assertDoesNotExist()
        composeTestRule.onNodeWithText("Ver no YouTube").assertDoesNotExist()
    }

    private fun sampleWikimediaPhotoItem(): LearnFeedItem {
        val today = LearnEditionSlot.formatDayKey()
        return LearnFeedItem(
            id = 201L,
            nativeLanguage = "pt-BR",
            targetLanguage = "en-US",
            languagePairKey = "pt-BR->en-US",
            cefrLevel = LearnLevel.BEGINNER,
            editionDayKey = today,
            editionSlot = LearnEditionSlot.MORNING,
            editionSlotKey = "${today}_morning",
            topicId = "coffee_order",
            blueprintId = LearnBlueprint.DIALOGUE_AND_CONTRAST.id,
            cardKind = LearnCardKind.EXPRESSION,
            orderInEdition = 0,
            payload = LearnCardPayload(
                headline = "Café da manhã em Londres",
                targetPhrase = "Could I get a flat white, please?",
                phoneticForNative = "Cud ai guét a flét uáit, plíz?",
                nativeTranslation = "Posso pedir um flat white, por favor?",
                mediaType = LearnMediaType.WIKIMEDIA_PHOTO,
                photo = LearnPhotoAttribution(
                    imageUrl = "https://upload.wikimedia.org/wikipedia/commons/sample.jpg",
                    thumbUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/sample.jpg",
                    author = "Jane Photographer",
                    licenseShortName = "CC BY-SA 4.0",
                    sourceUrl = "https://commons.wikimedia.org/wiki/File:Sample.jpg"
                )
            ),
            isSaved = false,
            createdAt = System.currentTimeMillis()
        )
    }

    private fun sampleYouTubeVideoItem(): LearnFeedItem {
        val today = LearnEditionSlot.formatDayKey()
        return LearnFeedItem(
            id = 202L,
            nativeLanguage = "pt-BR",
            targetLanguage = "en-US",
            languagePairKey = "pt-BR->en-US",
            cefrLevel = LearnLevel.INTERMEDIATE,
            editionDayKey = today,
            editionSlot = LearnEditionSlot.EVENING,
            editionSlotKey = "${today}_evening",
            topicId = "intonation_questions",
            blueprintId = LearnBlueprint.DIALOGUE_AND_CONTRAST.id,
            cardKind = LearnCardKind.VIDEO,
            orderInEdition = 1,
            payload = LearnCardPayload(
                headline = "Entonação natural em perguntas",
                targetPhrase = "How's it going today?",
                phoneticForNative = "Háuz it gôuin tudêi?",
                nativeTranslation = "Como estão as coisas hoje?",
                mediaType = LearnMediaType.YOUTUBE_VIDEO,
                video = LearnVideoMeta(
                    videoId = "abc123xyz",
                    title = "Natural English Question Intonation",
                    channelTitle = "English Coach",
                    thumbnailUrl = "https://i.ytimg.com/vi/abc123xyz/hqdefault.jpg",
                    watchUrl = "https://www.youtube.com/watch?v=abc123xyz",
                    durationLabel = "3:42"
                )
            ),
            isSaved = false,
            createdAt = System.currentTimeMillis()
        )
    }

    private fun sampleVisualBoardItem(): LearnFeedItem {
        val today = LearnEditionSlot.formatDayKey()
        return LearnFeedItem(
            id = 203L,
            nativeLanguage = "pt-BR",
            targetLanguage = "en-US",
            languagePairKey = "pt-BR->en-US",
            cefrLevel = LearnLevel.BEGINNER,
            editionDayKey = today,
            editionSlot = LearnEditionSlot.AFTERNOON,
            editionSlotKey = "${today}_afternoon",
            topicId = "vocab_board",
            blueprintId = LearnBlueprint.SPATIAL_AND_MINDMAP.id,
            cardKind = LearnCardKind.VOCABULARY,
            orderInEdition = 2,
            payload = LearnCardPayload(
                headline = "Vocabulário visual",
                targetPhrase = "Around the corner",
                nativeTranslation = "Logo ali na esquina",
                mediaType = LearnMediaType.VISUAL_BOARD,
                visualBoard = LearnVisualBoardData(
                    format = LearnVisualFormat.ILLUSTRATED_VOCAB,
                    palette = LearnEditorialPalette.WARM_CREAM,
                    badgeLabel = "VOCABULÁRIO",
                    boardTitle = "No bairro",
                    rows = listOf(LearnVocabRow("corner", "esquina", "córner"))
                )
            ),
            isSaved = false,
            createdAt = System.currentTimeMillis()
        )
    }
}
