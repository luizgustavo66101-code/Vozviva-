package com.example

import android.Manifest
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.FirebaseTranslationNaturalizer
import com.example.data.ai.NaturalizationContextTurn
import com.example.data.ai.NaturalizationOutcome
import com.example.data.ai.NaturalizationRequest
import com.example.data.local.AppDatabase
import com.example.data.local.HistoryAppearancePreferences
import com.example.data.local.LongTextConfirmationPreferences
import com.example.data.local.TranslationNaturalizationPreferences
import com.example.data.model.ChatInputOrigin
import com.example.data.model.TranslationMode
import com.example.data.model.TranslationStatus
import com.example.data.model.VoiceEngine
import com.example.ui.MainScreen
import com.example.ui.TranslationViewModel
import com.example.ui.theme.VozVivaTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
class TranslationNaturalizationTest {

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
        while (!condition() && System.currentTimeMillis() < deadline) {
            Thread.sleep(30L)
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        }
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
    }

    private fun awaitComposeCondition(timeoutMs: Long = 3_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            Thread.sleep(30L)
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            composeTestRule.waitForIdle()
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun `plus button replaces paste in compact and expanded bars and opens menu with Colar and Naturalizar Traducao`() {
        viewModel.setMode(TranslationMode.TEXT)
        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("btn_paste_text").assertDoesNotExist()
        composeTestRule.onNodeWithTag("btn_composer_plus_menu").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("chat_composer_plus_menu").assertIsDisplayed()
        composeTestRule.onNodeWithTag("menu_item_paste").assertIsDisplayed()
        composeTestRule.onNodeWithText("Colar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("menu_item_naturalize").assertIsDisplayed()
        composeTestRule.onNodeWithText("Naturalizar Tradução").assertIsDisplayed()
        composeTestRule.onNodeWithText("Refina automaticamente com IA para soar natural").assertIsDisplayed()
        composeTestRule.onNodeWithTag("menu_item_naturalize_switch").assertIsOn()

        // Close menu and check expanded composer footer also hosts the + button
        composeTestRule.onNodeWithTag("menu_item_paste").performClick()
        composeTestRule.waitForIdle()
        viewModel.onSourceTextChanged("Linha 1\nLinha 2\nLinha 3")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("btn_expand_composer").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("btn_composer_plus_menu").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_composer_plus_menu").assertIsDisplayed()
        composeTestRule.onNodeWithTag("menu_item_naturalize_switch").assertIsOn()
    }

    @Test
    fun `tapping Colar in plus menu pastes clipboard text, closes menu, and sets PASTED origin`() {
        viewModel.setMode(TranslationMode.TEXT)
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("clip", "Texto colado via menu"))

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("btn_composer_plus_menu").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("menu_item_paste").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("chat_composer_plus_menu").assertDoesNotExist()
        assertEquals("Texto colado via menu", viewModel.uiState.value.textTranslation.sourceText)
        assertEquals(ChatInputOrigin.PASTED, viewModel.uiState.value.textTranslation.lastInputOrigin)
    }

    @Test
    fun `naturalize toggle defaults to true, toggles in plus menu, and persists across ViewModel recreation`() = kotlinx.coroutines.test.runTest {
        val prefs = TranslationNaturalizationPreferences(app)
        assertTrue(prefs.isNaturalizeTranslationEnabled.first())
        assertTrue(viewModel.uiState.value.isNaturalizeTranslationEnabled)

        viewModel.setMode(TranslationMode.TEXT)
        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("btn_composer_plus_menu").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("menu_item_naturalize_switch").assertIsOn()

        composeTestRule.onNodeWithTag("menu_item_naturalize_switch").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("menu_item_naturalize_switch").assertIsOff()
        assertFalse(viewModel.uiState.value.isNaturalizeTranslationEnabled)

        awaitCondition { runBlocking { !prefs.isNaturalizeTranslationEnabled.first() } }
        assertFalse(prefs.isNaturalizeTranslationEnabled.first())

        // Recreate ViewModel and verify false persists
        viewModelStore.clear()
        val reopenedStore = ViewModelStore()
        val reopenedVm = ViewModelProvider(
            reopenedStore,
            ViewModelProvider.AndroidViewModelFactory(app)
        )[TranslationViewModel::class.java]
        awaitCondition { !reopenedVm.uiState.value.isNaturalizeTranslationEnabled }
        assertFalse(reopenedVm.uiState.value.isNaturalizeTranslationEnabled)

        // Toggle back ON and verify true persists
        reopenedVm.toggleNaturalizeTranslationEnabled()
        awaitCondition { runBlocking { prefs.isNaturalizeTranslationEnabled.first() } }
        assertTrue(prefs.isNaturalizeTranslationEnabled.first())
        reopenedStore.clear()
    }

    @Test
    fun `typing pause runs ML Kit first then replaces translatedText with naturalized AI output without extra badge`() {
        var mlKitCalls = 0
        var aiCalls = 0
        viewModel.textTranslatorOverride = { text, _, _ ->
            mlKitCalls++
            Result.success("Literal: $text")
        }
        viewModel.translationNaturalizerOverride = { original, _, _, _ ->
            aiCalls++
            Result.success("Natural: $original")
        }
        viewModel.setMode(TranslationMode.TEXT)

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        viewModel.onSourceTextChanged("Isso faz sentido", ChatInputOrigin.TYPED)

        // Advance past 300ms ML Kit debounce, before 1s AI pause fires
        Thread.sleep(50L)
        ShadowLooper.idleMainLooper(350, java.util.concurrent.TimeUnit.MILLISECONDS)
        composeTestRule.waitForIdle()
        awaitComposeCondition {
            viewModel.uiState.value.textTranslation.translatedText == "Literal: Isso faz sentido"
        }
        assertEquals(1, mlKitCalls)
        assertEquals(0, aiCalls)

        // Advance past ~1s pause -> AI replaces translatedText directly without extra badge
        ShadowLooper.idleMainLooper(800, java.util.concurrent.TimeUnit.MILLISECONDS)
        awaitComposeCondition {
            viewModel.uiState.value.textTranslation.translatedText == "Natural: Isso faz sentido" &&
                !viewModel.uiState.value.textTranslation.isNaturalizing
        }
        assertEquals(1, aiCalls)
        assertEquals("Natural: Isso faz sentido", viewModel.uiState.value.textTranslation.translatedText)
        composeTestRule.onNodeWithTag("translated_text_output").assertIsDisplayed()
        composeTestRule.onNodeWithText("Natural: Isso faz sentido").assertIsDisplayed()

        // Tapping send right after 1s pause does NOT trigger a duplicate AI call
        composeTestRule.onNodeWithTag("chat_send_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, aiCalls)
        assertTrue(
            viewModel.uiState.value.history.any {
                it.originalText == "Isso faz sentido" && it.translatedText == "Natural: Isso faz sentido"
            }
        )
    }

    @Test
    fun `immediate send before 1s pause awaits naturalization and saves naturalized result to history`() {
        var aiCalls = 0
        viewModel.textTranslatorOverride = { text, _, _ ->
            Result.success("Literal: $text")
        }
        viewModel.translationNaturalizerOverride = { original, _, _, _ ->
            aiCalls++
            Result.success("Natural: $original")
        }
        viewModel.setMode(TranslationMode.TEXT)

        viewModel.onSourceTextChanged("Tudo certo por aqui", ChatInputOrigin.TYPED)
        // Send immediately before 300ms debounce or 1s pause
        viewModel.submitChatTextTranslation()

        awaitCondition {
            !viewModel.uiState.value.textTranslation.isTranslating &&
                !viewModel.uiState.value.textTranslation.isNaturalizing &&
                viewModel.uiState.value.textTranslation.translatedText == "Natural: Tudo certo por aqui" &&
                viewModel.uiState.value.history.any {
                    it.databaseId > 0L &&
                        it.originalText == "Tudo certo por aqui" &&
                        it.translatedText == "Natural: Tudo certo por aqui"
                }
        }

        assertEquals(1, aiCalls)
        assertTrue(
            viewModel.uiState.value.history.any {
                it.originalText == "Tudo certo por aqui" && it.translatedText == "Natural: Tudo certo por aqui"
            }
        )
    }

    @Test
    fun `offline mode shows offline notice in plus menu, skips AI, and uses local ML Kit translation`() {
        var aiCalls = 0
        viewModel.isNetworkAvailable = { false }
        viewModel.refreshNetworkConnectivity()
        viewModel.textTranslatorOverride = { text, _, _ ->
            Result.success("Literal: $text")
        }
        viewModel.translationNaturalizerOverride = { original, _, _, _ ->
            aiCalls++
            Result.success("Natural: $original")
        }
        viewModel.setMode(TranslationMode.TEXT)

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("btn_composer_plus_menu").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Offline — usando tradução local ML Kit").assertIsDisplayed()
        // Dismiss menu by clicking paste (empty clip)
        composeTestRule.onNodeWithTag("menu_item_paste").performClick()
        composeTestRule.waitForIdle()

        viewModel.onSourceTextChanged("Bom dia", ChatInputOrigin.TYPED)
        awaitComposeCondition {
            viewModel.uiState.value.textTranslation.translatedText == "Literal: Bom dia"
        }

        // Wait well past 1s pause to confirm AI is never called offline
        Thread.sleep(900L)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        composeTestRule.waitForIdle()
        assertEquals(0, aiCalls)
        assertEquals("Literal: Bom dia", viewModel.uiState.value.textTranslation.translatedText)

        composeTestRule.onNodeWithTag("chat_send_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, aiCalls)
        assertTrue(
            viewModel.uiState.value.history.any {
                it.originalText == "Bom dia" && it.translatedText == "Literal: Bom dia"
            }
        )
    }

    @Test
    fun `when naturalization fails or is disabled, app gracefully preserves ML Kit literal translation`() {
        var aiCalls = 0
        viewModel.textTranslatorOverride = { text, _, _ ->
            Result.success("Literal: $text")
        }
        viewModel.translationNaturalizerOverride = { _, _, _, _ ->
            aiCalls++
            Result.failure(IllegalStateException("Network timeout"))
        }
        viewModel.setMode(TranslationMode.TEXT)

        viewModel.onSourceTextChanged("Preciso de ajuda", ChatInputOrigin.TYPED)
        awaitCondition { aiCalls == 1 && !viewModel.uiState.value.textTranslation.isNaturalizing }

        assertEquals("Literal: Preciso de ajuda", viewModel.uiState.value.textTranslation.translatedText)
        assertNull(viewModel.uiState.value.textTranslation.errorMessage)

        // Send when naturalization fails also keeps literal translation and saves to history
        viewModel.submitChatTextTranslation()
        awaitCondition {
            !viewModel.uiState.value.textTranslation.isTranslating &&
                !viewModel.uiState.value.textTranslation.isNaturalizing &&
                viewModel.uiState.value.history.any { it.originalText == "Preciso de ajuda" }
        }
        assertEquals("Literal: Preciso de ajuda", viewModel.uiState.value.textTranslation.translatedText)
        assertNull(viewModel.uiState.value.textTranslation.errorMessage)
        assertTrue(
            viewModel.uiState.value.history.any {
                it.originalText == "Preciso de ajuda" && it.translatedText == "Literal: Preciso de ajuda"
            }
        )

        // Toggling OFF prevents AI calls completely
        val callsBeforeOff = aiCalls
        viewModel.setNaturalizeTranslationEnabled(false)
        viewModel.onSourceTextChanged("Obrigado", ChatInputOrigin.TYPED)
        awaitCondition { viewModel.uiState.value.textTranslation.translatedText == "Literal: Obrigado" }
        Thread.sleep(900L)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertEquals(callsBeforeOff, aiCalls)
    }

    @Test
    fun `settings naturalize section syncs bidirectionally with plus menu and stops auto naturalization when off`() = kotlinx.coroutines.test.runTest {
        var aiCalls = 0
        viewModel.textTranslatorOverride = { text, _, _ ->
            Result.success("Literal: $text")
        }
        viewModel.translationNaturalizerOverride = { original, _, _, _ ->
            aiCalls++
            Result.success("Natural: $original")
        }
        viewModel.setMode(TranslationMode.TEXT)

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // Open Settings and verify new Naturalizar Tradução card and ON switch
        composeTestRule.onNodeWithTag("top_settings_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_naturalize_translation_card")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_naturalize_translation_switch")
            .assertIsOn()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_naturalize_translation_switch").assertIsOff()
        assertFalse(viewModel.uiState.value.isNaturalizeTranslationEnabled)
        val prefs = TranslationNaturalizationPreferences(app)
        awaitCondition { runBlocking { !prefs.isNaturalizeTranslationEnabled.first() } }
        assertFalse(prefs.isNaturalizeTranslationEnabled.first())

        // Close Settings and check + menu switch is synced OFF with manual hint
        composeTestRule.onNodeWithTag("settings_close_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("btn_composer_plus_menu").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("menu_item_naturalize_switch").assertIsOff()
        composeTestRule.onNodeWithText("Automático desativado • Toque aqui para naturalizar").assertIsDisplayed()

        // Dismiss menu and verify auto-naturalize does not trigger on pause or send
        composeTestRule.onNodeWithTag("menu_item_paste").performClick()
        composeTestRule.waitForIdle()

        viewModel.onSourceTextChanged("Como vai?", ChatInputOrigin.TYPED)
        awaitComposeCondition {
            viewModel.uiState.value.textTranslation.translatedText == "Literal: Como vai?"
        }
        Thread.sleep(900L)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertEquals(0, aiCalls)

        composeTestRule.onNodeWithTag("chat_send_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, aiCalls)

        // Toggle back ON via + menu and confirm Settings switch reflects ON
        composeTestRule.onNodeWithTag("btn_composer_plus_menu").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("menu_item_naturalize_switch").performClick()
        composeTestRule.waitForIdle()
        assertTrue(viewModel.uiState.value.isNaturalizeTranslationEnabled)
        composeTestRule.onNodeWithTag("menu_item_paste").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("top_settings_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_naturalize_translation_switch")
            .performScrollTo()
            .assertIsOn()
    }

    @Test
    fun `when auto mode is off, tapping naturalize row runs manual naturalization and shows visual confirmation`() {
        var aiCalls = 0
        viewModel.textTranslatorOverride = { text, _, _ ->
            Result.success("Literal: $text")
        }
        viewModel.translationNaturalizerOverride = { original, _, _, _ ->
            aiCalls++
            Result.success("Natural: $original")
        }
        viewModel.setNaturalizeTranslationEnabled(false)
        viewModel.setMode(TranslationMode.TEXT)

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        viewModel.onSourceTextChanged("Estou com pressa", ChatInputOrigin.TYPED)
        awaitComposeCondition {
            viewModel.uiState.value.textTranslation.translatedText == "Literal: Estou com pressa"
        }
        assertEquals(0, aiCalls)

        // Open + menu and tap the row (while switch stays OFF) to naturalize manually
        composeTestRule.onNodeWithTag("btn_composer_plus_menu").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("menu_item_naturalize_switch").assertIsOff()
        composeTestRule.onNodeWithTag("menu_item_naturalize").performClick()

        awaitComposeCondition {
            viewModel.uiState.value.textTranslation.translatedText == "Natural: Estou com pressa" &&
                viewModel.uiState.value.textTranslation.isManualNaturalizeConfirmed &&
                !viewModel.uiState.value.textTranslation.isNaturalizing
        }

        assertEquals(1, aiCalls)
        assertFalse(viewModel.uiState.value.isNaturalizeTranslationEnabled)
        assertEquals(1L, viewModel.uiState.value.textTranslation.manualNaturalizeEventId)
        composeTestRule.onNodeWithTag("chat_composer_plus_menu").assertDoesNotExist()
        composeTestRule.onNodeWithText("Natural: Estou com pressa").assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_manual_naturalize_confirmation").assertIsDisplayed()
        composeTestRule.onNodeWithText("Naturalizado com IA").assertIsDisplayed()

        // Manual tap while offline shows notice and does NOT invoke AI
        viewModel.isNetworkAvailable = { false }
        viewModel.refreshNetworkConnectivity()
        viewModel.naturalizeCurrentChatTranslationManually()
        assertEquals(1, aiCalls)
        assertTrue(viewModel.uiState.value.fallbackNotice?.contains("internet") == true)
    }

    @Test
    fun `native prompt builder includes regional variant metadata, recent conversation context, and semantic fidelity guards`() {
        val usPrompt = FirebaseTranslationNaturalizer.buildPrompt(
            NaturalizationRequest(
                originalText = "Estou muito cansado, acho que vou dormir.",
                literalTranslation = "I am very tired, I think I am going to sleep.",
                sourceLanguageCode = "pt-BR",
                sourceLanguageName = "Português",
                sourceLanguageNativeName = "Português (Brasil)",
                sourceCountryName = "Brasil",
                targetLanguageCode = "en-US",
                targetLanguageName = "Inglês",
                targetLanguageNativeName = "English (US)",
                targetCountryName = "Estados Unidos",
                conversationHistory = listOf(
                    NaturalizationContextTurn("Que dia longo hoje!", "What a long day today!"),
                    NaturalizationContextTurn("Nem me fale, trabalhei até tarde.", "Tell me about it, I worked late.")
                )
            )
        )

        assertTrue(usPrompt.contains("English (US)"))
        assertTrue(usPrompt.contains("Estados Unidos"))
        assertTrue(usPrompt.contains("en-US"))
        assertTrue(usPrompt.contains("Português (Brasil)"))
        assertTrue(usPrompt.contains("recentConversation"))
        assertTrue(usPrompt.contains("Que dia longo hoje!"))
        assertTrue(usPrompt.contains("Naturalize without inventing"))
        assertTrue(usPrompt.contains("Never force artificial slang"))
        assertTrue(usPrompt.contains("Would a native speaker"))

        val arPrompt = FirebaseTranslationNaturalizer.buildPrompt(
            NaturalizationRequest(
                originalText = "Você quer ir comigo?",
                literalTranslation = "¿Quieres ir conmigo?",
                sourceLanguageCode = "pt-BR",
                sourceLanguageName = "Português",
                sourceLanguageNativeName = "Português (Brasil)",
                sourceCountryName = "Brasil",
                targetLanguageCode = "es-AR",
                targetLanguageName = "Espanhol",
                targetLanguageNativeName = "Español (Argentina)",
                targetCountryName = "Argentina"
            )
        )
        assertTrue(arPrompt.contains("Español (Argentina)"))
        assertTrue(arPrompt.contains("Argentina"))
        assertTrue(arPrompt.contains("es-AR"))

        val jaPrompt = FirebaseTranslationNaturalizer.buildPrompt(
            NaturalizationRequest(
                originalText = "Com licença, pode me ajudar?",
                literalTranslation = "すみません、手伝ってくれますか？",
                sourceLanguageCode = "pt-BR",
                sourceLanguageName = "Português",
                sourceLanguageNativeName = "Português (Brasil)",
                sourceCountryName = "Brasil",
                targetLanguageCode = "ja",
                targetLanguageName = "Japonês",
                targetLanguageNativeName = "日本語",
                targetCountryName = "Japão"
            )
        )
        assertTrue(jaPrompt.contains("日本語"))
        assertTrue(jaPrompt.contains("Japão"))
        assertTrue(jaPrompt.contains("[ja]"))
    }

    @Test
    fun `chat naturalization forwards regional variant and chronological recent conversation context`() {
        val capturedRequests = mutableListOf<NaturalizationRequest>()
        viewModel.textTranslatorOverride = { text, _, _ ->
            Result.success("Literal: $text")
        }
        viewModel.naturalizationRequestOverride = { request ->
            capturedRequests += request
            Result.success("Natural: ${request.originalText}")
        }
        viewModel.setMode(TranslationMode.TEXT)
        viewModel.selectSourceLanguage("pt-BR")
        viewModel.selectTargetLanguage("es-AR")

        viewModel.onSourceTextChanged("Oi, tudo bem?", ChatInputOrigin.TYPED)
        viewModel.submitChatTextTranslation()
        awaitCondition {
            viewModel.uiState.value.history.any {
                it.databaseId > 0L && it.originalText == "Oi, tudo bem?"
            }
        }

        viewModel.onSourceTextChanged("Você quer tomar um café mais tarde?", ChatInputOrigin.TYPED)
        viewModel.submitChatTextTranslation()
        awaitCondition {
            viewModel.uiState.value.history.any {
                it.databaseId > 0L && it.originalText == "Você quer tomar um café mais tarde?"
            }
        }

        val secondReq = capturedRequests.last()
        assertEquals("es-AR", secondReq.targetLanguageCode)
        assertEquals("Español (Argentina)", secondReq.targetLanguageNativeName)
        assertEquals("Argentina", secondReq.targetCountryName)
        assertTrue(
            secondReq.conversationHistory.any {
                it.originalText == "Oi, tudo bem?" && it.translatedText == "Natural: Oi, tudo bem?"
            }
        )
    }

    @Test
    fun `voice mode final transcript runs ML Kit then native AI naturalization, updates card and history, and falls back offline or when disabled`() {
        val capturedVoiceRequests = mutableListOf<NaturalizationRequest>()
        viewModel.setVoiceEngine(VoiceEngine.NATIVE_MLKIT)
        viewModel.selectVoiceSourceLanguage("pt-BR")
        viewModel.selectVoiceTargetLanguage("en-US")
        viewModel.setMode(TranslationMode.CONTINUOUS)

        viewModel.textTranslatorOverride = { text, _, _ ->
            Result.success("Literal Voice: $text")
        }
        viewModel.naturalizationRequestOverride = { request ->
            capturedVoiceRequests += request
            Result.success("I'm exhausted. I think I'm gonna get some sleep.")
        }

        viewModel.speechRecognizerManager.onFinalTranscript?.invoke("Estou muito cansado, acho que vou dormir.")

        awaitCondition {
            viewModel.uiState.value.status == TranslationStatus.IDLE &&
                viewModel.uiState.value.translatedText == "I'm exhausted. I think I'm gonna get some sleep." &&
                viewModel.uiState.value.history.any {
                    it.databaseId > 0L &&
                        it.originalText == "Estou muito cansado, acho que vou dormir." &&
                        it.translatedText == "I'm exhausted. I think I'm gonna get some sleep."
                }
        }

        assertEquals(1, capturedVoiceRequests.size)
        assertEquals("en-US", capturedVoiceRequests.first().targetLanguageCode)
        assertEquals("English (US)", capturedVoiceRequests.first().targetLanguageNativeName)
        assertEquals("Estados Unidos", capturedVoiceRequests.first().targetCountryName)

        // When AI fails in Voice mode, ML Kit output is preserved gracefully
        viewModel.naturalizationRequestOverride = {
            Result.failure(IllegalStateException("Network error"))
        }
        viewModel.speechRecognizerManager.onFinalTranscript?.invoke("Preciso falar com você.")
        awaitCondition {
            viewModel.uiState.value.status == TranslationStatus.IDLE &&
                viewModel.uiState.value.translatedText == "Literal Voice: Preciso falar com você." &&
                viewModel.uiState.value.history.any {
                    it.databaseId > 0L &&
                        it.originalText == "Preciso falar com você." &&
                        it.translatedText == "Literal Voice: Preciso falar com você."
                }
        }

        // When disabled in Settings, Voice mode skips AI completely
        var aiCallsWhenDisabled = 0
        viewModel.naturalizationRequestOverride = {
            aiCallsWhenDisabled++
            Result.success("Should not run")
        }
        viewModel.setNaturalizeTranslationEnabled(false)
        viewModel.speechRecognizerManager.onFinalTranscript?.invoke("Até logo!")
        awaitCondition {
            viewModel.uiState.value.status == TranslationStatus.IDLE &&
                viewModel.uiState.value.translatedText == "Literal Voice: Até logo!"
        }
        assertEquals(0, aiCallsWhenDisabled)

        // When offline even if enabled, Voice mode skips AI completely
        viewModel.setNaturalizeTranslationEnabled(true)
        viewModel.isNetworkAvailable = { false }
        viewModel.refreshNetworkConnectivity()
        viewModel.speechRecognizerManager.onFinalTranscript?.invoke("Bom trabalho!")
        awaitCondition {
            viewModel.uiState.value.status == TranslationStatus.IDLE &&
                viewModel.uiState.value.translatedText == "Literal Voice: Bom trabalho!"
        }
        assertEquals(0, aiCallsWhenDisabled)
    }

    @Test
    fun `cancelling in-flight chat translation by rapid typing or submit never sets errorMessage`() {
        val firstCallStarted = kotlinx.coroutines.CompletableDeferred<Unit>()
        var callCount = 0
        viewModel.textTranslatorOverride = { text, _, _ ->
            callCount++
            if (callCount == 1) {
                firstCallStarted.complete(Unit)
                // Simulate a long-running ML Kit call interrupted by coroutine cancellation
                kotlinx.coroutines.awaitCancellation()
            } else {
                Result.success("Translated: $text")
            }
        }
        viewModel.setNaturalizeTranslationEnabled(false)
        viewModel.setMode(TranslationMode.TEXT)

        viewModel.onSourceTextChanged("Primeira frase", ChatInputOrigin.TYPED)
        Thread.sleep(50L)
        ShadowLooper.idleMainLooper(350, java.util.concurrent.TimeUnit.MILLISECONDS)
        awaitCondition { firstCallStarted.isCompleted }

        // Interrupt the first suspended translation with a new keystroke
        viewModel.onSourceTextChanged("Segunda frase", ChatInputOrigin.TYPED)
        Thread.sleep(50L)
        ShadowLooper.idleMainLooper(350, java.util.concurrent.TimeUnit.MILLISECONDS)

        awaitCondition {
            viewModel.uiState.value.textTranslation.translatedText == "Translated: Segunda frase" &&
                !viewModel.uiState.value.textTranslation.isTranslating
        }
        assertNull(viewModel.uiState.value.textTranslation.errorMessage)

        // Even if an underlying layer returns Result.failure(CancellationException), no error is surfaced
        viewModel.textTranslatorOverride = { _, _, _ ->
            Result.failure(kotlinx.coroutines.CancellationException("StandaloneCoroutine was cancelled"))
        }
        viewModel.onSourceTextChanged("Terceira frase", ChatInputOrigin.TYPED)
        Thread.sleep(50L)
        ShadowLooper.idleMainLooper(350, java.util.concurrent.TimeUnit.MILLISECONDS)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertNull(viewModel.uiState.value.textTranslation.errorMessage)
    }

    @Test
    fun `voice mode and chat dictation restore punctuated original from detailed AI naturalization without altering words`() {
        val capturedDetailedRequests = mutableListOf<NaturalizationRequest>()
        viewModel.setVoiceEngine(VoiceEngine.NATIVE_MLKIT)
        viewModel.selectVoiceSourceLanguage("pt-BR")
        viewModel.selectVoiceTargetLanguage("en-US")
        viewModel.setMode(TranslationMode.CONTINUOUS)

        viewModel.textTranslatorOverride = { text, _, _ ->
            Result.success("Literal: $text")
        }
        viewModel.naturalizationDetailedOverride = { request ->
            capturedDetailedRequests += request
            Result.success(
                NaturalizationOutcome(
                    naturalizedText = "Hey, how are you doing? I'm waiting outside.",
                    punctuatedOriginal = "Oi, tudo bem com você? Estou esperando aqui fora."
                )
            )
        }

        val unpunctuatedSpeech = "Oi tudo bem com você estou esperando aqui fora"
        viewModel.speechRecognizerManager.onFinalTranscript?.invoke(unpunctuatedSpeech)

        awaitCondition {
            viewModel.uiState.value.status == TranslationStatus.IDLE &&
                viewModel.uiState.value.originalText == "Oi, tudo bem com você? Estou esperando aqui fora." &&
                viewModel.uiState.value.history.any {
                    it.databaseId > 0L &&
                        it.originalText == "Oi, tudo bem com você? Estou esperando aqui fora." &&
                        it.translatedText == "Hey, how are you doing? I'm waiting outside."
                }
        }

        assertTrue(capturedDetailedRequests.single().requestPunctuatedOriginal)

        // Chat voice dictation submission also applies punctuated original cleanly
        viewModel.setMode(TranslationMode.TEXT)
        viewModel.selectSourceLanguage("pt-BR")
        viewModel.selectTargetLanguage("en-US")
        viewModel.naturalizationDetailedOverride = { request ->
            capturedDetailedRequests += request
            Result.success(
                NaturalizationOutcome(
                    naturalizedText = "Can we talk later, please?",
                    punctuatedOriginal = "Podemos conversar depois, por favor?"
                )
            )
        }
        viewModel.onSourceTextChanged("Podemos conversar depois por favor", ChatInputOrigin.VOICE_DICTATION)
        viewModel.submitChatTextTranslation()

        awaitCondition {
            !viewModel.uiState.value.textTranslation.isTranslating &&
                !viewModel.uiState.value.textTranslation.isNaturalizing &&
                viewModel.uiState.value.history.any {
                    it.databaseId > 0L &&
                        it.originalText == "Podemos conversar depois, por favor?" &&
                        it.translatedText == "Can we talk later, please?"
                }
        }
        assertTrue(capturedDetailedRequests.last().requestPunctuatedOriginal)
    }
}
