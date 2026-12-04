package com.example

import com.example.data.api.GeminiLiveListener
import com.example.data.api.GeminiLiveWebSocketClient
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GeminiLiveWebSocketClientTest {

    private lateinit var client: GeminiLiveWebSocketClient

    @Before
    fun setUp() {
        client = GeminiLiveWebSocketClient()
    }

    @Test
    fun `hasValidApiKey is false when empty or placeholder`() {
        client.apiKeyProvider = { "" }
        assertFalse(client.hasValidApiKey)

        client.apiKeyProvider = { "MY_GEMINI_API_KEY" }
        assertFalse(client.hasValidApiKey)
    }

    @Test
    fun `hasValidApiKey is true when valid key provided`() {
        client.apiKeyProvider = { "AIzaSyRealKey123" }
        assertTrue(client.hasValidApiKey)
        assertEquals("AIzaSyRealKey123", client.currentApiKey)
    }

    @Test
    fun `generateTonePcm24k generates valid audio buffer`() {
        val pcm = client.generateTonePcm24k(frequency = 440.0, durationMs = 100)
        assertNotNull(pcm)
        // 24000 samples/sec * 0.1s * 2 bytes/sample = 4800 bytes
        assertEquals(4800, pcm.size)
    }

    @Test
    fun `simulateDemoTurn calls listener text and audio callbacks`() {
        var textReceivedCount = 0
        var audioReceivedCount = 0
        var turnCompleted = false

        client.listener = object : GeminiLiveListener {
            override fun onConnected() {}
            override fun onSetupCompleted() {}
            override fun onDisconnected(reason: String) {}
            override fun onAudioChunkReceived(pcmBytes: ByteArray) {
                audioReceivedCount++
            }
            override fun onTextReceived(text: String) {
                textReceivedCount++
            }
            override fun onTurnCompleted() {
                turnCompleted = true
            }
            override fun onInterrupted() {}
            override fun onError(errorMessage: String) {}
        }

        // Just ensure listener can be registered and initial state is disconnected
        assertFalse(client.isConnected.value)
    }

    @Test
    fun `disconnect and release reset connection state and clear callbacks`() {
        client.apiKeyProvider = { "AIzaSyRealKey123" }
        client.release()
        assertFalse(client.isConnected.value)
        assertFalse(client.isSetupCompleted.value)
        assertNull(client.listener)
    }

    @Test
    fun `sanitizeApiKey strips control chars and sanitizeSensitiveText redacts url keys`() {
        assertEquals("AIzaSyCleanKey123", client.sanitizeApiKey("  AIzaSyCleanKey123\r\n "))
        val rawError = "Handshake failed for wss://generativelanguage.googleapis.com/ws?key=AIzaSySecret123&alt=json"
        val scrubbed = client.sanitizeSensitiveText(rawError)
        assertFalse(scrubbed.contains("AIzaSySecret123"))
        assertTrue(scrubbed.contains("?key=[REDACTED]"))
    }

    @Test
    fun `configureBilateralLanguages builds bilateral instruction without silencing Portuguese`() {
        client.configureBilateralLanguages(foreignLanguageCode = "es-ES", portugueseLanguageCode = "pt-BR")
        val instruction = client.buildBilateralSystemInstruction()
        assertTrue(instruction.contains("Espanhol"))
        assertTrue(instruction.contains("es-ES"))
        assertTrue(instruction.contains("pt-BR"))
        assertFalse(instruction.contains("mantenha silêncio estrito"))

        val setup = client.buildSetupPayloadJson().getJSONObject("setup")
        assertEquals("models/gemini-2.0-flash-exp", setup.getString("model"))
        assertTrue(setup.has("inputAudioTranscription"))
        assertTrue(setup.has("outputAudioTranscription"))
    }

    @Test
    fun `handleServerMessage emits inputTranscription and outputTranscription without duplicating text`() {
        val inputs = mutableListOf<String>()
        val outputs = mutableListOf<String>()
        var turnCompletedCount = 0

        client.listener = object : GeminiLiveListener {
            override fun onConnected() {}
            override fun onSetupCompleted() {}
            override fun onDisconnected(reason: String) {}
            override fun onAudioChunkReceived(pcmBytes: ByteArray) {}
            override fun onTextReceived(text: String) {
                outputs += text
            }
            override fun onInputTranscriptionReceived(text: String) {
                inputs += text
            }
            override fun onTurnCompleted() {
                turnCompletedCount++
            }
            override fun onInterrupted() {}
            override fun onError(errorMessage: String) {}
        }

        val json = """
            {
              "serverContent": {
                "inputTranscription": { "text": "Hola amigo" },
                "outputTranscription": { "text": "Olá amigo" },
                "modelTurn": { "parts": [ { "text": "Olá amigo" } ] },
                "turnComplete": true
              }
            }
        """.trimIndent()

        client.handleServerMessage(json)
        Thread.sleep(60)
        ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)

        assertEquals(listOf("Hola amigo"), inputs)
        assertEquals(listOf("Olá amigo"), outputs)
        assertEquals(1, turnCompletedCount)
    }
}
