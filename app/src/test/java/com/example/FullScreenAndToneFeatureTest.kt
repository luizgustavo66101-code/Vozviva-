package com.example

import android.Manifest
import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.FirebaseTranslationNaturalizer
import com.example.data.ai.NaturalizationRequest
import com.example.data.local.AppDatabase
import com.example.data.local.HistoryAppearancePreferences
import com.example.data.local.LongTextConfirmationPreferences
import com.example.data.local.TranslationNaturalizationPreferences
import com.example.data.model.ChatInputOrigin
import com.example.data.model.TranslationMode
import com.example.data.model.TranslationStatus
import com.example.ui.MainScreen
import com.example.ui.TranslationViewModel
import com.example.ui.components.FloatingCaptionCard
import com.example.ui.components.FullScreenCaptionOverlay
import com.example.ui.components.FullScreenDisplayData
import com.example.ui.components.wrapMarqueeOffset
import com.example.ui.theme.VozVivaTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class FullScreenAndToneFeatureTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var app: Application
    private lateinit var viewModelStore: ViewModelStore
    private lateinit var viewModel: TranslationViewModel

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        runBlocking {
            HistoryAppearancePreferences(app).clear()
            LongTextConfirmationPreferences(app).clear()
            TranslationNaturalizationPreferences(app).clear()
            val db = AppDatabase.getInstance(app)
            db.translationDao().clearAll()
            db.customDictionaryDao().clearAll()
        }
        viewModelStore = ViewModelStore()
        viewModel = ViewModelProvider(
            viewModelStore,
            ViewModelProvider.AndroidViewModelFactory(app)
        )[TranslationViewModel::class.java]
        viewModel.isNetworkAvailable = { true }
        viewModel.refreshNetworkConnectivity()
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        runBlocking {
            HistoryAppearancePreferences(app).clear()
            LongTextConfirmationPreferences(app).clear()
            TranslationNaturalizationPreferences(app).clear()
            val db = AppDatabase.getInstance(app)
            db.translationDao().clearAll()
            db.customDictionaryDao().clearAll()
        }
    }

    private fun awaitCondition(timeoutMs: Long = 3_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            ShadowLooper.idleMainLooper()
            composeTestRule.waitForIdle()
            if (condition()) return
            Thread.sleep(25)
        }
        assertTrue("Condition was not satisfied within ${timeoutMs}ms", condition())
    }

    @Test
    fun `naturalizer prompt keeps single natural flow without formal or casual register`() {
        val request = NaturalizationRequest(
            originalText = "Onde fica o banheiro?",
            literalTranslation = "Where is the bathroom?",
            sourceLanguageCode = "pt-BR",
            sourceLanguageName = "Português",
            targetLanguageCode = "en-US",
            targetLanguageName = "Inglês"
        )

        val prompt = FirebaseTranslationNaturalizer.buildPrompt(request)
        assertFalse(prompt.contains("\"targetRegister\""))
        assertTrue(prompt.contains("Where is the bathroom?"))
    }

    @Test
    fun `tone selector UI is completely absent from chat and settings`() {
        viewModel.textTranslatorOverride = { _, _, _ -> Result.success("Where is the reception?") }
        viewModel.naturalizationRequestOverride = { Result.success("Where's the reception?") }

        viewModel.setMode(TranslationMode.TEXT)
        viewModel.onSourceTextChanged("Onde fica a recepção?", ChatInputOrigin.TYPED)
        viewModel.submitChatTextTranslation()

        awaitCondition {
            viewModel.uiState.value.textTranslation.translatedText == "Where's the reception?" &&
                !viewModel.uiState.value.textTranslation.isNaturalizing
        }

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("chat_tone_selector_chip").assertDoesNotExist()
        composeTestRule.onNodeWithTag("top_settings_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_translation_tone_card").assertDoesNotExist()
    }

    @Test
    fun `fullscreen stage covers 100 percent of screen without rotate button, exposes interactive marquee, speed, pause, and drag`() {
        var speakCalls = 0
        var stopCalls = 0
        var dismissedCalls = 0
        var speaking = false

        composeTestRule.setContent {
            VozVivaTheme {
                FullScreenCaptionOverlay(
                    data = FullScreenDisplayData(
                        originalText = "Preciso ir para o aeroporto",
                        translatedText = "I need to go to the airport right now",
                        targetLanguageCode = "en-US"
                    ),
                    isSpeakingTts = speaking,
                    onSpeakTranslation = {
                        speakCalls++
                        speaking = true
                    },
                    onStopSpeaking = {
                        stopCalls++
                        speaking = false
                    },
                    onDismiss = { dismissedCalls++ }
                )
            }
        }

        composeTestRule.onNodeWithTag("fullscreen_caption_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fullscreen_rotate_button").assertDoesNotExist()
        composeTestRule.onNodeWithText("I need to go to the airport right now").assertIsDisplayed()
        composeTestRule.onNodeWithText("Preciso ir para o aeroporto").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fullscreen_mic_button").assertDoesNotExist()

        // Stage covers the entire overlay edge-to-edge (no limited outer card)
        val overlaySize = composeTestRule.onNodeWithTag("fullscreen_caption_overlay")
            .fetchSemanticsNode().size
        val stageSize = composeTestRule.onNodeWithTag("fullscreen_presentation_stage")
            .fetchSemanticsNode().size
        assertEquals(overlaySize.width, stageSize.width)
        assertEquals(overlaySize.height, stageSize.height)

        // Toggle Letreiro manually in portrait and verify speed + pause + size + touch scrub
        composeTestRule.onNodeWithTag("fullscreen_marquee_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("fullscreen_translated_text").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fullscreen_marquee_interactive_area").assertIsDisplayed()

        // Speed cycles 1x -> 1.5x -> 2x -> 0.5x -> 1x
        composeTestRule.onNodeWithTag("fullscreen_speed_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("1x").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fullscreen_speed_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("1.5x").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fullscreen_speed_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("2x").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fullscreen_speed_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("0.5x").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fullscreen_speed_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("1x").assertIsDisplayed()

        // Size button cycles M -> G -> MAX -> M and enlarges marquee text height
        composeTestRule.onNodeWithTag("fullscreen_size_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("M").assertIsDisplayed()
        val mediumTextHeight = composeTestRule.onNodeWithTag("fullscreen_translated_text")
            .fetchSemanticsNode().size.height

        composeTestRule.onNodeWithTag("fullscreen_size_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("G").assertIsDisplayed()

        composeTestRule.onNodeWithTag("fullscreen_size_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("MAX").assertIsDisplayed()
        val maxTextHeight = composeTestRule.onNodeWithTag("fullscreen_translated_text")
            .fetchSemanticsNode().size.height
        assertTrue(maxTextHeight > mediumTextHeight)

        composeTestRule.onNodeWithTag("fullscreen_size_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("M").assertIsDisplayed()

        // Play/Pause button toggles Paused badge cleanly
        composeTestRule.onNodeWithTag("fullscreen_play_pause_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("fullscreen_marquee_status_badge").assertIsDisplayed()
        composeTestRule.onNodeWithText("Pausado").assertIsDisplayed()

        // Tap on interactive marquee area unpauses, and swipe moves text position while paused
        composeTestRule.onNodeWithTag("fullscreen_marquee_interactive_area").performTouchInput { click() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("fullscreen_marquee_status_badge").assertDoesNotExist()

        composeTestRule.onNodeWithTag("fullscreen_play_pause_button").performClick()
        composeTestRule.waitForIdle()
        val leftBeforeDrag = composeTestRule.onNodeWithTag("fullscreen_translated_text")
            .fetchSemanticsNode().boundsInRoot.left
        composeTestRule.onNodeWithTag("fullscreen_marquee_interactive_area").performTouchInput {
            swipeRight(startX = 80f, endX = 320f, durationMillis = 180L)
        }
        composeTestRule.waitForIdle()
        val leftAfterDrag = composeTestRule.onNodeWithTag("fullscreen_translated_text")
            .fetchSemanticsNode().boundsInRoot.left
        assertTrue(
            "Expected horizontal drag to shift marquee position ($leftBeforeDrag -> $leftAfterDrag)",
            leftAfterDrag != leftBeforeDrag
        )

        // Wrap math sanity check for forward/reverse scrubbing
        assertEquals(599f, wrapMarqueeOffset(-451f, containerWidthPx = 600f, textWidthPx = 450f), 0.5f)
        assertEquals(-449f, wrapMarqueeOffset(601f, containerWidthPx = 600f, textWidthPx = 450f), 0.5f)

        composeTestRule.onNodeWithTag("fullscreen_speak_button").performClick()
        assertEquals(1, speakCalls)

        composeTestRule.onNodeWithTag("fullscreen_close_button").performClick()
        assertEquals(1, dismissedCalls)

        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()
        assertEquals(2, dismissedCalls)
    }

    @Test
    fun `fullscreen automatically activates marquee when device enters natural landscape orientation`() {
        composeTestRule.setContent {
            VozVivaTheme {
                Box(modifier = Modifier.size(width = 800.dp, height = 380.dp)) {
                    FullScreenCaptionOverlay(
                        data = FullScreenDisplayData(
                            originalText = "Bom dia a todos",
                            translatedText = "Good morning everyone",
                            targetLanguageCode = "en-US"
                        ),
                        isSpeakingTts = false,
                        onSpeakTranslation = {},
                        onStopSpeaking = {},
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("fullscreen_marquee_interactive_area").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fullscreen_speed_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fullscreen_play_pause_button").assertIsDisplayed()
    }

    @Test
    fun `fullscreen live voice overlay toggles mic and updates translation in real time`() {
        val originalState = mutableStateOf("")
        val translatedState = mutableStateOf("")
        val listeningState = mutableStateOf(false)
        var micToggleCount = 0

        composeTestRule.setContent {
            VozVivaTheme {
                FullScreenCaptionOverlay(
                    data = FullScreenDisplayData(
                        originalText = originalState.value,
                        translatedText = translatedState.value,
                        targetLanguageCode = "en-US"
                    ),
                    isVoiceLiveSupported = true,
                    isMicListening = listeningState.value,
                    isSpeakingTts = false,
                    onToggleLiveMic = {
                        micToggleCount++
                        listeningState.value = !listeningState.value
                    },
                    onSpeakTranslation = {},
                    onStopSpeaking = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("fullscreen_empty_hint").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fullscreen_mic_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, micToggleCount)
        composeTestRule.onNodeWithText("Ao vivo").assertIsDisplayed()

        // Activate Letreiro and stream live words progressively
        composeTestRule.onNodeWithTag("fullscreen_marquee_button").performClick()
        composeTestRule.runOnUiThread {
            originalState.value = "Bem-vindos"
            translatedState.value = "Welcome"
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("fullscreen_translated_text").assertIsDisplayed()
        composeTestRule.onNodeWithText("Welcome").assertIsDisplayed()

        composeTestRule.runOnUiThread {
            originalState.value = "Bem-vindos ao evento"
            translatedState.value = "Welcome to the event tonight"
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Welcome to the event tonight").assertIsDisplayed()
    }

    @Test
    fun `voice caption card allows expanding even when empty and main screen exposes live mic`() {
        var voiceExpandedCount = 0
        composeTestRule.setContent {
            VozVivaTheme {
                FloatingCaptionCard(
                    originalText = "",
                    translatedText = "",
                    status = TranslationStatus.IDLE,
                    onOpenHistory = {},
                    onExpandFullScreen = { voiceExpandedCount++ }
                )
            }
        }

        composeTestRule.onNodeWithTag("expand_voice_translation_button")
            .assertIsEnabled()
            .performClick()
        assertEquals(1, voiceExpandedCount)
    }

    @Test
    fun `main screen opens voice fullscreen with mic button and opens chat fullscreen without mic button`() {
        viewModel.textTranslatorOverride = { _, _, _ -> Result.success("Where is the station?") }
        viewModel.naturalizationRequestOverride = { Result.success("Where's the train station?") }

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // Open FullScreen from Voice mode even before speaking
        composeTestRule.onNodeWithTag("expand_voice_translation_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("fullscreen_caption_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fullscreen_mic_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fullscreen_speak_button").assertIsDisplayed()

        composeTestRule.onNodeWithTag("fullscreen_close_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("fullscreen_caption_overlay").assertDoesNotExist()

        // Switch to Chat mode, translate, and open FullScreen (no Voice live mic inside Chat fullscreen)
        viewModel.setMode(TranslationMode.TEXT)
        viewModel.onSourceTextChanged("Onde fica a estação?", ChatInputOrigin.TYPED)
        viewModel.submitChatTextTranslation()

        awaitCondition {
            viewModel.uiState.value.textTranslation.translatedText == "Where's the train station?" &&
                !viewModel.uiState.value.textTranslation.isNaturalizing
        }

        composeTestRule.onNodeWithTag("btn_expand_chat_translation")
            .assertIsDisplayed()
            .assertIsEnabled()
            .performClick()

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("fullscreen_caption_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fullscreen_mic_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("fullscreen_marquee_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("fullscreen_marquee_interactive_area").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fullscreen_translated_text").assertIsDisplayed()

        composeTestRule.onNodeWithTag("fullscreen_close_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("fullscreen_caption_overlay").assertDoesNotExist()
    }
}
