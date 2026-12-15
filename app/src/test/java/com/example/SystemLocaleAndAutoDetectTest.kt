package com.example

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.ResolveInfo
import android.content.pm.ServiceInfo
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.audio.SpeechRecognizerManager
import com.example.data.local.AppDatabase
import com.example.data.local.ChatbotConversationSummary
import com.example.data.local.HistoryAppearancePreferences
import com.example.data.local.LanguagePreferences
import com.example.data.local.LongTextConfirmationPreferences
import com.example.data.local.TranslationNaturalizationPreferences
import com.example.data.mlkit.BilateralLanguageResolver
import com.example.data.mlkit.LanguageDetectionManager
import com.example.data.mlkit.SystemLanguageResolver
import com.example.data.model.AvailableLanguages
import com.example.data.model.ChatInputOrigin
import com.example.data.model.LanguagePickerTarget
import com.example.data.model.TranslationMode
import com.example.ui.MainScreen
import com.example.ui.TranslationViewModel
import com.example.ui.components.ChatbotConversationsSideDrawer
import com.example.ui.components.HamburgerDrawerSheet
import com.example.ui.components.LanguageSelectionScreen
import com.example.ui.theme.VozVivaTheme
import com.google.mlkit.nl.languageid.IdentifiedLanguage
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
import org.robolectric.shadows.ShadowSpeechRecognizer
import java.util.Locale
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class SystemLocaleAndAutoDetectTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var previousLocale: Locale
    private var viewModelStore: ViewModelStore? = null

    @Before
    fun setUp() {
        previousLocale = Locale.getDefault()
        app = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val serviceIntent = Intent(RecognitionService.SERVICE_INTERFACE)
        val resolveInfo = ResolveInfo().apply {
            serviceInfo = ServiceInfo().apply {
                packageName = app.packageName
                name = "com.example.TestRecognitionService"
            }
        }
        @Suppress("DEPRECATION")
        Shadows.shadowOf(app.packageManager).addResolveInfoForIntent(serviceIntent, resolveInfo)
        runBlocking {
            HistoryAppearancePreferences(app).clear()
            LanguagePreferences(app).clear()
            LongTextConfirmationPreferences(app).clear()
            TranslationNaturalizationPreferences(app).clear()
            val db = AppDatabase.getInstance(app)
            db.translationDao().clearAll()
            db.customDictionaryDao().clearAll()
        }
    }

    @After
    fun tearDown() {
        viewModelStore?.clear()
        viewModelStore = null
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

    private fun createViewModel(): TranslationViewModel {
        viewModelStore?.clear()
        val store = ViewModelStore()
        viewModelStore = store
        return ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory(app)
        )[TranslationViewModel::class.java].apply {
            isNetworkAvailable = { false }
            refreshNetworkConnectivity()
        }
    }

    private fun awaitCondition(timeoutMs: Long = 3_500L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            Thread.sleep(25L)
            ShadowLooper.idleMainLooper(25L, TimeUnit.MILLISECONDS)
        }
        ShadowLooper.runUiThreadTasks()
    }

    @Test
    fun `system language resolver maps device locales dynamically without Portuguese lock-in`() {
        val us = SystemLanguageResolver.resolveInitialPair(Locale.US)
        assertEquals("en-US" to "es-ES", us.sourceLanguage to us.targetLanguage)

        val br = SystemLanguageResolver.resolveInitialPair(Locale.Builder().setLanguage("pt").setRegion("BR").build())
        assertEquals("pt-BR" to "en-US", br.sourceLanguage to br.targetLanguage)

        val mx = SystemLanguageResolver.resolveInitialPair(Locale.Builder().setLanguage("es").setRegion("MX").build())
        assertEquals("es-MX" to "en-US", mx.sourceLanguage to mx.targetLanguage)

        val jp = SystemLanguageResolver.resolveInitialPair(Locale.JAPAN)
        assertEquals("ja" to "en-US", jp.sourceLanguage to jp.targetLanguage)

        val fr = SystemLanguageResolver.resolveInitialPair(Locale.FRANCE)
        assertEquals("fr-FR" to "en-US", fr.sourceLanguage to fr.targetLanguage)
    }

    @Test
    fun `view model initializes from system locale and persists manual pair across restarts`() {
        Locale.setDefault(Locale.US)
        val firstVm = createViewModel()
        assertEquals("en-US", firstVm.uiState.value.voiceSourceLanguage)
        assertEquals("es-ES", firstVm.uiState.value.voiceTargetLanguage)
        assertEquals(AvailableLanguages.AUTO_DETECT_LANGUAGE_CODE, firstVm.uiState.value.textTranslation.sourceLanguage)
        assertEquals("es-ES", firstVm.uiState.value.textTranslation.targetLanguage)

        firstVm.selectVoiceSourceLanguage("fr-FR")
        firstVm.selectVoiceTargetLanguage("ja")
        firstVm.selectSourceLanguage("es-ES")
        firstVm.selectTargetLanguage("de-DE")

        awaitCondition {
            runBlocking {
                val saved = LanguagePreferences(app).languageSettings.first()
                saved.voiceSource == "fr-FR" &&
                    saved.voiceTarget == "ja" &&
                    saved.textSource == "es-ES" &&
                    saved.textTarget == "de-DE"
            }
        }

        val restartedVm = createViewModel()
        awaitCondition {
            restartedVm.uiState.value.voiceSourceLanguage == "fr-FR" &&
                restartedVm.uiState.value.voiceTargetLanguage == "ja" &&
                restartedVm.uiState.value.textTranslation.sourceLanguage == "es-ES" &&
                restartedVm.uiState.value.textTranslation.targetLanguage == "de-DE"
        }
    }

    @Test
    fun `text mode starts on auto detect toward English for pt-BR and avoids same-language translation`() {
        Locale.setDefault(Locale.Builder().setLanguage("pt").setRegion("BR").build())
        val vm = createViewModel()
        vm.setMode(TranslationMode.TEXT)
        assertEquals(AvailableLanguages.AUTO_DETECT_LANGUAGE_CODE, vm.uiState.value.textTranslation.sourceLanguage)
        assertEquals("en-US", vm.uiState.value.textTranslation.targetLanguage)

        vm.languageDetectorOverride = { text, _ ->
            when {
                text.contains("Good morning") -> "en"
                text.contains("Bom dia") -> "pt"
                else -> null
            }
        }
        vm.textTranslatorOverride = { _, src, dst -> Result.success("[$src->$dst]") }

        vm.onSourceTextChanged("Good morning everyone", ChatInputOrigin.TYPED)
        awaitCondition {
            vm.uiState.value.textTranslation.translatedText == "[en-US->pt-BR]"
        }
        assertEquals(AvailableLanguages.AUTO_DETECT_LANGUAGE_CODE, vm.uiState.value.textTranslation.sourceLanguage)
        assertEquals("en-US", vm.uiState.value.textTranslation.detectedSourceLanguage)
        assertEquals("pt-BR", vm.uiState.value.textTranslation.targetLanguage)

        vm.onSourceTextChanged("", ChatInputOrigin.TYPED)
        assertEquals(AvailableLanguages.AUTO_DETECT_LANGUAGE_CODE, vm.uiState.value.textTranslation.sourceLanguage)
        assertEquals(null, vm.uiState.value.textTranslation.detectedSourceLanguage)
    }

    @Test
    fun `generalized anchor partner bilateral detection routes US English and French without Portuguese`() {
        Locale.setDefault(Locale.US)
        val vm = createViewModel()
        vm.selectVoiceSourceLanguage("en-US")
        vm.selectVoiceTargetLanguage("fr-FR")
        vm.languageDetectorOverride = { text, _ ->
            when {
                text.contains("Bonjour") -> "fr"
                text.contains("Hello") -> "en"
                else -> null
            }
        }
        val calls = mutableListOf<Triple<String, String, String>>()
        vm.textTranslatorOverride = { text, src, dst ->
            calls += Triple(text, src, dst)
            Result.success("[$src->$dst]")
        }

        vm.speechRecognizerManager.onFinalTranscript?.invoke("Bonjour tout le monde")
        awaitCondition { vm.uiState.value.history.any { it.originalText == "Bonjour tout le monde" } }
        assertEquals("fr-FR", vm.uiState.value.voiceSourceLanguage)
        assertEquals("en-US", vm.uiState.value.voiceTargetLanguage)
        assertEquals(Triple("Bonjour tout le monde", "fr-FR", "en-US"), calls.last())

        vm.speechRecognizerManager.onFinalTranscript?.invoke("Hello, nice to meet you")
        awaitCondition { vm.uiState.value.history.any { it.originalText == "Hello, nice to meet you" } }
        assertEquals("en-US", vm.uiState.value.voiceSourceLanguage)
        assertEquals("fr-FR", vm.uiState.value.voiceTargetLanguage)
        assertEquals(Triple("Hello, nice to meet you", "en-US", "fr-FR"), calls.last())
    }

    @Test
    fun `language detection manager biases close Latin ties toward active pair and keeps noisy tokens null`() {
        val manager = LanguageDetectionManager()
        val picked = manager.pickBestCandidate(
            cleanText = "Salut mon ami",
            letterCount = 11,
            candidates = listOf(
                IdentifiedLanguage("ro", 0.56f),
                IdentifiedLanguage("fr", 0.45f)
            ),
            recognizerHintTag = "fr-FR",
            preferredLanguages = setOf("en-US", "fr-FR")
        )
        assertEquals("fr", picked)

        val noMatch = manager.pickBestCandidate(
            cleanText = "ok",
            letterCount = 2,
            candidates = listOf(IdentifiedLanguage("en", 0.9f)),
            recognizerHintTag = null,
            preferredLanguages = setOf("en-US", "es-ES")
        )
        // Raw pickBestCandidate receives filtered text; verify full identifyLanguage guard
        assertEquals("en", noMatch)
        runBlocking {
            assertNull(manager.identifyLanguage("ok", preferredLanguages = setOf("en-US", "es-ES")))
        }
        manager.close()
    }

    @Test
    @Config(sdk = [34])
    fun `speech recognizer sets allowed detection languages on Android 14+`() {
        val manager = SpeechRecognizerManager(app)
        manager.startListening(
            languageCode = "en-US",
            continuous = true,
            autoDetectLanguage = true,
            allowedLanguageTags = listOf("en-US", "fr-FR")
        )
        ShadowLooper.runUiThreadTasks()

        val recognizer = ShadowSpeechRecognizer.getLatestSpeechRecognizer()
        val shadow = Shadows.shadowOf(recognizer)
        val intent = shadow.lastRecognizerIntent
        assertTrue(intent.getBooleanExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, false))
        assertEquals(
            arrayListOf("en-US", "fr-FR"),
            intent.getStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES)
        )
        manager.destroy()
    }

    @Test
    @Config(sdk = [30])
    fun `speech recognizer omits Android 14 detection extras cleanly on Android 11`() {
        val manager = SpeechRecognizerManager(app)
        manager.startListening(
            languageCode = "pt-BR",
            continuous = true,
            autoDetectLanguage = true,
            allowedLanguageTags = listOf("pt-BR", "en-US")
        )
        ShadowLooper.runUiThreadTasks()

        val recognizer = ShadowSpeechRecognizer.getLatestSpeechRecognizer()
        val shadow = Shadows.shadowOf(recognizer)
        val intent = shadow.lastRecognizerIntent
        assertFalse(intent.hasExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION))
        assertFalse(intent.hasExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES))
        assertEquals("pt-BR", intent.getStringExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE))
        manager.destroy()
    }

    @Test
    fun `chat top bar omits standalone globe and offline badge and selects auto detect via source picker`() {
        Locale.setDefault(Locale.US)
        val vm = createViewModel()
        vm.setMode(TranslationMode.TEXT)
        vm.languageDetectorOverride = { text, _ ->
            if (text.contains("Bonjour")) "fr" else null
        }
        vm.textTranslatorOverride = { text, src, dst ->
            Result.success("[$src->$dst] $text")
        }

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = vm)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("btn_chat_auto_detect_globe").assertDoesNotExist()
        composeTestRule.onNodeWithText("Offline").assertDoesNotExist()

        composeTestRule.onNodeWithTag("btn_source_lang").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("lang_item_auto").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertEquals(AvailableLanguages.AUTO_DETECT_LANGUAGE_CODE, vm.uiState.value.textTranslation.sourceLanguage)
        composeTestRule.onNodeWithText("🌐 AUTO").assertIsDisplayed()

        vm.onSourceTextChanged("Bonjour tout le monde", ChatInputOrigin.TYPED)
        awaitCondition {
            vm.uiState.value.textTranslation.translatedText.contains("[fr-FR->es-ES]")
        }
        assertEquals(AvailableLanguages.AUTO_DETECT_LANGUAGE_CODE, vm.uiState.value.textTranslation.sourceLanguage)
        assertEquals("fr-FR", vm.uiState.value.textTranslation.detectedSourceLanguage)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("🌐 FR").assertIsDisplayed()

        // Swapping must resolve concrete detected language instead of moving "auto" to targetLanguage
        vm.swapTextLanguages()
        assertEquals("es-ES", vm.uiState.value.textTranslation.sourceLanguage)
        assertEquals("fr-FR", vm.uiState.value.textTranslation.targetLanguage)
        assertFalse(BilateralLanguageResolver.isAutoDetect(vm.uiState.value.textTranslation.targetLanguage))
    }

    @Test
    fun `language selection screen shows auto detect item for text source and supports globe search`() {
        var selected: String? = null
        composeTestRule.setContent {
            VozVivaTheme {
                LanguageSelectionScreen(
                    target = LanguagePickerTarget.TEXT_SOURCE,
                    currentSelectedCode = "en-US",
                    downloadedModels = emptySet(),
                    downloadingModels = emptySet(),
                    onSelectLanguage = { selected = it },
                    onDownloadModel = {},
                    onDeleteModel = {},
                    onNavigateBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("lang_item_auto").assertIsDisplayed()

        composeTestRule.onNodeWithTag("input_language_search").performTextInput("globo")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("lang_item_auto").assertIsDisplayed().performClick()
        assertEquals(AvailableLanguages.AUTO_DETECT_LANGUAGE_CODE, selected)
    }

    @Test
    @Config(sdk = [30])
    fun `frosted drawers render cleanly on Android 11 without blur errors`() {
        composeTestRule.setContent {
            VozVivaTheme {
                HamburgerDrawerSheet(
                    isVoiceModeActive = true,
                    isChatModeActive = false,
                    onOpenAiChatbot = {},
                    onSelectVoiceMode = {},
                    onSelectChatMode = {},
                    onOpenHistory = {},
                    onOpenSettings = {},
                    onCloseDrawer = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("hamburger_drawer_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("menu_item_ai_chatbot").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [34])
    fun `chatbot frosted drawer renders cleanly on Android 14+`() {
        composeTestRule.setContent {
            VozVivaTheme {
                ChatbotConversationsSideDrawer(
                    conversations = listOf(
                        ChatbotConversationSummary(
                            id = 1L,
                            title = "Prática em Francês",
                            isPinned = false,
                            updatedAt = 1000L
                        )
                    ),
                    activeConversationId = 1L,
                    listState = rememberLazyListState(),
                    onStartNewConversation = {},
                    onSelectConversation = {},
                    onTogglePinConversation = {},
                    onRequestRenameConversation = {},
                    onDeleteConversation = {},
                    onCloseDrawer = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chatbot_conversations_panel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_chatbot_drawer_new_chat").assertIsDisplayed()
    }
}
