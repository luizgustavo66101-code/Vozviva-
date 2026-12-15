package com.example

import android.Manifest
import android.app.Application
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.HistoryAppearancePreferences
import com.example.data.local.LanguagePreferences
import com.example.data.local.LongTextConfirmationPreferences
import com.example.data.local.TranslationNaturalizationPreferences
import com.example.data.mlkit.BilateralLanguageResolver
import com.example.data.mlkit.LanguageDetectionManager
import com.example.data.model.ChatInputOrigin
import com.example.data.model.TranslationMode
import com.example.data.model.TranslationStatus
import com.example.data.model.VoiceEngine
import com.example.ui.TranslationViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.Locale
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BilateralLanguageDetectionTest {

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
        viewModel.isNetworkAvailable = { false }
        viewModel.refreshNetworkConnectivity()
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

    private fun awaitCondition(timeoutMs: Long = 3_500L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            Thread.sleep(25L)
            ShadowLooper.idleMainLooper(25L, TimeUnit.MILLISECONDS)
        }
        ShadowLooper.runUiThreadTasks()
    }

    @Test
    fun `resolver uses selected screen foreign language when conversation starts in Portuguese`() {
        val resolution = BilateralLanguageResolver.resolveDirection(
            detectedCode = "pt",
            currentSource = "pt-BR",
            currentTarget = "ja",
            lastForeignLanguage = "ja",
            preferredPortugueseLanguage = "pt-BR"
        )
        assertEquals("pt-BR", resolution.sourceLanguage)
        assertEquals("ja", resolution.targetLanguage)
        assertEquals("ja", resolution.mostRecentForeignLanguage)
    }

    @Test
    fun `resolver switches to foreign-to-pt and updates recent foreign for next Portuguese turn`() {
        val foreignTurn = BilateralLanguageResolver.resolveDirection(
            detectedCode = "es",
            currentSource = "pt-BR",
            currentTarget = "en-US",
            lastForeignLanguage = "en-US",
            preferredPortugueseLanguage = "pt-BR"
        )
        assertEquals("es-ES", foreignTurn.sourceLanguage)
        assertEquals("pt-BR", foreignTurn.targetLanguage)
        assertEquals("es-ES", foreignTurn.mostRecentForeignLanguage)
        assertTrue(foreignTurn.directionChanged)
        assertTrue(foreignTurn.foreignLanguageUpdated)

        val portugueseReply = BilateralLanguageResolver.resolveDirection(
            detectedCode = "pt",
            currentSource = foreignTurn.sourceLanguage,
            currentTarget = foreignTurn.targetLanguage,
            lastForeignLanguage = foreignTurn.mostRecentForeignLanguage,
            preferredPortugueseLanguage = foreignTurn.preferredPortugueseLanguage
        )
        assertEquals("pt-BR", portugueseReply.sourceLanguage)
        assertEquals("es-ES", portugueseReply.targetLanguage)
        assertEquals("es-ES", portugueseReply.mostRecentForeignLanguage)
        assertTrue(portugueseReply.directionChanged)
    }

    @Test
    fun `resolver preserves existing regional variant and keeps direction when detection is null`() {
        val preserved = BilateralLanguageResolver.resolveDirection(
            detectedCode = "en",
            currentSource = "pt-PT",
            currentTarget = "en-GB",
            lastForeignLanguage = "en-GB",
            preferredPortugueseLanguage = "pt-PT"
        )
        assertEquals("en-GB", preserved.sourceLanguage)
        assertEquals("pt-PT", preserved.targetLanguage)

        val ambiguous = BilateralLanguageResolver.resolveDirection(
            detectedCode = null,
            currentSource = "en-GB",
            currentTarget = "pt-PT",
            lastForeignLanguage = "en-GB",
            preferredPortugueseLanguage = "pt-PT"
        )
        assertEquals("en-GB", ambiguous.sourceLanguage)
        assertEquals("pt-PT", ambiguous.targetLanguage)
        assertFalse(ambiguous.directionChanged)
    }

    @Test
    fun `language detection manager ignores tiny ambiguous tokens`() = runBlocking {
        val manager = LanguageDetectionManager()
        assertNull(manager.identifyLanguage("a"))
        assertNull(manager.identifyLanguage("ok"))
        assertNull(manager.identifyLanguage("123"))
        manager.close()
    }

    @Test
    fun `native voice mode detects foreign turns and routes subsequent Portuguese turns bilaterally`() {
        val capturedCalls = mutableListOf<Triple<String, String, String>>()
        viewModel.setVoiceEngine(VoiceEngine.NATIVE_MLKIT)
        viewModel.setMode(TranslationMode.CONTINUOUS)

        viewModel.languageDetectorOverride = { text, _ ->
            when {
                text.contains("Hola") -> "es"
                text.contains("Bonjour") -> "fr"
                text.contains("Tudo bem") || text.contains("Obrigado") -> "pt"
                else -> null
            }
        }
        viewModel.textTranslatorOverride = { text, src, dst ->
            capturedCalls += Triple(text, src, dst)
            Result.success("[$src->$dst] $text")
        }

        // 1. Starts in Portuguese -> uses default screen foreign language (en-US)
        viewModel.speechRecognizerManager.onFinalTranscript?.invoke("Tudo bem por aqui?")
        awaitCondition {
            viewModel.uiState.value.history.any { it.originalText == "Tudo bem por aqui?" }
        }
        assertEquals("pt-BR", viewModel.uiState.value.voiceSourceLanguage)
        assertEquals("en-US", viewModel.uiState.value.voiceTargetLanguage)
        assertEquals(Triple("Tudo bem por aqui?", "pt-BR", "en-US"), capturedCalls.last())

        // 2. Interlocutor speaks Spanish -> switches to es-ES -> pt-BR and records es-ES as most recent foreign
        viewModel.speechRecognizerManager.onFinalTranscript?.invoke("Hola, ¿dónde está la estación?")
        awaitCondition {
            viewModel.uiState.value.history.any { it.originalText == "Hola, ¿dónde está la estación?" }
        }
        assertEquals("es-ES", viewModel.uiState.value.voiceSourceLanguage)
        assertEquals("pt-BR", viewModel.uiState.value.voiceTargetLanguage)
        assertEquals("es-ES", viewModel.uiState.value.lastDetectedForeignVoiceLanguage)
        assertEquals(Triple("Hola, ¿dónde está la estación?", "es-ES", "pt-BR"), capturedCalls.last())

        // 3. User replies in Portuguese -> translates automatically to Spanish (es-ES)
        viewModel.speechRecognizerManager.onFinalTranscript?.invoke("Obrigado pela ajuda")
        awaitCondition {
            viewModel.uiState.value.history.any { it.originalText == "Obrigado pela ajuda" }
        }
        assertEquals("pt-BR", viewModel.uiState.value.voiceSourceLanguage)
        assertEquals("es-ES", viewModel.uiState.value.voiceTargetLanguage)
        assertEquals(Triple("Obrigado pela ajuda", "pt-BR", "es-ES"), capturedCalls.last())

        // 4. Ambiguous short token keeps current direction (pt-BR -> es-ES)
        viewModel.speechRecognizerManager.onFinalTranscript?.invoke("Ok")
        awaitCondition {
            viewModel.uiState.value.history.any { it.originalText == "Ok" }
        }
        assertEquals("pt-BR", viewModel.uiState.value.voiceSourceLanguage)
        assertEquals("es-ES", viewModel.uiState.value.voiceTargetLanguage)

        // 5. Another interlocutor speaks French -> updates most recent foreign to fr-FR
        viewModel.speechRecognizerManager.onFinalTranscript?.invoke("Bonjour tout le monde")
        awaitCondition {
            viewModel.uiState.value.history.any { it.originalText == "Bonjour tout le monde" }
        }
        assertEquals("fr-FR", viewModel.uiState.value.voiceSourceLanguage)
        assertEquals("pt-BR", viewModel.uiState.value.voiceTargetLanguage)
        assertEquals("fr-FR", viewModel.uiState.value.lastDetectedForeignVoiceLanguage)

        // 6. User speaks Portuguese again -> translates to fr-FR
        viewModel.speechRecognizerManager.onFinalTranscript?.invoke("Tudo bem, vamos conversar")
        awaitCondition {
            viewModel.uiState.value.history.any { it.originalText == "Tudo bem, vamos conversar" }
        }
        assertEquals("pt-BR", viewModel.uiState.value.voiceSourceLanguage)
        assertEquals("fr-FR", viewModel.uiState.value.voiceTargetLanguage)
        assertEquals(Triple("Tudo bem, vamos conversar", "pt-BR", "fr-FR"), capturedCalls.last())
    }

    @Test
    fun `gemini live input transcription detects foreign language and switches bilateral voice UI chips`() {
        viewModel.setVoiceEngine(VoiceEngine.GEMINI_LIVE)
        viewModel.setMode(TranslationMode.CONTINUOUS)
        viewModel.languageDetectorOverride = { text, _ ->
            when {
                text.contains("necesito") -> "es"
                text.contains("posso ajudar") -> "pt"
                else -> null
            }
        }

        // Turn 1: Interlocutor speaks Spanish
        viewModel.onInputTranscriptionReceived("Hola, necesito ayuda")
        viewModel.onTextReceived("Olá, preciso de ajuda")
        viewModel.onTurnCompleted()

        awaitCondition {
            viewModel.uiState.value.history.any {
                it.databaseId > 0L && it.originalText == "Hola, necesito ayuda"
            }
        }
        assertEquals("es-ES", viewModel.uiState.value.voiceSourceLanguage)
        assertEquals("pt-BR", viewModel.uiState.value.voiceTargetLanguage)
        assertEquals("es-ES", viewModel.uiState.value.lastDetectedForeignVoiceLanguage)

        // Turn 2: User responds in Portuguese -> UI automatically flips to pt-BR -> es-ES
        viewModel.onInputTranscriptionReceived("Claro, posso ajudar sim")
        viewModel.onTextReceived("Claro, puedo ayudar")
        viewModel.onTurnCompleted()

        awaitCondition {
            viewModel.uiState.value.history.any {
                it.databaseId > 0L && it.originalText == "Claro, posso ajudar sim"
            }
        }
        assertEquals("pt-BR", viewModel.uiState.value.voiceSourceLanguage)
        assertEquals("es-ES", viewModel.uiState.value.voiceTargetLanguage)
        assertEquals(TranslationStatus.IDLE, viewModel.uiState.value.status)
    }

    @Test
    fun `text mode detects foreign and Portuguese input and respects manual override for current text`() {
        val capturedCalls = mutableListOf<Triple<String, String, String>>()
        viewModel.setMode(TranslationMode.TEXT)
        viewModel.selectSourceLanguage("pt-BR")
        viewModel.languageDetectorOverride = { text, _ ->
            when {
                text.contains("Guten Morgen") -> "de"
                text.contains("Buenos días") -> "es"
                text.contains("Bom dia") || text.contains("Com certeza") -> "pt"
                else -> null
            }
        }
        viewModel.textTranslatorOverride = { text, src, dst ->
            capturedCalls += Triple(text, src, dst)
            Result.success("[$src->$dst] $text")
        }

        // 1. Typed German updates chips to de-DE -> pt-BR
        viewModel.onSourceTextChanged("Guten Morgen, wie geht es dir?", ChatInputOrigin.TYPED)
        awaitCondition {
            viewModel.uiState.value.textTranslation.translatedText.contains("[de-DE->pt-BR]")
        }
        assertEquals("de-DE", viewModel.uiState.value.textTranslation.sourceLanguage)
        assertEquals("pt-BR", viewModel.uiState.value.textTranslation.targetLanguage)
        assertEquals("de-DE", viewModel.uiState.value.lastDetectedForeignTextLanguage)

        // 2. Subsequent Portuguese uses most recent foreign (de-DE)
        viewModel.onSourceTextChanged("Com certeza, tudo ótimo!", ChatInputOrigin.TYPED)
        awaitCondition {
            viewModel.uiState.value.textTranslation.translatedText.contains("[pt-BR->de-DE]")
        }
        assertEquals("pt-BR", viewModel.uiState.value.textTranslation.sourceLanguage)
        assertEquals("de-DE", viewModel.uiState.value.textTranslation.targetLanguage)

        // 3. Dictated Spanish updates chips to es-ES -> pt-BR and remembers es-ES
        viewModel.onSourceTextChanged("Buenos días a todos", ChatInputOrigin.VOICE_DICTATION)
        awaitCondition {
            viewModel.uiState.value.textTranslation.translatedText.contains("[es-ES->pt-BR]")
        }
        assertEquals("es-ES", viewModel.uiState.value.lastDetectedForeignTextLanguage)

        // 4. Instant submit with Portuguese routes to es-ES
        viewModel.onSourceTextChanged("Bom dia pessoal", ChatInputOrigin.TYPED)
        viewModel.submitChatTextTranslation()
        awaitCondition {
            viewModel.uiState.value.history.any {
                it.databaseId > 0L && it.originalText == "Bom dia pessoal"
            }
        }
        val submitted = viewModel.uiState.value.history.first { it.originalText == "Bom dia pessoal" }
        assertEquals("pt-BR", submitted.sourceLanguage)
        assertEquals("es-ES", submitted.targetLanguage)

        // 5. Manual source override for active text is preserved without reverting
        viewModel.onSourceTextChanged("Texto ambíguo para ajuste manual", ChatInputOrigin.TYPED)
        viewModel.selectSourceLanguage("fr-FR")
        awaitCondition {
            viewModel.uiState.value.textTranslation.translatedText.contains("[fr-FR->")
        }
        assertEquals("fr-FR", viewModel.uiState.value.textTranslation.sourceLanguage)
    }
}
