package com.example.data.ai

import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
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

    suspend fun synthesizeSpeech(
        spokenText: String,
        voiceName: String = FirebaseChatbotNeuralTtsService.FEMALE_VOICE_NAME
    ): Result<ChatbotSynthesizedAudio> = synthesizeFemaleSpeech(spokenText)
}

/**
 * Synthesizes natural studio voice audio via Firebase AI Logic using Gemini TTS
 * ("Aoede" feminine / "Charon" masculine). No client-side API keys are stored or used.
 */
@OptIn(PublicPreviewAPI::class)
class FirebaseChatbotNeuralTtsService : ChatbotNeuralTtsService {

    companion object {
        // Centralized supported TTS model identifier (Firebase AI Logic).
        internal const val TTS_MODEL = "gemini-3.1-flash-tts-preview"
        internal const val FEMALE_VOICE_NAME = "Aoede"
        internal const val MALE_VOICE_NAME = "Charon"
        internal const val REQUEST_TIMEOUT_MS = 45_000L
    }

    private fun buildModelForVoice(voiceName: String): GenerativeModel {
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.AUDIO)
            speechConfig = SpeechConfig(voice = Voice(voiceName))
        }
        return Firebase.ai.generativeModel(
            modelName = TTS_MODEL,
            generationConfig = config
        )
    }

    private val femaleModel by lazy { buildModelForVoice(FEMALE_VOICE_NAME) }
    private val maleModel by lazy { buildModelForVoice(MALE_VOICE_NAME) }

    override suspend fun synthesizeFemaleSpeech(spokenText: String): Result<ChatbotSynthesizedAudio> {
        return synthesizeSpeech(spokenText, FEMALE_VOICE_NAME)
    }

    override suspend fun synthesizeSpeech(
        spokenText: String,
        voiceName: String
    ): Result<ChatbotSynthesizedAudio> {
        val cleanText = spokenText.trim()
        if (cleanText.isBlank()) {
            return Result.failure(IllegalArgumentException("Texto vazio para síntese de voz."))
        }

        val targetModel = when (voiceName) {
            MALE_VOICE_NAME -> maleModel
            else -> femaleModel
        }

        return withContext(Dispatchers.IO) {
            try {
                val response = withTimeout(REQUEST_TIMEOUT_MS) {
                    targetModel.generateContent(cleanText)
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
