package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withTimeout

enum class ChatbotRole {
    USER,
    ASSISTANT
}

enum class ChatbotAttachmentKind {
    IMAGE,
    AUDIO
}

data class ChatbotAttachmentSummary(
    val kind: ChatbotAttachmentKind,
    val label: String,
    val detail: String = ""
)

data class AudioInlineAttachment(
    val bytes: ByteArray,
    val mimeType: String
)

data class ChatbotMessage(
    val id: String,
    val role: ChatbotRole,
    val text: String,
    val isStreaming: Boolean = false,
    val attachments: List<ChatbotAttachmentSummary> = emptyList()
)

data class AiChatbotRequest(
    val prompt: String,
    val history: List<ChatbotMessage>,
    val sourceLanguageCode: String,
    val sourceLanguageName: String,
    val targetLanguageCode: String,
    val targetLanguageName: String,
    val imageAttachments: List<Bitmap> = emptyList(),
    val audioAttachments: List<AudioInlineAttachment> = emptyList()
)

interface AiChatbotService {
    fun streamReply(request: AiChatbotRequest): Flow<String>
}

class FirebaseAiChatbotService : AiChatbotService {

    companion object {
        private const val TAG = "AiChatbotService"
        // Centralized conversational model identifiers for easy lifecycle management.
        internal const val CONVERSATION_MODEL = "gemini-3.5-flash-lite"
        internal const val FALLBACK_CONVERSATION_MODEL = "gemini-4-hydrogen"
        internal const val DEFAULT_MAX_HISTORY_TURNS = 16
        internal const val DEFAULT_MAX_CONTEXT_CHARS = 12_000
        internal const val DEFAULT_MAX_CHARS_PER_TURN = 1_600
        internal const val DEFAULT_MAX_PROMPT_CHARS = 2_400
        internal const val PRIMARY_REQUEST_TIMEOUT_MS = 25_000L
        internal const val FALLBACK_REQUEST_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )

        internal fun isTransientFailure(t: Throwable): Boolean {
            if (t is RequestTimeoutException || t is QuotaExceededException) return true
            if (t is ServerException) {
                val msg = t.message.orEmpty().lowercase()
                if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) {
                    return false
                }
                return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                    TRANSIENT_PHRASES.any { it in msg }
            }
            return false
        }

        internal fun sanitizeChatInput(raw: String, maxLength: Int = DEFAULT_MAX_PROMPT_CHARS): String {
            return raw
                .replace(Regex("[\\p{Cntrl}&&[^\\n\\r\\t ]]"), " ")
                .trim()
                .take(maxLength)
        }

        /**
         * Selects a recent, token-budgeted window of complete (USER, ASSISTANT) pairs from the
         * unlimited visual conversation history without ever splitting dependent turns.
         */
        internal fun selectContextWindowForModel(
            messages: List<ChatbotMessage>,
            maxTurns: Int = DEFAULT_MAX_HISTORY_TURNS,
            maxTotalChars: Int = DEFAULT_MAX_CONTEXT_CHARS,
            maxCharsPerTurn: Int = DEFAULT_MAX_CHARS_PER_TURN
        ): List<ChatbotMessage> {
            val cleaned = messages
                .asSequence()
                .filter { !it.isStreaming }
                .mapNotNull { msg ->
                    val sanitized = sanitizeChatInput(msg.text, maxCharsPerTurn)
                    if (sanitized.isBlank()) null else msg.copy(text = sanitized)
                }
                .toList()

            if (cleaned.isEmpty() || maxTurns <= 0 || maxTotalChars <= 0) return emptyList()

            // Collapse consecutive same-role entries (e.g., after interrupted retries).
            val normalized = mutableListOf<ChatbotMessage>()
            for (msg in cleaned) {
                val last = normalized.lastOrNull()
                if (last != null && last.role == msg.role) {
                    normalized[normalized.lastIndex] = last.copy(
                        text = sanitizeChatInput("${last.text}\n${msg.text}", maxCharsPerTurn)
                    )
                } else {
                    normalized.add(msg)
                }
            }
            if (normalized.firstOrNull()?.role == ChatbotRole.ASSISTANT) {
                normalized.removeAt(0)
            }
            if (normalized.lastOrNull()?.role == ChatbotRole.USER) {
                normalized.removeAt(normalized.lastIndex)
            }
            if (normalized.size < 2) return emptyList()

            // Group into dependent (USER, ASSISTANT) pairs and walk backwards within budget.
            val pairs = normalized.chunked(2).filter { it.size == 2 }
            val selectedPairs = mutableListOf<List<ChatbotMessage>>()
            var remainingTurns = maxTurns
            var remainingChars = maxTotalChars

            for (pair in pairs.asReversed()) {
                val pairChars = pair[0].text.length + pair[1].text.length
                if (remainingTurns < 2) break
                if (selectedPairs.isNotEmpty() && pairChars > remainingChars) break
                if (selectedPairs.isEmpty() && pairChars > remainingChars) {
                    // Always include at least the most recent turn pair truncated safely if large.
                    val userCap = (maxTotalChars / 3).coerceAtLeast(100)
                    val assistantCap = (maxTotalChars - userCap).coerceAtLeast(100)
                    selectedPairs.add(
                        listOf(
                            pair[0].copy(text = pair[0].text.take(userCap)),
                            pair[1].copy(text = pair[1].text.take(assistantCap))
                        )
                    )
                    break
                }
                selectedPairs.add(pair)
                remainingTurns -= 2
                remainingChars -= pairChars
            }

            return selectedPairs.asReversed().flatten()
        }

        internal fun trimHistoryForFreeTier(
            messages: List<ChatbotMessage>,
            maxTurns: Int = 10,
            maxCharsPerTurn: Int = 1200
        ): List<ChatbotMessage> = selectContextWindowForModel(
            messages = messages,
            maxTurns = maxTurns,
            maxTotalChars = maxTurns.coerceAtLeast(1) * maxCharsPerTurn,
            maxCharsPerTurn = maxCharsPerTurn
        )

        internal fun buildSystemGuide(request: AiChatbotRequest): String {
            val srcLabel = "${sanitizeChatInput(request.sourceLanguageName, 64)} (${sanitizeChatInput(request.sourceLanguageCode, 24)})"
            val tgtLabel = "${sanitizeChatInput(request.targetLanguageName, 64)} (${sanitizeChatInput(request.targetLanguageCode, 24)})"
            return buildString {
                appendLine("Você é a Ana, a assistente de IA do VozViva, especialista em comunicação intercultural, tradução natural, expressões idiomáticas, contexto regional, gírias e pronúncia.")
                appendLine("Par de idiomas ativo no tradutor do usuário: de $srcLabel para $tgtLabel.")
                appendLine("Como responder:")
                appendLine("1. Escreva de forma humana, natural, acolhedora e direta, como uma conversa real entre duas pessoas — nunca como um robô ou manual técnico.")
                appendLine("2. Em saudações ou perguntas curtas (como 'Oi, tudo bem?'), responda com naturalidade em texto simples e fluido, sem colocar negrito em cumprimentos ou abrir títulos artificiais.")
                appendLine("3. Evite negritos excessivos e marcações desnecessárias; use listas ou destaque apenas quando realmente organizarem comparações ou exemplos práticos.")
                appendLine("4. Adapte-se automaticamente ao idioma usado pelo usuário (português por padrão) e considere o histórico anterior para perguntas de acompanhamento.")
                appendLine("5. Dê exemplos reais usados por nativos e explique a diferença entre tradução literal e expressão natural quando relevante. Se não tiver certeza sobre algum fato, seja transparente e não invente informações.")
            }.trim()
        }
    }

    private fun buildChatConfig(level: ThinkingLevel) = generationConfig {
        temperature = 0.65f
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = CONVERSATION_MODEL,
            generationConfig = buildChatConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val fallbackModel by lazy {
        // gemini-4-hydrogen rejects ThinkingLevel.MINIMAL with HTTP 400; use LOW.
        Firebase.ai.generativeModel(
            modelName = FALLBACK_CONVERSATION_MODEL,
            generationConfig = buildChatConfig(ThinkingLevel.LOW)
        )
    }

    override fun streamReply(request: AiChatbotRequest): Flow<String> = flow {
        val cleanPrompt = sanitizeChatInput(request.prompt, DEFAULT_MAX_PROMPT_CHARS)
        val hasMedia = request.imageAttachments.isNotEmpty() || request.audioAttachments.isNotEmpty()
        require(cleanPrompt.isNotBlank() || hasMedia) { "A mensagem não pode estar vazia." }

        val effectivePrompt = when {
            cleanPrompt.isNotBlank() -> cleanPrompt
            request.imageAttachments.isNotEmpty() && request.audioAttachments.isNotEmpty() ->
                "Analise a imagem e o áudio enviados no contexto de aprendizado e tradução de idiomas."
            request.imageAttachments.isNotEmpty() ->
                "Analise o texto e o contexto desta imagem para o usuário, explicando significado, tom ou expressão natural quando útil."
            else ->
                "Ouça este áudio enviado pelo usuário. Transcreva brevemente o que foi dito e dê feedback natural sobre pronúncia, significado ou equivalência idiomática."
        }

        val boundedContext = selectContextWindowForModel(request.history)
        val systemGuide = buildSystemGuide(request)

        val sdkHistory = buildList {
            add(content("user") { text(systemGuide) })
            add(
                content("model") {
                    text("Oi! Eu sou a Ana e está tudo ótimo por aqui. Pode mandar sua dúvida sobre expressões, traduções, pronúncia, imagens ou áudios.")
                }
            )
            boundedContext.forEach { msg ->
                val sdkRole = if (msg.role == ChatbotRole.USER) "user" else "model"
                add(content(sdkRole) { text(msg.text) })
            }
        }

        val userTurnContent = content("user") {
            request.imageAttachments.forEach { bmp ->
                image(bmp)
            }
            request.audioAttachments.forEach { audio ->
                inlineData(audio.bytes, audio.mimeType)
            }
            text(effectivePrompt)
        }

        val chosenPrimary = if (hasMedia) fallbackModel else primaryModel
        val chosenFallback = if (hasMedia) primaryModel else fallbackModel

        suspend fun streamFrom(targetModel: GenerativeModel, timeoutMs: Long): Boolean {
            var emittedAny = false
            withTimeout(timeoutMs) {
                val chat = targetModel.startChat(history = sdkHistory)
                chat.sendMessageStream(userTurnContent).collect { chunk ->
                    val delta = chunk.text.orEmpty()
                    if (delta.isNotEmpty()) {
                        emittedAny = true
                        emit(delta)
                    }
                }
            }
            return emittedAny
        }

        var emittedFromPrimary = false
        try {
            emittedFromPrimary = streamFrom(chosenPrimary, PRIMARY_REQUEST_TIMEOUT_MS)
        } catch (e: TimeoutCancellationException) {
            if (emittedFromPrimary) throw e
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Ana model timed out after ${PRIMARY_REQUEST_TIMEOUT_MS}ms; failing over", e)
            streamFrom(chosenFallback, FALLBACK_REQUEST_TIMEOUT_MS)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            if (emittedFromPrimary || !isTransientFailure(t)) {
                throw t
            }
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Ana model hit transient error; failing over to fallback model", t)
            streamFrom(chosenFallback, FALLBACK_REQUEST_TIMEOUT_MS)
        }
    }.flowOn(Dispatchers.IO)
}
