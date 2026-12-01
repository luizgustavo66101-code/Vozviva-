package com.example

import android.Manifest
import android.app.Application
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.FirebaseTranslationNaturalizer
import com.example.data.ai.NaturalizationContextTurn
import com.example.data.ai.NaturalizationRequest
import com.example.data.ai.TranslationNaturalizer
import com.example.data.local.AppDatabase
import com.example.data.local.HistoryAppearancePreferences
import com.example.data.local.LongTextConfirmationPreferences
import com.example.data.local.TranslationNaturalizationPreferences
import com.example.data.model.ChatInputOrigin
import com.example.data.model.TranslationMode
import com.example.data.model.TranslationStatus
import com.example.data.model.VoiceEngine
import com.example.ui.TranslationViewModel
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NativeNaturalizationEngineScenariosTest {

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
            Thread.sleep(25L)
            ShadowLooper.idleMainLooper(25L, TimeUnit.MILLISECONDS)
        }
        ShadowLooper.runUiThreadTasks()
    }

    private fun extractPayloadJson(prompt: String): JSONObject {
        val marker = "\nData:\n"
        val start = prompt.indexOf(marker)
        assertTrue("Prompt must contain structured JSON Data block", start >= 0)
        return JSONObject(prompt.substring(start + marker.length).trim())
    }

    private fun containsExcessiveSlang(text: String, localeCode: String): Boolean {
        val normalized = text.lowercase()
        val slangMarkers = when (localeCode.lowercase()) {
            "pt-pt" -> listOf("mano", "bro", "meu puto", "bué da cena", "tipo assim", "mékie", "chavalo")
            "en-us" -> listOf("yo fam", "bruh", "no cap", "fr fr", "bussin", "lowkey", "sus", "homie")
            "ja" -> listOf("マジ卍", "草", "ヤバすぎ", "うける", "ぴえん", "それな")
            else -> emptyList()
        }
        return slangMarkers.any { marker -> normalized.contains(marker.lowercase()) }
    }

    @Test
    fun `scenario 1 regional dialect pt-PT adapts phrasing to European Portuguese preserving neutral tone without excessive slang`() {
        val capturedRequests = mutableListOf<NaturalizationRequest>()
        viewModel.textTranslatorOverride = { _, _, _ ->
            Result.success("Estou tentando pegar o ônibus para o trabalho, falamos depois.")
        }
        viewModel.translationNaturalizer = object : TranslationNaturalizer {
            override suspend fun naturalizeTranslation(request: NaturalizationRequest): Result<String> {
                capturedRequests += request
                return Result.success("Estou a apanhar o autocarro para o trabalho, falamos mais logo.")
            }
        }

        viewModel.setMode(TranslationMode.TEXT)
        viewModel.selectSourceLanguage("en-US")
        viewModel.selectTargetLanguage("pt-PT")

        viewModel.onSourceTextChanged("I'm catching the bus to work, talk to you later.", ChatInputOrigin.TYPED)
        viewModel.submitChatTextTranslation()

        awaitCondition {
            viewModel.uiState.value.history.any {
                it.databaseId > 0L && it.originalText == "I'm catching the bus to work, talk to you later."
            }
        }

        assertEquals(1, capturedRequests.size)
        val request = capturedRequests.single()
        assertEquals("pt-PT", request.targetLanguageCode)
        assertEquals("Português (Portugal)", request.targetLanguageNativeName)
        assertEquals("Portugal", request.targetCountryName)

        val prompt = FirebaseTranslationNaturalizer.buildPrompt(request)
        val payload = extractPayloadJson(prompt)
        assertEquals("Português (Portugal) [pt-PT]", payload.getString("targetLocale"))
        assertTrue(prompt.contains("Respect regional and cultural norms"))
        assertTrue(prompt.contains("Never force artificial slang"))

        val output = viewModel.uiState.value.textTranslation.translatedText
        assertEquals("Estou a apanhar o autocarro para o trabalho, falamos mais logo.", output)
        assertTrue("Expected European Portuguese 'a apanhar' construction", output.contains("a apanhar"))
        assertTrue("Expected European Portuguese 'autocarro'", output.contains("autocarro"))
        assertFalse("Should not retain Brazilian literal 'ônibus'", output.contains("ônibus"))
        assertFalse("Should preserve neutral conversational tone without forced slang", containsExcessiveSlang(output, "pt-PT"))
    }

    @Test
    fun `scenario 2 English idiom en-US replaces literal phrasing naturally while keeping direct serious tone and avoiding caricature slang`() {
        val capturedRequests = mutableListOf<NaturalizationRequest>()
        viewModel.textTranslatorOverride = { _, _, _ ->
            Result.success("I do not know what you are doing, but I think you should talk to me.")
        }
        viewModel.translationNaturalizer = object : TranslationNaturalizer {
            override suspend fun naturalizeTranslation(request: NaturalizationRequest): Result<String> {
                capturedRequests += request
                return Result.success("I don't know what you're up to, but I think we should talk.")
            }
        }

        // Seed a recent conversational turn so context continuity is also validated
        viewModel.setMode(TranslationMode.TEXT)
        viewModel.selectSourceLanguage("pt-BR")
        viewModel.selectTargetLanguage("en-US")

        viewModel.onSourceTextChanged("Você tem estado muito distante hoje.", ChatInputOrigin.TYPED)
        viewModel.submitChatTextTranslation()
        awaitCondition {
            viewModel.uiState.value.history.any {
                it.databaseId > 0L && it.originalText == "Você tem estado muito distante hoje."
            }
        }

        val targetInput = "Eu não sei o que você está fazendo, mas acho que deveria conversar comigo."
        viewModel.onSourceTextChanged(targetInput, ChatInputOrigin.TYPED)
        viewModel.submitChatTextTranslation()
        awaitCondition {
            viewModel.uiState.value.history.any {
                it.databaseId > 0L && it.originalText == targetInput
            }
        }

        val secondRequest = capturedRequests.last()
        assertEquals("en-US", secondRequest.targetLanguageCode)
        assertEquals("English (US)", secondRequest.targetLanguageNativeName)
        assertEquals("Estados Unidos", secondRequest.targetCountryName)
        assertTrue(
            "Recent conversation context must preserve continuity for serious tone",
            secondRequest.conversationHistory.any { it.originalText == "Você tem estado muito distante hoje." }
        )

        val prompt = FirebaseTranslationNaturalizer.buildPrompt(secondRequest)
        val payload = extractPayloadJson(prompt)
        assertEquals("English (US) — Estados Unidos [en-US]", payload.getString("targetLocale"))
        assertTrue(payload.has("recentConversation"))
        assertTrue(prompt.contains("Naturalize without inventing"))

        val output = viewModel.uiState.value.textTranslation.translatedText
        assertEquals("I don't know what you're up to, but I think we should talk.", output)
        assertTrue("Expected natural US contractions", output.contains("don't") && output.contains("you're"))
        assertTrue("Expected idiomatic phrasing 'what you're up to'", output.contains("what you're up to"))
        assertFalse("Avoid stiff textbook 'I do not know'", output.contains("I do not know"))
        assertFalse("Avoid excessive or forced slang in a serious conversation", containsExcessiveSlang(output, "en-US"))
    }

    @Test
    fun `scenario 3 informal Japanese preserves casual friendly register in Voice mode without stiff keigo or excessive youth slang`() {
        val capturedRequests = mutableListOf<NaturalizationRequest>()
        viewModel.setVoiceEngine(VoiceEngine.NATIVE_MLKIT)
        viewModel.selectVoiceSourceLanguage("pt-BR")
        viewModel.selectVoiceTargetLanguage("ja")
        viewModel.setMode(TranslationMode.CONTINUOUS)

        viewModel.textTranslatorOverride = { _, _, _ ->
            Result.success("私は今日とても疲れています。これを明日にしましょうか？")
        }
        viewModel.translationNaturalizer = object : TranslationNaturalizer {
            override suspend fun naturalizeTranslation(request: NaturalizationRequest): Result<String> {
                capturedRequests += request
                return Result.success("今日はすごく疲れたから、これ明日にしない？")
            }
        }

        val spokenSentence = "Tô exausto hoje, bora deixar isso pra amanhã?"
        viewModel.speechRecognizerManager.onFinalTranscript?.invoke(spokenSentence)

        awaitCondition {
            viewModel.uiState.value.status == TranslationStatus.IDLE &&
                viewModel.uiState.value.translatedText == "今日はすごく疲れたから、これ明日にしない？" &&
                viewModel.uiState.value.history.any {
                    it.databaseId > 0L && it.originalText == spokenSentence
                }
        }

        assertEquals(1, capturedRequests.size)
        val request = capturedRequests.single()
        assertEquals("ja", request.targetLanguageCode)
        assertEquals("日本語", request.targetLanguageNativeName)
        assertEquals("Japão", request.targetCountryName)

        val prompt = FirebaseTranslationNaturalizer.buildPrompt(request)
        val payload = extractPayloadJson(prompt)
        assertEquals("日本語 — Japão [ja]", payload.getString("targetLocale"))
        assertTrue(prompt.contains("Japanese social politeness/formality"))
        assertTrue(prompt.contains("match the speaker's actual tone naturally"))

        val output = viewModel.uiState.value.translatedText
        assertEquals("今日はすごく疲れたから、これ明日にしない？", output)
        assertTrue("Informal suggestion should preserve casual spoken ending", output.contains("しない？"))
        assertFalse("Informal phrase should not force stiff keigo or textbook '私は'", output.contains("私は") || output.contains("ございます"))
        assertFalse("Informal phrase must not inject excessive internet/youth slang", containsExcessiveSlang(output, "ja"))
    }

    @Test
    fun `tone and slang guardrail helper distinguishes natural phrasing from excessive slang across all three scenarios`() {
        // Natural phrasing passes guardrails
        assertFalse(containsExcessiveSlang("Estou a apanhar o autocarro para o trabalho, falamos mais logo.", "pt-PT"))
        assertFalse(containsExcessiveSlang("I don't know what you're up to, but I think we should talk.", "en-US"))
        assertFalse(containsExcessiveSlang("今日はすごく疲れたから、これ明日にしない？", "ja"))

        // Overly forced slang is caught cleanly
        assertTrue(containsExcessiveSlang("Yo fam no cap bruh, what are you doing?", "en-US"))
        assertTrue(containsExcessiveSlang("Mano, meu puto, tipo assim vou no autocarro.", "pt-PT"))
        assertTrue(containsExcessiveSlang("今日マジ卍ヤバすぎ草、明日でいいっしょ", "ja"))

        // Context limit & prompt sanity check for multi-turn inputs
        val prompt = FirebaseTranslationNaturalizer.buildPrompt(
            NaturalizationRequest(
                originalText = "Vamos combinar assim então.",
                literalTranslation = "Let's agree like this then.",
                sourceLanguageCode = "pt-BR",
                sourceLanguageName = "Português",
                sourceLanguageNativeName = "Português (Brasil)",
                sourceCountryName = "Brasil",
                targetLanguageCode = "en-US",
                targetLanguageName = "Inglês",
                targetLanguageNativeName = "English (US)",
                targetCountryName = "Estados Unidos",
                conversationHistory = listOf(
                    NaturalizationContextTurn("1", "one"),
                    NaturalizationContextTurn("2", "two"),
                    NaturalizationContextTurn("3", "three"),
                    NaturalizationContextTurn("4", "four"),
                    NaturalizationContextTurn("5", "five")
                )
            )
        )
        val recent = extractPayloadJson(prompt).getJSONArray("recentConversation")
        assertEquals(FirebaseTranslationNaturalizer.MAX_CONTEXT_TURNS, recent.length())
    }
}
