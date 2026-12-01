package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.BuildConfig

class ApiKeyManager(context: Context) {

    companion object {
        private const val PREFS_NAME = "vozviva_prefs"
        private const val KEY_GEMINI_API_KEY = "custom_gemini_api_key"
        private const val PLACEHOLDER_KEY = "MY_GEMINI_API_KEY"
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun sanitizeKey(raw: String?): String =
        raw?.filter { !it.isISOControl() }?.trim().orEmpty()

    fun getApiKey(): String {
        val customKey = sanitizeKey(prefs.getString(KEY_GEMINI_API_KEY, ""))
        if (customKey.isNotBlank()) {
            return customKey
        }
        val buildKey = sanitizeKey(BuildConfig.GEMINI_API_KEY)
        if (buildKey.isNotBlank() && buildKey != PLACEHOLDER_KEY) {
            return buildKey
        }
        return ""
    }

    fun hasValidApiKey(): Boolean {
        return getApiKey().isNotBlank()
    }

    fun saveCustomApiKey(key: String) {
        val cleaned = sanitizeKey(key)
        if (cleaned.isNotEmpty()) {
            prefs.edit().putString(KEY_GEMINI_API_KEY, cleaned).apply()
        }
    }

    fun clearCustomApiKey() {
        prefs.edit().remove(KEY_GEMINI_API_KEY).apply()
    }

    fun isConfiguredViaBuildConfig(): Boolean {
        val buildKey = sanitizeKey(BuildConfig.GEMINI_API_KEY)
        return buildKey.isNotBlank() && buildKey != PLACEHOLDER_KEY
    }

    fun getMaskedKey(): String {
        val key = getApiKey()
        if (key.length <= 8) return if (key.isNotEmpty()) "••••••••" else ""
        return "${key.take(4)}••••••••${key.takeLast(4)}"
    }
}
