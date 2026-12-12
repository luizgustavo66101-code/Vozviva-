package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.example.data.model.TranslationStatus
import com.example.ui.components.FloatingCaptionCard
import com.example.ui.theme.VozVivaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FloatingCaptionCardTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `empty state shows clickable language pills, divider swap, and muted action buttons`() {
        var sourceClicks = 0
        var targetClicks = 0
        var swapClicks = 0
        var historyClicks = 0

        composeTestRule.setContent {
            VozVivaTheme {
                FloatingCaptionCard(
                    originalText = "",
                    translatedText = "",
                    status = TranslationStatus.IDLE,
                    sourceLang = "pt-BR",
                    targetLang = "en-US",
                    onSwapLanguages = { swapClicks++ },
                    onOpenSourcePicker = { sourceClicks++ },
                    onOpenTargetPicker = { targetClicks++ },
                    onOpenHistory = { historyClicks++ }
                )
            }
        }

        composeTestRule.onNodeWithText("🇧🇷 PT").assertIsDisplayed()
        composeTestRule.onNodeWithText("🇺🇸 EN").assertIsDisplayed()
        composeTestRule.onNodeWithText("Original (Português)").assertDoesNotExist()
        composeTestRule.onNodeWithText("Tradução (Inglês)").assertDoesNotExist()

        composeTestRule.onNodeWithTag("voice_source_lang_btn").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("voice_target_lang_btn").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("voice_swap_languages_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("Ver Histórico").assertIsDisplayed().performClick()

        composeTestRule.onNodeWithTag("speak_translation_button").assertIsDisplayed().assertIsNotEnabled()
        composeTestRule.onNodeWithTag("copy_translation_button").assertIsDisplayed().assertIsNotEnabled()
        composeTestRule.onNodeWithTag("btn_save_voice_translation").assertIsDisplayed().assertIsNotEnabled()

        assertEquals(1, sourceClicks)
        assertEquals(1, targetClicks)
        assertEquals(1, swapClicks)
        assertEquals(1, historyClicks)
    }

    @Test
    fun `language pills update compact flag and code dynamically when languages change`() {
        var source by mutableStateOf("pt-BR")
        var target by mutableStateOf("en-US")

        composeTestRule.setContent {
            VozVivaTheme {
                FloatingCaptionCard(
                    originalText = "",
                    translatedText = "",
                    status = TranslationStatus.IDLE,
                    sourceLang = source,
                    targetLang = target,
                    onOpenHistory = {}
                )
            }
        }

        composeTestRule.onNodeWithText("🇧🇷 PT").assertIsDisplayed()
        composeTestRule.onNodeWithText("🇺🇸 EN").assertIsDisplayed()

        source = "es-ES"
        target = "fr-FR"
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("🇪🇸 ES").assertIsDisplayed()
        composeTestRule.onNodeWithText("🇫🇷 FR").assertIsDisplayed()
    }

    @Test
    fun `populated state renders original and translated texts with enabled action buttons`() {
        var sourceClicks = 0
        var targetClicks = 0
        var swapClicks = 0
        var speakClicks = 0
        var saveClicks = 0

        composeTestRule.setContent {
            VozVivaTheme {
                FloatingCaptionCard(
                    originalText = "que bom",
                    translatedText = "That's great!",
                    status = TranslationStatus.IDLE,
                    sourceLang = "pt-BR",
                    targetLang = "en-US",
                    latencyMs = 54L,
                    onSwapLanguages = { swapClicks++ },
                    onOpenSourcePicker = { sourceClicks++ },
                    onOpenTargetPicker = { targetClicks++ },
                    onSpeakTranslation = { speakClicks++ },
                    onSaveTranslation = { saveClicks++ },
                    onOpenHistory = {}
                )
            }
        }

        composeTestRule.onNodeWithText("que bom").assertIsDisplayed()
        composeTestRule.onNodeWithText("That's great!").assertIsDisplayed()
        composeTestRule.onNodeWithTag("translation_latency_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("speak_translation_button").assertIsDisplayed().assertIsEnabled().performClick()
        composeTestRule.onNodeWithTag("copy_translation_button").assertIsDisplayed().assertIsEnabled()
        composeTestRule.onNodeWithTag("btn_save_voice_translation").assertIsDisplayed().assertIsEnabled().performClick()

        composeTestRule.onNodeWithTag("voice_source_lang_btn").performClick()
        composeTestRule.onNodeWithTag("voice_target_lang_btn").performClick()
        composeTestRule.onNodeWithTag("voice_swap_languages_button").performClick()

        assertEquals(1, sourceClicks)
        assertEquals(1, targetClicks)
        assertEquals(1, swapClicks)
        assertEquals(1, speakClicks)
        assertEquals(1, saveClicks)
    }

    @Test
    fun `card expands asymmetrically up to fixed ceiling when speaking long text and shrinks back when cleared`() {
        var currentOriginal by mutableStateOf("")
        var currentTranslated by mutableStateOf("")
        var currentStatus by mutableStateOf(TranslationStatus.IDLE)

        composeTestRule.setContent {
            VozVivaTheme {
                FloatingCaptionCard(
                    originalText = currentOriginal,
                    translatedText = currentTranslated,
                    status = currentStatus,
                    onOpenHistory = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        val idleCardHeight = composeTestRule.onNodeWithTag("floating_caption_card")
            .getUnclippedBoundsInRoot().height

        val longSpeech = (1..20).joinToString("\n") { "Palavra número $it na fala contínua" }
        val longTranslation = (1..20).joinToString("\n") { "Translated word number $it in live speech" }

        composeTestRule.mainClock.autoAdvance = false
        currentStatus = TranslationStatus.TRANSLATING
        currentOriginal = longSpeech
        currentTranslated = longTranslation
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        repeat(10) {
            composeTestRule.mainClock.advanceTimeBy(16L)
        }
        val midExpandHeight = composeTestRule.onNodeWithTag("floating_caption_card")
            .getUnclippedBoundsInRoot().height

        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.mainClock.advanceTimeBy(400L)
        composeTestRule.waitForIdle()

        val expandedOriginalHeight = composeTestRule.onNodeWithTag("original_scroll_container")
            .getUnclippedBoundsInRoot().height
        val expandedTranslatedHeight = composeTestRule.onNodeWithTag("translated_scroll_container")
            .getUnclippedBoundsInRoot().height
        val expandedCardHeight = composeTestRule.onNodeWithTag("floating_caption_card")
            .getUnclippedBoundsInRoot().height

        assertTrue(
            "Mid-animation height ($midExpandHeight) should animate smoothly between idle ($idleCardHeight) and expanded ($expandedCardHeight)",
            midExpandHeight > idleCardHeight && midExpandHeight < expandedCardHeight
        )
        assertTrue("Expanded card ($expandedCardHeight) should be taller than idle ($idleCardHeight)", expandedCardHeight > idleCardHeight)
        assertTrue("Translated block ($expandedTranslatedHeight) should be taller than original ($expandedOriginalHeight)", expandedTranslatedHeight > expandedOriginalHeight)
        assertTrue("Original block should cap at 76dp, was $expandedOriginalHeight", expandedOriginalHeight <= 77.dp)
        assertTrue("Translated block should cap at 132dp, was $expandedTranslatedHeight", expandedTranslatedHeight <= 133.dp)

        // Returning to inactive + empty restores compact size smoothly
        composeTestRule.mainClock.autoAdvance = false
        currentStatus = TranslationStatus.IDLE
        currentOriginal = ""
        currentTranslated = ""
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        repeat(10) {
            composeTestRule.mainClock.advanceTimeBy(16L)
        }
        val midCollapseHeight = composeTestRule.onNodeWithTag("floating_caption_card")
            .getUnclippedBoundsInRoot().height

        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.mainClock.advanceTimeBy(400L)
        composeTestRule.waitForIdle()

        val collapsedCardHeight = composeTestRule.onNodeWithTag("floating_caption_card")
            .getUnclippedBoundsInRoot().height
        assertTrue(
            "Mid-collapse height ($midCollapseHeight) should animate smoothly between expanded ($expandedCardHeight) and collapsed ($collapsedCardHeight)",
            midCollapseHeight < expandedCardHeight && midCollapseHeight > collapsedCardHeight
        )
        assertTrue("Collapsed card ($collapsedCardHeight) should return near idle ($idleCardHeight)", collapsedCardHeight <= idleCardHeight + 2.dp)
    }

    @Test
    fun `manual upward scroll shows jump to live arrow and tapping it returns to bottom`() {
        val longTranslation = (1..25).joinToString("\n") { "Line item $it of simultaneous live translation" }
        var userInteractingSeen = false

        composeTestRule.setContent {
            VozVivaTheme {
                FloatingCaptionCard(
                    originalText = "Fala longa de teste para tradução simultânea.",
                    translatedText = longTranslation,
                    status = TranslationStatus.LISTENING,
                    onOpenHistory = {},
                    onUserScrollInteractionChanged = { if (it) userInteractingSeen = true }
                )
            }
        }

        // Wait for initial auto-scroll to reach the bottom
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(600L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("translated_jump_to_live_btn").assertDoesNotExist()

        // User swipes down (scrolls viewport up to read earlier words)
        composeTestRule.onNodeWithTag("translated_scroll_container").performTouchInput {
            swipeDown(startY = top + 10f, endY = bottom - 10f, durationMillis = 200L)
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(400L)
        composeTestRule.waitForIdle()

        assertTrue("Manual scroll should notify interaction", userInteractingSeen)
        composeTestRule.onNodeWithTag("translated_jump_to_live_btn").assertIsDisplayed().performClick()

        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(500L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("translated_jump_to_live_btn").assertDoesNotExist()
    }

    @Test
    fun `streaming new words keep auto-scroll active and manual pause preserves position until jump arrow resumes live mode`() {
        var streamedTranslation by mutableStateOf(
            (1..12).joinToString("\n") { "Word chunk $it arriving live" }
        )

        composeTestRule.setContent {
            VozVivaTheme {
                FloatingCaptionCard(
                    originalText = "Falando continuamente ao vivo",
                    translatedText = streamedTranslation,
                    status = TranslationStatus.LISTENING,
                    onOpenHistory = {}
                )
            }
        }

        // Initial chunk auto-scrolls to bottom -> discreet jump arrow stays hidden
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(400L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("translated_jump_to_live_btn").assertDoesNotExist()

        // More words stream in rapidly -> auto-scroll keeps following bottom without pausing
        for (chunk in 13..18) {
            streamedTranslation += "\nWord chunk $chunk arriving live"
            composeTestRule.waitForIdle()
            composeTestRule.mainClock.advanceTimeBy(120L)
        }
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("translated_jump_to_live_btn").assertDoesNotExist()

        // User manually scrolls up to reread earlier lines -> auto-scroll pauses & discreet arrow appears
        composeTestRule.onNodeWithTag("translated_scroll_container").performTouchInput {
            swipeDown(startY = top + 10f, endY = bottom - 10f, durationMillis = 200L)
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("translated_jump_to_live_btn").assertIsDisplayed()

        // Additional new words arrive while user is reading -> auto-scroll MUST stay paused & arrow remains visible
        streamedTranslation += "\nWord chunk 19 arriving live\nWord chunk 20 arriving live"
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(350L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("translated_jump_to_live_btn").assertIsDisplayed()

        // Tapping the discreet arrow jumps back to bottom and resumes live auto-scroll
        composeTestRule.onNodeWithTag("translated_jump_to_live_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(350L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("translated_jump_to_live_btn").assertDoesNotExist()
    }

    @Test
    fun `secondary action icons fade out while status is LISTENING and reappear on IDLE`() {
        var currentStatus by mutableStateOf(TranslationStatus.LISTENING)

        composeTestRule.setContent {
            VozVivaTheme {
                FloatingCaptionCard(
                    originalText = "Bom dia",
                    translatedText = "Good morning",
                    status = currentStatus,
                    sourceLang = "pt-BR",
                    targetLang = "en-US",
                    onOpenHistory = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.waitForIdle()

        // Live speech and translation text remain visible during speech
        composeTestRule.onNodeWithText("Bom dia").assertIsDisplayed()
        composeTestRule.onNodeWithText("Good morning").assertIsDisplayed()

        // Language pills, secondary action icons & history link are hidden while actively listening
        composeTestRule.onNodeWithTag("voice_source_lang_btn").assertDoesNotExist()
        composeTestRule.onNodeWithTag("voice_target_lang_btn").assertDoesNotExist()
        composeTestRule.onNodeWithTag("voice_swap_languages_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("speak_translation_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("copy_translation_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("btn_save_voice_translation").assertDoesNotExist()
        composeTestRule.onNodeWithText("Ver Histórico").assertDoesNotExist()

        // Return to IDLE -> language pills and secondary controls reappear
        currentStatus = TranslationStatus.IDLE
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("voice_source_lang_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_target_lang_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_swap_languages_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("speak_translation_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("copy_translation_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_save_voice_translation").assertIsDisplayed()
        composeTestRule.onNodeWithText("Ver Histórico").assertIsDisplayed()
    }
}
