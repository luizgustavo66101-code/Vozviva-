package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.HistoryAppearancePreferences
import com.example.ui.MainScreen
import com.example.ui.TranslationViewModel
import com.example.ui.components.BottomFadingEdgeVisibleKey
import com.example.ui.components.HistoryGlassActiveKey
import com.example.ui.components.SimpleSettingsBottomSheet
import com.example.ui.theme.VozVivaTheme
import kotlinx.coroutines.flow.first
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
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class HistoryGlassIntegrationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var viewModelStore: ViewModelStore
    private lateinit var viewModel: TranslationViewModel

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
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
    fun `settings places Glass toggle under Traducao e Interface, starts off, toggles silently, and persists`() {
        composeTestRule.setContent {
            VozVivaTheme {
                SimpleSettingsBottomSheet(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        val voiceSection = composeTestRule.onNodeWithTag("settings_voice_selection_card")
            .assertIsDisplayed()
        val glassCard = composeTestRule.onNodeWithTag("settings_history_glass_card")
            .performScrollTo()
            .assertIsDisplayed()

        assertTrue(
            "History Glass toggle row must appear below Voice selection in Tradução e Interface",
            voiceSection.getUnclippedBoundsInRoot().top < glassCard.getUnclippedBoundsInRoot().top
        )

        val glassSwitch = composeTestRule.onNodeWithTag("settings_history_glass_switch")
            .performScrollTo()
        glassSwitch.assertIsOff()
        assertFalse(viewModel.uiState.value.isHistoryGlassEnabled)

        // SimpleSettingsBottomSheet itself must remain unaffected by HistoryGlassActiveKey
        composeTestRule.onNodeWithTag("simple_settings_bottom_sheet")
            .assert(SemanticsMatcher.keyNotDefined(HistoryGlassActiveKey))

        glassSwitch.performClick()
        composeTestRule.waitForIdle()

        glassSwitch.assertIsOn()
        assertTrue(viewModel.uiState.value.isHistoryGlassEnabled)

        val prefsStore = HistoryAppearancePreferences(app)
        var persisted = false
        var attempts = 0
        while (!persisted && attempts < 40) {
            Thread.sleep(25L)
            persisted = runBlocking { prefsStore.isHistoryGlassEnabled.first() }
            attempts++
        }
        assertTrue(persisted)
    }

    @Test
    fun `toggling Glass in Ajustes activates Glass exclusively on HistoryBottomSheet and preserves fading edge`() {
        // Seed enough history items to verify scroll fading edge stays intact alongside Glass
        runBlocking {
            val dao = AppDatabase.getInstance(app).translationDao()
            val now = System.currentTimeMillis()
            repeat(8) { index ->
                dao.insertTranslation(
                    com.example.data.local.TranslationEntity(
                        originalText = "Frase original $index",
                        translatedText = "Translated phrase $index",
                        pronunciation = "pronunciation $index",
                        sourceLanguage = "pt-BR",
                        targetLanguage = "en-US",
                        timestamp = now - index * 1000L,
                        isSaved = index == 0
                    )
                )
            }
        }

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // MainScreen itself must never receive HistoryGlassActiveKey
        composeTestRule.onNodeWithTag("main_screen")
            .assert(SemanticsMatcher.keyNotDefined(HistoryGlassActiveKey))

        // 1. Open History initially -> Glass must start OFF
        composeTestRule.onNodeWithText("Ver Histórico").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("history_bottom_sheet")
            .assert(SemanticsMatcher.expectValue(HistoryGlassActiveKey, false))
        composeTestRule.onNodeWithTag("history_lazy_list")
            .assert(SemanticsMatcher.expectValue(BottomFadingEdgeVisibleKey, true))

        // Dismiss History
        composeTestRule.onNodeWithTag("history_bottom_sheet").performTouchInput {
            swipeDown(startY = top + 40f, endY = bottom + 800f)
        }
        composeTestRule.waitForIdle()

        // 2. Open Ajustes -> enable Glass silently
        composeTestRule.onNodeWithTag("top_settings_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("simple_settings_bottom_sheet")
            .assert(SemanticsMatcher.keyNotDefined(HistoryGlassActiveKey))
        composeTestRule.onNodeWithTag("settings_history_glass_switch")
            .performScrollTo()
            .assertIsOff()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_history_glass_switch").assertIsOn()

        // Close Ajustes
        composeTestRule.onNodeWithTag("settings_close_button").performClick()
        composeTestRule.waitForIdle()

        // MainScreen remains untouched by Glass
        composeTestRule.onNodeWithTag("main_screen")
            .assert(SemanticsMatcher.keyNotDefined(HistoryGlassActiveKey))

        // 3. Reopen History -> Glass is now active and fading edge remains intact
        composeTestRule.onNodeWithText("Ver Histórico").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("history_bottom_sheet")
            .assert(SemanticsMatcher.expectValue(HistoryGlassActiveKey, true))
        composeTestRule.onNodeWithTag("history_lazy_list")
            .assert(SemanticsMatcher.expectValue(BottomFadingEdgeVisibleKey, true))
        assertEquals(true, viewModel.uiState.value.isHistoryGlassEnabled)
    }
}
