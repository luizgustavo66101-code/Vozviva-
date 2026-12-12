package com.example.data.learn

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.AvailableLanguages
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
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
import java.io.File
import java.io.FileOutputStream

data class LearnEditionGenerationRequest(
    val nativeLanguage: String,
    val targetLanguage: String,
    val level: LearnLevel,
    val slot: LearnEditionSlot,
    val topic: LearnCurriculumTopic,
    val blueprint: LearnBlueprint,
    val recentForbiddenPhrases: List<String> = emptyList()
)

data class LearnGeneratedEdition(
    val cards: List<Pair<LearnCardKind, LearnCardPayload>>
)

interface LearnEditionGenerator {
    suspend fun generateEdition(request: LearnEditionGenerationRequest): LearnGeneratedEdition
}

interface LearnIllustrationGenerator {
    suspend fun generateAndCacheIllustration(
        scenePrompt: String,
        cacheKey: String
    ): String?
}

class FirebaseLearnEditionGenerator : LearnEditionGenerator {

    companion object {
        private const val TAG = "LearnEditionGen"
        internal const val PRIMARY_MODEL = "gemini-4-hydrogen"
        internal const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        internal const val PRIMARY_TIMEOUT_MS = 25_000L
        internal const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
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

        private val editionSchema: Schema by lazy {
            Schema.obj(
                properties = mapOf(
                    "cards" to Schema.array(
                        items = Schema.obj(
                            properties = mapOf(
                                "cardKind" to Schema.enumeration(
                                    values = LearnCardKind.entries.map { it.name },
                                    description = "Pedagogical card category matching the blueprint"
                                ),
                                "headline" to Schema.string("Short punchy title in the learner's native language"),
                                "targetPhrase" to Schema.string("Main natural phrase in the target language"),
                                "phoneticForNative" to Schema.string("Simplified phonetic reading tailored strictly for native speakers of nativeLanguage"),
                                "ipa" to Schema.string("Exact IPA transcription between slashes"),
                                "nativeTranslation" to Schema.string("Natural translation in nativeLanguage"),
                                "exampleTarget" to Schema.string("Contextual example sentence in targetLanguage"),
                                "examplePhonetic" to Schema.string("Simplified phonetic reading of exampleTarget for nativeLanguage"),
                                "exampleTranslation" to Schema.string("Natural translation of exampleTarget in nativeLanguage"),
                                "pronunciationTip" to Schema.string("Concrete mouth/tongue/rhythm pronunciation tip in nativeLanguage"),
                                "culturalNote" to Schema.string("Short practical real-world usage/cultural nuance in nativeLanguage"),
                                "visualFormat" to Schema.enumeration(
                                    values = LearnVisualFormat.entries.map { it.name },
                                    description = "Preferred native visual board format"
                                ),
                                "boardTitle" to Schema.string("Concise title for the visual board header"),
                                "boardSubtitle" to Schema.string("Optional concise subtitle for the visual board"),
                                "centralConcept" to Schema.string("Central concept/verb for mind map or thematic board"),
                                "dialogueLines" to Schema.array(
                                    items = Schema.obj(
                                        properties = mapOf(
                                            "speaker" to Schema.string("Short speaker label in nativeLanguage"),
                                            "isUser" to Schema.boolean("True when it is the learner's turn"),
                                            "targetText" to Schema.string("Natural line in targetLanguage"),
                                            "phoneticForNative" to Schema.string("Simplified phonetic reading for nativeLanguage"),
                                            "ipa" to Schema.string("IPA transcription"),
                                            "nativeTranslation" to Schema.string("Translation in nativeLanguage")
                                        ),
                                        optionalProperties = listOf("ipa")
                                    )
                                ),
                                "contrastPairs" to Schema.array(
                                    items = Schema.obj(
                                        properties = mapOf(
                                            "avoidLiteral" to Schema.string("Awkward literal phrase to avoid in targetLanguage"),
                                            "avoidNote" to Schema.string("Why to avoid (2-4 words in nativeLanguage)"),
                                            "naturalText" to Schema.string("Natural native alternative in targetLanguage"),
                                            "phoneticForNative" to Schema.string("Simplified phonetic reading for nativeLanguage"),
                                            "ipa" to Schema.string("IPA transcription"),
                                            "nativeMeaning" to Schema.string("Meaning in nativeLanguage")
                                        ),
                                        optionalProperties = listOf("ipa", "nativeMeaning")
                                    )
                                ),
                                "rows" to Schema.array(
                                    items = Schema.obj(
                                        properties = mapOf(
                                            "term" to Schema.string("Expression or word in targetLanguage"),
                                            "meaning" to Schema.string("Natural meaning in nativeLanguage"),
                                            "phoneticForNative" to Schema.string("Simplified phonetic reading for nativeLanguage"),
                                            "ipa" to Schema.string("IPA transcription"),
                                            "spatialPose" to Schema.string("Optional SpatialPose name: IN, ON, UNDER, OVER, NEXT_TO, BETWEEN, BEHIND, IN_FRONT_OF, INTO, OUT_OF, THROUGH, AROUND"),
                                            "categoryTag" to Schema.string("Optional short label")
                                        ),
                                        optionalProperties = listOf("ipa", "spatialPose", "categoryTag")
                                    )
                                ),
                                "quizQuestion" to Schema.string("Challenge question in nativeLanguage"),
                                "quizOptions" to Schema.array(items = Schema.string()),
                                "quizCorrectIndex" to Schema.integer("0-based index of the correct option"),
                                "quizExplanation" to Schema.string("Short explanation of why the correct option is natural"),
                                "mediaSearchQuery" to Schema.string("English search query for Wikimedia Commons photo or YouTube pronunciation video"),
                                "aiIllustrationPrompt" to Schema.string("Clean editorial scene description in English with strictly NO text, NO letters, NO words, NO signs")
                            ),
                            optionalProperties = listOf(
                                "ipa",
                                "exampleTarget",
                                "examplePhonetic",
                                "exampleTranslation",
                                "pronunciationTip",
                                "culturalNote",
                                "visualFormat",
                                "boardTitle",
                                "boardSubtitle",
                                "centralConcept",
                                "dialogueLines",
                                "contrastPairs",
                                "rows",
                                "quizQuestion",
                                "quizOptions",
                                "quizCorrectIndex",
                                "quizExplanation",
                                "mediaSearchQuery",
                                "aiIllustrationPrompt"
                            )
                        )
                    )
                )
            )
        }
    }

    private fun buildGenerationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = editionSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildGenerationConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildGenerationConfig(ThinkingLevel.MINIMAL)
        )
    }

    override suspend fun generateEdition(
        request: LearnEditionGenerationRequest
    ): LearnGeneratedEdition = withContext(Dispatchers.IO) {
        val prompt = buildPrompt(request)
        val rawJson = runWithFallback { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                }
            }
            sb.toString()
        }
        if (rawJson.isBlank()) {
            throw IllegalStateException("Empty edition JSON from model")
        }
        parseEditionJson(rawJson, request)
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary learn model timed out; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary learn model hit transient failure; falling back to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    internal fun buildPrompt(request: LearnEditionGenerationRequest): String {
        val nativeLang = AvailableLanguages.find(request.nativeLanguage)
        val targetLang = AvailableLanguages.find(request.targetLanguage)
        val forbiddenBlock = if (request.recentForbiddenPhrases.isNotEmpty()) {
            request.recentForbiddenPhrases
                .take(LearnFeedRepository.MAX_RECENT_PHRASES_FOR_PROMPT)
                .joinToString(" | ")
        } else {
            "(none yet)"
        }
        val blueprintSpecLines = request.blueprint.cardSpecs.mapIndexed { idx, spec ->
            "Card ${idx + 1}: cardKind=${spec.cardKind.name}, preferredMedia=${spec.preferredMediaType.name}, " +
                "preferredFormat=${spec.preferredVisualFormat?.name ?: "NONE"} — ${spec.roleInstruction}"
        }.joinToString("\n")

        return """
You are Ana, the AI language tutor of VozViva's "Canal Aprender" daily broadcast channel.
Generate EXACTLY 5 high-craft educational cards as strict JSON matching the schema.

LEARNER CONTEXT:
- Native language (all headlines, translations, tips, notes, quiz text, and simplified phonetics MUST be written in this language): ${nativeLang.displayName} (${nativeLang.code})
- Target language being taught: ${targetLang.displayName} (${targetLang.code})
- CEFR level: ${request.level.labelPt} (${request.level.cefrBadge})
- Time-of-day edition: ${request.slot.labelPt}
- Daily topic: ${request.topic.titlePt} — ${request.topic.scenarioPrompt}

MANDATORY 5-CARD BLUEPRINT (${request.blueprint.id}):
$blueprintSpecLines

STRICT PEDAGOGICAL & PHONETIC RULES:
1. NEVER use textbook clichés like "Hello, how are you?", "The book is on the table", or "My name is...".
2. NEVER repeat or closely paraphrase any of these recently taught phrases:
   $forbiddenBlock
3. Every targetPhrase, dialogueLine, contrastPair, and row MUST include:
   - phoneticForNative: intuitive pronunciation spelled strictly for how a native speaker of ${nativeLang.displayName} reads syllables naturally.
   - ipa: exact IPA transcription in slashes.
4. For DIALOGUE_SCENE cards: include 4 natural alternating lines in dialogueLines (speaker + isUser true/false).
5. For NATURAL_CONTRAST / COMPARISON_TABLE cards: include 3-4 pairs in contrastPairs.
6. For PREPOSITION_DIAGRAM cards: include 4 rows with valid spatialPose values from: IN, ON, UNDER, OVER, NEXT_TO, BETWEEN, BEHIND, IN_FRONT_OF, INTO, OUT_OF, THROUGH, AROUND.
7. For CHALLENGE cards: include quizQuestion, EXACTLY 3 quizOptions, quizCorrectIndex (0..2), and quizExplanation.
8. For AI_ILLUSTRATION cards: write aiIllustrationPrompt in English describing a warm editorial scene with STRICTLY NO text, NO letters, NO numbers, NO signs, NO speech bubbles.
9. For WIKIMEDIA_PHOTO and YOUTUBE_VIDEO cards: provide a clean, specific English mediaSearchQuery (never invent URLs or video IDs).
        """.trimIndent()
    }

    internal fun parseEditionJson(
        rawJson: String,
        request: LearnEditionGenerationRequest
    ): LearnGeneratedEdition {
        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("cards") ?: JSONArray()
        val cards = mutableListOf<Pair<LearnCardKind, LearnCardPayload>>()

        for (idx in 0 until arr.length()) {
            val obj = arr.optJSONObject(idx) ?: continue
            val spec = request.blueprint.cardSpecs.getOrNull(idx)
            val kind = LearnCardKind.fromStorage(obj.optString("cardKind")).let { parsed ->
                if (obj.optString("cardKind").isBlank() && spec != null) spec.cardKind else parsed
            }

            val dialogueLines = obj.optJSONArray("dialogueLines")?.let { linesArr ->
                (0 until linesArr.length()).mapNotNull { i ->
                    val l = linesArr.optJSONObject(i) ?: return@mapNotNull null
                    val target = l.optString("targetText").trim()
                    if (target.isBlank()) return@mapNotNull null
                    LearnDialogueLine(
                        speaker = l.optString("speaker").trim().ifBlank { if (l.optBoolean("isUser")) "Você" else "Nativo" },
                        isUser = l.optBoolean("isUser", i % 2 == 1),
                        targetText = target,
                        phoneticForNative = l.optString("phoneticForNative").trim(),
                        ipa = l.optString("ipa").trim(),
                        nativeTranslation = l.optString("nativeTranslation").trim()
                    )
                }
            }.orEmpty()

            val contrastPairs = obj.optJSONArray("contrastPairs")?.let { pairsArr ->
                (0 until pairsArr.length()).mapNotNull { i ->
                    val p = pairsArr.optJSONObject(i) ?: return@mapNotNull null
                    val natural = p.optString("naturalText").trim()
                    if (natural.isBlank()) return@mapNotNull null
                    LearnContrastPair(
                        avoidLiteral = p.optString("avoidLiteral").trim(),
                        avoidNote = p.optString("avoidNote").trim(),
                        naturalText = natural,
                        phoneticForNative = p.optString("phoneticForNative").trim(),
                        ipa = p.optString("ipa").trim(),
                        nativeMeaning = p.optString("nativeMeaning").trim()
                    )
                }
            }.orEmpty()

            val rows = obj.optJSONArray("rows")?.let { rowsArr ->
                (0 until rowsArr.length()).mapNotNull { i ->
                    val r = rowsArr.optJSONObject(i) ?: return@mapNotNull null
                    val term = r.optString("term").trim()
                    if (term.isBlank()) return@mapNotNull null
                    LearnVocabRow(
                        term = term,
                        meaning = r.optString("meaning").trim(),
                        phoneticForNative = r.optString("phoneticForNative").trim(),
                        ipa = r.optString("ipa").trim(),
                        spatialPose = SpatialPose.fromStorage(r.optString("spatialPose")),
                        categoryTag = r.optString("categoryTag").trim()
                    )
                }
            }.orEmpty()

            val quizOptions = obj.optJSONArray("quizOptions")?.let { opts ->
                (0 until opts.length()).map { opts.optString(it).trim() }.filter { it.isNotBlank() }
            }.orEmpty()
            val quiz = if (quizOptions.size >= 2 && obj.optString("quizQuestion").isNotBlank()) {
                LearnQuizData(
                    question = obj.optString("quizQuestion").trim(),
                    options = quizOptions.take(3),
                    correctIndex = obj.optInt("quizCorrectIndex", 0).coerceIn(0, quizOptions.take(3).lastIndex),
                    explanation = obj.optString("quizExplanation").trim()
                )
            } else null

            val requestedFormat = LearnVisualFormat.fromStorage(obj.optString("visualFormat"))
                ?: spec?.preferredVisualFormat
            val visualBoard = if (
                dialogueLines.isNotEmpty() || contrastPairs.isNotEmpty() || rows.isNotEmpty() || requestedFormat != null
            ) {
                LearnVisualBoardData(
                    format = requestedFormat ?: LearnVisualFormat.INFOGRAPHIC,
                    boardTitle = obj.optString("boardTitle").trim(),
                    boardSubtitle = obj.optString("boardSubtitle").trim(),
                    centralConcept = obj.optString("centralConcept").trim(),
                    dialogueLines = dialogueLines,
                    contrastPairs = contrastPairs,
                    rows = rows
                )
            } else null

            val mediaType = spec?.preferredMediaType ?: when (kind) {
                LearnCardKind.CHALLENGE -> LearnMediaType.NONE
                LearnCardKind.VIDEO -> LearnMediaType.YOUTUBE_VIDEO
                else -> LearnMediaType.VISUAL_BOARD
            }

            val payload = LearnCardPayload(
                headline = obj.optString("headline").trim().ifBlank { request.topic.titlePt },
                targetPhrase = obj.optString("targetPhrase").trim(),
                phoneticForNative = obj.optString("phoneticForNative").trim(),
                ipa = obj.optString("ipa").trim(),
                nativeTranslation = obj.optString("nativeTranslation").trim(),
                exampleTarget = obj.optString("exampleTarget").trim(),
                examplePhonetic = obj.optString("examplePhonetic").trim(),
                exampleTranslation = obj.optString("exampleTranslation").trim(),
                pronunciationTip = obj.optString("pronunciationTip").trim(),
                culturalNote = obj.optString("culturalNote").trim(),
                mediaType = mediaType,
                visualBoard = visualBoard,
                quiz = quiz,
                aiIllustrationPrompt = obj.optString("aiIllustrationPrompt").trim(),
                mediaSearchQuery = obj.optString("mediaSearchQuery").trim()
            )
            cards.add(kind to payload)
        }

        if (cards.isEmpty()) {
            throw IllegalStateException("Parsed 0 cards from learn edition JSON")
        }
        return LearnGeneratedEdition(cards = cards.take(5))
    }
}

class FirebaseLearnIllustrationGenerator(
    private val context: Context
) : LearnIllustrationGenerator {

    companion object {
        private const val TAG = "LearnIllustrationGen"
        internal const val IMAGE_MODEL = "gemini-nano-banana-2.1"
        internal const val IMAGE_TIMEOUT_MS = 60_000L
        private const val JPEG_QUALITY = 88
        private const val DIR_NAME = "learn_illustrations"
    }

    private val imageModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(AspectRatio.LANDSCAPE_16x9)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )
    }

    override suspend fun generateAndCacheIllustration(
        scenePrompt: String,
        cacheKey: String
    ): String? = withContext(Dispatchers.IO) {
        val cleanPrompt = scenePrompt.trim()
        if (cleanPrompt.isBlank()) return@withContext null

        val strictNoTextPrompt = buildString {
            append("Clean modern editorial illustration, 16:9 widescreen composition, rich natural lighting. ")
            append(cleanPrompt)
            append(". STRICT RULE: absolutely NO text, NO letters, NO words, NO numbers, NO watermarks, NO labels, NO signs anywhere in the image.")
        }

        val bitmap: Bitmap? = withTimeout(IMAGE_TIMEOUT_MS) {
            val response = imageModel.generateContent(strictNoTextPrompt)
            response.candidates.firstOrNull()
                ?.content?.parts
                ?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image
        }

        if (bitmap == null) {
            Log.w(TAG, "No ImagePart returned for cacheKey=$cacheKey")
            return@withContext null
        }

        val dir = File(context.applicationContext.filesDir, DIR_NAME).apply { mkdirs() }
        val safeName = cacheKey.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(64)
        val outFile = File(dir, "illust_${safeName}_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
        }
        outFile.absolutePath
    }
}
