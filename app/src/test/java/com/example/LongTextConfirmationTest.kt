package com.example

import android.Manifest
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.content.pm.ServiceInfo
import android.speech.RecognitionService
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.HistoryAppearancePreferences
import com.example.data.local.LongTextConfirmationPreferences
import com.example.data.local.TranslationNaturalizationPreferences
import com.example.data.model.ChatInputOrigin
import com.example.data.model.TranslationMode
import com.example.data.model.VoiceEngine
import com.example.ui.MainScreen
import com.example.ui.TranslationViewModel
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class LongTextConfirmationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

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

    private fun awaitCondition(timeoutMs: Long = 2_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            Thread.sleep(30L)
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        }
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
    }

    private fun awaitComposeCondition(timeoutMs: Long = 2_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            Thread.sleep(30L)
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            composeTestRule.waitForIdle()
        }
        composeTestRule.waitForIdle()
    }

    private fun buildTextOfLength(length: Int, prefix: String = "Texto de teste "): String {
        val sb = StringBuilder(prefix)
        var counter = 1
        while (sb.length < length) {
            sb.append("palavra").append(counter++).append(' ')
        }
        return sb.substring(0, length)
    }

    @Test
    fun `scenario 1 - setting disabled by default with short text translates automatically in real time`() {
        assertFalse(viewModel.uiState.value.isConfirmLongTextEnabled)
        var translationCalls = 0
        viewModel.textTranslatorOverride = { text, _, _ ->
            translationCalls++
            Result.success("EN: $text")
        }
        viewModel.setMode(TranslationMode.TEXT)

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("input_source_text").performTextInput("Bom dia amigo")
        awaitComposeCondition { viewModel.uiState.value.textTranslation.translatedText == "EN: Bom dia amigo" }

        assertEquals(1, translationCalls)
        assertFalse(viewModel.uiState.value.textTranslation.isAwaitingLongTextConfirmation)
        composeTestRule.onNodeWithTag("chat_long_text_review_notice").assertDoesNotExist()
        composeTestRule.onNodeWithTag("translated_text_output").assertIsDisplayed()
    }

    @Test
    fun `scenario 2 - setting disabled with long text over 300 chars translates automatically without confirmation pause`() {
        assertFalse(viewModel.uiState.value.isConfirmLongTextEnabled)
        var translationCalls = 0
        viewModel.textTranslatorOverride = { text, _, _ ->
            translationCalls++
            Result.success("EN(${text.length}): $text")
        }
        viewModel.setMode(TranslationMode.TEXT)

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        val longText = buildTextOfLength(360)
        viewModel.onSourceTextChanged(longText, ChatInputOrigin.TYPED)
        awaitComposeCondition { viewModel.uiState.value.textTranslation.translatedText == "EN(360): $longText" }

        assertEquals(1, translationCalls)
        assertFalse(viewModel.uiState.value.textTranslation.isAwaitingLongTextConfirmation)
        composeTestRule.onNodeWithTag("chat_long_text_review_notice").assertDoesNotExist()
        composeTestRule.onNodeWithTag("translated_text_output").assertIsDisplayed()
    }

    @Test
    fun `scenario 3 - setting enabled with short text up to 300 chars continues real-time translation`() {
        var translationCalls = 0
        viewModel.textTranslatorOverride = { text, _, _ ->
            translationCalls++
            Result.success("EN: $text")
        }
        viewModel.setConfirmLongTextEnabled(true)
        viewModel.setMode(TranslationMode.TEXT)

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        val boundaryText = buildTextOfLength(300)
        viewModel.onSourceTextChanged(boundaryText, ChatInputOrigin.TYPED)
        awaitComposeCondition { viewModel.uiState.value.textTranslation.translatedText == "EN: $boundaryText" }

        assertEquals(1, translationCalls)
        assertFalse(viewModel.uiState.value.textTranslation.isAwaitingLongTextConfirmation)
        composeTestRule.onNodeWithTag("chat_long_text_review_notice").assertDoesNotExist()
    }

    @Test
    fun `scenario 4 - setting enabled with long typed text pauses auto-translation, allows editing, and translates on arrow click`() {
        var translationCalls = 0
        val translatedInputs = mutableListOf<String>()
        viewModel.textTranslatorOverride = { text, _, _ ->
            translationCalls++
            translatedInputs.add(text)
            Result.success("EN: $text")
        }
        viewModel.setConfirmLongTextEnabled(true)
        viewModel.setMode(TranslationMode.TEXT)

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        val initialLongText = buildTextOfLength(340)
        composeTestRule.onNodeWithTag("input_source_text").performTextInput(initialLongText)
        Thread.sleep(450L)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        composeTestRule.waitForIdle()

        assertEquals("Auto-translation must be paused above 300 chars", 0, translationCalls)
        assertTrue(viewModel.uiState.value.textTranslation.isAwaitingLongTextConfirmation)
        assertEquals("", viewModel.uiState.value.textTranslation.translatedText)
        composeTestRule.onNodeWithTag("chat_long_text_review_notice").assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_send_button").assertIsDisplayed()

        // User continues writing/reviewing additional content
        val extraContent = " mais conteúdo revisado pelo usuário."
        composeTestRule.onNodeWithTag("input_source_text").performTextInput(extraContent)
        Thread.sleep(400L)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        composeTestRule.waitForIdle()

        assertEquals("Editing while above limit must keep translation paused", 0, translationCalls)
        val fullExpectedText = viewModel.uiState.value.textTranslation.sourceText
        assertTrue(fullExpectedText.length > 360)

        // Tap confirmation arrow button
        composeTestRule.onNodeWithTag("chat_send_button").performClick()
        awaitComposeCondition { viewModel.uiState.value.textTranslation.translatedText == "EN: $fullExpectedText" }

        assertEquals(1, translationCalls)
        assertEquals(listOf(fullExpectedText), translatedInputs)
        assertEquals("", viewModel.uiState.value.textTranslation.sourceText)
        assertFalse(viewModel.uiState.value.textTranslation.isAwaitingLongTextConfirmation)
        composeTestRule.onNodeWithTag("chat_long_text_review_notice").assertDoesNotExist()
        composeTestRule.onNodeWithTag("translated_text_output").assertIsDisplayed()
    }

    @Test
    fun `scenario 5 - setting enabled with long pasted text pauses auto-translation, allows additions, and translates full text on arrow click`() {
        var translationCalls = 0
        viewModel.textTranslatorOverride = { text, _, _ ->
            translationCalls++
            Result.success("EN: $text")
        }
        viewModel.setConfirmLongTextEnabled(true)
        viewModel.setMode(TranslationMode.TEXT)

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        val pastedLongText = buildTextOfLength(350, prefix = "Texto colado: ")
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("long", pastedLongText))

        composeTestRule.onNodeWithTag("btn_composer_plus_menu").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("menu_item_paste").performClick()
        Thread.sleep(450L)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        composeTestRule.waitForIdle()

        assertEquals(ChatInputOrigin.PASTED, viewModel.uiState.value.textTranslation.lastInputOrigin)
        assertTrue(viewModel.uiState.value.textTranslation.isAwaitingLongTextConfirmation)
        assertEquals("Pasted long text must wait for arrow confirmation", 0, translationCalls)
        composeTestRule.onNodeWithTag("chat_long_text_review_notice").assertIsDisplayed()

        // User adds more text after pasting
        val appended = "$pastedLongText Complemento final."
        viewModel.onSourceTextChanged(appended, ChatInputOrigin.TYPED)
        Thread.sleep(400L)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        composeTestRule.waitForIdle()
        assertEquals(0, translationCalls)

        composeTestRule.onNodeWithTag("chat_send_button").performClick()
        awaitComposeCondition { viewModel.uiState.value.textTranslation.translatedText == "EN: $appended" }

        assertEquals(1, translationCalls)
        assertFalse(viewModel.uiState.value.textTranslation.isAwaitingLongTextConfirmation)
        assertTrue(
            viewModel.uiState.value.history.any { it.originalText == appended && it.translatedText == "EN: $appended" }
        )
    }

    @Test
    fun `scenario 6 - reducing long text below limit resumes automatic real-time translation`() {
        var translationCalls = 0
        viewModel.textTranslatorOverride = { text, _, _ ->
            translationCalls++
            Result.success("EN: $text")
        }
        viewModel.setConfirmLongTextEnabled(true)
        viewModel.setMode(TranslationMode.TEXT)

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        val longText = buildTextOfLength(340)
        viewModel.onSourceTextChanged(longText, ChatInputOrigin.TYPED)
        Thread.sleep(420L)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        composeTestRule.waitForIdle()

        assertTrue(viewModel.uiState.value.textTranslation.isAwaitingLongTextConfirmation)
        assertEquals(0, translationCalls)
        composeTestRule.onNodeWithTag("chat_long_text_review_notice").assertIsDisplayed()

        // Reduce text below 300 chars
        val reducedText = buildTextOfLength(220, prefix = "Texto reduzido ")
        viewModel.onSourceTextChanged(reducedText, ChatInputOrigin.TYPED)
        awaitComposeCondition { viewModel.uiState.value.textTranslation.translatedText == "EN: $reducedText" }

        assertFalse(viewModel.uiState.value.textTranslation.isAwaitingLongTextConfirmation)
        assertEquals(1, translationCalls)
        composeTestRule.onNodeWithTag("chat_long_text_review_notice").assertDoesNotExist()
        composeTestRule.onNodeWithTag("translated_text_output").assertIsDisplayed()
    }

    @Test
    fun `scenario 7 - voice recognition with short transcript works normally regardless of setting`() {
        var translationCalls = 0
        viewModel.textTranslatorOverride = { text, _, _ ->
            translationCalls++
            Result.success("EN: $text")
        }

        // Chat dictation with setting enabled
        viewModel.setConfirmLongTextEnabled(true)
        viewModel.setMode(TranslationMode.TEXT)
        viewModel.onSourceTextChanged("Olá, como você está?", ChatInputOrigin.VOICE_DICTATION)

        awaitCondition { viewModel.uiState.value.textTranslation.translatedText == "EN: Olá, como você está?" }
        assertFalse(viewModel.uiState.value.textTranslation.isAwaitingLongTextConfirmation)
        assertEquals(1, translationCalls)

        // Voice mode (NATIVE_MLKIT) short transcript
        viewModel.setMode(TranslationMode.CONTINUOUS)
        viewModel.setVoiceEngine(VoiceEngine.NATIVE_MLKIT)
        viewModel.speechRecognizerManager.onFinalTranscript?.invoke("Bom dia")
        awaitCondition { viewModel.uiState.value.translatedText == "EN: Bom dia" }
        assertEquals(2, translationCalls)
    }

    @Test
    fun `scenario 8 - long voice recognition transcript over 300 chars never triggers confirmation pause even when setting enabled`() {
        var translationCalls = 0
        viewModel.textTranslatorOverride = { text, _, _ ->
            translationCalls++
            Result.success("EN: $text")
        }
        viewModel.setConfirmLongTextEnabled(true)
        viewModel.setMode(TranslationMode.TEXT)

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        val longSpokenPartial = buildTextOfLength(350, prefix = "Ditado parcial ")
        val longSpokenFinal = buildTextOfLength(410, prefix = "Ditado completo ")

        // Register a mock RecognitionService in Robolectric so startListening keeps dictation active
        val serviceIntent = Intent(RecognitionService.SERVICE_INTERFACE)
        val resolveInfo = ResolveInfo().apply {
            serviceInfo = ServiceInfo().apply {
                packageName = app.packageName
                name = "com.example.TestRecognitionService"
            }
        }
        Shadows.shadowOf(app.packageManager).addResolveInfoForIntent(serviceIntent, resolveInfo)

        // Simulate active Chat dictation delivering >300 chars via SpeechRecognizerManager callbacks
        viewModel.toggleChatDictation()
        assertTrue(viewModel.uiState.value.textTranslation.isDictating)
        viewModel.speechRecognizerManager.onPartialTranscript?.invoke(longSpokenPartial)
        composeTestRule.waitForIdle()

        assertFalse(
            "Long voice partial transcript must NEVER trigger confirmation pause",
            viewModel.uiState.value.textTranslation.isAwaitingLongTextConfirmation
        )
        composeTestRule.onNodeWithTag("chat_long_text_review_notice").assertDoesNotExist()

        viewModel.speechRecognizerManager.onFinalTranscript?.invoke(longSpokenFinal)
        awaitComposeCondition { viewModel.uiState.value.textTranslation.translatedText == "EN: $longSpokenFinal" }

        assertFalse(viewModel.uiState.value.textTranslation.isAwaitingLongTextConfirmation)
        assertTrue(translationCalls >= 1)
        composeTestRule.onNodeWithTag("chat_long_text_review_notice").assertDoesNotExist()
        composeTestRule.onNodeWithTag("translated_text_output").assertIsDisplayed()

        // Also verify Voice mode (NATIVE_MLKIT) long transcript translates uninterrupted in real time
        viewModel.setMode(TranslationMode.CONTINUOUS)
        viewModel.setVoiceEngine(VoiceEngine.NATIVE_MLKIT)
        viewModel.speechRecognizerManager.onFinalTranscript?.invoke(longSpokenFinal)
        awaitComposeCondition { viewModel.uiState.value.translatedText == "EN: $longSpokenFinal" }
        assertEquals("EN: $longSpokenFinal", viewModel.uiState.value.translatedText)
    }

    @Test
    fun `scenario 9 - confirm long text setting defaults to false, toggles in Settings UI, and persists across ViewModel recreation`() = kotlinx.coroutines.test.runTest {
        val prefs = LongTextConfirmationPreferences(app)
        assertFalse("DataStore preference must default to false", prefs.isConfirmLongTextEnabled.first())
        assertFalse(viewModel.uiState.value.isConfirmLongTextEnabled)

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // Open Settings and verify title, description, and default OFF state
        composeTestRule.onNodeWithTag("top_settings_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_confirm_long_text_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Confirmar textos longos").assertIsDisplayed()
        composeTestRule.onNodeWithText("Pede confirmação acima de 300 caracteres").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_confirm_long_text_switch").assertIsOff()

        // Enable toggle via Settings UI
        composeTestRule.onNodeWithTag("settings_confirm_long_text_switch")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_confirm_long_text_switch").assertIsOn()
        assertTrue(viewModel.uiState.value.isConfirmLongTextEnabled)

        var persistedEnabled = false
        var attempts = 0
        while (!persistedEnabled && attempts < 40) {
            Thread.sleep(25L)
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            persistedEnabled = prefs.isConfirmLongTextEnabled.first()
            attempts++
        }
        assertTrue("DataStore must persist enabled state", persistedEnabled)

        // Simulate closing and reopening the app by recreating ViewModel
        viewModelStore.clear()
        val reopenedStore = ViewModelStore()
        val reopenedVm = ViewModelProvider(
            reopenedStore,
            ViewModelProvider.AndroidViewModelFactory(app)
        )[TranslationViewModel::class.java]

        awaitCondition { reopenedVm.uiState.value.isConfirmLongTextEnabled }
        assertTrue(reopenedVm.uiState.value.isConfirmLongTextEnabled)

        // Verify persisted setting actively pauses >300 char input after reopen
        var callsAfterReopen = 0
        reopenedVm.textTranslatorOverride = { text, _, _ ->
            callsAfterReopen++
            Result.success("EN: $text")
        }
        reopenedVm.onSourceTextChanged(buildTextOfLength(350), ChatInputOrigin.TYPED)
        Thread.sleep(400L)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertTrue(reopenedVm.uiState.value.textTranslation.isAwaitingLongTextConfirmation)
        assertEquals(0, callsAfterReopen)

        // Disable setting and verify false persists across another reopen
        reopenedVm.setConfirmLongTextEnabled(false)
        attempts = 0
        while (prefs.isConfirmLongTextEnabled.first() && attempts < 40) {
            Thread.sleep(25L)
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            attempts++
        }
        assertFalse(prefs.isConfirmLongTextEnabled.first())
        reopenedStore.clear()

        val thirdStore = ViewModelStore()
        val thirdVm = ViewModelProvider(
            thirdStore,
            ViewModelProvider.AndroidViewModelFactory(app)
        )[TranslationViewModel::class.java]
        Thread.sleep(60L)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertFalse(thirdVm.uiState.value.isConfirmLongTextEnabled)
        thirdStore.clear()
    }

    @Test
    fun `scenario 10 - configurable char limit in Settings adjusts 100 to 1000, clamps bounds, and persists`() = kotlinx.coroutines.test.runTest {
        val prefs = LongTextConfirmationPreferences(app)
        assertEquals(300, prefs.confirmLongTextLimit.first())
        assertEquals(300, viewModel.uiState.value.longTextCharLimit)

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("top_settings_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_long_text_limit_section").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_confirm_long_text_switch")
            .performScrollTo()
            .assertIsOff()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_long_text_limit_section").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_long_text_limit_value").assertIsDisplayed()
        composeTestRule.onNodeWithText("300 caracteres").assertIsDisplayed()

        // Quick preset 100
        composeTestRule.onNodeWithTag("settings_long_text_preset_100").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(100, viewModel.uiState.value.longTextCharLimit)
        composeTestRule.onNodeWithText("100 caracteres").assertIsDisplayed()

        // Clamp below 100 via ViewModel
        viewModel.setConfirmLongTextLimit(40)
        assertEquals(100, viewModel.uiState.value.longTextCharLimit)

        // Fine tune +50 -> 150
        composeTestRule.onNodeWithTag("settings_long_text_limit_increase").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(150, viewModel.uiState.value.longTextCharLimit)
        composeTestRule.onNodeWithText("150 caracteres").assertIsDisplayed()

        // Quick preset 1000 and clamp above 1000
        composeTestRule.onNodeWithTag("settings_long_text_preset_1000").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1000, viewModel.uiState.value.longTextCharLimit)
        viewModel.setConfirmLongTextLimit(1500)
        assertEquals(1000, viewModel.uiState.value.longTextCharLimit)

        // Fine tune -50 -> 950
        composeTestRule.onNodeWithTag("settings_long_text_limit_decrease").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(950, viewModel.uiState.value.longTextCharLimit)

        // Quick preset 500 and verify DataStore persistence across ViewModel recreation
        composeTestRule.onNodeWithTag("settings_long_text_preset_500").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(500, viewModel.uiState.value.longTextCharLimit)

        var persistedLimit = 300
        var attempts = 0
        while (persistedLimit != 500 && attempts < 40) {
            Thread.sleep(25L)
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            persistedLimit = prefs.confirmLongTextLimit.first()
            attempts++
        }
        assertEquals(500, persistedLimit)

        viewModelStore.clear()
        val reopenedStore = ViewModelStore()
        val reopenedVm = ViewModelProvider(
            reopenedStore,
            ViewModelProvider.AndroidViewModelFactory(app)
        )[TranslationViewModel::class.java]
        awaitCondition { reopenedVm.uiState.value.longTextCharLimit == 500 }
        assertEquals(500, reopenedVm.uiState.value.longTextCharLimit)
        reopenedStore.clear()
    }

    @Test
    fun `scenario 11 - lowering or raising char limit dynamically re-evaluates active chat draft`() {
        var translationCalls = 0
        viewModel.textTranslatorOverride = { text, _, _ ->
            translationCalls++
            Result.success("EN: $text")
        }
        viewModel.setConfirmLongTextEnabled(true)
        viewModel.setMode(TranslationMode.TEXT)

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // 160 chars translates automatically under default 300 limit
        val text160 = buildTextOfLength(160)
        viewModel.onSourceTextChanged(text160, ChatInputOrigin.TYPED)
        awaitComposeCondition { viewModel.uiState.value.textTranslation.translatedText == "EN: $text160" }
        assertFalse(viewModel.uiState.value.textTranslation.isAwaitingLongTextConfirmation)
        assertEquals(1, translationCalls)

        // Lower limit to 100 -> active 160-char draft immediately enters confirmation pause
        viewModel.setConfirmLongTextLimit(100)
        composeTestRule.waitForIdle()
        assertTrue(viewModel.uiState.value.textTranslation.isAwaitingLongTextConfirmation)
        composeTestRule.onNodeWithTag("chat_long_text_review_notice").assertIsDisplayed()

        // Raise limit to 500 -> active 160-char draft resumes automatic real-time translation
        viewModel.setConfirmLongTextLimit(500)
        awaitComposeCondition {
            !viewModel.uiState.value.textTranslation.isAwaitingLongTextConfirmation &&
                translationCalls >= 2
        }
        assertFalse(viewModel.uiState.value.textTranslation.isAwaitingLongTextConfirmation)
        composeTestRule.onNodeWithTag("chat_long_text_review_notice").assertDoesNotExist()
    }
}
