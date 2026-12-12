package com.example.data.ai

import android.util.Log
import com.example.data.local.ChannelPhraseEntry
import com.example.data.local.ChannelPostPayload
import com.example.data.local.ChannelPostType
import com.example.data.local.ChannelVideoInfo
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

data class ChannelContentRequest(
    val languageCode: String,
    val languageDisplayName: String,
    val preferredType: ChannelPostType,
    val recentTitles: List<String> = emptyList()
)

data class ChannelGeneratedPost(
    val postType: ChannelPostType,
    val title: String,
    val payload: ChannelPostPayload,
    val caption: String,
    val mediaSizeLabel: String
)

interface ChannelContentGenerator {
    suspend fun generatePost(request: ChannelContentRequest): ChannelGeneratedPost
}

class FirebaseChannelContentGenerator : ChannelContentGenerator {

    companion object {
        private const val TAG = "ChannelContentGen"
        internal const val PRIMARY_MODEL = "gemini-4-hydrogen"
        internal const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        internal const val PRIMARY_TIMEOUT_MS = 25_000L
        internal const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "timeout",
            "deadline exceeded",
            "resource exhausted",
            "too many requests"
        )
    }

    private val responseSchema: Schema = Schema.obj(
        properties = mapOf(
            "levelLabel" to Schema.string("CEFR level badge such as A1–A2, A2–B1, or B1–B2"),
            "badgeLabel" to Schema.string("Short uppercase card badge in pt-BR, e.g. DIÁLOGO EM CENA, NATURAL × LITERAL, EXPRESSÕES CORINGA, VÍDEO • PRONÚNCIA"),
            "cardTitle" to Schema.string("Short engaging title in pt-BR"),
            "sectionTitle" to Schema.string("Uppercase pt-BR study section heading below the card"),
            "entries" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "targetPhrase" to Schema.string("Natural phrase in the target language"),
                        "portugueseMeaning" to Schema.string("Natural Brazilian Portuguese meaning"),
                        "phoneticGuide" to Schema.string("Easy Brazilian-Portuguese phonetic reading"),
                        "speakerLabel" to Schema.string("Speaker name for DIALOGUE_SCENE like Colega or Você, else empty"),
                        "isUserSpeaker" to Schema.boolean("true if speaker is Você in DIALOGUE_SCENE, else false"),
                        "literalAvoid" to Schema.string("Literal unnatural phrase to avoid in NATURAL_VS_LITERAL, else empty"),
                        "literalAvoidNote" to Schema.string("Short pt-BR reason why literal sounds unnatural, else empty")
                    )
                )
            ),
            "focusPhrase" to Schema.obj(
                properties = mapOf(
                    "targetPhrase" to Schema.string("Hero phrase to practice in target language"),
                    "portugueseMeaning" to Schema.string("Natural pt-BR translation"),
                    "phoneticGuide" to Schema.string("Easy pt-BR phonetic reading")
                )
            ),
            "examplePhrase" to Schema.obj(
                properties = mapOf(
                    "targetPhrase" to Schema.string("Contextual example sentence in target language"),
                    "portugueseMeaning" to Schema.string("Natural pt-BR translation")
                )
            ),
            "pronunciationTip" to Schema.string("Short practical pronunciation or cultural tip in pt-BR"),
            "videoTitle" to Schema.string("Pronunciation lesson title for VIDEO_PRONUNCIATION, else empty"),
            "videoFocusWord" to Schema.string("Key difficult word in target language for VIDEO_PRONUNCIATION, else empty"),
            "videoIpa" to Schema.string("IPA transcription for the focus word, e.g. /ˈɔː.fər/, else empty"),
            "videoSearchQuery" to Schema.string("Clean YouTube search query to watch pronunciation videos for this word/topic, else empty")
        )
    )

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                temperature = 0.7f
                maxOutputTokens = 4096
                responseMimeType = "application/json"
                responseSchema = this@FirebaseChannelContentGenerator.responseSchema
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                temperature = 0.65f
                maxOutputTokens = 4096
                responseMimeType = "application/json"
                responseSchema = this@FirebaseChannelContentGenerator.responseSchema
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    override suspend fun generatePost(request: ChannelContentRequest): ChannelGeneratedPost {
        val prompt = buildPrompt(request)
        return try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                executeModelStream(primaryModel, prompt, request)
            }
        } catch (e: CancellationException) {
            if (e !is TimeoutCancellationException) throw e
            Log.w(TAG, "Primary channel model timed out; failing over to $FALLBACK_MODEL")
            withTimeout(FALLBACK_TIMEOUT_MS) {
                executeModelStream(fallbackModel, prompt, request)
            }
        } catch (t: Throwable) {
            if (!isTransientFailoverError(t)) throw t
            Log.w(TAG, "Primary channel model transient error (${t.javaClass.simpleName}); failing over to $FALLBACK_MODEL")
            withTimeout(FALLBACK_TIMEOUT_MS) {
                executeModelStream(fallbackModel, prompt, request)
            }
        }
    }

    private suspend fun executeModelStream(
        model: GenerativeModel,
        prompt: String,
        request: ChannelContentRequest
    ): ChannelGeneratedPost = withContext(Dispatchers.IO) {
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            currentCoroutineContext().ensureActive()
            chunk.text?.let { buffer.append(it) }
        }
        parseGeneratedJson(buffer.toString(), request)
    }

    private fun buildPrompt(request: ChannelContentRequest): String {
        val recentBlock = if (request.recentTitles.isEmpty()) {
            "Nenhum tema anterior."
        } else {
            request.recentTitles.joinToString(" | ")
        }
        val typeGuide = when (request.preferredType) {
            ChannelPostType.DIALOGUE_SCENE ->
                """Formato DIALOGUE_SCENE (badgeLabel: "DIÁLOGO EM CENA"): crie um mini diálogo realista de 4 falas alternadas entre "Colega" (isUserSpeaker=false) e "Você" (isUserSpeaker=true), com pronúncia fonética abrasileirada, tradução natural, focusPhrase principal, examplePhrase e pronunciationTip."""
            ChannelPostType.NATURAL_VS_LITERAL ->
                """Formato NATURAL_VS_LITERAL (badgeLabel: "NATURAL × LITERAL"): crie 4 pares comparando o que evitar (literalAvoid + literalAvoidNote curto em pt-BR) versus como nativos realmente falam (targetPhrase + portugueseMeaning + phoneticGuide), além de focusPhrase, examplePhrase e pronunciationTip."""
            ChannelPostType.EXPRESSION_LIST ->
                """Formato EXPRESSION_LIST (badgeLabel: "EXPRESSÕES CORINGA"): crie 5 expressões úteis de um mesmo tema do dia a dia (viagem, trabalho, café, amizade, limites), todas com phoneticGuide abrasileirado, examplePhrase contextual e pronunciationTip."""
            ChannelPostType.VIDEO_PRONUNCIATION ->
                """Formato VIDEO_PRONUNCIATION (badgeLabel: "VÍDEO • PRONÚNCIA"): escolha 1 palavra difícil e útil do idioma ${request.languageDisplayName} (preencha videoTitle, videoFocusWord, videoIpa e videoSearchQuery para buscar aula de pronúncia no YouTube — NUNCA invente URLs ou IDs de vídeo), mais focusPhrase, examplePhrase e pronunciationTip."""
            ChannelPostType.QUICK_TIP ->
                """Formato QUICK_TIP (badgeLabel: ""): crie uma micro-dica direta e memorável de uso real com focusPhrase (targetPhrase + portugueseMeaning + phoneticGuide), examplePhrase e pronunciationTip prático."""
        }
        return """
            Você é a Professora Ana, tutora de idiomas do aplicativo VozViva.
            Crie 1 pílula prática para brasileiros estudarem ${request.languageDisplayName} (${request.languageCode}).
            
            $typeGuide
            
            Regras obrigatórias:
            - Escreva títulos, explicações e pronúncia fonética abrasileirada (fácil de ler por brasileiros) em português do Brasil.
            - Evite repetir os temas recentes: $recentBlock
            - Nunca mencione marcas terceiras nem invente URLs.
            - Retorne APENAS JSON válido no schema definido.
        """.trimIndent()
    }

    internal fun parseGeneratedJson(rawJson: String, request: ChannelContentRequest): ChannelGeneratedPost {
        val cleaned = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val root = JSONObject(cleaned)

        val levelLabel = root.optString("levelLabel", "A1–A2").trim().ifBlank { "A1–A2" }
        val badgeLabel = root.optString("badgeLabel").trim()
        val cardTitle = root.optString("cardTitle").trim()
        val sectionTitle = root.optString("sectionTitle").trim()
        val entriesArr = root.optJSONArray("entries") ?: JSONArray()
        val entries = buildList {
            for (i in 0 until entriesArr.length()) {
                val obj = entriesArr.optJSONObject(i) ?: continue
                val target = obj.optString("targetPhrase").trim()
                val pt = obj.optString("portugueseMeaning").trim()
                if (target.isNotBlank() || pt.isNotBlank()) {
                    add(
                        ChannelPhraseEntry(
                            targetPhrase = target,
                            portugueseMeaning = pt,
                            phoneticGuide = obj.optString("phoneticGuide").trim(),
                            speakerLabel = obj.optString("speakerLabel").trim(),
                            isUserSpeaker = obj.optBoolean("isUserSpeaker", false),
                            literalAvoid = obj.optString("literalAvoid").trim(),
                            literalAvoidNote = obj.optString("literalAvoidNote").trim()
                        )
                    )
                }
            }
        }

        val focusPhrase = root.optJSONObject("focusPhrase")?.let { obj ->
            val target = obj.optString("targetPhrase").trim()
            val pt = obj.optString("portugueseMeaning").trim()
            if (target.isBlank()) null else ChannelPhraseEntry(
                targetPhrase = target,
                portugueseMeaning = pt,
                phoneticGuide = obj.optString("phoneticGuide").trim()
            )
        }
        val examplePhrase = root.optJSONObject("examplePhrase")?.let { obj ->
            val target = obj.optString("targetPhrase").trim()
            val pt = obj.optString("portugueseMeaning").trim()
            if (target.isBlank()) null else ChannelPhraseEntry(
                targetPhrase = target,
                portugueseMeaning = pt
            )
        }
        val pronunciationTip = root.optString("pronunciationTip").trim()

        val videoTitle = root.optString("videoTitle").trim()
        val videoInfo = if (request.preferredType == ChannelPostType.VIDEO_PRONUNCIATION && videoTitle.isNotBlank()) {
            ChannelVideoInfo(
                title = videoTitle,
                channelName = "YouTube • Pronúncia guiada",
                durationLabel = "08:20",
                focusWord = root.optString("videoFocusWord").trim(),
                ipaLabel = root.optString("videoIpa").trim(),
                searchQuery = root.optString("videoSearchQuery").trim()
            )
        } else {
            null
        }

        if (entries.isEmpty() && focusPhrase == null) {
            throw IllegalStateException("A Ana retornou uma pílula vazia. Tente novamente.")
        }

        val resolvedTitle = cardTitle.ifBlank { sectionTitle }.ifBlank { "Pílula de ${request.languageDisplayName}" }
        val payload = ChannelPostPayload(
            levelLabel = levelLabel,
            badgeLabel = badgeLabel,
            cardTitle = cardTitle,
            sectionTitle = sectionTitle.ifBlank { resolvedTitle.uppercase() },
            entries = entries,
            focusPhrase = focusPhrase,
            examplePhrase = examplePhrase,
            pronunciationTip = pronunciationTip,
            videoInfo = videoInfo
        )
        return ChannelGeneratedPost(
            postType = request.preferredType,
            title = resolvedTitle,
            payload = payload,
            caption = "",
            mediaSizeLabel = ""
        )
    }

    private fun isTransientFailoverError(t: Throwable): Boolean {
        if (t is TimeoutCancellationException || t is RequestTimeoutException || t is QuotaExceededException) {
            return true
        }
        val msg = t.message.orEmpty().lowercase()
        if (NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
        if (t is ServerException || TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return true
        return TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
    }
}
