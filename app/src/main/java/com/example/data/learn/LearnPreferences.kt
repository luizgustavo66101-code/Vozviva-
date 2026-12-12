package com.example.data.learn

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray

class LearnPreferences(
    context: Context,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    companion object {
        private const val PREFS_NAME = "vozviva_learn_channel_prefs"

        const val MAX_DAILY_FEED_GENERATIONS = 12
        const val MAX_DAILY_AI_ILLUSTRATIONS = 3
        const val MAX_RECENT_TOPICS = 14
        const val MAX_RECENT_BLUEPRINTS = 4
        const val MAX_TRACKED_SLOTS = 30

        private const val KEY_NATIVE_LANG = "native_language"
        private const val KEY_TARGET_LANG = "target_language"
        private const val KEY_CEFR_LEVEL = "cefr_level"

        private const val KEY_QUOTA_DAY = "quota_day_key"
        private const val KEY_DAILY_FEED_COUNT = "daily_feed_count"
        private const val KEY_DAILY_ILLUSTRATION_COUNT = "daily_illustration_count"

        private const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
        private const val KEY_LAST_NOTIFIED_SLOT = "last_notified_slot"

        private const val KEY_THEME_ID = "theme_id"
        private const val KEY_ACCENT_ID = "accent_id"
        private const val KEY_WALLPAPER_TYPE = "wallpaper_type"
        private const val KEY_WALLPAPER_CUSTOM_PATH = "wallpaper_custom_path"
        private const val KEY_WALLPAPER_BRIGHTNESS = "wallpaper_brightness"
        private const val KEY_WALLPAPER_OPACITY = "wallpaper_opacity"
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var nativeLanguage: String
        get() = prefs.getString(KEY_NATIVE_LANG, "pt-BR") ?: "pt-BR"
        set(value) {
            prefs.edit().putString(KEY_NATIVE_LANG, value).apply()
        }

    var targetLanguage: String
        get() = prefs.getString(KEY_TARGET_LANG, "en-US") ?: "en-US"
        set(value) {
            prefs.edit().putString(KEY_TARGET_LANG, value).apply()
        }

    var cefrLevel: LearnLevel
        get() = LearnLevel.fromStorage(prefs.getString(KEY_CEFR_LEVEL, LearnLevel.BEGINNER.code))
        set(value) {
            prefs.edit().putString(KEY_CEFR_LEVEL, value.code).apply()
        }

    var notificationsEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_NOTIFICATIONS_ENABLED, value).apply()
        }

    var lastNotifiedSlotKey: String?
        get() = prefs.getString(KEY_LAST_NOTIFIED_SLOT, null)
        set(value) {
            prefs.edit().putString(KEY_LAST_NOTIFIED_SLOT, value).apply()
        }

    fun getLanguagePairKey(): String = buildLearnLanguagePairKey(nativeLanguage, targetLanguage)

    fun getThemeConfig(): LearnThemeConfig = LearnThemeConfig(
        themeId = prefs.getString(KEY_THEME_ID, "midnight_navy") ?: "midnight_navy",
        accentId = prefs.getString(KEY_ACCENT_ID, "vozviva_blue") ?: "vozviva_blue",
        wallpaperType = LearnWallpaperType.fromStorage(prefs.getString(KEY_WALLPAPER_TYPE, null)),
        customPhotoPath = prefs.getString(KEY_WALLPAPER_CUSTOM_PATH, null)?.ifBlank { null },
        wallpaperBrightness = prefs.getFloat(KEY_WALLPAPER_BRIGHTNESS, 0.55f).coerceIn(0f, 1f),
        wallpaperOpacity = prefs.getFloat(KEY_WALLPAPER_OPACITY, 0.22f).coerceIn(0f, 1f)
    )

    fun saveThemeConfig(config: LearnThemeConfig) {
        prefs.edit()
            .putString(KEY_THEME_ID, config.themeId)
            .putString(KEY_ACCENT_ID, config.accentId)
            .putString(KEY_WALLPAPER_TYPE, config.wallpaperType.name)
            .putString(KEY_WALLPAPER_CUSTOM_PATH, config.customPhotoPath ?: "")
            .putFloat(KEY_WALLPAPER_BRIGHTNESS, config.wallpaperBrightness.coerceIn(0f, 1f))
            .putFloat(KEY_WALLPAPER_OPACITY, config.wallpaperOpacity.coerceIn(0f, 1f))
            .apply()
    }

    // --- Daily Quotas ---

    private fun ensureQuotaDayFresh(todayKey: String) {
        val storedDay = prefs.getString(KEY_QUOTA_DAY, null)
        if (storedDay != todayKey) {
            prefs.edit()
                .putString(KEY_QUOTA_DAY, todayKey)
                .putInt(KEY_DAILY_FEED_COUNT, 0)
                .putInt(KEY_DAILY_ILLUSTRATION_COUNT, 0)
                .apply()
        }
    }

    fun getDailyFeedGenerationsUsed(dayKey: String = LearnEditionSlot.formatDayKey(nowProvider())): Int {
        ensureQuotaDayFresh(dayKey)
        return prefs.getInt(KEY_DAILY_FEED_COUNT, 0)
    }

    fun canGenerateFeedToday(dayKey: String = LearnEditionSlot.formatDayKey(nowProvider())): Boolean =
        getDailyFeedGenerationsUsed(dayKey) < MAX_DAILY_FEED_GENERATIONS

    fun incrementDailyFeedGenerations(dayKey: String = LearnEditionSlot.formatDayKey(nowProvider())) {
        ensureQuotaDayFresh(dayKey)
        val current = prefs.getInt(KEY_DAILY_FEED_COUNT, 0)
        prefs.edit().putInt(KEY_DAILY_FEED_COUNT, current + 1).apply()
    }

    fun getDailyAiIllustrationsUsed(dayKey: String = LearnEditionSlot.formatDayKey(nowProvider())): Int {
        ensureQuotaDayFresh(dayKey)
        return prefs.getInt(KEY_DAILY_ILLUSTRATION_COUNT, 0)
    }

    fun canGenerateAiIllustrationToday(dayKey: String = LearnEditionSlot.formatDayKey(nowProvider())): Boolean =
        getDailyAiIllustrationsUsed(dayKey) < MAX_DAILY_AI_ILLUSTRATIONS

    fun incrementDailyAiIllustrations(dayKey: String = LearnEditionSlot.formatDayKey(nowProvider())) {
        ensureQuotaDayFresh(dayKey)
        val current = prefs.getInt(KEY_DAILY_ILLUSTRATION_COUNT, 0)
        prefs.edit().putInt(KEY_DAILY_ILLUSTRATION_COUNT, current + 1).apply()
    }

    // --- Anti-repetition: Topics (last 14), Blueprints (last 4 per pair/level), Generated Slots ---

    private fun topicsKey(pairKey: String): String = "recent_topics_$pairKey"
    private fun blueprintsKey(pairKey: String, level: LearnLevel): String = "recent_blueprints_${pairKey}_${level.code}"
    private fun slotsKey(pairKey: String): String = "generated_slots_$pairKey"

    fun getRecentTopicIds(pairKey: String): List<String> = readStringList(topicsKey(pairKey))

    fun recordTopicUsed(pairKey: String, topicId: String) {
        val updated = (readStringList(topicsKey(pairKey)).filterNot { it == topicId } + topicId)
            .takeLast(MAX_RECENT_TOPICS)
        writeStringList(topicsKey(pairKey), updated)
    }

    fun getRecentBlueprintIds(pairKey: String, level: LearnLevel): List<String> =
        readStringList(blueprintsKey(pairKey, level))

    fun recordBlueprintUsed(pairKey: String, level: LearnLevel, blueprintId: String) {
        val updated = (readStringList(blueprintsKey(pairKey, level)).filterNot { it == blueprintId } + blueprintId)
            .takeLast(MAX_RECENT_BLUEPRINTS)
        writeStringList(blueprintsKey(pairKey, level), updated)
    }

    fun isSlotGenerated(pairKey: String, slotKey: String): Boolean =
        slotKey in readStringList(slotsKey(pairKey))

    fun markSlotGenerated(pairKey: String, slotKey: String) {
        val updated = (readStringList(slotsKey(pairKey)).filterNot { it == slotKey } + slotKey)
            .takeLast(MAX_TRACKED_SLOTS)
        writeStringList(slotsKey(pairKey), updated)
    }

    fun clearGeneratedSlotsForPair(pairKey: String) {
        prefs.edit().remove(slotsKey(pairKey)).apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    private fun readStringList(key: String): List<String> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                arr.optString(idx).trim().ifBlank { null }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun writeStringList(key: String, values: List<String>) {
        val arr = JSONArray()
        values.forEach { arr.put(it) }
        prefs.edit().putString(key, arr.toString()).apply()
    }
}
