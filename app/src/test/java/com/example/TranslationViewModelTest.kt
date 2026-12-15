package com.example

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.TranslationMode
import com.example.data.model.TranslationStatus
import com.example.ui.TranslationViewModel
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TranslationViewModelTest {

    private lateinit var app: Application
    private lateinit var viewModelStore: androidx.lifecycle.ViewModelStore
    private lateinit var viewModel: TranslationViewModel
    private lateinit var previousLocale: Locale

    @Before
    fun setUp() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale("pt", "BR"))
        app = ApplicationProvider.getApplicationContext()
        val serviceIntent = android.content.Intent(android.speech.RecognitionService.SERVICE_INTERFACE)
        val resolveInfo = android.content.pm.ResolveInfo().apply {
            serviceInfo = android.content.pm.ServiceInfo().apply {
                packageName = app.packageName
                name = "com.example.TestRecognitionService"
            }
        }
        @Suppress("DEPRECATION")
        shadowOf(app.packageManager).addResolveInfoForIntent(serviceIntent, resolveInfo)
        kotlinx.coroutines.runBlocking {
            com.example.data.local.HistoryAppearancePreferences(app).clear()
            com.example.data.local.LanguagePreferences(app).clear()
            com.example.data.local.LongTextConfirmationPreferences(app).clear()
            com.example.data.local.TranslationNaturalizationPreferences(app).clear()
            com.example.data.local.VoicePreferences(app).clear()
            val db = com.example.data.local.AppDatabase.getInstance(app)
            db.translationDao().clearAll()
            db.customDictionaryDao().clearAll()
        }
        viewModelStore = androidx.lifecycle.ViewModelStore()
        viewModel = androidx.lifecycle.ViewModelProvider(
            viewModelStore,
            androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory(app)
        )[TranslationViewModel::class.java]
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        kotlinx.coroutines.runBlocking {
            com.example.data.local.HistoryAppearancePreferences(app).clear()
            com.example.data.local.LanguagePreferences(app).clear()
            com.example.data.local.LongTextConfirmationPreferences(app).clear()
            com.example.data.local.TranslationNaturalizationPreferences(app).clear()
            com.example.data.local.VoicePreferences(app).clear()
            val db = com.example.data.local.AppDatabase.getInstance(app)
            db.translationDao().clearAll()
            db.customDictionaryDao().clearAll()
        }
        Locale.setDefault(previousLocale)
    }

    @Test
    fun `initial state is idle`() {
        val factoryCreated = androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory
            .getInstance(app)
            .create(TranslationViewModel::class.java)
        assertNotNull(factoryCreated)

        val state = viewModel.uiState.value
        assertEquals(TranslationStatus.IDLE, state.status)
        assertEquals(TranslationMode.CONTINUOUS, state.mode)
        assertTrue(state.showEarphoneWarning)
    }

    @Test
    fun `switchMode toggles between continuous and walkie talkie`() {
        assertEquals(TranslationMode.CONTINUOUS, viewModel.uiState.value.mode)

        viewModel.switchMode()
        assertEquals(TranslationMode.WALKIE_TALKIE, viewModel.uiState.value.mode)

        viewModel.switchMode()
        assertEquals(TranslationMode.CONTINUOUS, viewModel.uiState.value.mode)
    }

    @Test
    fun `dismissEarphoneWarning hides banner`() {
        assertTrue(viewModel.uiState.value.showEarphoneWarning)
        viewModel.dismissEarphoneWarning()
        assertFalse(viewModel.uiState.value.showEarphoneWarning)
    }

    @Test
    fun `onMicPermissionResult updates state appropriately`() {
        viewModel.onMicPermissionResult(isGranted = true, shouldShowRationale = false, triggerActionAfterGrant = false)
        assertTrue(viewModel.uiState.value.hasMicPermission)
        assertFalse(viewModel.uiState.value.showPermissionErrorDialog)

        viewModel.onMicPermissionResult(isGranted = false, shouldShowRationale = true, triggerActionAfterGrant = false)
        assertFalse(viewModel.uiState.value.hasMicPermission)
        assertTrue(viewModel.uiState.value.showPermissionErrorDialog)
    }

    @Test
    fun `saveApiKey updates hasValidApiKey`() {
        viewModel.saveApiKey("AIzaSyNewCustomKey")
        assertTrue(viewModel.uiState.value.hasValidApiKey)
        assertFalse(viewModel.uiState.value.isDemoModeActive)

        viewModel.clearApiKey()
        if (viewModel.apiKeyManager.isConfiguredViaBuildConfig()) {
            assertTrue(viewModel.uiState.value.hasValidApiKey)
        } else {
            assertFalse(viewModel.uiState.value.hasValidApiKey)
            assertTrue(viewModel.uiState.value.isDemoModeActive)
        }
    }

    @Test
    fun `turnCompleted adds item to history`() {
        viewModel.onTextReceived("Olá, mundo!")
        viewModel.onTurnCompleted()

        val history = viewModel.uiState.value.history
        assertEquals(1, history.size)
        assertEquals("Olá, mundo!", history[0].translatedText)
    }

    @Test
    fun `setMode to TEXT updates mode`() {
        viewModel.setMode(TranslationMode.TEXT)
        assertEquals(TranslationMode.TEXT, viewModel.uiState.value.mode)
    }

    @Test
    fun `swapTextLanguages swaps source and target language`() {
        assertEquals(
            com.example.data.model.AvailableLanguages.AUTO_DETECT_LANGUAGE_CODE,
            viewModel.uiState.value.textTranslation.sourceLanguage
        )
        assertEquals("en-US", viewModel.uiState.value.textTranslation.targetLanguage)

        viewModel.swapTextLanguages()

        assertEquals("en-US", viewModel.uiState.value.textTranslation.sourceLanguage)
        assertEquals("pt-BR", viewModel.uiState.value.textTranslation.targetLanguage)

        viewModel.swapTextLanguages()

        assertEquals("pt-BR", viewModel.uiState.value.textTranslation.sourceLanguage)
        assertEquals("en-US", viewModel.uiState.value.textTranslation.targetLanguage)
    }

    @Test
    fun `selectSourceLanguage and selectTargetLanguage work correctly`() {
        viewModel.selectSourceLanguage("es-ES")
        assertEquals("es-ES", viewModel.uiState.value.textTranslation.sourceLanguage)

        viewModel.selectTargetLanguage("fr-FR")
        assertEquals("fr-FR", viewModel.uiState.value.textTranslation.targetLanguage)
    }

    @Test
    fun `saveCurrentTextTranslationToHistory adds item to history`() {
        viewModel.onSourceTextChanged("Bom dia")
        viewModel.saveApiKey("key")
        // Simulate a translated state
        val currentHistoryCount = viewModel.uiState.value.history.size

        // Manually test saving
        viewModel.selectSourceLanguage("pt-BR")
        viewModel.selectTargetLanguage("en-US")
        viewModel.onSourceTextChanged("Olá")
        // If translated text is empty it shouldn't save
        viewModel.saveCurrentTextTranslationToHistory()
        assertEquals(currentHistoryCount, viewModel.uiState.value.history.size)
    }

    @Test
    fun `clearTextTranslation clears text fields`() {
        viewModel.onSourceTextChanged("Texto para limpar")
        assertEquals("Texto para limpar", viewModel.uiState.value.textTranslation.sourceText)

        viewModel.clearTextTranslation()
        assertEquals("", viewModel.uiState.value.textTranslation.sourceText)
        assertEquals("", viewModel.uiState.value.textTranslation.lastOriginalText)
        assertEquals("", viewModel.uiState.value.textTranslation.translatedText)
    }

    @Test
    fun `submitChatTextTranslation translates immediately, clears input, persists to history, and supports starring`() = kotlinx.coroutines.test.runTest {
        viewModel.textTranslatorOverride = { text, _, _ -> Result.success("Good evening ($text)") }
        viewModel.onSourceTextChanged("Boa noite")
        viewModel.submitChatTextTranslation()

        assertEquals("", viewModel.uiState.value.textTranslation.sourceText)
        assertEquals("Boa noite", viewModel.uiState.value.textTranslation.lastOriginalText)

        var attempts = 0
        while (viewModel.uiState.value.history.none { it.databaseId > 0L && it.originalText == "Boa noite" } && attempts < 30) {
            Thread.sleep(40L)
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            attempts++
        }

        assertEquals("Good evening (Boa noite)", viewModel.uiState.value.textTranslation.translatedText)
        val entry = viewModel.uiState.value.history.firstOrNull { it.originalText == "Boa noite" }
        assertNotNull(entry)
        assertEquals("Good evening (Boa noite)", entry?.translatedText)
        assertFalse(entry?.isSaved ?: true)

        // Starring after send promotes the existing Room record instead of creating a duplicate
        viewModel.saveCurrentTextTranslationToHistory()
        attempts = 0
        while (viewModel.uiState.value.history.count { it.originalText == "Boa noite" && it.isSaved } == 0 && attempts < 30) {
            Thread.sleep(40L)
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            attempts++
        }
        assertEquals(1, viewModel.uiState.value.history.count { it.originalText == "Boa noite" })
        assertTrue(viewModel.uiState.value.history.first { it.originalText == "Boa noite" }.isSaved)
    }

    @Test
    fun `voice engine defaults to NATIVE_MLKIT and can be changed`() {
        val state = viewModel.uiState.value
        assertEquals(com.example.data.model.VoiceEngine.NATIVE_MLKIT, state.voiceEngine)
        assertEquals("pt-BR", state.voiceSourceLanguage)
        assertEquals("en-US", state.voiceTargetLanguage)

        viewModel.setVoiceEngine(com.example.data.model.VoiceEngine.GEMINI_LIVE)
        assertEquals(com.example.data.model.VoiceEngine.GEMINI_LIVE, viewModel.uiState.value.voiceEngine)
    }

    @Test
    fun `swapVoiceLanguages swaps voice source and target languages`() {
        assertEquals("pt-BR", viewModel.uiState.value.voiceSourceLanguage)
        assertEquals("en-US", viewModel.uiState.value.voiceTargetLanguage)

        viewModel.swapVoiceLanguages()
        assertEquals("en-US", viewModel.uiState.value.voiceSourceLanguage)
        assertEquals("pt-BR", viewModel.uiState.value.voiceTargetLanguage)
    }

    @Test
    fun `selectVoiceSourceLanguage and selectVoiceTargetLanguage update languages`() {
        viewModel.selectVoiceSourceLanguage("es")
        assertEquals("es", viewModel.uiState.value.voiceSourceLanguage)

        viewModel.selectVoiceTargetLanguage("fr")
        assertEquals("fr", viewModel.uiState.value.voiceTargetLanguage)
    }

    @Test
    fun `toggleAutoSpeakVoiceTranslation toggles auto speak`() {
        assertFalse(viewModel.uiState.value.autoSpeakVoiceTranslation)
        viewModel.toggleAutoSpeakVoiceTranslation()
        assertTrue(viewModel.uiState.value.autoSpeakVoiceTranslation)
        viewModel.toggleAutoSpeakVoiceTranslation()
        assertFalse(viewModel.uiState.value.autoSpeakVoiceTranslation)
    }

    @Test
    fun `ttsEngine defaults to NATURAL_NEURAL and can switch to SYSTEM_DEFAULT`() {
        assertEquals(com.example.audio.TtsEngine.NATURAL_NEURAL, viewModel.uiState.value.ttsEngine)
        viewModel.setTtsEngine(com.example.audio.TtsEngine.SYSTEM_DEFAULT)
        assertEquals(com.example.audio.TtsEngine.SYSTEM_DEFAULT, viewModel.uiState.value.ttsEngine)
        viewModel.setTtsEngine(com.example.audio.TtsEngine.NATURAL_NEURAL)
        assertEquals(com.example.audio.TtsEngine.NATURAL_NEURAL, viewModel.uiState.value.ttsEngine)
    }

    @Test
    fun `clearHistory empties uiState history`() {
        viewModel.onTextReceived("Texto para histórico")
        viewModel.onTurnCompleted()
        assertTrue(viewModel.uiState.value.history.isNotEmpty())

        viewModel.clearHistory()
        assertTrue(viewModel.uiState.value.history.isEmpty())
    }

    @Test
    fun `initial latency is null and audio chunk updates speaking status`() {
        assertNull(viewModel.uiState.value.currentLatencyMs)
        viewModel.onAudioChunkReceived(ByteArray(10))
        assertEquals(TranslationStatus.SPEAKING, viewModel.uiState.value.status)
    }

    @Test
    fun `speech rate and pitch default to 1_0 and can be adjusted and reset`() {
        val state = viewModel.uiState.value
        assertEquals(1.0f, state.speechRate, 0.01f)
        assertEquals(1.0f, state.speechPitch, 0.01f)

        viewModel.setSpeechRate(1.5f)
        assertEquals(1.5f, viewModel.uiState.value.speechRate, 0.01f)
        assertEquals(1.5f, viewModel.audioCoordinator.getSpeechRate(), 0.01f)

        viewModel.setSpeechPitch(0.8f)
        assertEquals(0.8f, viewModel.uiState.value.speechPitch, 0.01f)
        assertEquals(0.8f, viewModel.audioCoordinator.getSpeechPitch(), 0.01f)

        // Test clamping
        viewModel.setSpeechRate(3.0f)
        assertEquals(2.0f, viewModel.uiState.value.speechRate, 0.01f)

        viewModel.setSpeechPitch(0.2f)
        assertEquals(0.5f, viewModel.uiState.value.speechPitch, 0.01f)

        // Reset
        viewModel.resetSpeechSettings()
        assertEquals(1.0f, viewModel.uiState.value.speechRate, 0.01f)
        assertEquals(1.0f, viewModel.uiState.value.speechPitch, 0.01f)
    }

    @Test
    fun `sherpaModels list is populated and handles download request`() {
        val models = viewModel.uiState.value.sherpaModels
        assertTrue("Sherpa models should be registered", models.isNotEmpty())
        val ptModel = models.first { it.languageCode == "pt" }
        assertNotNull(ptModel)

        viewModel.downloadSherpaModel(ptModel.id)
        val updated = viewModel.uiState.value.sherpaModels.first { it.id == ptModel.id }
        assertTrue(updated.isDownloading || updated.isDownloaded)
    }

    @Test
    fun `selectSherpaModel updates active model`() {
        assertEquals("vits-piper-pt_BR-leticia", viewModel.uiState.value.selectedSherpaModelId)
        viewModel.selectSherpaModel("vits-piper-en_US-amy")
        assertEquals("vits-piper-en_US-amy", viewModel.uiState.value.selectedSherpaModelId)
        assertEquals("vits-piper-en_US-amy", viewModel.audioCoordinator.getSelectedModelId())
    }

    @Test
    fun `voice gender can be switched between female male and system default`() {
        assertEquals(com.example.audio.VoiceGender.FEMALE, viewModel.uiState.value.voiceGender)

        viewModel.setVoiceGender(com.example.audio.VoiceGender.MALE)
        assertEquals(com.example.audio.VoiceGender.MALE, viewModel.uiState.value.voiceGender)
        assertEquals(com.example.audio.VoiceGender.MALE, viewModel.audioCoordinator.getVoiceGender())

        viewModel.setVoiceGender(com.example.audio.VoiceGender.SYSTEM_DEFAULT)
        assertEquals(com.example.audio.VoiceGender.SYSTEM_DEFAULT, viewModel.uiState.value.voiceGender)
        assertEquals(com.example.audio.VoiceGender.SYSTEM_DEFAULT, viewModel.audioCoordinator.getVoiceGender())

        viewModel.setVoiceGender(com.example.audio.VoiceGender.FEMALE)
        assertEquals(com.example.audio.VoiceGender.FEMALE, viewModel.uiState.value.voiceGender)
    }

    @Test
    fun `lockContinuous and stopContinuous manage continuous locked state`() {
        assertFalse(viewModel.uiState.value.isContinuousLocked)

        // Mock permission granted
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        viewModel.onMicPermissionResult(isGranted = true, shouldShowRationale = false, triggerActionAfterGrant = false)

        viewModel.lockContinuous()
        assertTrue(viewModel.uiState.value.isContinuousLocked)
        assertEquals(TranslationMode.CONTINUOUS, viewModel.uiState.value.mode)

        viewModel.stopContinuous()
        assertFalse(viewModel.uiState.value.isContinuousLocked)
        assertEquals(TranslationStatus.IDLE, viewModel.uiState.value.status)
    }

    @Test
    fun `showQuickTapHint and dismissQuickTapHint toggle hint visibility`() {
        assertFalse(viewModel.uiState.value.quickTapHintVisible)

        viewModel.showQuickTapHint()
        assertTrue(viewModel.uiState.value.quickTapHintVisible)

        viewModel.dismissQuickTapHint()
        assertFalse(viewModel.uiState.value.quickTapHintVisible)
    }

    @Test
    fun `startPushToTalk switches mode to WALKIE_TALKIE`() {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        viewModel.onMicPermissionResult(isGranted = true, shouldShowRationale = false, triggerActionAfterGrant = false)
        viewModel.startPushToTalk()
        assertEquals(TranslationMode.WALKIE_TALKIE, viewModel.uiState.value.mode)
        assertFalse(viewModel.uiState.value.isContinuousLocked)

        viewModel.stopPushToTalk()
        assertEquals(TranslationStatus.IDLE, viewModel.uiState.value.status)
        assertEquals("", viewModel.uiState.value.originalText)
    }

    @Test
    fun `auto collapse pauses while user interacts with card and clears after idle delay`() = kotlinx.coroutines.test.runTest {
        viewModel.autoCollapseDelayMs = 80L
        Thread.sleep(50L)
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        viewModel.setCardUserInteracting(true)
        viewModel.onTextReceived("Hello world!")
        viewModel.onTurnCompleted()

        assertEquals("Hello world!", viewModel.uiState.value.translatedText)
        val historyCountBeforeWait = viewModel.uiState.value.history.size
        assertTrue("onTurnCompleted should record item in history", historyCountBeforeWait >= 1)

        Thread.sleep(130L)
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertEquals("Text must stay while user is scrolling/reading", "Hello world!", viewModel.uiState.value.translatedText)

        viewModel.setCardUserInteracting(false)
        Thread.sleep(200L)
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertEquals("", viewModel.uiState.value.translatedText)
        assertEquals("", viewModel.uiState.value.originalText)

        // Allow async Room insert/collection on Dispatchers.IO to settle on cold DB startup
        var historyPersisted = viewModel.uiState.value.history.any { it.translatedText == "Hello world!" }
        var attempts = 0
        while (!historyPersisted && attempts < 20) {
            Thread.sleep(50L)
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            historyPersisted = viewModel.uiState.value.history.any { it.translatedText == "Hello world!" }
            attempts++
        }
        assertTrue("Saved history must remain intact", historyPersisted)
    }

    @Test
    fun `orphaned provisional placeholder clears immediately on mode switch to compact`() {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        viewModel.onMicPermissionResult(isGranted = true, shouldShowRationale = false, triggerActionAfterGrant = false)
        viewModel.startPushToTalk()
        assertEquals("Ouvindo…", viewModel.uiState.value.originalText)

        viewModel.setMode(TranslationMode.CONTINUOUS)
        assertEquals(TranslationStatus.IDLE, viewModel.uiState.value.status)
        assertEquals("", viewModel.uiState.value.originalText)
        assertEquals("", viewModel.uiState.value.translatedText)
    }

    @Test
    fun `onTurnCompleted resets status to IDLE and triggers delayed auto collapse`() = kotlinx.coroutines.test.runTest {
        viewModel.autoCollapseDelayMs = 60L
        viewModel.onTextReceived("Good morning!")
        viewModel.onTurnCompleted()

        assertEquals(TranslationStatus.IDLE, viewModel.uiState.value.status)
        assertEquals("Good morning!", viewModel.uiState.value.translatedText)

        Thread.sleep(120L)
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertEquals("", viewModel.uiState.value.translatedText)
        assertEquals("", viewModel.uiState.value.originalText)
    }

    @Test
    fun `saved history items fall back to offline pronunciation when AI fails and refine when retried online`() = kotlinx.coroutines.test.runTest {
        var shouldFail = true
        viewModel.isNetworkAvailable = { true }
        viewModel.pronunciationGenerator = object : com.example.data.ai.PronunciationGenerator {
            override suspend fun generatePronunciation(
                translatedText: String,
                targetLanguageCode: String,
                targetLanguageName: String,
                originalText: String,
                sourceLanguageCode: String,
                sourceLanguageName: String
            ): String {
                if (shouldFail) throw IllegalStateException("Falha temporária de rede")
                return "ai ém rír on vei-kei-shon ($targetLanguageCode)"
            }
        }

        val dbId = viewModel.historyRepository.saveTranslation(
            originalText = "Estou aqui de férias",
            translatedText = "I am here on vacation",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            detectedLanguage = "🇧🇷 Português → 🇺🇸 Inglês",
            isSaved = true
        )
        assertTrue(dbId > 0)

        var item = viewModel.uiState.value.history.find { it.databaseId == dbId }
        var attempts = 0
        while (item == null && attempts < 25) {
            Thread.sleep(40L)
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            item = viewModel.uiState.value.history.find { it.databaseId == dbId }
            attempts++
        }
        assertTrue("History item should appear in ViewModel state", item != null)

        viewModel.ensureHistoryPronunciations()
        var fallbackState = viewModel.uiState.value.pronunciationStates[dbId]
        attempts = 0
        while (fallbackState !is com.example.ui.PronunciationStatus.OfflineFallback && attempts < 25) {
            Thread.sleep(40L)
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            fallbackState = viewModel.uiState.value.pronunciationStates[dbId]
            attempts++
        }
        assertTrue(
            "Failed AI call should fall back cleanly to OfflineFallback status",
            fallbackState is com.example.ui.PronunciationStatus.OfflineFallback
        )
        val offlineItem = viewModel.uiState.value.history.find { it.databaseId == dbId }
        assertTrue(
            "Offline pronunciation must still be generated and persisted even when AI fails",
            offlineItem?.pronunciation?.contains("vei-kei-shon") == true
        )

        // Retry with AI online upgrades pronunciation and clears OfflineFallback state
        shouldFail = false
        viewModel.retryPronunciation(offlineItem!!)
        var updatedItem = viewModel.uiState.value.history.find { it.databaseId == dbId }
        attempts = 0
        while (updatedItem?.pronunciation != "ai ém rír on vei-kei-shon (en-US)" && attempts < 25) {
            Thread.sleep(40L)
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            updatedItem = viewModel.uiState.value.history.find { it.databaseId == dbId }
            attempts++
        }

        assertEquals("ai ém rír on vei-kei-shon (en-US)", updatedItem?.pronunciation)
        assertTrue(
            "Fallback state should clear after AI refinement succeeds",
            viewModel.uiState.value.pronunciationStates[dbId] == null
        )
    }

    @Test
    fun `offline mode skips AI network wait and immediately persists local pronunciation then refines via retryAllFailedPronunciations`() = kotlinx.coroutines.test.runTest {
        var online = false
        var aiCalls = 0
        viewModel.isNetworkAvailable = { online }
        viewModel.pronunciationGenerator = object : com.example.data.ai.PronunciationGenerator {
            override suspend fun generatePronunciationsBatch(
                requests: List<com.example.data.ai.PronunciationRequest>
            ): Map<Long, String> {
                aiCalls++
                return requests.associate { it.id to "ia-refinada-${it.targetLanguageCode}" }
            }

            override suspend fun generatePronunciation(
                translatedText: String,
                targetLanguageCode: String,
                targetLanguageName: String,
                originalText: String,
                sourceLanguageCode: String,
                sourceLanguageName: String
            ): String {
                aiCalls++
                return "ia-refinada-$targetLanguageCode"
            }
        }

        val dbId = viewModel.historyRepository.saveTranslation(
            originalText = "Bom dia",
            translatedText = "Good morning",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            detectedLanguage = "🇧🇷 Português → 🇺🇸 Inglês",
            isSaved = true
        )

        viewModel.ensureDatabasePronunciations(forceRetry = true)
        var attempts = 0
        while (viewModel.uiState.value.history.find { it.databaseId == dbId }?.pronunciation.isNullOrBlank() && attempts < 25) {
            Thread.sleep(40L)
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            attempts++
        }

        assertEquals("Offline mode must not invoke AI generator", 0, aiCalls)
        val offlineRecord = viewModel.uiState.value.history.find { it.databaseId == dbId }
        assertTrue(offlineRecord?.pronunciation?.contains("gud") == true)
        assertTrue(viewModel.uiState.value.pronunciationStates[dbId] is com.example.ui.PronunciationStatus.OfflineFallback)

        // Come back online and refine all offline fallback items
        online = true
        viewModel.retryAllFailedPronunciations()
        attempts = 0
        while (viewModel.uiState.value.history.find { it.databaseId == dbId }?.pronunciation != "ia-refinada-en-US" && attempts < 25) {
            Thread.sleep(40L)
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            attempts++
        }

        assertTrue("Online refinement should invoke AI generator", aiCalls >= 1)
        assertEquals(
            "ia-refinada-en-US",
            viewModel.uiState.value.history.find { it.databaseId == dbId }?.pronunciation
        )
        assertNull(viewModel.uiState.value.pronunciationStates[dbId])
    }

    @Test
    fun `room MIGRATION_2_3 preserves existing saved records and adds nullable pronunciation column`() {
        val dbName = "migration_test_vozviva_${System.nanoTime()}.db"
        val helperDb = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(
            app.getDatabasePath(dbName).apply { parentFile?.mkdirs() },
            null
        )
        helperDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS translations (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                originalText TEXT NOT NULL,
                translatedText TEXT NOT NULL,
                sourceLanguage TEXT NOT NULL,
                targetLanguage TEXT NOT NULL,
                detectedLanguage TEXT NOT NULL,
                timestamp INTEGER NOT NULL,
                isSaved INTEGER NOT NULL
            )
            """.trimIndent()
        )
        helperDb.execSQL(
            """
            INSERT INTO translations (originalText, translatedText, sourceLanguage, targetLanguage, detectedLanguage, timestamp, isSaved)
            VALUES ('Bom dia', 'Good morning', 'pt-BR', 'en-US', 'PT → EN', 1700000000000, 1)
            """.trimIndent()
        )
        helperDb.version = 2
        helperDb.close()

        val migratedDb = androidx.room.Room.databaseBuilder(
            app,
            com.example.data.local.AppDatabase::class.java,
            dbName
        )
            .addMigrations(
                com.example.data.local.AppDatabase.MIGRATION_2_3,
                com.example.data.local.AppDatabase.MIGRATION_3_4,
                com.example.data.local.AppDatabase.MIGRATION_4_5,
                com.example.data.local.AppDatabase.MIGRATION_5_6
            )
            .allowMainThreadQueries()
            .build()

        val cursor = migratedDb.openHelper.readableDatabase.query("SELECT originalText, translatedText, isSaved, pronunciation FROM translations")
        assertTrue("Existing v2 row must survive migration", cursor.moveToFirst())
        assertEquals("Bom dia", cursor.getString(0))
        assertEquals("Good morning", cursor.getString(1))
        assertEquals(1, cursor.getInt(2))
        assertTrue("Migrated pronunciation column should default to NULL", cursor.isNull(3))
        cursor.close()
        migratedDb.close()
    }

    @Test
    fun `ensureDatabasePronunciations prepares detailed phonetic pronunciations in batch for all stored records`() = kotlinx.coroutines.test.runTest {
        val batchCallSizes = mutableListOf<Int>()
        val capturedOriginals = mutableListOf<String>()
        viewModel.isNetworkAvailable = { true }
        viewModel.pronunciationGenerator = object : com.example.data.ai.PronunciationGenerator {
            override suspend fun generatePronunciation(
                translatedText: String,
                targetLanguageCode: String,
                targetLanguageName: String,
                originalText: String,
                sourceLanguageCode: String,
                sourceLanguageName: String
            ): String = "single-$targetLanguageCode"

            override suspend fun generatePronunciationsBatch(
                requests: List<com.example.data.ai.PronunciationRequest>
            ): Map<Long, String> {
                batchCallSizes.add(requests.size)
                requests.forEach { capturedOriginals.add(it.originalText) }
                return requests.associate { req ->
                    req.id to "fonetica-detalhada-${req.targetLanguageCode}-${req.translatedText.lowercase()}"
                }
            }
        }

        val dao = com.example.data.local.AppDatabase.getInstance(app).translationDao()
        val id1 = dao.insertTranslation(
            com.example.data.local.TranslationEntity(
                originalText = "Bom dia",
                translatedText = "Good morning",
                sourceLanguage = "pt-BR",
                targetLanguage = "en-US",
                pronunciation = null,
                isSaved = true
            )
        )
        val id2 = dao.insertTranslation(
            com.example.data.local.TranslationEntity(
                originalText = "Obrigado",
                translatedText = "Arigatou",
                sourceLanguage = "pt-BR",
                targetLanguage = "ja",
                pronunciation = null,
                isSaved = false
            )
        )
        val id3 = dao.insertTranslation(
            com.example.data.local.TranslationEntity(
                originalText = "Com licença",
                translatedText = "Excusez-moi",
                sourceLanguage = "pt-BR",
                targetLanguage = "fr-FR",
                pronunciation = "já-existente",
                isSaved = true
            )
        )

        viewModel.ensureDatabasePronunciations(forceRetry = true)

        var pending = viewModel.historyRepository.getTranslationsWithoutPronunciation()
        var attempts = 0
        while (pending.isNotEmpty() && attempts < 30) {
            Thread.sleep(40L)
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            pending = viewModel.historyRepository.getTranslationsWithoutPronunciation()
            attempts++
        }

        assertTrue("All stored translations should now have pronunciations", pending.isEmpty())
        assertTrue("Batch endpoint should be used for stored items missing pronunciation", batchCallSizes.any { it >= 2 })
        assertTrue("Both original phrases in the pair must be passed to Gemini", capturedOriginals.containsAll(listOf("Bom dia", "Obrigado")))

        val updatedHistory = viewModel.uiState.value.history
        assertEquals(
            "fonetica-detalhada-en-US-good morning",
            updatedHistory.find { it.databaseId == id1 }?.pronunciation
        )
        assertEquals(
            "fonetica-detalhada-ja-arigatou",
            updatedHistory.find { it.databaseId == id2 }?.pronunciation
        )
        assertEquals(
            "já-existente",
            updatedHistory.find { it.databaseId == id3 }?.pronunciation
        )
    }

    @Test
    fun `dictionaryPhrases dynamically adapts to active language pair and copies starred phrases to Salvas`() = kotlinx.coroutines.test.runTest {
        viewModel.isNetworkAvailable = { false }

        // Default pt-BR -> en-US
        viewModel.refreshDictionarySnapshot(triggerOfflineTranslation = false)
        val initialPhrases = viewModel.uiState.value.dictionaryPhrases
        assertEquals(150, initialPhrases.size)
        assertEquals("Olá!", initialPhrases.first().originalText)
        assertEquals("Hello!", initialPhrases.first().translatedText)
        assertTrue(initialPhrases.first().pronunciation.isNotBlank())

        // Switch voice languages to es-ES -> fr-FR
        viewModel.selectVoiceSourceLanguage("es-ES")
        viewModel.selectVoiceTargetLanguage("fr-FR")
        val updatedPhrases = viewModel.uiState.value.dictionaryPhrases
        assertEquals("¡Hola!", updatedPhrases.first().originalText)
        assertEquals("Bonjour !", updatedPhrases.first().translatedText)

        // Star a dictionary phrase to save a copy into Room (Salvas)
        val targetPhrase = updatedPhrases[5] // Thank you / Merci beaucoup
        viewModel.toggleSaveDictionaryPhrase(targetPhrase)

        var savedMatch = viewModel.uiState.value.history.find {
            it.isSaved && it.translatedText == targetPhrase.translatedText && it.originalText == targetPhrase.originalText
        }
        var attempts = 0
        while (savedMatch == null && attempts < 25) {
            Thread.sleep(40L)
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            savedMatch = viewModel.uiState.value.history.find {
                it.isSaved && it.translatedText == targetPhrase.translatedText && it.originalText == targetPhrase.originalText
            }
            attempts++
        }

        assertNotNull("Starred dictionary phrase must be copied into Salvas", savedMatch)
        assertEquals(targetPhrase.pronunciation, savedMatch?.pronunciation)
        assertTrue(
            "Dictionary item should reflect saved state",
            viewModel.uiState.value.dictionaryPhrases.first { it.id == targetPhrase.id }.isSaved
        )
    }

    @Test
    fun `room MIGRATION_3_4 creates custom_dictionary_phrases table and preserves existing translations`() = kotlinx.coroutines.test.runTest {
        val dbName = "migration_v3_v4_${System.nanoTime()}.db"
        val dbFile = app.getDatabasePath(dbName).apply { parentFile?.mkdirs() }

        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(dbFile, null).apply {
            execSQL(
                """
                CREATE TABLE IF NOT EXISTS translations (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    originalText TEXT NOT NULL,
                    translatedText TEXT NOT NULL,
                    sourceLanguage TEXT NOT NULL,
                    targetLanguage TEXT NOT NULL,
                    detectedLanguage TEXT NOT NULL,
                    timestamp INTEGER NOT NULL,
                    isSaved INTEGER NOT NULL,
                    pronunciation TEXT
                )
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO translations (originalText, translatedText, sourceLanguage, targetLanguage, detectedLanguage, timestamp, isSaved, pronunciation)
                VALUES ('Boa tarde', 'Good afternoon', 'pt-BR', 'en-US', 'PT → EN', 1700000000000, 1, 'gud áf-têr-nun')
                """.trimIndent()
            )
            version = 3
            close()
        }

        val migratedDb = androidx.room.Room.databaseBuilder(
            app,
            com.example.data.local.AppDatabase::class.java,
            dbName
        )
            .addMigrations(
                com.example.data.local.AppDatabase.MIGRATION_3_4,
                com.example.data.local.AppDatabase.MIGRATION_4_5,
                com.example.data.local.AppDatabase.MIGRATION_5_6
            )
            .allowMainThreadQueries()
            .build()

        val cursor = migratedDb.openHelper.readableDatabase.query("SELECT originalText, translatedText, pronunciation FROM translations")
        assertTrue(cursor.moveToFirst())
        assertEquals("Boa tarde", cursor.getString(0))
        assertEquals("Good afternoon", cursor.getString(1))
        assertEquals("gud áf-têr-nun", cursor.getString(2))
        cursor.close()

        val customId = migratedDb.customDictionaryDao().insertCustomPhrase(
            com.example.data.local.CustomDictionaryEntity(
                originalText = "Frase permanente",
                translatedText = "Permanent phrase",
                pronunciation = "pêr-ma-nênt freiz",
                sourceLanguage = "pt-BR",
                targetLanguage = "en-US"
            )
        )
        assertTrue(customId > 0)
        migratedDb.close()
    }

    @Test
    fun `addHistoryItemToDictionary places phrase right below Top 20, survives clearHistory, and deletes only inside Dicionario`() = kotlinx.coroutines.test.runTest {
        viewModel.isNetworkAvailable = { false }

        val historyItem = com.example.data.model.TranslationItem(
            databaseId = 99L,
            originalText = "Preciso de um adaptador de tomada",
            translatedText = "I need a power adapter",
            pronunciation = null,
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            isSaved = true
        )

        viewModel.addHistoryItemToDictionary(historyItem)

        var customInDict = viewModel.uiState.value.dictionaryPhrases.find { it.isUserAdded }
        var attempts = 0
        while (customInDict == null && attempts < 30) {
            Thread.sleep(40L)
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            customInDict = viewModel.uiState.value.dictionaryPhrases.find { it.isUserAdded }
            attempts++
        }

        assertNotNull("Added phrase should appear in dictionaryPhrases", customInDict)
        assertEquals("I need a power adapter", customInDict?.translatedText)
        assertTrue("Offline pronunciation should be generated if missing", !customInDict?.pronunciation.isNullOrBlank())

        val snapshot = viewModel.uiState.value.dictionaryPhrases
        assertEquals(151, snapshot.size)
        assertTrue("First 20 entries must stay Top 20", snapshot.take(20).all { it.isTop20 })
        assertTrue("User-added phrase must appear right at index 20 (immediately below Top 20)", snapshot[20].isUserAdded)
        assertEquals(
            setOf(com.example.data.dictionary.dictionaryPairSignature("Preciso de um adaptador de tomada", "I need a power adapter")),
            viewModel.uiState.value.dictionaryPhraseSignatures
        )

        // Clearing history in Todas/Salvas MUST NOT delete permanent Dicionário entries
        viewModel.onTextReceived("Frase temporária")
        viewModel.onTurnCompleted()
        assertTrue(viewModel.uiState.value.history.isNotEmpty())
        viewModel.clearHistory()
        assertTrue(viewModel.uiState.value.history.isEmpty())

        Thread.sleep(80L)
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertTrue(
            "User-added phrase must remain permanently in Dicionário after clearHistory()",
            viewModel.uiState.value.dictionaryPhrases.any { it.isUserAdded && it.translatedText == "I need a power adapter" }
        )

        // Explicit delete from Dicionário removes it permanently
        viewModel.deleteCustomDictionaryPhrase(customInDict!!.customDatabaseId)
        attempts = 0
        while (viewModel.uiState.value.dictionaryPhrases.any { it.isUserAdded } && attempts < 30) {
            Thread.sleep(40L)
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            attempts++
        }

        assertEquals(150, viewModel.uiState.value.dictionaryPhrases.size)
        assertTrue(viewModel.uiState.value.dictionaryPhraseSignatures.isEmpty())
    }

    @Test
    fun `history glass preference defaults to false in DataStore and persists across ViewModel recreation`() = kotlinx.coroutines.test.runTest {
        val prefsStore = com.example.data.local.HistoryAppearancePreferences(app)
        assertFalse(
            "DataStore preference must default to false when unset",
            prefsStore.isHistoryGlassEnabled.first()
        )
        assertFalse(
            "History Glass preference must start disabled by default",
            viewModel.uiState.value.isHistoryGlassEnabled
        )

        viewModel.setHistoryGlassEnabled(true)
        assertTrue(viewModel.uiState.value.isHistoryGlassEnabled)

        var persisted = false
        var attempts = 0
        while (!persisted && attempts < 40) {
            Thread.sleep(25L)
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            persisted = prefsStore.isHistoryGlassEnabled.first()
            attempts++
        }
        assertTrue("DataStore must persist enabled state", persisted)

        // Recreate ViewModel cleanly to simulate app restart
        viewModelStore.clear()
        val recreatedStore = androidx.lifecycle.ViewModelStore()
        val recreatedVm = androidx.lifecycle.ViewModelProvider(
            recreatedStore,
            androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory(app)
        )[TranslationViewModel::class.java]

        attempts = 0
        while (!recreatedVm.uiState.value.isHistoryGlassEnabled && attempts < 40) {
            Thread.sleep(25L)
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            attempts++
        }
        assertTrue(
            "Enabled Glass preference must persist from DataStore across ViewModel recreation",
            recreatedVm.uiState.value.isHistoryGlassEnabled
        )

        recreatedVm.toggleHistoryGlass()
        assertFalse(recreatedVm.uiState.value.isHistoryGlassEnabled)

        attempts = 0
        while (prefsStore.isHistoryGlassEnabled.first() && attempts < 40) {
            Thread.sleep(25L)
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            attempts++
        }
        assertFalse(prefsStore.isHistoryGlassEnabled.first())
        recreatedStore.clear()

        val thirdStore = androidx.lifecycle.ViewModelStore()
        val thirdVm = androidx.lifecycle.ViewModelProvider(
            thirdStore,
            androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory(app)
        )[TranslationViewModel::class.java]
        Thread.sleep(50L)
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertFalse(
            "Disabled Glass preference must persist from DataStore across ViewModel recreation",
            thirdVm.uiState.value.isHistoryGlassEnabled
        )
        thirdStore.clear()
    }

    @Test
    fun `voice preferences persist engine gender rate pitch and autoSpeak across ViewModel recreation`() = kotlinx.coroutines.runBlocking {
        val voiceStore = com.example.data.local.VoicePreferences(app)
        val defaults = voiceStore.voiceSettings.first()
        assertEquals(com.example.audio.TtsEngine.NATURAL_NEURAL, defaults.ttsEngine)
        assertEquals(com.example.audio.VoiceGender.FEMALE, defaults.voiceGender)
        assertEquals(1.0f, defaults.speechRate, 0.01f)
        assertEquals(1.0f, defaults.speechPitch, 0.01f)
        assertFalse(defaults.autoSpeakVoiceTranslation)

        viewModel.setTtsEngine(com.example.audio.TtsEngine.SYSTEM_DEFAULT)
        viewModel.setVoiceGender(com.example.audio.VoiceGender.MALE)
        viewModel.setSpeechRate(1.3f)
        viewModel.setSpeechPitch(0.8f)
        viewModel.toggleAutoSpeakVoiceTranslation()

        val deadline = System.currentTimeMillis() + 4_000L
        var snap = voiceStore.voiceSettings.first()
        while (System.currentTimeMillis() < deadline &&
            (snap.ttsEngine != com.example.audio.TtsEngine.SYSTEM_DEFAULT ||
                snap.voiceGender != com.example.audio.VoiceGender.MALE ||
                kotlin.math.abs(snap.speechRate - 1.3f) > 0.02f ||
                kotlin.math.abs(snap.speechPitch - 0.8f) > 0.02f ||
                !snap.autoSpeakVoiceTranslation)
        ) {
            kotlinx.coroutines.delay(25L)
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            snap = voiceStore.voiceSettings.first()
        }

        assertEquals(com.example.audio.TtsEngine.SYSTEM_DEFAULT, snap.ttsEngine)
        assertEquals(com.example.audio.VoiceGender.MALE, snap.voiceGender)
        assertEquals(1.3f, snap.speechRate, 0.02f)
        assertEquals(0.8f, snap.speechPitch, 0.02f)
        assertTrue(snap.autoSpeakVoiceTranslation)

        viewModelStore.clear()
        val recreatedStore = androidx.lifecycle.ViewModelStore()
        val recreatedVm = androidx.lifecycle.ViewModelProvider(
            recreatedStore,
            androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory(app)
        )[TranslationViewModel::class.java]

        val restoreDeadline = System.currentTimeMillis() + 4_000L
        while (System.currentTimeMillis() < restoreDeadline &&
            (recreatedVm.uiState.value.ttsEngine != com.example.audio.TtsEngine.SYSTEM_DEFAULT ||
                recreatedVm.uiState.value.voiceGender != com.example.audio.VoiceGender.MALE ||
                !recreatedVm.uiState.value.autoSpeakVoiceTranslation)
        ) {
            kotlinx.coroutines.delay(25L)
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        }

        val restored = recreatedVm.uiState.value
        assertEquals(com.example.audio.TtsEngine.SYSTEM_DEFAULT, restored.ttsEngine)
        assertEquals(com.example.audio.VoiceGender.MALE, restored.voiceGender)
        assertEquals(1.3f, restored.speechRate, 0.02f)
        assertEquals(0.8f, restored.speechPitch, 0.02f)
        assertTrue(restored.autoSpeakVoiceTranslation)
        recreatedStore.clear()
    }

    @Test
    fun `audio coordinator routes NATURAL_NEURAL to Aoede or Charon online and falls back offline`() {
        val samplePcm = ByteArray(96) { i -> ((i * 7) % 120).toByte() }
        val requestedVoices = mutableListOf<String>()
        val playedVoices = mutableListOf<String>()
        var online = true

        val fakeNeuralTts = object : com.example.data.ai.ChatbotNeuralTtsService {
            override suspend fun synthesizeFemaleSpeech(spokenText: String): Result<com.example.data.ai.ChatbotSynthesizedAudio> {
                return synthesizeSpeech(spokenText, com.example.data.ai.FirebaseChatbotNeuralTtsService.FEMALE_VOICE_NAME)
            }

            override suspend fun synthesizeSpeech(
                spokenText: String,
                voiceName: String
            ): Result<com.example.data.ai.ChatbotSynthesizedAudio> {
                requestedVoices.add(voiceName)
                return Result.success(
                    com.example.data.ai.ChatbotSynthesizedAudio(
                        rawBytes = samplePcm,
                        mimeType = "audio/L16;rate=24000"
                    )
                )
            }
        }

        val isolatedSystemTts = com.example.audio.TextToSpeechManager(app, isNetworkAvailable = { online })
        val coordinator = com.example.audio.AudioSynthesisCoordinator(
            context = app,
            systemTts = isolatedSystemTts,
            sherpaModelManager = viewModel.sherpaModelManager,
            neuralTtsService = fakeNeuralTts,
            isNetworkAvailable = { online }
        )
        coordinator.neuralAudioPlaybackOverride = { _, voiceName, audio ->
            assertTrue(audio.pcm16Bytes.isNotEmpty())
            playedVoices.add(voiceName)
        }

        try {
            coordinator.setTtsEngine(com.example.audio.TtsEngine.NATURAL_NEURAL)
            coordinator.setVoiceGender(com.example.audio.VoiceGender.FEMALE)
            coordinator.speak("Bom dia!", "pt-BR")

            val femaleDeadline = System.currentTimeMillis() + 3_000L
            while (playedVoices.size < 1 && System.currentTimeMillis() < femaleDeadline) {
                Thread.sleep(20L)
                org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            }
            assertEquals(listOf("Aoede"), requestedVoices)
            assertEquals(listOf("Aoede"), playedVoices)

            coordinator.setVoiceGender(com.example.audio.VoiceGender.MALE)
            coordinator.speak("Good morning!", "en-US")

            val maleDeadline = System.currentTimeMillis() + 3_000L
            while (playedVoices.size < 2 && System.currentTimeMillis() < maleDeadline) {
                Thread.sleep(20L)
                org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            }
            assertEquals(listOf("Aoede", "Charon"), requestedVoices)
            assertEquals(listOf("Aoede", "Charon"), playedVoices)

            // Offline triggers fallback notice without calling cloud TTS
            online = false
            var fallbackNotice: String? = null
            coordinator.speak("Sem internet agora", "pt-BR") { notice ->
                fallbackNotice = notice
            }
            val offlineDeadline = System.currentTimeMillis() + 3_000L
            while (fallbackNotice == null && System.currentTimeMillis() < offlineDeadline) {
                Thread.sleep(20L)
                org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            }
            assertNotNull(fallbackNotice)
            assertEquals(2, requestedVoices.size)
        } finally {
            coordinator.shutdown()
        }
    }

    @Test
    fun `audio coordinator caches repeated neural speech offline and cancels pending chunk prefetch on stop`() {
        val samplePcm = ByteArray(96) { i -> ((i * 5) % 100).toByte() }
        val requestedChunks = java.util.Collections.synchronizedList(mutableListOf<String>())
        val playedChunks = java.util.Collections.synchronizedList(mutableListOf<String>())
        val chunk2Gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        var online = true

        val fakeNeuralTts = object : com.example.data.ai.ChatbotNeuralTtsService {
            override suspend fun synthesizeFemaleSpeech(spokenText: String): Result<com.example.data.ai.ChatbotSynthesizedAudio> {
                return synthesizeSpeech(spokenText, com.example.data.ai.FirebaseChatbotNeuralTtsService.FEMALE_VOICE_NAME)
            }

            override suspend fun synthesizeSpeech(
                spokenText: String,
                voiceName: String
            ): Result<com.example.data.ai.ChatbotSynthesizedAudio> {
                requestedChunks.add(spokenText)
                if (spokenText.contains("Segunda parte")) {
                    chunk2Gate.await()
                }
                return Result.success(
                    com.example.data.ai.ChatbotSynthesizedAudio(
                        rawBytes = samplePcm,
                        mimeType = "audio/L16;rate=24000"
                    )
                )
            }
        }

        val isolatedSystemTts = com.example.audio.TextToSpeechManager(app, isNetworkAvailable = { online })
        val coordinator = com.example.audio.AudioSynthesisCoordinator(
            context = app,
            systemTts = isolatedSystemTts,
            sherpaModelManager = viewModel.sherpaModelManager,
            neuralTtsService = fakeNeuralTts,
            isNetworkAvailable = { online }
        )
        coordinator.neuralAudioPlaybackOverride = { chunkText, _, _ ->
            playedChunks.add(chunkText)
        }

        try {
            coordinator.setTtsEngine(com.example.audio.TtsEngine.NATURAL_NEURAL)
            coordinator.setVoiceGender(com.example.audio.VoiceGender.FEMALE)

            // Short phrase: cached after first play, replays offline with 0 extra TTS calls
            coordinator.speak("Bom dia!", "pt-BR")
            val shortDeadline = System.currentTimeMillis() + 3_000L
            while (playedChunks.size < 1 && System.currentTimeMillis() < shortDeadline) {
                Thread.sleep(20L)
                org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            }
            assertEquals(1, requestedChunks.size)

            online = false
            coordinator.speak("Bom dia!", "pt-BR")
            val replayDeadline = System.currentTimeMillis() + 3_000L
            while (playedChunks.size < 2 && System.currentTimeMillis() < replayDeadline) {
                Thread.sleep(20L)
                org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            }
            assertEquals("Cached replay must not issue another cloud TTS request", 1, requestedChunks.size)
            assertEquals(2, playedChunks.size)

            // Multi-sentence online translation: chunk 0 plays before chunk 1 resolves; stop() cancels cleanly
            online = true
            val longTranslation = "Primeira sentença curta e objetiva para abertura imediata. " +
                "Segunda parte mais extensa que permanece aguardando síntese em segundo plano até a abertura do áudio terminar."
            coordinator.speak(longTranslation, "pt-BR")
            val chunk0Deadline = System.currentTimeMillis() + 3_000L
            while (playedChunks.size < 3 && System.currentTimeMillis() < chunk0Deadline) {
                Thread.sleep(20L)
                org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            }
            assertEquals(3, playedChunks.size)

            coordinator.stop()
            assertFalse(coordinator.isSpeaking.value)
            chunk2Gate.complete(Unit)
            Thread.sleep(60L)
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            assertEquals("Stopped stream must not play gated chunk 2", 3, playedChunks.size)
        } finally {
            coordinator.shutdown()
        }
    }

    @Test
    fun `system TTS scorer ranks local high quality Brazilian voice above afs and unreachable network voices`() {
        val ptBr = java.util.Locale.forLanguageTag("pt-BR")
        val ptPt = java.util.Locale.forLanguageTag("pt-PT")

        val highQualityBrFemale = android.speech.tts.Voice(
            "pt-br-x-sfg-local",
            ptBr,
            android.speech.tts.Voice.QUALITY_VERY_HIGH,
            android.speech.tts.Voice.LATENCY_NORMAL,
            false,
            emptySet()
        )
        val afsLegacyVoice = android.speech.tts.Voice(
            "pt-br-x-afs",
            ptBr,
            android.speech.tts.Voice.QUALITY_NORMAL,
            android.speech.tts.Voice.LATENCY_LOW,
            false,
            emptySet()
        )
        val ptPtFemale = android.speech.tts.Voice(
            "pt-pt-x-fem-local",
            ptPt,
            android.speech.tts.Voice.QUALITY_VERY_HIGH,
            android.speech.tts.Voice.LATENCY_NORMAL,
            false,
            emptySet()
        )
        val networkOnlyFemale = android.speech.tts.Voice(
            "pt-br-x-fem-network",
            ptBr,
            android.speech.tts.Voice.QUALITY_VERY_HIGH,
            android.speech.tts.Voice.LATENCY_NORMAL,
            true,
            emptySet()
        )

        val localScore = com.example.audio.TextToSpeechManager.scoreSystemVoice(
            highQualityBrFemale, ptBr, com.example.audio.VoiceGender.FEMALE, networkOnline = true
        )
        val afsScore = com.example.audio.TextToSpeechManager.scoreSystemVoice(
            afsLegacyVoice, ptBr, com.example.audio.VoiceGender.FEMALE, networkOnline = true
        )
        val ptPtScore = com.example.audio.TextToSpeechManager.scoreSystemVoice(
            ptPtFemale, ptBr, com.example.audio.VoiceGender.FEMALE, networkOnline = true
        )
        val offlineNetScore = com.example.audio.TextToSpeechManager.scoreSystemVoice(
            networkOnlyFemale, ptBr, com.example.audio.VoiceGender.FEMALE, networkOnline = false
        )

        assertTrue("BR HD female voice must beat legacy afs voice", localScore > afsScore)
        assertTrue("pt-BR female voice must beat pt-PT voice when pt-BR requested", localScore > ptPtScore)
        assertTrue("Local offline voice must beat network-required voice when offline", localScore > offlineNetScore)
    }

    @Test
    fun `system TTS fixes female-male substring bug, pins voices deterministically, and protects foreign language SYSTEM_DEFAULT`() {
        val enUs = java.util.Locale.US
        val ptBr = java.util.Locale.forLanguageTag("pt-BR")

        val enFemaleNamed = android.speech.tts.Voice(
            "en-us-female-local",
            enUs,
            android.speech.tts.Voice.QUALITY_HIGH,
            android.speech.tts.Voice.LATENCY_NORMAL,
            false,
            emptySet()
        )
        val enWomanNamed = android.speech.tts.Voice(
            "en-us-woman-local",
            enUs,
            android.speech.tts.Voice.QUALITY_HIGH,
            android.speech.tts.Voice.LATENCY_NORMAL,
            false,
            emptySet()
        )
        val enMaleNamed = android.speech.tts.Voice(
            "en-us-male-local",
            enUs,
            android.speech.tts.Voice.QUALITY_HIGH,
            android.speech.tts.Voice.LATENCY_NORMAL,
            false,
            emptySet()
        )
        val ptDefaultVoice = android.speech.tts.Voice(
            "pt-br-x-sfg-local",
            ptBr,
            android.speech.tts.Voice.QUALITY_VERY_HIGH,
            android.speech.tts.Voice.LATENCY_NORMAL,
            false,
            emptySet()
        )

        // Tokenized matching must NOT misclassify "female"/"woman" as male
        assertTrue(com.example.audio.TextToSpeechManager.isGenderMatchedVoice(enFemaleNamed, com.example.audio.VoiceGender.FEMALE))
        assertFalse(com.example.audio.TextToSpeechManager.isGenderMatchedVoice(enFemaleNamed, com.example.audio.VoiceGender.MALE))
        assertTrue(com.example.audio.TextToSpeechManager.isGenderMatchedVoice(enWomanNamed, com.example.audio.VoiceGender.FEMALE))
        assertFalse(com.example.audio.TextToSpeechManager.isGenderMatchedVoice(enWomanNamed, com.example.audio.VoiceGender.MALE))
        assertTrue(com.example.audio.TextToSpeechManager.isGenderMatchedVoice(enMaleNamed, com.example.audio.VoiceGender.MALE))
        assertFalse(com.example.audio.TextToSpeechManager.isGenderMatchedVoice(enMaleNamed, com.example.audio.VoiceGender.FEMALE))

        // SYSTEM_DEFAULT for English must NOT adopt a Portuguese device defaultVoice
        val systemEnglishChoice = com.example.audio.TextToSpeechManager.selectDeterministicVoice(
            voices = listOf(ptDefaultVoice, enMaleNamed, enFemaleNamed),
            locale = enUs,
            gender = com.example.audio.VoiceGender.SYSTEM_DEFAULT,
            networkOnline = true,
            defaultVoice = ptDefaultVoice
        )
        assertNotNull(systemEnglishChoice)
        assertEquals("en", systemEnglishChoice?.locale?.language)

        // SYSTEM_DEFAULT for Portuguese SHOULD keep device defaultVoice when language matches
        val systemPortugueseChoice = com.example.audio.TextToSpeechManager.selectDeterministicVoice(
            voices = listOf(ptDefaultVoice, enFemaleNamed),
            locale = ptBr,
            gender = com.example.audio.VoiceGender.SYSTEM_DEFAULT,
            networkOnline = true,
            defaultVoice = ptDefaultVoice
        )
        assertEquals(ptDefaultVoice.name, systemPortugueseChoice?.name)

        // Deterministic voice pinning keeps exact same voice regardless of Set iteration order
        val pinned = com.example.audio.TextToSpeechManager.selectDeterministicVoice(
            voices = linkedSetOf(enWomanNamed, enFemaleNamed),
            locale = enUs,
            gender = com.example.audio.VoiceGender.FEMALE,
            networkOnline = true,
            pinnedVoiceName = enWomanNamed.name
        )
        assertEquals(enWomanNamed.name, pinned?.name)
    }

    @Test
    fun `system TTS applies subtle pitch and rate calibration only for unmatched MALE fallback at default tuning`() {
        val ptBr = java.util.Locale.forLanguageTag("pt-BR")
        val femaleFallback = android.speech.tts.Voice(
            "pt-br-x-sfg-local",
            ptBr,
            android.speech.tts.Voice.QUALITY_VERY_HIGH,
            android.speech.tts.Voice.LATENCY_NORMAL,
            false,
            emptySet()
        )
        val trueMaleVoice = android.speech.tts.Voice(
            "pt-br-x-ptd-local",
            ptBr,
            android.speech.tts.Voice.QUALITY_VERY_HIGH,
            android.speech.tts.Voice.LATENCY_NORMAL,
            false,
            emptySet()
        )

        val fallbackCalibration = com.example.audio.TextToSpeechManager.resolveEffectiveSpeechTuning(
            gender = com.example.audio.VoiceGender.MALE,
            chosenVoice = femaleFallback,
            requestedRate = 1.0f,
            requestedPitch = 1.0f
        )
        assertEquals(0.98f, fallbackCalibration.rate, 0.001f)
        assertEquals(0.86f, fallbackCalibration.pitch, 0.001f)

        val nullVoiceCalibration = com.example.audio.TextToSpeechManager.resolveEffectiveSpeechTuning(
            gender = com.example.audio.VoiceGender.MALE,
            chosenVoice = null,
            requestedRate = 1.0f,
            requestedPitch = 1.0f
        )
        assertEquals(0.98f, nullVoiceCalibration.rate, 0.001f)
        assertEquals(0.86f, nullVoiceCalibration.pitch, 0.001f)

        val nativeMaleVoice = com.example.audio.TextToSpeechManager.resolveEffectiveSpeechTuning(
            gender = com.example.audio.VoiceGender.MALE,
            chosenVoice = trueMaleVoice,
            requestedRate = 1.0f,
            requestedPitch = 1.0f
        )
        assertEquals(1.0f, nativeMaleVoice.rate, 0.001f)
        assertEquals(1.0f, nativeMaleVoice.pitch, 0.001f)

        val customTuning = com.example.audio.TextToSpeechManager.resolveEffectiveSpeechTuning(
            gender = com.example.audio.VoiceGender.MALE,
            chosenVoice = femaleFallback,
            requestedRate = 1.25f,
            requestedPitch = 0.9f
        )
        assertEquals(1.25f, customTuning.rate, 0.001f)
        assertEquals(0.9f, customTuning.pitch, 0.001f)

        val femaleStandard = com.example.audio.TextToSpeechManager.resolveEffectiveSpeechTuning(
            gender = com.example.audio.VoiceGender.FEMALE,
            chosenVoice = femaleFallback,
            requestedRate = 1.0f,
            requestedPitch = 1.0f
        )
        assertEquals(1.0f, femaleStandard.rate, 0.001f)
        assertEquals(1.0f, femaleStandard.pitch, 0.001f)
    }

    @Test
    fun `clearAllLocalData empties history and resets chatbot state while preserving dictionary`() {
        viewModel.onTextReceived("Frase salva para limpar")
        viewModel.onTurnCompleted()
        assertTrue(viewModel.uiState.value.history.isNotEmpty())

        viewModel.clearAllLocalData()

        assertTrue(viewModel.uiState.value.history.isEmpty())
        assertTrue(viewModel.uiState.value.aiChatbot.messages.isEmpty())
        assertEquals(150, viewModel.uiState.value.dictionaryPhrases.size)
    }
}
