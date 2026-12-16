package com.example

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ResolveInfo
import android.content.pm.ServiceInfo
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.test.core.app.ApplicationProvider
import com.example.ai.configureAppCheck
import com.example.audio.AudioSynthesisCoordinator
import com.example.audio.RecognizerCandidate
import com.example.audio.SherpaModelManager
import com.example.audio.SpeechRecognizerManager
import com.example.audio.TextToSpeechManager
import com.example.audio.TtsEngine
import com.example.audio.VoiceGender
import com.example.data.ai.ChatbotNeuralTtsService
import com.example.data.ai.ChatbotSynthesizedAudio
import com.example.data.ai.FirebaseTranslationNaturalizer
import com.example.data.ai.NaturalizationRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSpeechRecognizer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AudioAndSpeechFixTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
    }

    @Test
    fun `resolveBindableServiceComponents ignores permission-locked assistant and unexported services and prioritizes Google`() {
        val serviceIntent = Intent(RecognitionService.SERVICE_INTERFACE)
        val shadowPm = Shadows.shadowOf(app.packageManager)

        val chatGptAssistant = ResolveInfo().apply {
            serviceInfo = ServiceInfo().apply {
                packageName = "com.openai.chatgpt"
                name = "com.openai.feature.assistant.impl.AssistantVoiceInteractionService"
                exported = true
                enabled = true
                permission = "android.permission.BIND_VOICE_INTERACTION"
            }
        }
        val unexportedService = ResolveInfo().apply {
            serviceInfo = ServiceInfo().apply {
                packageName = "com.example.hidden"
                name = "com.example.hidden.PrivateRecognitionService"
                exported = false
                enabled = true
            }
        }
        val googleQuickSearch = ResolveInfo().apply {
            serviceInfo = ServiceInfo().apply {
                packageName = "com.google.android.googlequicksearchbox"
                name = "com.google.android.voicesearch.serviceapi.GoogleRecognitionService"
                exported = true
                enabled = true
            }
        }
        val googleTts = ResolveInfo().apply {
            serviceInfo = ServiceInfo().apply {
                packageName = "com.google.android.tts"
                name = "com.google.android.apps.speech.tts.googletts.service.GoogleTTSRecognitionService"
                exported = true
                enabled = true
            }
        }

        @Suppress("DEPRECATION")
        shadowPm.addResolveInfoForIntent(serviceIntent, chatGptAssistant)
        @Suppress("DEPRECATION")
        shadowPm.addResolveInfoForIntent(serviceIntent, unexportedService)
        @Suppress("DEPRECATION")
        shadowPm.addResolveInfoForIntent(serviceIntent, googleQuickSearch)
        @Suppress("DEPRECATION")
        shadowPm.addResolveInfoForIntent(serviceIntent, googleTts)

        val components = SpeechRecognizerManager.resolveBindableServiceComponents(app)
        assertEquals(
            listOf(
                ComponentName(
                    "com.google.android.tts",
                    "com.google.android.apps.speech.tts.googletts.service.GoogleTTSRecognitionService"
                ),
                ComponentName(
                    "com.google.android.googlequicksearchbox",
                    "com.google.android.voicesearch.serviceapi.GoogleRecognitionService"
                )
            ),
            components
        )
        assertTrue(SpeechRecognizerManager.isAvailable(app))
    }

    @Test
    fun `speech recognizer falls back to next candidate when primary recognizer fails and emits friendly error if all fail`() {
        val manager = SpeechRecognizerManager(app)
        val attempted = mutableListOf<RecognizerCandidate>()
        var reportedError: String? = null

        val primary = RecognizerCandidate.ExplicitService(
            ComponentName("com.openai.chatgpt", "AssistantVoiceInteractionService")
        )
        val secondary = RecognizerCandidate.SystemDefault

        manager.candidatesProviderOverride = { listOf(primary, secondary) }
        manager.recognizerFactoryOverride = { candidate ->
            attempted.add(candidate)
            if (candidate == primary) {
                throw SecurityException("Not allowed to bind to service Intent { act=android.speech.RecognitionService cmp=com.openai.chatgpt/.AssistantVoiceInteractionService }")
            }
            SpeechRecognizer.createSpeechRecognizer(app)
        }
        manager.onErrorOccurred = { reportedError = it }

        manager.startListening(languageCode = "pt-BR", continuous = false)
        ShadowLooper.runUiThreadTasks()

        assertEquals(listOf(primary, secondary), attempted)
        assertTrue(manager.isListening.value)
        assertEquals(null, reportedError)
        assertNotNull(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
        manager.destroy()

        // When no candidates can start, error message must stay user-friendly (no raw Intent dump)
        val failingManager = SpeechRecognizerManager(app)
        var failureMessage: String? = null
        failingManager.candidatesProviderOverride = { listOf(primary) }
        failingManager.recognizerFactoryOverride = { null }
        failingManager.onErrorOccurred = { failureMessage = it }

        failingManager.startListening(languageCode = "pt-BR", continuous = false)
        ShadowLooper.runUiThreadTasks()

        assertFalse(failingManager.isListening.value)
        assertNotNull(failureMessage)
        assertFalse(failureMessage!!.contains("Intent {"))
        assertFalse(failureMessage!!.contains("com.openai.chatgpt"))
        failingManager.destroy()
    }

    @Test
    fun `audio coordinator propagates configured speechRate and speechPitch to system TTS and fallback`() {
        val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
        val sherpaManager = SherpaModelManager(app, scope)
        val systemTts = TextToSpeechManager(app, isNetworkAvailable = { false })
        systemTts.onInit(TextToSpeech.SUCCESS)

        val failingNeuralService = object : ChatbotNeuralTtsService {
            override suspend fun synthesizeFemaleSpeech(spokenText: String): Result<ChatbotSynthesizedAudio> {
                return Result.failure(IllegalStateException("offline"))
            }
        }

        val coordinator = AudioSynthesisCoordinator(
            context = app,
            systemTts = systemTts,
            sherpaModelManager = sherpaManager,
            neuralTtsService = failingNeuralService,
            isNetworkAvailable = { false }
        )

        try {
            coordinator.setSpeechRate(1.45f)
            coordinator.setSpeechPitch(1.2f)
            coordinator.setTtsEngine(TtsEngine.SYSTEM_DEFAULT)
            coordinator.setVoiceGender(VoiceGender.FEMALE)

            coordinator.speak("Teste de velocidade", "pt-BR")
            assertEquals(1.45f, systemTts.lastSpokenRate ?: 0f, 0.001f)
            assertEquals(1.2f, systemTts.lastSpokenPitch ?: 0f, 0.001f)

            // Also verify neural offline fallback passes configured rate and pitch
            coordinator.setSpeechRate(0.8f)
            coordinator.setSpeechPitch(0.95f)
            coordinator.setTtsEngine(TtsEngine.NATURAL_NEURAL)
            coordinator.speak("Teste fallback offline", "pt-BR")
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

            assertEquals(0.8f, systemTts.lastSpokenRate ?: 0f, 0.001f)
            assertEquals(0.95f, systemTts.lastSpokenPitch ?: 0f, 0.001f)
        } finally {
            coordinator.shutdown()
            scope.cancel()
        }
    }

    @Test
    fun `system TTS reports error when initialization fails with a pending speak request`() {
        val systemTts = TextToSpeechManager(app, isNetworkAvailable = { true })
        var reportedError: String? = null
        systemTts.onErrorOccurred = { reportedError = it }

        systemTts.speak("Olá mundo", "pt-BR")
        systemTts.onInit(TextToSpeech.ERROR)

        assertNotNull(reportedError)
        systemTts.shutdown()
    }

    @Test
    fun `configureAppCheck handles startup cleanly without crashing`() {
        configureAppCheck(app, null)
    }

    @Test
    fun `speech recognizer intent sets EXTRA_ENABLE_FORMATTING to String quality mode and disables offensive word masking`() {
        val manager = SpeechRecognizerManager(app)
        val intent = manager.buildRecognizerIntent()

        assertEquals(
            RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY,
            intent.getStringExtra(RecognizerIntent.EXTRA_ENABLE_FORMATTING)
        )
        assertFalse(intent.getBooleanExtra(RecognizerIntent.EXTRA_MASK_OFFENSIVE_WORDS, true))
        manager.destroy()
    }

    @Test
    fun `spoken transcript normalizes whitespace and initial capitalization safely`() {
        assertEquals(
            "Olá, tudo bem com você?",
            SpeechRecognizerManager.normalizeSpokenTranscript("  olá,   tudo bem   com você? ")
        )
        assertEquals(
            "Bom dia!",
            SpeechRecognizerManager.normalizeSpokenTranscript("Bom dia!")
        )
        assertEquals(
            "123 teste",
            SpeechRecognizerManager.normalizeSpokenTranscript("123 teste")
        )
    }

    @Test
    fun `naturalizer punctuation parser restores commas and periods while rejecting paraphrased words`() {
        assertTrue(FirebaseTranslationNaturalizer.needsPunctuationRefinement("eu cheguei agora mas estou cansado"))
        assertFalse(FirebaseTranslationNaturalizer.needsPunctuationRefinement("Eu cheguei agora, mas estou cansado."))
        assertFalse(FirebaseTranslationNaturalizer.needsPunctuationRefinement("bom dia"))

        val validOutcome = FirebaseTranslationNaturalizer.parseNaturalizationResponse(
            rawJson = """{"naturalizedText":"I just got here, though I'm beat.","punctuatedOriginal":"Eu cheguei agora, mas estou cansado."}""",
            rawOriginal = "eu cheguei agora mas estou cansado",
            acceptPunctuated = true
        )
        assertEquals("I just got here, though I'm beat.", validOutcome.naturalizedText)
        assertEquals("Eu cheguei agora, mas estou cansado.", validOutcome.punctuatedOriginal)

        // Reject if AI tries to rewrite or add words instead of only punctuating
        val paraphrasedOutcome = FirebaseTranslationNaturalizer.parseNaturalizationResponse(
            rawJson = """{"naturalizedText":"I just arrived.","punctuatedOriginal":"Eu acabei de chegar, porém estou exausto."}""",
            rawOriginal = "eu cheguei agora mas estou cansado",
            acceptPunctuated = true
        )
        assertNullOrBlank(paraphrasedOutcome.punctuatedOriginal)

        val promptWithPunctuation = FirebaseTranslationNaturalizer.buildPrompt(
            NaturalizationRequest(
                originalText = "oi tudo bem com voce",
                literalTranslation = "hi how are you",
                sourceLanguageCode = "pt-BR",
                sourceLanguageName = "Português",
                targetLanguageCode = "en-US",
                targetLanguageName = "Inglês",
                requestPunctuatedOriginal = true
            )
        )
        assertTrue(promptWithPunctuation.contains("requestPunctuatedOriginal"))
        assertTrue(promptWithPunctuation.contains("punctuatedOriginal"))
    }

    private fun assertNullOrBlank(value: String?) {
        assertTrue("Expected null or blank but was '$value'", value.isNullOrBlank())
    }
}
