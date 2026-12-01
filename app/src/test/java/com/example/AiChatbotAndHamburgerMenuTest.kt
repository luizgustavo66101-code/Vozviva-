package com.example

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.ResolveInfo
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.speech.RecognitionService
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ChatbotLocalFallbackOutcome
import com.example.audio.TtsEngine
import com.example.audio.VoiceGender
import com.example.data.ai.ChatbotMessage
import com.example.data.ai.ChatbotRole
import com.example.data.ai.ChatbotSynthesizedAudio
import com.example.data.ai.FirebaseAiChatbotService
import com.example.data.local.AppDatabase
import com.example.data.local.HistoryAppearancePreferences
import com.example.data.model.TranslationMode
import com.example.ui.MainScreen
import com.example.ui.TranslationViewModel
import com.example.ui.theme.VozVivaTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
class AiChatbotAndHamburgerMenuTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var viewModelStore: ViewModelStore
    private lateinit var viewModel: TranslationViewModel

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val audioManager = app.getSystemService(AudioManager::class.java)
        Shadows.shadowOf(audioManager).setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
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
            val db = AppDatabase.getInstance(app)
            db.translationDao().clearAll()
            db.customDictionaryDao().clearAll()
            db.chatbotDao().clearAllMessages()
            db.chatbotDao().clearAllConversations()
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
            db.chatbotDao().clearAllMessages()
            db.chatbotDao().clearAllConversations()
        }
    }

    private fun awaitStreamingCondition(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            Thread.sleep(25L)
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        }
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        composeTestRule.waitForIdle()
    }

    @Test
    fun `top left hamburger opens drawer and launches AI chatbot with clean Markdown actions and clear`() {
        viewModel.isNetworkAvailable = { true }
        viewModel.aiChatbotStreamOverride = { req ->
            flow {
                emit("**Olá!** ")
                delay(15)
                emit("Posso ajudar com \"${req.prompt}\" usando ${req.targetLanguageCode}.")
            }
        }

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("top_hamburger_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("hamburger_drawer_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("menu_item_ai_chatbot").assertIsDisplayed()
        composeTestRule.onNodeWithText("Grátis").assertIsDisplayed()

        composeTestRule.onNodeWithTag("menu_item_ai_chatbot").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ai_chatbot_bottom_sheet").assertIsDisplayed()
        val welcomeBounds = composeTestRule.onNodeWithTag("chatbot_welcome_card").fetchSemanticsNode().boundsInRoot
        val sheetBounds = composeTestRule.onNodeWithTag("ai_chatbot_bottom_sheet").fetchSemanticsNode().boundsInRoot
        println("DEBUG_WELCOME: sheetBounds=$sheetBounds welcomeBounds=$welcomeBounds chip0=${composeTestRule.onNodeWithTag("chatbot_chip_0").fetchSemanticsNode().boundsInRoot}")
        composeTestRule.onNodeWithTag("chatbot_welcome_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("chatbot_chip_0").assertIsDisplayed()

        composeTestRule.onNodeWithTag("chatbot_input_field").performTextInput("Como dizer obrigado?")
        composeTestRule.onNodeWithTag("btn_chatbot_send").performClick()

        awaitStreamingCondition {
            val msgs = viewModel.uiState.value.aiChatbot.messages
            msgs.size == 2 && !msgs.last().isStreaming
        }

        val messages = viewModel.uiState.value.aiChatbot.messages
        assertEquals(ChatbotRole.USER, messages[0].role)
        assertEquals("Como dizer obrigado?", messages[0].text)
        assertEquals(ChatbotRole.ASSISTANT, messages[1].role)
        assertTrue(messages[1].text.contains("Posso ajudar com \"Como dizer obrigado?\""))

        // Clean rendered UI omits raw ** asterisks
        assertEquals(0, composeTestRule.onAllNodesWithText("**Olá!**", substring = true).fetchSemanticsNodes().size)

        // All 3 ChatGPT-style actions appear on completed assistant reply
        composeTestRule.onNodeWithTag("btn_chatbot_speak_${messages[1].id}").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_chatbot_copy_${messages[1].id}").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_chatbot_regenerate_${messages[1].id}").assertIsDisplayed()

        // Clear conversation restores welcome state
        composeTestRule.onNodeWithTag("btn_chatbot_clear").performClick()
        composeTestRule.waitForIdle()
        assertTrue(viewModel.uiState.value.aiChatbot.messages.isEmpty())
        composeTestRule.onNodeWithTag("chatbot_welcome_card").assertIsDisplayed()
    }

    @Test
    fun `expand and collapse toggle transitions smoothly between drawer and fullscreen`() {
        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("top_hamburger_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("menu_item_ai_chatbot").performClick()
        composeTestRule.waitForIdle()

        // Starts in drawer mode
        assertFalse(viewModel.uiState.value.aiChatbot.isExpanded)
        composeTestRule.onNodeWithTag("btn_chatbot_expand_toggle").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Expands to fullscreen
        assertTrue(viewModel.uiState.value.aiChatbot.isExpanded)

        // Clicking diagonal collapse arrow returns cleanly to drawer mode without closing
        composeTestRule.onNodeWithTag("btn_chatbot_expand_toggle").performClick()
        composeTestRule.waitForIdle()
        assertFalse(viewModel.uiState.value.aiChatbot.isExpanded)
        composeTestRule.onNodeWithTag("ai_chatbot_bottom_sheet").assertIsDisplayed()

        // Closing sheet resets cleanly
        composeTestRule.onNodeWithTag("btn_chatbot_close").performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, composeTestRule.onAllNodesWithTag("ai_chatbot_bottom_sheet").fetchSemanticsNodes().size)
    }

    @Test
    fun `stop generation preserves partial reply and regenerate replaces assistant reply without duplicating prompt`() {
        viewModel.isNetworkAvailable = { true }
        var generationCounter = 0
        val streamHoldGate = CompletableDeferred<Unit>()
        viewModel.aiChatbotStreamOverride = { req ->
            generationCounter++
            val runId = generationCounter
            flow {
                if (runId == 1) {
                    emit("Primeira parte parcial")
                    streamHoldGate.await()
                    emit(" que não deve completar.")
                } else {
                    emit("Resposta regenerada #$runId para ${req.prompt}")
                }
            }
        }

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("top_hamburger_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("menu_item_ai_chatbot").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("chatbot_input_field").performTextInput("Explique phrasal verbs")
        composeTestRule.onNodeWithTag("btn_chatbot_send").performClick()

        // Wait until first partial chunk arrives while still streaming
        awaitStreamingCondition {
            val msgs = viewModel.uiState.value.aiChatbot.messages
            msgs.size == 2 && msgs[1].text.contains("Primeira parte parcial") && viewModel.uiState.value.aiChatbot.isSending
        }

        // Tap stop button
        composeTestRule.onNodeWithTag("btn_chatbot_stop").assertIsDisplayed().performClick()
        awaitStreamingCondition { !viewModel.uiState.value.aiChatbot.isSending }

        val afterStop = viewModel.uiState.value.aiChatbot.messages
        assertEquals(2, afterStop.size)
        assertEquals("Primeira parte parcial", afterStop[1].text)
        assertFalse(afterStop[1].isStreaming)

        // Tap Regenerate on that assistant message
        val stoppedAssistantId = afterStop[1].id
        composeTestRule.onNodeWithTag("btn_chatbot_regenerate_$stoppedAssistantId").assertIsDisplayed().performClick()

        awaitStreamingCondition {
            val msgs = viewModel.uiState.value.aiChatbot.messages
            msgs.size == 2 && !msgs[1].isStreaming && msgs[1].text.contains("Resposta regenerada #2")
        }

        val afterRegenerate = viewModel.uiState.value.aiChatbot.messages
        assertEquals(2, afterRegenerate.size)
        assertEquals("Explique phrasal verbs", afterRegenerate[0].text)
        assertNotEquals(stoppedAssistantId, afterRegenerate[1].id)
    }

    @Test
    fun `chatbot voice dictation populates composer draft without auto-sending or touching translator voice settings`() {
        val originalGender = viewModel.uiState.value.voiceGender
        val originalTtsEngine = viewModel.uiState.value.ttsEngine

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("top_hamburger_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("menu_item_ai_chatbot").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("btn_chatbot_mic").assertIsDisplayed().performClick()
        awaitStreamingCondition { viewModel.uiState.value.aiChatbot.isDictating }

        // Simulate partial & final recognition from SpeechRecognizerManager
        viewModel.speechRecognizerManager.onSpeechStarted?.invoke()
        viewModel.speechRecognizerManager.onPartialTranscript?.invoke("Como uso")
        viewModel.speechRecognizerManager.onFinalTranscript?.invoke("Como uso anyway em inglês")
        awaitStreamingCondition { !viewModel.uiState.value.aiChatbot.isDictating }

        // Draft is populated for user review and NOT auto-sent
        assertEquals("Como uso anyway em inglês", viewModel.uiState.value.aiChatbot.draftText)
        assertTrue(viewModel.uiState.value.aiChatbot.messages.isEmpty())
        assertFalse(viewModel.uiState.value.aiChatbot.isSending)

        // Global translator settings remain untouched
        assertEquals(originalGender, viewModel.uiState.value.voiceGender)
        assertEquals(originalTtsEngine, viewModel.uiState.value.ttsEngine)
    }

    @Test
    fun `room persistence restores previous chatbot conversation across ViewModel recreation`() {
        viewModel.isNetworkAvailable = { true }
        viewModel.aiChatbotStreamOverride = { req ->
            flow { emit("Explicação salva sobre: ${req.prompt}") }
        }

        viewModel.sendChatbotMessage("O que significa break a leg?")
        awaitStreamingCondition {
            val msgs = viewModel.uiState.value.aiChatbot.messages
            msgs.size == 2 && !msgs.last().isStreaming
        }
        val firstConvId = viewModel.uiState.value.aiChatbot.activeConversationId
        assertTrue(firstConvId != null && firstConvId > 0L)

        // Recreate a fresh ViewModel from a new ViewModelStore
        viewModelStore.clear()
        val freshStore = ViewModelStore()
        val restoredVm = ViewModelProvider(
            freshStore,
            ViewModelProvider.AndroidViewModelFactory(app)
        )[TranslationViewModel::class.java]

        awaitStreamingCondition {
            restoredVm.uiState.value.aiChatbot.messages.size == 2
        }

        assertEquals(firstConvId, restoredVm.uiState.value.aiChatbot.activeConversationId)
        assertEquals("O que significa break a leg?", restoredVm.uiState.value.aiChatbot.messages[0].text)
        assertEquals("Explicação salva sobre: O que significa break a leg?", restoredVm.uiState.value.aiChatbot.messages[1].text)
        freshStore.clear()
    }

    @Test
    fun `dedicated chatbot female voice plays on demand enforces single active playback and falls back when offline`() {
        var online = true
        var neuralSpokenInput: String? = null
        val synthesizedWav = createMinimalWavBytes()

        viewModel.isNetworkAvailable = { online }
        viewModel.chatbotNeuralTtsOverride = { text ->
            neuralSpokenInput = text
            Result.success(ChatbotSynthesizedAudio(synthesizedWav, "audio/wav"))
        }
        var playbackHoldGate = CompletableDeferred<Unit>()
        viewModel.chatbotVoicePlayer.neuralAudioPlaybackOverride = { _, _ ->
            playbackHoldGate.await()
        }

        var localFallbackFinishHook: (() -> Unit)? = null
        var femaleVoiceAvailable = true
        viewModel.chatbotVoicePlayer.localFemaleFallbackOverride = { _, _, onFinished ->
            if (femaleVoiceAvailable) {
                localFallbackFinishHook = onFinished
                ChatbotLocalFallbackOutcome.Started
            } else {
                ChatbotLocalFallbackOutcome.NoFemaleVoiceAvailable
            }
        }

        // Preserve non-female global translator selection to prove complete isolation
        viewModel.setVoiceGender(VoiceGender.MALE)
        viewModel.setTtsEngine(TtsEngine.SYSTEM_DEFAULT)

        viewModel.aiChatbotStreamOverride = { req ->
            flow { emit("**Oi!** Tudo bem com *${req.prompt}*?") }
        }

        viewModel.sendChatbotMessage("saudação")
        awaitStreamingCondition {
            val msgs = viewModel.uiState.value.aiChatbot.messages
            msgs.size == 2 && !msgs.last().isStreaming
        }
        val msg1Id = viewModel.uiState.value.aiChatbot.messages[1].id

        // Does NOT auto-speak on completion (on-demand only)
        assertNull(viewModel.uiState.value.aiChatbot.playingMessageId)
        assertNull(viewModel.uiState.value.aiChatbot.synthesizingMessageId)

        // Tap Listen online -> cleans markdown before neural TTS
        viewModel.toggleSpeakChatbotMessage(msg1Id, viewModel.uiState.value.aiChatbot.messages[1].text, "pt-BR")
        awaitStreamingCondition { viewModel.uiState.value.aiChatbot.playingMessageId == msg1Id }
        assertEquals("Oi! Tudo bem com saudação?", neuralSpokenInput)
        assertEquals(VoiceGender.MALE, viewModel.uiState.value.voiceGender)

        // Tap Listen again while playing -> stops cleanly
        viewModel.toggleSpeakChatbotMessage(msg1Id, viewModel.uiState.value.aiChatbot.messages[1].text, "pt-BR")
        awaitStreamingCondition { viewModel.uiState.value.aiChatbot.playingMessageId == null }

        // Switch offline -> uses local female fallback and shows notice
        online = false
        viewModel.toggleSpeakChatbotMessage(msg1Id, "Oi! Tudo bem?", "pt-BR")
        awaitStreamingCondition {
            viewModel.uiState.value.aiChatbot.playingMessageId == msg1Id &&
                viewModel.uiState.value.aiChatbot.isUsingLocalVoiceFallback
        }
        assertTrue(viewModel.uiState.value.aiChatbot.ttsNoticeMessage?.contains("voz feminina do aparelho") == true)
        localFallbackFinishHook?.invoke()
        awaitStreamingCondition { viewModel.uiState.value.aiChatbot.playingMessageId == null }

        // When no local female voice exists offline -> surfaces unavailable error instead of male voice
        femaleVoiceAvailable = false
        viewModel.toggleSpeakChatbotMessage(msg1Id, "Teste indisponível", "pt-BR")
        awaitStreamingCondition { viewModel.uiState.value.aiChatbot.ttsErrorMessage != null }
        assertTrue(viewModel.uiState.value.aiChatbot.ttsErrorMessage!!.contains("Nenhuma voz feminina"))
    }

    @Test
    fun `hamburger menu shortcuts switch Voice Chat History and Settings cleanly`() {
        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("top_hamburger_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("menu_item_nav_chat").performClick()
        composeTestRule.waitForIdle()
        assertEquals(TranslationMode.TEXT, viewModel.uiState.value.mode)

        composeTestRule.onNodeWithTag("top_hamburger_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("menu_item_nav_voice").performClick()
        composeTestRule.waitForIdle()
        assertNotEquals(TranslationMode.TEXT, viewModel.uiState.value.mode)

        composeTestRule.onNodeWithTag("top_hamburger_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("menu_item_nav_history").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Traduções").assertIsDisplayed()
    }

    @Test
    fun `offline chatbot attempt surfaces error banner and retry succeeds once back online`() {
        var online = false
        viewModel.isNetworkAvailable = { online }
        viewModel.aiChatbotStreamOverride = { req ->
            flow { emit("Resposta recuperada para: ${req.prompt}") }
        }

        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("top_hamburger_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("menu_item_ai_chatbot").performClick()
        composeTestRule.waitForIdle()

        // Tap updated starter chip while offline
        composeTestRule.onNodeWithTag("chatbot_chip_1").performClick()
        awaitStreamingCondition { viewModel.uiState.value.aiChatbot.errorMessage != null }
        composeTestRule.mainClock.advanceTimeBy(450L)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("chatbot_error_banner").assertIsDisplayed()
        val bannerBounds = composeTestRule.onNodeWithTag("chatbot_error_banner").fetchSemanticsNode().boundsInRoot
        val retryBounds = composeTestRule.onNodeWithTag("btn_chatbot_retry").fetchSemanticsNode().boundsInRoot
        println("DEBUG_RETRY: bannerBounds=$bannerBounds retryBounds=$retryBounds")
        composeTestRule.onNodeWithTag("btn_chatbot_retry").assertIsDisplayed()

        // Go online and retry
        online = true
        composeTestRule.onNodeWithTag("btn_chatbot_retry").performClick()
        awaitStreamingCondition {
            val msgs = viewModel.uiState.value.aiChatbot.messages
            msgs.size == 2 && !msgs.last().isStreaming
        }

        // Should not duplicate the user prompt on retry
        assertEquals(2, viewModel.uiState.value.aiChatbot.messages.size)
        assertEquals(1, composeTestRule.onAllNodesWithText("Como um nativo diria isso?").fetchSemanticsNodes().size)
        assertTrue(
            viewModel.uiState.value.aiChatbot.messages[1].text
                .startsWith("Resposta recuperada para:")
        )
    }

    @Test
    fun `quota 429 error surfaces user-friendly rate limit message`() {
        viewModel.isNetworkAvailable = { true }
        viewModel.aiChatbotStreamOverride = {
            flow {
                throw IllegalStateException("HTTP 429 RESOURCE_EXHAUSTED quota exceeded")
            }
        }

        viewModel.sendChatbotMessage("Oi")
        awaitStreamingCondition {
            !viewModel.uiState.value.aiChatbot.isSending &&
                viewModel.uiState.value.aiChatbot.errorMessage != null
        }

        assertTrue(
            viewModel.uiState.value.aiChatbot.errorMessage!!
                .contains("limite temporário de solicitações", ignoreCase = true)
        )
    }

    @Test
    fun `trimHistoryForFreeTier bounds turns, char length, and keeps alternating user-model pairs`() {
        val longText = "a".repeat(2000)
        val raw = listOf(
            ChatbotMessage("0", ChatbotRole.ASSISTANT, "orphan leading assistant"),
            ChatbotMessage("1", ChatbotRole.USER, "u1"),
            ChatbotMessage("2", ChatbotRole.ASSISTANT, "m1"),
            ChatbotMessage("3", ChatbotRole.USER, longText),
            ChatbotMessage("4", ChatbotRole.ASSISTANT, "m2"),
            ChatbotMessage("5", ChatbotRole.ASSISTANT, "m2b"),
            ChatbotMessage("6", ChatbotRole.USER, "streaming user", isStreaming = true),
            ChatbotMessage("7", ChatbotRole.USER, "trailing unmerged user")
        )

        val trimmed = FirebaseAiChatbotService.trimHistoryForFreeTier(
            messages = raw,
            maxTurns = 4,
            maxCharsPerTurn = 1200
        )

        assertTrue(trimmed.isNotEmpty())
        assertEquals(ChatbotRole.USER, trimmed.first().role)
        assertEquals(ChatbotRole.ASSISTANT, trimmed.last().role)
        assertTrue(trimmed.all { it.text.length <= 1200 })
        for (i in 1 until trimmed.size) {
            assertNotEquals(trimmed[i - 1].role, trimmed[i].role)
        }
    }

    private fun createMinimalWavBytes(): ByteArray {
        val sampleRate = 24_000
        val samples = ShortArray(480) { 4_000 }
        val dataSize = samples.size * 2
        val buf = java.nio.ByteBuffer.allocate(44 + dataSize).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt(36 + dataSize)
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(16)
        buf.putShort(1)
        buf.putShort(1)
        buf.putInt(sampleRate)
        buf.putInt(sampleRate * 2)
        buf.putShort(2)
        buf.putShort(16)
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(dataSize)
        samples.forEach { buf.putShort(it) }
        return buf.array()
    }
}
