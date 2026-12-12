package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.example.data.model.AvailableLanguages
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ChannelPostType {
    DIALOGUE_SCENE,
    NATURAL_VS_LITERAL,
    EXPRESSION_LIST,
    VIDEO_PRONUNCIATION,
    QUICK_TIP;

    companion object {
        fun fromStorage(raw: String): ChannelPostType = when (raw.uppercase(Locale.ROOT)) {
            "DIALOGUE_SCENE", "TRAINING_DRILL" -> DIALOGUE_SCENE
            "NATURAL_VS_LITERAL", "COMMON_MISTAKE", "VISUAL_POSTER" -> NATURAL_VS_LITERAL
            "EXPRESSION_LIST", "SLANG_LIST" -> EXPRESSION_LIST
            "VIDEO_PRONUNCIATION" -> VIDEO_PRONUNCIATION
            "QUICK_TIP", "USEFUL_PHRASES" -> QUICK_TIP
            else -> QUICK_TIP
        }
    }
}

enum class ChannelPosterStyle {
    WARM_PARCHMENT,
    CLEAN_LIGHT_BLUE,
    CONTRAST_CHECKLIST;

    companion object {
        fun fromStorage(raw: String): ChannelPosterStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CLEAN_LIGHT_BLUE
    }
}

data class ChannelPhraseEntry(
    val targetPhrase: String,
    val portugueseMeaning: String,
    val phoneticGuide: String = "",
    val speakerLabel: String = "",
    val isUserSpeaker: Boolean = false,
    val literalAvoid: String = "",
    val literalAvoidNote: String = ""
)

data class ChannelVideoInfo(
    val title: String = "",
    val channelName: String = "YouTube • Pronúncia guiada",
    val durationLabel: String = "06:40",
    val focusWord: String = "",
    val ipaLabel: String = "",
    val searchQuery: String = ""
) {
    fun buildSafeYouTubeUrl(): String {
        val query = searchQuery.ifBlank {
            listOf(title, focusWord, "pronunciation").filter { it.isNotBlank() }.joinToString(" ")
        }.trim()
        val encoded = try {
            URLEncoder.encode(query.ifBlank { "english pronunciation" }, "UTF-8")
        } catch (_: Throwable) {
            "english+pronunciation"
        }
        return "https://www.youtube.com/results?search_query=$encoded"
    }
}

data class ChannelPostPayload(
    val levelLabel: String = "A1–A2",
    val badgeLabel: String = "",
    val cardTitle: String = "",
    val sectionTitle: String = "",
    val entries: List<ChannelPhraseEntry> = emptyList(),
    val focusPhrase: ChannelPhraseEntry? = null,
    val examplePhrase: ChannelPhraseEntry? = null,
    val pronunciationTip: String = "",
    val videoInfo: ChannelVideoInfo? = null,
    // Legacy compatibility fields preserved for smooth upgrades
    val explanation: String = "",
    val wrongExample: String = "",
    val posterHeading: String = "",
    val posterStyle: ChannelPosterStyle = ChannelPosterStyle.CLEAN_LIGHT_BLUE,
    val drillDurationSec: Int = 14
) {
    fun toJsonString(): String {
        val root = JSONObject()
        root.put("levelLabel", levelLabel)
        root.put("badgeLabel", badgeLabel)
        root.put("cardTitle", cardTitle)
        root.put("sectionTitle", sectionTitle)
        val arr = JSONArray()
        entries.forEach { entry ->
            arr.put(entry.toJsonObject())
        }
        root.put("entries", arr)
        focusPhrase?.let { root.put("focusPhrase", it.toJsonObject()) }
        examplePhrase?.let { root.put("examplePhrase", it.toJsonObject()) }
        root.put("pronunciationTip", pronunciationTip)
        videoInfo?.let { v ->
            root.put(
                "videoInfo",
                JSONObject().apply {
                    put("title", v.title)
                    put("channelName", v.channelName)
                    put("durationLabel", v.durationLabel)
                    put("focusWord", v.focusWord)
                    put("ipaLabel", v.ipaLabel)
                    put("searchQuery", v.searchQuery)
                }
            )
        }
        root.put("explanation", explanation)
        root.put("wrongExample", wrongExample)
        root.put("posterHeading", posterHeading)
        root.put("posterStyle", posterStyle.name)
        root.put("drillDurationSec", drillDurationSec)
        return root.toString()
    }

    companion object {
        private fun ChannelPhraseEntry.toJsonObject(): JSONObject = JSONObject().apply {
            put("targetPhrase", targetPhrase)
            put("portugueseMeaning", portugueseMeaning)
            put("phoneticGuide", phoneticGuide)
            put("speakerLabel", speakerLabel)
            put("isUserSpeaker", isUserSpeaker)
            put("literalAvoid", literalAvoid)
            put("literalAvoidNote", literalAvoidNote)
        }

        private fun parseEntry(obj: JSONObject?): ChannelPhraseEntry? {
            if (obj == null) return null
            val target = obj.optString("targetPhrase").trim()
            val pt = obj.optString("portugueseMeaning").trim()
            val phonetic = obj.optString("phoneticGuide").trim()
            if (target.isBlank() && pt.isBlank()) return null
            return ChannelPhraseEntry(
                targetPhrase = target,
                portugueseMeaning = pt,
                phoneticGuide = phonetic,
                speakerLabel = obj.optString("speakerLabel").trim(),
                isUserSpeaker = obj.optBoolean("isUserSpeaker", false),
                literalAvoid = obj.optString("literalAvoid").trim(),
                literalAvoidNote = obj.optString("literalAvoidNote").trim()
            )
        }

        fun fromJsonString(raw: String): ChannelPostPayload {
            if (raw.isBlank()) return ChannelPostPayload()
            return try {
                val root = JSONObject(raw)
                val arr = root.optJSONArray("entries") ?: JSONArray()
                val parsedEntries = buildList {
                    for (i in 0 until arr.length()) {
                        parseEntry(arr.optJSONObject(i))?.let { add(it) }
                    }
                }
                val videoObj = root.optJSONObject("videoInfo")
                val parsedVideo = videoObj?.let { v ->
                    val title = v.optString("title").trim()
                    if (title.isBlank()) null else ChannelVideoInfo(
                        title = title,
                        channelName = v.optString("channelName", "YouTube • Pronúncia guiada").trim(),
                        durationLabel = v.optString("durationLabel", "06:40").trim(),
                        focusWord = v.optString("focusWord").trim(),
                        ipaLabel = v.optString("ipaLabel").trim(),
                        searchQuery = v.optString("searchQuery").trim()
                    )
                }
                ChannelPostPayload(
                    levelLabel = root.optString("levelLabel", "A1–A2").trim().ifBlank { "A1–A2" },
                    badgeLabel = root.optString("badgeLabel").trim(),
                    cardTitle = root.optString("cardTitle").trim()
                        .ifBlank { root.optString("posterHeading").trim() },
                    sectionTitle = root.optString("sectionTitle").trim(),
                    entries = parsedEntries,
                    focusPhrase = parseEntry(root.optJSONObject("focusPhrase")),
                    examplePhrase = parseEntry(root.optJSONObject("examplePhrase")),
                    pronunciationTip = root.optString("pronunciationTip").trim()
                        .ifBlank { root.optString("explanation").trim() },
                    videoInfo = parsedVideo,
                    explanation = root.optString("explanation").trim(),
                    wrongExample = root.optString("wrongExample").trim(),
                    posterHeading = root.optString("posterHeading").trim(),
                    posterStyle = ChannelPosterStyle.fromStorage(root.optString("posterStyle")),
                    drillDurationSec = root.optInt("drillDurationSec", 14).coerceIn(8, 60)
                )
            } catch (_: Throwable) {
                ChannelPostPayload()
            }
        }
    }
}

@Entity(
    tableName = "channel_posts",
    indices = [
        Index(value = ["channelLanguage", "createdAt"]),
        Index(value = ["channelLanguage", "dayKey"])
    ]
)
data class ChannelPostEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val channelLanguage: String,
    val postType: String,
    val title: String,
    val payloadJson: String,
    val caption: String = "",
    val mediaSizeLabel: String = "",
    val isMediaLoaded: Boolean = true,
    val userReactionEmoji: String? = null,
    val isStarred: Boolean = false,
    val dayKey: String = "seed_v2",
    val createdAt: Long = System.currentTimeMillis()
)

data class ChannelPostItem(
    val id: Long,
    val channelLanguage: String,
    val postType: ChannelPostType,
    val title: String,
    val payload: ChannelPostPayload,
    val caption: String,
    val mediaSizeLabel: String,
    val isMediaLoaded: Boolean,
    val userReactionEmoji: String?,
    val isStarred: Boolean,
    val dayKey: String,
    val createdAt: Long
) {
    fun allDictionaryEntries(): List<ChannelPhraseEntry> {
        val list = mutableListOf<ChannelPhraseEntry>()
        payload.focusPhrase?.let { list.add(it) }
        payload.entries.forEach { entry ->
            if (list.none { it.targetPhrase.equals(entry.targetPhrase, ignoreCase = true) }) {
                list.add(entry)
            }
        }
        payload.examplePhrase?.let { example ->
            if (list.none { it.targetPhrase.equals(example.targetPhrase, ignoreCase = true) }) {
                list.add(example)
            }
        }
        return list.filter { it.targetPhrase.isNotBlank() && it.portugueseMeaning.isNotBlank() }
    }

    fun sequencePhrases(): List<String> {
        val fromEntries = payload.entries.map { it.targetPhrase.trim() }.filter { it.isNotBlank() }
        if (fromEntries.isNotEmpty()) return fromEntries
        return listOfNotNull(
            payload.focusPhrase?.targetPhrase?.trim()?.takeIf { it.isNotBlank() },
            payload.examplePhrase?.targetPhrase?.trim()?.takeIf { it.isNotBlank() }
        )
    }

    fun buildSpokenTargetText(): String {
        val phrases = sequencePhrases()
        if (phrases.isNotEmpty()) return phrases.joinToString(". ")
        return title
    }

    fun primaryPracticePhrase(): String {
        return payload.focusPhrase?.targetPhrase?.takeIf { it.isNotBlank() }
            ?: payload.entries.firstOrNull()?.targetPhrase?.takeIf { it.isNotBlank() }
            ?: payload.cardTitle.takeIf { it.isNotBlank() }
            ?: title
    }

    fun buildPracticePrompt(): String {
        val langName = AvailableLanguages.find(channelLanguage).displayName
        val phrase = primaryPracticePhrase()
        val heading = payload.sectionTitle.ifBlank { payload.cardTitle.ifBlank { title } }
        return "Quero praticar a expressão \"$phrase\" em $langName (do aviso \"$heading\"). Me explique quando usar naturalmente e crie um diálogo curto comigo para eu treinar!"
    }

    fun buildCopyableText(): String {
        val sb = StringBuilder()
        val heading = payload.cardTitle.ifBlank { title }
        if (heading.isNotBlank()) sb.append(heading).append("\n\n")
        payload.entries.forEach { e ->
            if (e.literalAvoid.isNotBlank()) {
                sb.append("✕ Evite: ${e.literalAvoid}\n")
            }
            val speakerPrefix = if (e.speakerLabel.isNotBlank()) "${e.speakerLabel}: " else ""
            sb.append("$speakerPrefix${e.targetPhrase}\n")
            if (e.phoneticGuide.isNotBlank()) sb.append("(${e.phoneticGuide})\n")
            if (e.portugueseMeaning.isNotBlank()) sb.append("${e.portugueseMeaning}\n")
            sb.append("\n")
        }
        payload.focusPhrase?.let { f ->
            sb.append("${f.targetPhrase}\n")
            if (f.phoneticGuide.isNotBlank()) sb.append("(${f.phoneticGuide})\n")
            if (f.portugueseMeaning.isNotBlank()) sb.append("${f.portugueseMeaning}\n\n")
        }
        if (payload.pronunciationTip.isNotBlank()) {
            sb.append("💡 ${payload.pronunciationTip}")
        }
        return sb.toString().trim()
    }
}

data class ChannelUiState(
    val activeChannelLanguage: String = "en-US",
    val posts: List<ChannelPostItem> = emptyList(),
    val selectedPostId: Long? = null,
    val reactionSheetPostId: Long? = null,
    val isGenerating: Boolean = false,
    val isDailySyncRunning: Boolean = false,
    val errorMessage: String? = null,
    val noticeMessage: String? = null,
    val audioFallbackNotice: String? = null,
    val speakingPostId: Long? = null,
    val loadingAudioPostId: Long? = null,
    val activePhraseKey: String? = null,
    val activeSequencePostId: Long? = null,
    val activeSequenceIndex: Int = -1,
    val fullscreenCardPostId: Long? = null,
    val showOnlyStarred: Boolean = false
)

@Dao
interface ChannelDao {
    @Query("SELECT * FROM channel_posts WHERE channelLanguage = :channelLanguage ORDER BY createdAt ASC, id ASC")
    fun observePostsForChannel(channelLanguage: String): Flow<List<ChannelPostEntity>>

    @Query("SELECT * FROM channel_posts WHERE channelLanguage = :channelLanguage ORDER BY createdAt ASC, id ASC")
    suspend fun getPostsForChannelOnce(channelLanguage: String): List<ChannelPostEntity>

    @Query("SELECT COUNT(*) FROM channel_posts WHERE channelLanguage = :channelLanguage")
    suspend fun countPostsForChannel(channelLanguage: String): Int

    @Query("SELECT COUNT(*) FROM channel_posts WHERE channelLanguage = :channelLanguage AND dayKey = :dayKey")
    suspend fun countPostsForDay(channelLanguage: String, dayKey: String): Int

    @Query("DELETE FROM channel_posts WHERE channelLanguage = :channelLanguage AND dayKey = 'seed'")
    suspend fun deleteLegacySeedPosts(channelLanguage: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPost(post: ChannelPostEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPosts(posts: List<ChannelPostEntity>)

    @Query("UPDATE channel_posts SET isMediaLoaded = :loaded WHERE id = :postId")
    suspend fun setMediaLoaded(postId: Long, loaded: Boolean)

    @Query("UPDATE channel_posts SET userReactionEmoji = :emoji WHERE id = :postId")
    suspend fun setReaction(postId: Long, emoji: String?)

    @Query("UPDATE channel_posts SET isStarred = :starred WHERE id = :postId")
    suspend fun setStarred(postId: Long, starred: Boolean)

    @Query("DELETE FROM channel_posts WHERE channelLanguage = :channelLanguage")
    suspend fun clearChannel(channelLanguage: String)

    @Query("DELETE FROM channel_posts")
    suspend fun clearAll()
}

class ChannelRepository(private val dao: ChannelDao) {

    companion object {
        const val CURRENT_SEED_KEY = "seed_v2"

        fun normalizeChannelLanguage(languageCode: String): String {
            if (languageCode.isBlank() || languageCode.equals("auto", ignoreCase = true)) {
                return "en-US"
            }
            return AvailableLanguages.find(languageCode).code
        }

        fun formatDayKey(timestampMs: Long = System.currentTimeMillis()): String {
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestampMs))
        }
    }

    fun observePosts(channelLanguage: String): Flow<List<ChannelPostItem>> {
        val norm = normalizeChannelLanguage(channelLanguage)
        return dao.observePostsForChannel(norm).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    suspend fun getPostsOnce(channelLanguage: String): List<ChannelPostItem> {
        val norm = normalizeChannelLanguage(channelLanguage)
        return dao.getPostsForChannelOnce(norm).map { it.toDomain() }
    }

    suspend fun hasGeneratedForDay(channelLanguage: String, dayKey: String): Boolean {
        val norm = normalizeChannelLanguage(channelLanguage)
        return dao.countPostsForDay(norm, dayKey) > 0
    }

    suspend fun insertPost(
        channelLanguage: String,
        postType: ChannelPostType,
        title: String,
        payload: ChannelPostPayload,
        caption: String = "",
        mediaSizeLabel: String = "",
        isMediaLoaded: Boolean = true,
        dayKey: String = formatDayKey(),
        createdAt: Long = System.currentTimeMillis()
    ): Long {
        val norm = normalizeChannelLanguage(channelLanguage)
        return dao.insertPost(
            ChannelPostEntity(
                channelLanguage = norm,
                postType = postType.name,
                title = title,
                payloadJson = payload.toJsonString(),
                caption = caption,
                mediaSizeLabel = mediaSizeLabel,
                isMediaLoaded = isMediaLoaded,
                userReactionEmoji = null,
                isStarred = false,
                dayKey = dayKey,
                createdAt = createdAt
            )
        )
    }

    suspend fun setMediaLoaded(postId: Long, loaded: Boolean = true) {
        dao.setMediaLoaded(postId, loaded)
    }

    suspend fun setReaction(postId: Long, emoji: String?) {
        dao.setReaction(postId, emoji)
    }

    suspend fun setStarred(postId: Long, starred: Boolean) {
        dao.setStarred(postId, starred)
    }

    suspend fun clearAll() {
        dao.clearAll()
    }

    suspend fun ensureStarterPostsIfEmpty(
        channelLanguage: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val norm = normalizeChannelLanguage(channelLanguage)
        val existing = dao.getPostsForChannelOnce(norm)
        val hasV2OrGenerated = existing.any { it.dayKey != "seed" }
        if (existing.isNotEmpty() && hasV2OrGenerated) return false
        if (existing.isNotEmpty() && existing.all { it.dayKey == "seed" }) {
            dao.deleteLegacySeedPosts(norm)
        }
        val starter = ChannelStarterCatalog.buildStarterPosts(norm, nowMs)
        dao.insertPosts(starter)
        return true
    }

    private fun ChannelPostEntity.toDomain(): ChannelPostItem = ChannelPostItem(
        id = id,
        channelLanguage = channelLanguage,
        postType = ChannelPostType.fromStorage(postType),
        title = title,
        payload = ChannelPostPayload.fromJsonString(payloadJson),
        caption = caption,
        mediaSizeLabel = mediaSizeLabel,
        isMediaLoaded = isMediaLoaded,
        userReactionEmoji = userReactionEmoji,
        isStarred = isStarred,
        dayKey = dayKey,
        createdAt = createdAt
    )
}

object ChannelStarterCatalog {

    fun buildStarterPosts(channelLanguage: String, nowMs: Long = System.currentTimeMillis()): List<ChannelPostEntity> {
        val base = AvailableLanguages.find(channelLanguage).baseCode.lowercase(Locale.ROOT)
        val normalized = AvailableLanguages.find(channelLanguage).code
        val m = 60_000L
        return when (base) {
            "es" -> buildSpanishStarter(normalized, nowMs, m)
            "fr" -> buildFrenchStarter(normalized, nowMs, m)
            else -> buildEnglishStarter(normalized, nowMs, m)
        }
    }

    private fun buildEnglishStarter(lang: String, now: Long, m: Long): List<ChannelPostEntity> = listOf(
        ChannelPostEntity(
            channelLanguage = lang,
            postType = ChannelPostType.DIALOGUE_SCENE.name,
            title = "Recusando um convite de última hora",
            payloadJson = ChannelPostPayload(
                levelLabel = "A1–A2",
                badgeLabel = "DIÁLOGO EM CENA",
                cardTitle = "Recusando um convite de última hora",
                sectionTitle = "COMO RECUSAR UM CONVITE COM EDUCAÇÃO",
                entries = listOf(
                    ChannelPhraseEntry(
                        targetPhrase = "Hey, do you want to grab some coffee?",
                        portugueseMeaning = "Ei, quer tomar um café?",
                        phoneticGuide = "Rei, du iú uant tchu grab sam cófi?",
                        speakerLabel = "Colega",
                        isUserSpeaker = false
                    ),
                    ChannelPhraseEntry(
                        targetPhrase = "I'd love to, but I'm swamped right now.",
                        portugueseMeaning = "Eu adoraria, mas estou atolado agora.",
                        phoneticGuide = "Aid lâv tu, bât aim suâmped rait náu.",
                        speakerLabel = "Você",
                        isUserSpeaker = true
                    ),
                    ChannelPhraseEntry(
                        targetPhrase = "No worries! Maybe another time.",
                        portugueseMeaning = "Sem problemas! Talvez outra hora.",
                        phoneticGuide = "Nô uâris! Meibi anóder táim.",
                        speakerLabel = "Colega",
                        isUserSpeaker = false
                    ),
                    ChannelPhraseEntry(
                        targetPhrase = "Definitely! Let's aim for next week.",
                        portugueseMeaning = "Com certeza! Vamos marcar para semana que vem.",
                        phoneticGuide = "Définitli! Léts eim for nékst uík.",
                        speakerLabel = "Você",
                        isUserSpeaker = true
                    )
                ),
                focusPhrase = ChannelPhraseEntry(
                    targetPhrase = "I'd love to, but I'm swamped right now.",
                    portugueseMeaning = "Eu adoraria, mas estou atolado de trabalho agora.",
                    phoneticGuide = "Aid lâv tu, bât aim suâmped rait náu."
                ),
                examplePhrase = ChannelPhraseEntry(
                    targetPhrase = "I'd love to join for lunch, but I'm swamped.",
                    portugueseMeaning = "Eu adoraria ir almoçar, mas estou atolado."
                ),
                pronunciationTip = "Atenção ao som de 'swamped': o 'a' soa aberto e relaxado, e o -ed final tem som de /t/ suave."
            ).toJsonString(),
            dayKey = ChannelRepository.CURRENT_SEED_KEY,
            createdAt = now - 25 * m
        ),
        ChannelPostEntity(
            channelLanguage = lang,
            postType = ChannelPostType.NATURAL_VS_LITERAL.name,
            title = "Tradução literal vs. Como nativos falam",
            payloadJson = ChannelPostPayload(
                levelLabel = "A1–A2",
                badgeLabel = "NATURAL × LITERAL",
                cardTitle = "Tradução literal vs. Como nativos falam",
                sectionTitle = "EVITE SOAR GROSSEIRO AO DIZER 'NÃO'",
                entries = listOf(
                    ChannelPhraseEntry(
                        targetPhrase = "I'll pass on this one.",
                        portugueseMeaning = "Vou deixar passar dessa vez / Passo essa.",
                        phoneticGuide = "Ail pés on dis uân",
                        literalAvoid = "I don't want this.",
                        literalAvoidNote = "Soa duro demais"
                    ),
                    ChannelPhraseEntry(
                        targetPhrase = "Maybe some other time.",
                        portugueseMeaning = "Talvez em outra ocasião.",
                        phoneticGuide = "Meibi sam óder táim",
                        literalAvoid = "No, I can't.",
                        literalAvoidNote = "Falta cortesia"
                    ),
                    ChannelPhraseEntry(
                        targetPhrase = "I'm keeping it simple today.",
                        portugueseMeaning = "Estou preferindo algo leve hoje.",
                        phoneticGuide = "Aim kípin it símpol tudei",
                        literalAvoid = "I will not eat that.",
                        literalAvoidNote = "Inadequado"
                    ),
                    ChannelPhraseEntry(
                        targetPhrase = "That's very kind, but I'm good.",
                        portugueseMeaning = "Muito gentil da sua parte, mas estou bem.",
                        phoneticGuide = "Déts véri kaind, bât aim gud",
                        literalAvoid = "No thanks, I hate it.",
                        literalAvoidNote = "Ofensivo"
                    )
                ),
                focusPhrase = ChannelPhraseEntry(
                    targetPhrase = "I'll pass on this one.",
                    portugueseMeaning = "Vou deixar passar dessa vez / Passo essa.",
                    phoneticGuide = "Ail pés on dis uân."
                ),
                examplePhrase = ChannelPhraseEntry(
                    targetPhrase = "Thanks for the offer, but I'll pass on this one.",
                    portugueseMeaning = "Obrigado pela oferta, mas dispenso dessa vez."
                ),
                pronunciationTip = "O 'th' em 'this' é pronunciado com a língua entre os dentes, gerando um som vibrante leve."
            ).toJsonString(),
            dayKey = ChannelRepository.CURRENT_SEED_KEY,
            createdAt = now - 18 * m
        ),
        ChannelPostEntity(
            channelLanguage = lang,
            postType = ChannelPostType.EXPRESSION_LIST.name,
            title = "Frases para recusar com tato",
            payloadJson = ChannelPostPayload(
                levelLabel = "A2–B1",
                badgeLabel = "EXPRESSÕES CORINGA",
                cardTitle = "Frases para recusar com tato",
                sectionTitle = "EXPRESSÕES CORINGAS PARA ESTABELECER LIMITES",
                entries = listOf(
                    ChannelPhraseEntry("I'm tied up", "Compromisso inadiável", "Aim táid âp"),
                    ChannelPhraseEntry("Rain check?", "Adiar para outro dia", "Rein tchék?"),
                    ChannelPhraseEntry("Count me out", "Recusa firme e direta", "Caunt mi áut"),
                    ChannelPhraseEntry("I'm maxed out", "Esgotado de tarefas", "Aim mékst áut"),
                    ChannelPhraseEntry("Not my thing", "Não faz meu estilo", "Nót mai thing")
                ),
                examplePhrase = ChannelPhraseEntry(
                    targetPhrase = "I need to step back from extra projects right now.",
                    portugueseMeaning = "Preciso me afastar de projetos extras agora."
                ),
                pronunciationTip = "Toque em qualquer frase acima para ouvir a entonação natural e repetir em voz alta."
            ).toJsonString(),
            dayKey = ChannelRepository.CURRENT_SEED_KEY,
            createdAt = now - 12 * m
        ),
        ChannelPostEntity(
            channelLanguage = lang,
            postType = ChannelPostType.VIDEO_PRONUNCIATION.name,
            title = "How to pronounce offer (CORRECTLY)",
            payloadJson = ChannelPostPayload(
                levelLabel = "A2–B1",
                badgeLabel = "VÍDEO • PRONÚNCIA",
                cardTitle = "How to pronounce offer (CORRECTLY)",
                sectionTitle = "TREINO DE RITMO: COMO RECUSAR SEM CULPA",
                focusPhrase = ChannelPhraseEntry(
                    targetPhrase = "I appreciate the thought, but I can't.",
                    portugueseMeaning = "Agradeço a intenção, mas não posso.",
                    phoneticGuide = "Ai apríchiet da thót, bât ai ként."
                ),
                examplePhrase = ChannelPhraseEntry(
                    targetPhrase = "I appreciate the thought, but I'll have to pass.",
                    portugueseMeaning = "Agradeço a lembrança, mas vou ter que recusar."
                ),
                videoInfo = ChannelVideoInfo(
                    title = "How to pronounce offer (CORRECTLY)",
                    channelName = "YouTube • Pronúncia guiada em inglês",
                    durationLabel = "10:38",
                    focusWord = "offer",
                    ipaLabel = "/ˈɔː.fər/",
                    searchQuery = "how to pronounce offer english pronunciation"
                ),
                pronunciationTip = "Dê leve ênfase à primeira sílaba em 'OFF-er' e relaxe o final com o som suave de /ər/."
            ).toJsonString(),
            dayKey = ChannelRepository.CURRENT_SEED_KEY,
            createdAt = now - 6 * m
        ),
        ChannelPostEntity(
            channelLanguage = lang,
            postType = ChannelPostType.QUICK_TIP.name,
            title = "TESTE SEU TATO SOCIAL",
            payloadJson = ChannelPostPayload(
                levelLabel = "A1–A2",
                sectionTitle = "TESTE SEU TATO SOCIAL",
                focusPhrase = ChannelPhraseEntry(
                    targetPhrase = "Thanks, but I'll pass.",
                    portugueseMeaning = "Obrigado, mas passo.",
                    phoneticGuide = "Thênks, bât ail pés."
                ),
                examplePhrase = ChannelPhraseEntry(
                    targetPhrase = "Thanks for inviting me, but I'll pass this time.",
                    portugueseMeaning = "Obrigado por me convidar, mas passo dessa vez."
                ),
                pronunciationTip = "O 's' inicial em 'thanks' deve ser soprado sem encostar a língua no céu da boca."
            ).toJsonString(),
            dayKey = ChannelRepository.CURRENT_SEED_KEY,
            createdAt = now - 2 * m
        )
    )

    private fun buildSpanishStarter(lang: String, now: Long, m: Long): List<ChannelPostEntity> = listOf(
        ChannelPostEntity(
            channelLanguage = lang,
            postType = ChannelPostType.DIALOGUE_SCENE.name,
            title = "Recusando um convite com simpatia",
            payloadJson = ChannelPostPayload(
                levelLabel = "A1–A2",
                badgeLabel = "DIÁLOGO EM CENA",
                cardTitle = "Recusando um convite com simpatia",
                sectionTitle = "COMO DIZER NÃO SEM PERDER A SIMPATIA",
                entries = listOf(
                    ChannelPhraseEntry("¿Vamos a tomar un café ahora?", "Vamos tomar um café agora?", "Bâmos a tomár un kafé aôra?", "Colega", false),
                    ChannelPhraseEntry("Me encantaría, pero estoy a tope hoy.", "Eu adoraria, mas estou lotado hoje.", "Me encantaría, péro estói a tôpe ôi.", "Você", true),
                    ChannelPhraseEntry("¡Sin problema! Lo dejamos para otro día.", "Sem problema! Deixamos para outro dia.", "Sin problêma! Lo derrâmos para ôdro día.", "Colega", false),
                    ChannelPhraseEntry("¡Genial! La semana que viene seguro.", "Ótimo! Semana que vem com certeza.", "Reniál! La semâna ke biêne segúro.", "Você", true)
                ),
                focusPhrase = ChannelPhraseEntry("Me encantaría, pero estoy a tope hoy.", "Eu adoraria, mas estou atolado hoje.", "Me encantaría, péro estói a tôpe ôi."),
                pronunciationTip = "'Estar a tope' é super natural na Espanha e na América Latina para dizer que está muito ocupado."
            ).toJsonString(),
            dayKey = ChannelRepository.CURRENT_SEED_KEY,
            createdAt = now - 15 * m
        ),
        ChannelPostEntity(
            channelLanguage = lang,
            postType = ChannelPostType.NATURAL_VS_LITERAL.name,
            title = "Portunhol vs. Espanhol natural",
            payloadJson = ChannelPostPayload(
                levelLabel = "A1–A2",
                badgeLabel = "NATURAL × LITERAL",
                cardTitle = "Portunhol vs. Espanhol natural",
                sectionTitle = "FALE COMO UM NATIVO NO DIA A DIA",
                entries = listOf(
                    ChannelPhraseEntry("Esta vez paso, gracias.", "Dessa vez eu passo, obrigado.", "Ésta bês pâso, grácias", literalAvoid = "No quiero eso.", literalAvoidNote = "Soa seco demais"),
                    ChannelPhraseEntry("Mejor en otra ocasión.", "Melhor em outra ocasião.", "Merrór en ôtra okasión", literalAvoid = "No puedo.", literalAvoidNote = "Falta tato"),
                    ChannelPhraseEntry("Te agradezco, pero estoy bien así.", "Agradeço, mas estou bem assim.", "Te agradêsko, péro estói biên así", literalAvoid = "No, gracias, no me gusta.", literalAvoidNote = "Pode soar rude")
                ),
                focusPhrase = ChannelPhraseEntry("Esta vez paso, gracias.", "Dessa vez eu passo, obrigado.", "Ésta bês pâso, grácias."),
                pronunciationTip = "O 'v' em 'vez' tem som bem próximo de um 'b' suave no espanhol falado."
            ).toJsonString(),
            dayKey = ChannelRepository.CURRENT_SEED_KEY,
            createdAt = now - 8 * m
        ),
        ChannelPostEntity(
            channelLanguage = lang,
            postType = ChannelPostType.VIDEO_PRONUNCIATION.name,
            title = "Pronúncia natural do R e J em espanhol",
            payloadJson = ChannelPostPayload(
                levelLabel = "A2–B1",
                badgeLabel = "VÍDEO • PRONÚNCIA",
                cardTitle = "Pronúncia natural do R e J em espanhol",
                sectionTitle = "TREINO DE RITMO EM ESPANHOL",
                focusPhrase = ChannelPhraseEntry("Muchas gracias por pensar en mí.", "Muito obrigado por lembrar de mim.", "Mútchas grácias por pensár en mí."),
                videoInfo = ChannelVideoInfo(
                    title = "Como pronunciar R e J como nativo em espanhol",
                    channelName = "YouTube • Pronúncia guiada em espanhol",
                    durationLabel = "08:15",
                    focusWord = "mejor",
                    ipaLabel = "/meˈxoɾ/",
                    searchQuery = "como pronunciar j e r em espanhol pronuncia"
                ),
                pronunciationTip = "O 'j' em 'mejor' nasce suave na garganta, parecido com o 'rr' de 'carro' no português."
            ).toJsonString(),
            dayKey = ChannelRepository.CURRENT_SEED_KEY,
            createdAt = now - 3 * m
        )
    )

    private fun buildFrenchStarter(lang: String, now: Long, m: Long): List<ChannelPostEntity> = listOf(
        ChannelPostEntity(
            channelLanguage = lang,
            postType = ChannelPostType.DIALOGUE_SCENE.name,
            title = "Recusando um convite com elegância",
            payloadJson = ChannelPostPayload(
                levelLabel = "A1–A2",
                badgeLabel = "DIÁLOGO EM CENA",
                cardTitle = "Recusando um convite com elegância",
                sectionTitle = "EDUCAÇÃO NATURAL EM FRANCÊS",
                entries = listOf(
                    ChannelPhraseEntry("On prend un café tout à l'heure ?", "Tomamos um café mais tarde?", "On prân an kafê tut a lêr?", "Colega", false),
                    ChannelPhraseEntry("J'adorerais, mais je suis débordé aujourd'hui.", "Eu adoraria, mas estou atolado hoje.", "Jadorerê, mê jê suí debordê ojurduí.", "Você", true),
                    ChannelPhraseEntry("Pas de souci ! Une prochaine fois.", "Sem problemas! Numa próxima vez.", "Pá de sussí! Ine prochéne fuá.", "Colega", false)
                ),
                focusPhrase = ChannelPhraseEntry("J'adorerais, mais je suis débordé.", "Eu adoraria, mas estou atolado.", "Jadorerê, mê jê suí debordê."),
                pronunciationTip = "Não pronuncie o 's' final em 'mais' nem em 'suis': o francês privilegia ligações fluidas."
            ).toJsonString(),
            dayKey = ChannelRepository.CURRENT_SEED_KEY,
            createdAt = now - 10 * m
        ),
        ChannelPostEntity(
            channelLanguage = lang,
            postType = ChannelPostType.NATURAL_VS_LITERAL.name,
            title = "Literal vs. Francês natural",
            payloadJson = ChannelPostPayload(
                levelLabel = "A1–A2",
                badgeLabel = "NATURAL × LITERAL",
                cardTitle = "Literal vs. Francês natural",
                sectionTitle = "SOE NATURAL NA FRANÇA",
                entries = listOf(
                    ChannelPhraseEntry("Je passe mon tour cette fois.", "Passo a vez dessa vez.", "Jê páss mon tur sét fuá", literalAvoid = "Je ne veux pas ça.", literalAvoidNote = "Direto demais"),
                    ChannelPhraseEntry("C'est gentil, mais ça va aller.", "Que gentil, mas estou bem.", "Sê jantí, mê sá vá alê", literalAvoid = "Non merci, jamais.", literalAvoidNote = "Soa brusco")
                ),
                focusPhrase = ChannelPhraseEntry("C'est gentil, mais ça va aller.", "Que gentil, mas estou bem.", "Sê jantí, mê sá vá alê."),
                pronunciationTip = "'Ça va aller' é uma forma educadíssima e super comum para recusar ofertas sem desconforto."
            ).toJsonString(),
            dayKey = ChannelRepository.CURRENT_SEED_KEY,
            createdAt = now - 4 * m
        )
    )
}
