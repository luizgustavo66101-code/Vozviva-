package com.example.data.learn

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class LearnLevel(
    val code: String,
    val labelPt: String,
    val cefrBadge: String
) {
    BEGINNER("A1_A2", "Iniciante", "A1–A2"),
    INTERMEDIATE("B1_B2", "Intermediário", "B1–B2"),
    ADVANCED("C1", "Avançado", "C1");

    companion object {
        fun fromStorage(raw: String?): LearnLevel =
            entries.firstOrNull {
                it.name.equals(raw, ignoreCase = true) ||
                    it.code.equals(raw, ignoreCase = true) ||
                    it.cefrBadge.equals(raw, ignoreCase = true)
            } ?: BEGINNER
    }
}

enum class LearnEditionSlot(
    val id: String,
    val labelPt: String,
    val startHour: Int,
    val endHourInclusive: Int
) {
    MORNING("morning", "Manhã", 6, 12),
    AFTERNOON("afternoon", "Tarde", 13, 18),
    EVENING("evening", "Noite", 19, 23),
    OVERNIGHT("overnight", "Madrugada", 0, 5);

    val allowsGeneration: Boolean
        get() = this != OVERNIGHT

    companion object {
        fun fromHour(hourOfDay: Int): LearnEditionSlot = when (hourOfDay) {
            in 6..12 -> MORNING
            in 13..18 -> AFTERNOON
            in 19..23 -> EVENING
            else -> OVERNIGHT
        }

        fun currentSlot(nowMs: Long = System.currentTimeMillis()): LearnEditionSlot {
            val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
            return fromHour(cal.get(Calendar.HOUR_OF_DAY))
        }

        fun formatDayKey(nowMs: Long = System.currentTimeMillis()): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))

        fun buildSlotKey(dayKey: String, slot: LearnEditionSlot): String =
            "${dayKey}_${slot.id}"

        fun currentSlotKey(nowMs: Long = System.currentTimeMillis()): String =
            buildSlotKey(formatDayKey(nowMs), currentSlot(nowMs))

        fun fromStorage(raw: String?): LearnEditionSlot =
            entries.firstOrNull {
                it.name.equals(raw, ignoreCase = true) || it.id.equals(raw, ignoreCase = true)
            } ?: AFTERNOON
    }
}

enum class LearnCardKind {
    EXPRESSION,
    DIALOGUE,
    CONTRAST,
    VOCABULARY,
    CHALLENGE,
    VIDEO,
    TIP;

    companion object {
        fun fromStorage(raw: String?): LearnCardKind =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EXPRESSION
    }
}

enum class LearnVisualFormat {
    INFOGRAPHIC,
    COMPARISON_TABLE,
    ILLUSTRATED_VOCAB,
    PREPOSITION_DIAGRAM,
    MIND_MAP,
    EXPRESSION_WAYS,
    THEMATIC_SCHEME,
    GRAMMAR_BOARD,
    DIALOGUE_SCENE,
    NATURAL_CONTRAST,
    AI_ILLUSTRATION;

    companion object {
        fun fromStorage(raw: String?): LearnVisualFormat? =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    }
}

enum class LearnEditorialPalette {
    EDITORIAL_DARK,
    WARM_CREAM,
    LILAC_SCHEME,
    CRISP_LIGHT,
    FLAGS_COMPARE,
    OCEAN_MIND;

    companion object {
        fun fromStorage(raw: String?): LearnEditorialPalette =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EDITORIAL_DARK
    }
}

enum class SpatialPose {
    IN,
    ON,
    UNDER,
    OVER,
    NEXT_TO,
    BETWEEN,
    BEHIND,
    IN_FRONT_OF,
    INTO,
    OUT_OF,
    THROUGH,
    AROUND;

    companion object {
        fun fromStorage(raw: String?): SpatialPose? {
            if (raw.isNullOrBlank()) return null
            val normalized = raw.trim().uppercase(Locale.ROOT).replace('-', '_').replace(' ', '_')
            return entries.firstOrNull { it.name == normalized }
        }
    }
}

enum class LearnMediaType {
    NONE,
    VISUAL_BOARD,
    AI_ILLUSTRATION,
    WIKIMEDIA_PHOTO,
    YOUTUBE_VIDEO;

    companion object {
        fun fromStorage(raw: String?): LearnMediaType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NONE
    }
}

enum class LearnWallpaperType {
    DOODLES,
    SOLID,
    GRADIENT,
    CUSTOM_PHOTO;

    companion object {
        fun fromStorage(raw: String?): LearnWallpaperType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DOODLES
    }
}

data class LearnThemeConfig(
    val themeId: String = "midnight_navy",
    val accentId: String = "vozviva_blue",
    val wallpaperType: LearnWallpaperType = LearnWallpaperType.DOODLES,
    val customPhotoPath: String? = null,
    val wallpaperBrightness: Float = 0.55f,
    val wallpaperOpacity: Float = 0.22f
)

data class LearnDialogueLine(
    val speaker: String,
    val isUser: Boolean,
    val targetText: String,
    val phoneticForNative: String = "",
    val ipa: String = "",
    val nativeTranslation: String = ""
)

data class LearnContrastPair(
    val avoidLiteral: String,
    val avoidNote: String = "",
    val naturalText: String,
    val phoneticForNative: String = "",
    val ipa: String = "",
    val nativeMeaning: String = ""
)

data class LearnVocabRow(
    val term: String,
    val meaning: String,
    val phoneticForNative: String = "",
    val ipa: String = "",
    val spatialPose: SpatialPose? = null,
    val categoryTag: String = ""
)

data class LearnQuizData(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val selectedIndex: Int? = null
)

data class LearnPhotoAttribution(
    val imageUrl: String,
    val thumbUrl: String = "",
    val author: String = "",
    val licenseShortName: String = "",
    val sourceUrl: String = "",
    val description: String = ""
)

data class LearnVideoMeta(
    val videoId: String? = null,
    val title: String,
    val channelTitle: String = "",
    val thumbnailUrl: String = "",
    val watchUrl: String,
    val durationLabel: String = "",
    val isSearchFallback: Boolean = false
)

data class LearnVisualBoardData(
    val format: LearnVisualFormat,
    val palette: LearnEditorialPalette = LearnEditorialPalette.EDITORIAL_DARK,
    val badgeLabel: String = "",
    val boardTitle: String = "",
    val boardSubtitle: String = "",
    val centralConcept: String = "",
    val dialogueLines: List<LearnDialogueLine> = emptyList(),
    val contrastPairs: List<LearnContrastPair> = emptyList(),
    val rows: List<LearnVocabRow> = emptyList()
)

data class LearnCardPayload(
    val headline: String,
    val targetPhrase: String = "",
    val phoneticForNative: String = "",
    val ipa: String = "",
    val nativeTranslation: String = "",
    val exampleTarget: String = "",
    val examplePhonetic: String = "",
    val exampleTranslation: String = "",
    val pronunciationTip: String = "",
    val culturalNote: String = "",
    val mediaType: LearnMediaType = LearnMediaType.NONE,
    val visualBoard: LearnVisualBoardData? = null,
    val quiz: LearnQuizData? = null,
    val photo: LearnPhotoAttribution? = null,
    val video: LearnVideoMeta? = null,
    val aiIllustrationPath: String? = null,
    val aiIllustrationPrompt: String = "",
    val mediaSearchQuery: String = "",
    val mediaBroken: Boolean = false
) {
    fun toJsonString(): String {
        val root = JSONObject()
        root.put("headline", headline)
        root.put("targetPhrase", targetPhrase)
        root.put("phoneticForNative", phoneticForNative)
        root.put("ipa", ipa)
        root.put("nativeTranslation", nativeTranslation)
        root.put("exampleTarget", exampleTarget)
        root.put("examplePhonetic", examplePhonetic)
        root.put("exampleTranslation", exampleTranslation)
        root.put("pronunciationTip", pronunciationTip)
        root.put("culturalNote", culturalNote)
        root.put("mediaType", mediaType.name)
        root.put("aiIllustrationPath", aiIllustrationPath ?: "")
        root.put("aiIllustrationPrompt", aiIllustrationPrompt)
        root.put("mediaSearchQuery", mediaSearchQuery)
        root.put("mediaBroken", mediaBroken)

        visualBoard?.let { board ->
            root.put("visualBoard", JSONObject().apply {
                put("format", board.format.name)
                put("palette", board.palette.name)
                put("badgeLabel", board.badgeLabel)
                put("boardTitle", board.boardTitle)
                put("boardSubtitle", board.boardSubtitle)
                put("centralConcept", board.centralConcept)
                put("dialogueLines", JSONArray().apply {
                    board.dialogueLines.forEach { line ->
                        put(JSONObject().apply {
                            put("speaker", line.speaker)
                            put("isUser", line.isUser)
                            put("targetText", line.targetText)
                            put("phoneticForNative", line.phoneticForNative)
                            put("ipa", line.ipa)
                            put("nativeTranslation", line.nativeTranslation)
                        })
                    }
                })
                put("contrastPairs", JSONArray().apply {
                    board.contrastPairs.forEach { pair ->
                        put(JSONObject().apply {
                            put("avoidLiteral", pair.avoidLiteral)
                            put("avoidNote", pair.avoidNote)
                            put("naturalText", pair.naturalText)
                            put("phoneticForNative", pair.phoneticForNative)
                            put("ipa", pair.ipa)
                            put("nativeMeaning", pair.nativeMeaning)
                        })
                    }
                })
                put("rows", JSONArray().apply {
                    board.rows.forEach { row ->
                        put(JSONObject().apply {
                            put("term", row.term)
                            put("meaning", row.meaning)
                            put("phoneticForNative", row.phoneticForNative)
                            put("ipa", row.ipa)
                            put("spatialPose", row.spatialPose?.name ?: "")
                            put("categoryTag", row.categoryTag)
                        })
                    }
                })
            })
        }

        quiz?.let { q ->
            root.put("quiz", JSONObject().apply {
                put("question", q.question)
                put("options", JSONArray().apply { q.options.forEach { put(it) } })
                put("correctIndex", q.correctIndex)
                put("explanation", q.explanation)
                if (q.selectedIndex != null) put("selectedIndex", q.selectedIndex)
            })
        }

        photo?.let { p ->
            root.put("photo", JSONObject().apply {
                put("imageUrl", p.imageUrl)
                put("thumbUrl", p.thumbUrl)
                put("author", p.author)
                put("licenseShortName", p.licenseShortName)
                put("sourceUrl", p.sourceUrl)
                put("description", p.description)
            })
        }

        video?.let { v ->
            root.put("video", JSONObject().apply {
                put("videoId", v.videoId ?: "")
                put("title", v.title)
                put("channelTitle", v.channelTitle)
                put("thumbnailUrl", v.thumbnailUrl)
                put("watchUrl", v.watchUrl)
                put("durationLabel", v.durationLabel)
                put("isSearchFallback", v.isSearchFallback)
            })
        }

        return root.toString()
    }

    companion object {
        fun fromJsonString(raw: String): LearnCardPayload {
            if (raw.isBlank()) return LearnCardPayload(headline = "")
            return try {
                val root = JSONObject(raw)
                val board = root.optJSONObject("visualBoard")?.let { b ->
                    val format = LearnVisualFormat.fromStorage(b.optString("format"))
                        ?: LearnVisualFormat.INFOGRAPHIC
                    val dialogueLines = b.optJSONArray("dialogueLines")?.let { arr ->
                        (0 until arr.length()).mapNotNull { idx ->
                            val o = arr.optJSONObject(idx) ?: return@mapNotNull null
                            val text = o.optString("targetText").trim()
                            if (text.isBlank()) return@mapNotNull null
                            LearnDialogueLine(
                                speaker = o.optString("speaker").trim(),
                                isUser = o.optBoolean("isUser", false),
                                targetText = text,
                                phoneticForNative = o.optString("phoneticForNative").trim(),
                                ipa = o.optString("ipa").trim(),
                                nativeTranslation = o.optString("nativeTranslation").trim()
                            )
                        }
                    }.orEmpty()
                    val contrastPairs = b.optJSONArray("contrastPairs")?.let { arr ->
                        (0 until arr.length()).mapNotNull { idx ->
                            val o = arr.optJSONObject(idx) ?: return@mapNotNull null
                            val natural = o.optString("naturalText").trim()
                            if (natural.isBlank()) return@mapNotNull null
                            LearnContrastPair(
                                avoidLiteral = o.optString("avoidLiteral").trim(),
                                avoidNote = o.optString("avoidNote").trim(),
                                naturalText = natural,
                                phoneticForNative = o.optString("phoneticForNative").trim(),
                                ipa = o.optString("ipa").trim(),
                                nativeMeaning = o.optString("nativeMeaning").trim()
                            )
                        }
                    }.orEmpty()
                    val rows = b.optJSONArray("rows")?.let { arr ->
                        (0 until arr.length()).mapNotNull { idx ->
                            val o = arr.optJSONObject(idx) ?: return@mapNotNull null
                            val term = o.optString("term").trim()
                            if (term.isBlank()) return@mapNotNull null
                            LearnVocabRow(
                                term = term,
                                meaning = o.optString("meaning").trim(),
                                phoneticForNative = o.optString("phoneticForNative").trim(),
                                ipa = o.optString("ipa").trim(),
                                spatialPose = SpatialPose.fromStorage(o.optString("spatialPose")),
                                categoryTag = o.optString("categoryTag").trim()
                            )
                        }
                    }.orEmpty()
                    LearnVisualBoardData(
                        format = format,
                        palette = LearnEditorialPalette.fromStorage(b.optString("palette")),
                        badgeLabel = b.optString("badgeLabel").trim(),
                        boardTitle = b.optString("boardTitle").trim(),
                        boardSubtitle = b.optString("boardSubtitle").trim(),
                        centralConcept = b.optString("centralConcept").trim(),
                        dialogueLines = dialogueLines,
                        contrastPairs = contrastPairs,
                        rows = rows
                    )
                }

                val quiz = root.optJSONObject("quiz")?.let { q ->
                    val optsArr = q.optJSONArray("options") ?: JSONArray()
                    val options = (0 until optsArr.length())
                        .map { optsArr.optString(it).trim() }
                        .filter { it.isNotBlank() }
                    if (options.size >= 2) {
                        LearnQuizData(
                            question = q.optString("question").trim(),
                            options = options,
                            correctIndex = q.optInt("correctIndex", 0).coerceIn(0, options.lastIndex),
                            explanation = q.optString("explanation").trim(),
                            selectedIndex = if (q.has("selectedIndex")) q.optInt("selectedIndex") else null
                        )
                    } else null
                }

                val photo = root.optJSONObject("photo")?.let { p ->
                    val url = p.optString("imageUrl").trim()
                    if (url.isNotBlank()) {
                        LearnPhotoAttribution(
                            imageUrl = url,
                            thumbUrl = p.optString("thumbUrl").trim(),
                            author = p.optString("author").trim(),
                            licenseShortName = p.optString("licenseShortName").trim(),
                            sourceUrl = p.optString("sourceUrl").trim(),
                            description = p.optString("description").trim()
                        )
                    } else null
                }

                val video = root.optJSONObject("video")?.let { v ->
                    val watch = v.optString("watchUrl").trim()
                    if (watch.isNotBlank()) {
                        LearnVideoMeta(
                            videoId = v.optString("videoId").trim().ifBlank { null },
                            title = v.optString("title").trim(),
                            channelTitle = v.optString("channelTitle").trim(),
                            thumbnailUrl = v.optString("thumbnailUrl").trim(),
                            watchUrl = watch,
                            durationLabel = v.optString("durationLabel").trim(),
                            isSearchFallback = v.optBoolean("isSearchFallback", false)
                        )
                    } else null
                }

                LearnCardPayload(
                    headline = root.optString("headline").trim(),
                    targetPhrase = root.optString("targetPhrase").trim(),
                    phoneticForNative = root.optString("phoneticForNative").trim(),
                    ipa = root.optString("ipa").trim(),
                    nativeTranslation = root.optString("nativeTranslation").trim(),
                    exampleTarget = root.optString("exampleTarget").trim(),
                    examplePhonetic = root.optString("examplePhonetic").trim(),
                    exampleTranslation = root.optString("exampleTranslation").trim(),
                    pronunciationTip = root.optString("pronunciationTip").trim(),
                    culturalNote = root.optString("culturalNote").trim(),
                    mediaType = LearnMediaType.fromStorage(root.optString("mediaType")),
                    visualBoard = board,
                    quiz = quiz,
                    photo = photo,
                    video = video,
                    aiIllustrationPath = root.optString("aiIllustrationPath").trim().ifBlank { null },
                    aiIllustrationPrompt = root.optString("aiIllustrationPrompt").trim(),
                    mediaSearchQuery = root.optString("mediaSearchQuery").trim(),
                    mediaBroken = root.optBoolean("mediaBroken", false)
                )
            } catch (_: Throwable) {
                LearnCardPayload(headline = "")
            }
        }
    }
}

data class LearnFeedItem(
    val id: Long,
    val nativeLanguage: String,
    val targetLanguage: String,
    val languagePairKey: String,
    val cefrLevel: LearnLevel,
    val editionDayKey: String,
    val editionSlot: LearnEditionSlot,
    val editionSlotKey: String,
    val topicId: String,
    val blueprintId: String,
    val cardKind: LearnCardKind,
    val orderInEdition: Int,
    val payload: LearnCardPayload,
    val isSaved: Boolean,
    val createdAt: Long
) {
    fun buildPracticePrompt(): String {
        val phrase = payload.targetPhrase.ifBlank { payload.headline }
        return "Quero praticar \"$phrase\" (${cefrLevel.cefrBadge}) do Canal Aprender com exemplos naturais e um pequeno diálogo comigo."
    }

    fun collectSpeakablePhrases(): List<String> {
        val list = mutableListOf<String>()
        payload.visualBoard?.let { board ->
            board.dialogueLines.forEach { if (it.targetText.isNotBlank()) list.add(it.targetText) }
            board.contrastPairs.forEach { if (it.naturalText.isNotBlank()) list.add(it.naturalText) }
            board.rows.forEach { if (it.term.isNotBlank()) list.add(it.term) }
        }
        if (list.isEmpty()) {
            if (payload.targetPhrase.isNotBlank()) list.add(payload.targetPhrase)
            if (payload.exampleTarget.isNotBlank()) list.add(payload.exampleTarget)
        }
        return list.distinct()
    }
}

fun buildLearnLanguagePairKey(nativeLanguage: String, targetLanguage: String): String {
    val nativeBase = nativeLanguage.trim().lowercase(Locale.ROOT).substringBefore('-').ifBlank { "pt" }
    val targetBase = targetLanguage.trim().lowercase(Locale.ROOT).substringBefore('-').ifBlank { "en" }
    return "${nativeBase}_to_${targetBase}"
}
