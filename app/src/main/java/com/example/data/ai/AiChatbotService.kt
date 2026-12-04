package com.example.data.ai

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withTimeout

enum class ChatbotRole {
    USER,
    ASSISTANT
}

data class ChatbotMessage(
    val id: String,
    val role: ChatbotRole,
    val text: String,
    val isStreaming: Boolean = false
)

data class AiChatbotRequest(
    val prompt: String,
    val history: List<ChatbotMessage>,
    val sourceLanguageCode: String,
    val sourceLanguageName: String,
    val targetLanguageCode: String,
    val targetLanguageName: String
)

interface AiChatbotService {
    fun streamReply(request: AiChatbotRequest): Flow<String>
}

class FirebaseAiChatbotService : AiChatbotService {

    companion object {
        // Centralized conversational model identifier for easy lifecycle management.
        internal const val CONVERSATION_MODEL = "gemini-3.5-flash-lite"
        internal const val DEFAULT_MAX_HISTORY_TURNS = 16
        internal const val DEFAULT_MAX_CONTEXT_CHARS = 12_000
        internal const val DEFAULT_MAX_CHARS_PER_TURN = 1_600
        internal const val DEFAULT_MAX_PROMPT_CHARS = 2_400
        internal const val REQUEST_TIMEOUT_MS = 60_000L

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
                appendLine("Você é a Ana, a assistente de IA do V Fluent Voice, especialista em comunicação intercultural, tradução natural, expressões idiomáticas, contexto regional, gírias e pronúncia.")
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

    private val chatConfig by lazy {
        generationConfig {
            temperature = 0.65f
            maxOutputTokens = 2048
            thinkingConfig = thinkingConfig {
                thinkingLevel = ThinkingLevel.MINIMAL
            }
        }
    }

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = CONVERSATION_MODEL,
            generationConfig = chatConfig
        )
    }

    override fun streamReply(request: AiChatbotRequest): Flow<String> = flow {
        val cleanPrompt = sanitizeChatInput(request.prompt, DEFAULT_MAX_PROMPT_CHARS)
        require(cleanPrompt.isNotBlank()) { "A mensagem não pode estar vazia." }

        val boundedContext = selectContextWindowForModel(request.history)
        val systemGuide = buildSystemGuide(request)

        val sdkHistory = buildList {
            add(content("user") { text(systemGuide) })
            add(
                content("model") {
                    text("Oi! Eu sou a Ana e está tudo ótimo por aqui. Pode mandar sua dúvida sobre expressões, traduções, pronúncia ou qualquer assunto.")
                }
            )
            boundedContext.forEach { msg ->
                val sdkRole = if (msg.role == ChatbotRole.USER) "user" else "model"
                add(content(sdkRole) { text(msg.text) })
            }
        }

        val chat = model.startChat(history = sdkHistory)

        try {
            withTimeout(REQUEST_TIMEOUT_MS) {
                chat.sendMessageStream(cleanPrompt).collect { chunk ->
                    val delta = chunk.text.orEmpty()
                    if (delta.isNotEmpty()) {
                        emit(delta)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        }
    }.flowOn(Dispatchers.IO)
}
