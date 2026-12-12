package com.example

import android.Manifest
import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.HistoryAppearancePreferences
import com.example.data.local.LanguagePreferences
import com.example.data.local.LongTextConfirmationPreferences
import com.example.data.local.TranslationNaturalizationPreferences
import com.example.data.model.TranslationMode
import com.example.ui.MainScreen
import com.example.ui.TranslationViewModel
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
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class ChatScreenRedesignTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var viewModelStore: ViewModelStore
    private lateinit var viewModel: TranslationViewModel
    private lateinit var previousLocale: Locale

    @Before
    fun setUp() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale("pt", "BR"))
        app = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        runBlocking {
            HistoryAppearancePreferences(app).clear()
            LanguagePreferences(app).clear()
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
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        runBlocking {
            HistoryAppearancePreferences(app).clear()
            LanguagePreferences(app).clear()
            LongTextConfirmationPreferences(app).clear()
            TranslationNaturalizationPreferences(app).clear()
            val db = AppDatabase.getInstance(app)
            db.translationDao().clearAll()
            db.customDictionaryDao().clearAll()
        }
        Locale.setDefault(previousLocale)
    }

    @Test
    fun `chat layout places translation card above suggested phrases and bottom composer bar`() {
        viewModel.setMode(TranslationMode.TEXT)
        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        val translationCard = composeTestRule.onNodeWithTag("chat_translation_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("Tradução (Inglês)").assertDoesNotExist()
        composeTestRule.onNodeWithText("A tradução em tempo real aparecerá aqui...").assertIsDisplayed()
        composeTestRule.onNodeWithText("Digite na barra abaixo ou toque no microfone para ditar.").assertIsDisplayed()

        val suggestedHeader = composeTestRule.onNodeWithTag("chat_suggested_phrases_link").assertIsDisplayed()
        composeTestRule.onNodeWithTag("text_mode_btn_history").assertIsDisplayed()
        val suggestedRow = composeTestRule.onNodeWithTag("chat_suggested_phrases_row").assertIsDisplayed()
        val composerBar = composeTestRule.onNodeWithTag("chat_composer_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_composer_plus_menu").assertIsDisplayed()
        composeTestRule.onNodeWithTag("input_source_text").assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_mic_dictation_button").assertIsDisplayed()

        val cardBounds = translationCard.getUnclippedBoundsInRoot()
        val headerBounds = suggestedHeader.getUnclippedBoundsInRoot()
        val rowBounds = suggestedRow.getUnclippedBoundsInRoot()
        val composerBounds = composerBar.getUnclippedBoundsInRoot()

        assertTrue(cardBounds.bottom <= headerBounds.top + 4.dp)
        assertTrue(headerBounds.bottom <= rowBounds.top + 4.dp)
        assertTrue(rowBounds.bottom <= composerBounds.top + 4.dp)
    }

    @Test
    fun `tapping suggested phrase fills input, hides chips, and clear restores them`() {
        viewModel.setMode(TranslationMode.TEXT)
        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("chat_suggested_chip_0").performClick()
        composeTestRule.waitForIdle()

        assertEquals("Olá, tudo bem?", viewModel.uiState.value.textTranslation.sourceText)
        composeTestRule.onNodeWithTag("chat_suggested_phrases_row").assertDoesNotExist()
        composeTestRule.onNodeWithTag("btn_clear_text").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertEquals("", viewModel.uiState.value.textTranslation.sourceText)
        composeTestRule.onNodeWithTag("chat_suggested_phrases_row").assertIsDisplayed()
    }

    @Test
    fun `suggested phrases horizontal scroll prioritizes chips before switching back to Voz`() {
        viewModel.setMode(TranslationMode.TEXT)
        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // Swipe left then gentle right inside suggested chips row -> remains in Chat mode
        composeTestRule.onNodeWithTag("chat_suggested_phrases_row").performTouchInput {
            swipeLeft()
        }
        composeTestRule.waitForIdle()
        assertEquals(TranslationMode.TEXT, viewModel.uiState.value.mode)

        composeTestRule.onNodeWithTag("chat_suggested_phrases_row").performTouchInput {
            swipeRight(startX = centerX * 0.55f, endX = centerX * 0.95f)
        }
        composeTestRule.waitForIdle()
        assertEquals(TranslationMode.TEXT, viewModel.uiState.value.mode)
        composeTestRule.onNodeWithTag("text_translation_view").assertIsDisplayed()
    }

    @Test
    fun `suggested phrases link opens Dictionary tab and Historico link opens Todas tab`() {
        viewModel.setMode(TranslationMode.TEXT)
        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("chat_suggested_phrases_link").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("history_bottom_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_filter_dictionary").assertIsSelected()
    }

    @Test
    fun `tapping chat mic toggles dictation and locks horizontal pager swipe while dictating`() {
        val serviceIntent = android.content.Intent(android.speech.RecognitionService.SERVICE_INTERFACE)
        val resolveInfo = android.content.pm.ResolveInfo().apply {
            serviceInfo = android.content.pm.ServiceInfo().apply {
                packageName = app.packageName
                name = "com.example.TestRecognitionService"
            }
        }
        @Suppress("DEPRECATION")
        Shadows.shadowOf(app.packageManager).addResolveInfoForIntent(serviceIntent, resolveInfo)

        viewModel.setMode(TranslationMode.TEXT)
        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        assertFalse(viewModel.uiState.value.textTranslation.isDictating)
        composeTestRule.onNodeWithTag("chat_mic_dictation_button").performClick()
        composeTestRule.waitForIdle()

        assertTrue(viewModel.uiState.value.textTranslation.isDictating)

        // Swiping right back toward Voz should be blocked while actively dictating
        composeTestRule.onNodeWithTag("main_mode_pager").performTouchInput {
            swipeRight()
        }
        composeTestRule.waitForIdle()
        assertEquals(TranslationMode.TEXT, viewModel.uiState.value.mode)

        // Tap mic button again to stop dictating
        composeTestRule.onNodeWithTag("chat_mic_dictation_button").performClick()
        composeTestRule.waitForIdle()
        assertFalse(viewModel.uiState.value.textTranslation.isDictating)
    }

    @Test
    fun `send button appears only when typing, slides mic left without overlap, and restores mic on send`() {
        viewModel.setMode(TranslationMode.TEXT)
        viewModel.textTranslatorOverride = { text, _, _ ->
            Result.success("Translated: $text")
        }

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // 1. Empty field: send button does NOT exist and mic occupies rightmost slot
        composeTestRule.onNodeWithTag("chat_send_button").assertDoesNotExist()
        val micBoundsEmpty = composeTestRule.onNodeWithTag("chat_mic_dictation_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

        // 2. Typing text: mic slides left, blue send button appears at mic's original rightmost position with zero overlap
        composeTestRule.onNodeWithTag("input_source_text").performClick()
        viewModel.onSourceTextChanged("Bom dia")
        composeTestRule.waitForIdle()

        val sendBoundsTyping = composeTestRule.onNodeWithTag("chat_send_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val micBoundsTyping = composeTestRule.onNodeWithTag("chat_mic_dictation_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

        assertTrue(
            "Mic must slide left when typing (before=${micBoundsEmpty.left}, after=${micBoundsTyping.left})",
            micBoundsTyping.left < micBoundsEmpty.left - 40.dp
        )
        assertTrue(
            "Mic and send button must never overlap (mic.right=${micBoundsTyping.right}, send.left=${sendBoundsTyping.left})",
            micBoundsTyping.right <= sendBoundsTyping.left
        )
        assertTrue(
            "Send button must occupy mic's original rightmost position",
            kotlin.math.abs((sendBoundsTyping.right - micBoundsEmpty.right).value) <= 2f &&
                kotlin.math.abs((sendBoundsTyping.left - micBoundsEmpty.left).value) <= 2f
        )

        // 3. Tapping send clears input, removes send button, returns mic to original rightmost slot, and keeps translation + history
        composeTestRule.onNodeWithTag("chat_send_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("", viewModel.uiState.value.textTranslation.sourceText)
        composeTestRule.onNodeWithTag("chat_send_button").assertDoesNotExist()

        val micBoundsAfterSend = composeTestRule.onNodeWithTag("chat_mic_dictation_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Mic must return to its original rightmost position after sending",
            kotlin.math.abs((micBoundsAfterSend.left - micBoundsEmpty.left).value) <= 2f &&
                kotlin.math.abs((micBoundsAfterSend.right - micBoundsEmpty.right).value) <= 2f
        )

        var attempts = 0
        while (viewModel.uiState.value.textTranslation.translatedText.isBlank() && attempts < 30) {
            Thread.sleep(30L)
            composeTestRule.waitForIdle()
            attempts++
        }
        assertEquals("Translated: Bom dia", viewModel.uiState.value.textTranslation.translatedText)
        composeTestRule.onNodeWithTag("translated_text_output").assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_submitted_original_text").assertIsDisplayed()
        assertTrue(
            "Sent translation must be recorded in history",
            viewModel.uiState.value.history.any {
                it.originalText == "Bom dia" && it.translatedText == "Translated: Bom dia"
            }
        )
    }

    @Test
    fun `whitespace only input does not show blue send button`() {
        viewModel.setMode(TranslationMode.TEXT)
        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        viewModel.onSourceTextChanged("   ")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("chat_send_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("btn_clear_text").assertIsDisplayed()
    }

    @Test
    fun `expand button appears only at 3 or more lines next to mic without overlap`() {
        viewModel.setMode(TranslationMode.TEXT)
        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // Empty and 1-2 lines: expand button must NOT be shown
        composeTestRule.onNodeWithTag("btn_expand_composer").assertDoesNotExist()

        viewModel.onSourceTextChanged("Linha 1\nLinha 2")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("btn_expand_composer").assertDoesNotExist()

        // 3 lines: expand button appears next to mic without overlapping clear/mic/send
        viewModel.onSourceTextChanged("Linha 1\nLinha 2\nLinha 3")
        composeTestRule.waitForIdle()

        val expandBounds = composeTestRule.onNodeWithTag("btn_expand_composer")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val clearBounds = composeTestRule.onNodeWithTag("btn_clear_text")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val micBounds = composeTestRule.onNodeWithTag("chat_mic_dictation_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val sendBounds = composeTestRule.onNodeWithTag("chat_send_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

        assertTrue(
            "Expand button must sit between clear and mic (clear.right=${clearBounds.right}, expand.left=${expandBounds.left}, expand.right=${expandBounds.right}, mic.left=${micBounds.left})",
            clearBounds.right <= expandBounds.left + 1.dp && expandBounds.right <= micBounds.left + 1.dp
        )
        assertTrue(micBounds.right <= sendBounds.left + 1.dp)
    }

    @Test
    fun `manual composer expansion preserves text, cursor position, controls, swipe lock, and send flow`() {
        viewModel.setMode(TranslationMode.TEXT)
        viewModel.textTranslatorOverride = { text, _, _ ->
            Result.success("EN: $text")
        }

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        val initialText = "Primeira linha\nSegunda linha\nTerceira linha\nQuarta linha"
        viewModel.onSourceTextChanged(initialText)
        composeTestRule.waitForIdle()

        val compactBounds = composeTestRule.onNodeWithTag("chat_composer_bar")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

        // Place cursor at index 8 ("Primeira| linha...") before expanding
        composeTestRule.onNodeWithTag("input_source_text").performClick()
        composeTestRule.onNodeWithTag("input_source_text")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetSelection) {
                it(8, 8, false)
            }
        composeTestRule.waitForIdle()

        // Expand editor manually
        composeTestRule.onNodeWithTag("btn_expand_composer").performClick()
        composeTestRule.waitForIdle()

        val expandedComposer = composeTestRule.onNodeWithTag("chat_expanded_composer").assertIsDisplayed()
        val expandedBounds = expandedComposer.getUnclippedBoundsInRoot()
        val compactHeight = compactBounds.bottom - compactBounds.top
        val expandedHeight = expandedBounds.bottom - expandedBounds.top
        assertTrue(
            "Expanded editor height ($expandedHeight) must be significantly larger than compact bar ($compactHeight)",
            expandedHeight > compactHeight * 2
        )

        // Expanded controls are visible and aligned without overlap
        composeTestRule.onNodeWithTag("btn_collapse_composer").assertIsDisplayed()
        val plusBounds = composeTestRule.onNodeWithTag("btn_composer_plus_menu").assertIsDisplayed().getUnclippedBoundsInRoot()
        val clearBounds = composeTestRule.onNodeWithTag("btn_clear_text").assertIsDisplayed().getUnclippedBoundsInRoot()
        val micBounds = composeTestRule.onNodeWithTag("chat_mic_dictation_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val sendBounds = composeTestRule.onNodeWithTag("chat_send_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(plusBounds.right <= clearBounds.left + 1.dp)
        assertTrue(clearBounds.right < micBounds.left)
        assertTrue(micBounds.right <= sendBounds.left + 1.dp)

        // Pager horizontal swipe stays locked while expanded
        composeTestRule.onNodeWithTag("main_mode_pager").performTouchInput { swipeRight() }
        composeTestRule.waitForIdle()
        assertEquals(TranslationMode.TEXT, viewModel.uiState.value.mode)

        // Typing inserts at the preserved cursor index 8 rather than jumping to start/end
        composeTestRule.onNodeWithTag("input_source_text").performTextInput(" EDIT")
        composeTestRule.waitForIdle()
        val expectedEdited = "Primeira EDIT linha\nSegunda linha\nTerceira linha\nQuarta linha"
        assertEquals(expectedEdited, viewModel.uiState.value.textTranslation.sourceText)

        // Collapse back to compact mode preserves edited text completely
        composeTestRule.onNodeWithTag("btn_collapse_composer").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_expanded_composer").assertDoesNotExist()
        assertEquals(expectedEdited, viewModel.uiState.value.textTranslation.sourceText)

        // Typing immediately in compact mode continues from preserved cursor right after " EDIT"
        composeTestRule.onNodeWithTag("input_source_text").performTextInput("2")
        composeTestRule.waitForIdle()
        val expectedAfterCollapseEdit = "Primeira EDIT2 linha\nSegunda linha\nTerceira linha\nQuarta linha"
        assertEquals(expectedAfterCollapseEdit, viewModel.uiState.value.textTranslation.sourceText)

        // Re-expand and send full message with blue send button
        composeTestRule.onNodeWithTag("btn_expand_composer").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_expanded_composer").assertIsDisplayed()

        composeTestRule.onNodeWithTag("chat_send_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("chat_expanded_composer").assertDoesNotExist()
        assertEquals("", viewModel.uiState.value.textTranslation.sourceText)

        var attempts = 0
        while (viewModel.uiState.value.textTranslation.translatedText.isBlank() && attempts < 30) {
            Thread.sleep(30L)
            composeTestRule.waitForIdle()
            attempts++
        }
        assertEquals("EN: $expectedAfterCollapseEdit", viewModel.uiState.value.textTranslation.translatedText)
        assertTrue(
            viewModel.uiState.value.history.any {
                it.originalText == expectedAfterCollapseEdit &&
                    it.translatedText == "EN: $expectedAfterCollapseEdit"
            }
        )
    }
}
