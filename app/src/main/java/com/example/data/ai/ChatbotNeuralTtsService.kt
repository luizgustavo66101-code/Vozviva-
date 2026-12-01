package com.example.data.ai

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

data class ChatbotSynthesizedAudio(
    val rawBytes: ByteArray,
    val mimeType: String
)

interface ChatbotNeuralTtsService {
    suspend fun synthesizeFemaleSpeech(spokenText: String): Result<ChatbotSynthesizedAudio>
}

/**
 * Synthesizes natural feminine voice audio exclusively for the AI Chatbot via Firebase AI Logic
 * using a dedicated single studio voice ("Aoede"). No client-side API keys are stored or used.
 */
@OptIn(PublicPreviewAPI::class)
class FirebaseChatbotNeuralTtsService : ChatbotNeuralTtsService {

    companion object {
        // Centralized TTS model identifier for easy lifecycle management.
        internal const val TTS_MODEL = "gemini-3.8-flash-lite-tts"
        internal const val FEMALE_VOICE_NAME = "Aoede"
        internal const val REQUEST_TIMEOUT_MS = 45_000L
    }

    private val ttsConfig by lazy {
        generationConfig {
            responseModalities = listOf(ResponseModality.AUDIO)
            speechConfig = SpeechConfig(voice = Voice(FEMALE_VOICE_NAME))
        }
    }

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = TTS_MODEL,
            generationConfig = ttsConfig
        )
    }

    override suspend fun synthesizeFemaleSpeech(spokenText: String): Result<ChatbotSynthesizedAudio> {
        val cleanText = spokenText.trim()
        if (cleanText.isBlank()) {
            return Result.failure(IllegalArgumentException("Texto vazio para síntese de voz."))
        }

        return withContext(Dispatchers.IO) {
            try {
                val response = withTimeout(REQUEST_TIMEOUT_MS) {
                    model.generateContent(cleanText)
                }

                val audioPart = response.inlineDataParts.firstOrNull { part ->
                    part.inlineData.isNotEmpty()
                } ?: return@withContext Result.failure(
                    IllegalStateException("Resposta de áudio vazia do serviço neural.")
                )

                Result.success(
                    ChatbotSynthesizedAudio(
                        rawBytes = audioPart.inlineData,
                        mimeType = audioPart.mimeType
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }
    }
}
