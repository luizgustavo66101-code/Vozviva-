package com.example

import android.Manifest
import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.HistoryAppearancePreferences
import com.example.data.model.TranslationMode
import com.example.data.model.TranslationStatus
import com.example.ui.MainScreen
import com.example.ui.TranslationViewModel
import com.example.ui.theme.VozVivaTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class MainScreenSwipeNavigationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var viewModelStore: ViewModelStore
    private lateinit var viewModel: TranslationViewModel

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val serviceIntent = android.content.Intent(android.speech.RecognitionService.SERVICE_INTERFACE)
        val resolveInfo = android.content.pm.ResolveInfo().apply {
            serviceInfo = android.content.pm.ServiceInfo().apply {
                packageName = app.packageName
                name = "com.example.TestRecognitionService"
            }
        }
        @Suppress("DEPRECATION")
        Shadows.shadowOf(app.packageManager).addResolveInfoForIntent(serviceIntent, resolveInfo)
        runBlocking {
            HistoryAppearancePreferences(app).clear()
            val db = AppDatabase.getInstance(app)
            db.translationDao().clearAll()
            db.customDictionaryDao().clearAll()
        }
        viewModelStore = ViewModelStore()
        viewModel = ViewModelProvider(
            viewModelStore,
            ViewModelProvider.AndroidViewModelFactory(app)
        )[TranslationViewModel::class.java]
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        runBlocking {
            HistoryAppearancePreferences(app).clear()
            val db = AppDatabase.getInstance(app)
            db.translationDao().clearAll()
            db.customDictionaryDao().clearAll()
        }
    }

    @Test
    fun `mode switcher shows Voz and Chat and supports both tap and horizontal swipe`() {
        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // Top mode switcher remains visible with "Voz" and "Chat" (not "Texto")
        composeTestRule.onNodeWithTag("primary_mode_switcher").assertIsDisplayed()
        composeTestRule.onNodeWithText("Voz").assertIsDisplayed()
        composeTestRule.onNodeWithText("Chat").assertIsDisplayed()
        composeTestRule.onNodeWithText("Texto").assertDoesNotExist()
        composeTestRule.onNodeWithTag("floating_caption_card").assertIsDisplayed()

        // Swipe left on pager -> switches to Chat page
        composeTestRule.onNodeWithTag("main_mode_pager").performTouchInput {
            swipeLeft()
        }
        composeTestRule.waitForIdle()

        assertEquals(TranslationMode.TEXT, viewModel.uiState.value.mode)
        composeTestRule.onNodeWithTag("text_translation_view").assertIsDisplayed()
        composeTestRule.onNodeWithText("Voz").assertIsDisplayed()
        composeTestRule.onNodeWithText("Chat").assertIsDisplayed()

        // Swipe right on pager -> returns to Voz page
        composeTestRule.onNodeWithTag("main_mode_pager").performTouchInput {
            swipeRight()
        }
        composeTestRule.waitForIdle()

        assertNotEquals(TranslationMode.TEXT, viewModel.uiState.value.mode)
        composeTestRule.onNodeWithTag("floating_caption_card").assertIsDisplayed()

        // Clicking Chat and Voz tabs still works seamlessly
        composeTestRule.onNodeWithTag("tab_mode_text").performClick()
        composeTestRule.waitForIdle()
        assertEquals(TranslationMode.TEXT, viewModel.uiState.value.mode)
        composeTestRule.onNodeWithTag("text_translation_view").assertIsDisplayed()

        composeTestRule.onNodeWithTag("tab_mode_voice").performClick()
        composeTestRule.waitForIdle()
        assertNotEquals(TranslationMode.TEXT, viewModel.uiState.value.mode)
        composeTestRule.onNodeWithTag("floating_caption_card").assertIsDisplayed()
    }

    @Test
    fun `horizontal swipe is blocked while microphone is capturing and orb drag-to-lock still works`() {
        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // Start Walkie-Talkie capture (LISTENING)
        viewModel.startPushToTalk()
        composeTestRule.waitForIdle()
        assertEquals(TranslationStatus.LISTENING, viewModel.uiState.value.status)

        // Swiping horizontally must NOT switch to Chat while mic is capturing
        composeTestRule.onNodeWithTag("main_mode_pager").performTouchInput {
            swipeLeft()
        }
        composeTestRule.waitForIdle()
        assertNotEquals(TranslationMode.TEXT, viewModel.uiState.value.mode)
        composeTestRule.onNodeWithTag("floating_caption_card").assertIsDisplayed()

        // Stop capture cleanly -> idle again -> swipe is re-enabled
        viewModel.stopPushToTalk()
        composeTestRule.waitForIdle()

        // Verify CentralOrbButton upward drag-to-lock still locks continuous mode cleanly inside MainScreen
        composeTestRule.onNodeWithTag("central_orb_action_button").performTouchInput {
            swipeUp(startY = centerY, endY = centerY - 260f, durationMillis = 300L)
        }
        composeTestRule.waitForIdle()

        assertTrue(viewModel.uiState.value.isContinuousLocked)
        composeTestRule.onNodeWithTag("continuous_locked_badge").assertIsDisplayed()

        // Even while locked continuous, horizontal swipe stays blocked
        composeTestRule.onNodeWithTag("main_mode_pager").performTouchInput {
            swipeLeft()
        }
        composeTestRule.waitForIdle()
        assertNotEquals(TranslationMode.TEXT, viewModel.uiState.value.mode)
    }
}
