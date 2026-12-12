package com.example.data.local

import com.example.data.cloud.UserPreferencesDoc
import com.example.data.model.TranslationItem
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class ExportableConversation(
    val conversation: ChatbotConversationEntity,
    val messages: List<ChatbotMessageEntity>
)

/**
 * Builds a clean, portable JSON snapshot of the user's personal data stored in VozViva
 * (LGPD Art. 18, V), intentionally excluding API keys, OAuth tokens, and internal identifiers.
 */
object UserDataExportBuilder {

    fun buildExportJson(
        preferences: UserPreferencesDoc,
        translations: List<TranslationItem>,
        dictionaryPhrases: List<CustomDictionaryEntity>,
        conversations: List<ExportableConversation>,
        exportedAtMs: Long = System.currentTimeMillis()
    ): String {
        val isoFormatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

        val root = JSONObject().apply {
            put("app", "VozViva")
            put("exportedAt", isoFormatter.format(Date(exportedAtMs)))
            put(
                "lgpdNote",
                "Exportação portátil dos dados locais do titular no VozViva (LGPD Art. 18, V). Segredos e credenciais de autenticação não são incluídos."
            )
            put(
                "preferences",
                JSONObject().apply {
                    preferences.voiceSource?.let { put("voiceSource", it) }
                    preferences.voiceTarget?.let { put("voiceTarget", it) }
                    preferences.textSource?.let { put("textSource", it) }
                    preferences.textTarget?.let { put("textTarget", it) }
                    put("voiceGender", preferences.voiceGender)
                    put("speechRate", preferences.speechRate)
                    put("speechPitch", preferences.speechPitch)
                    put("autoSpeakVoiceTranslation", preferences.autoSpeakVoiceTranslation)
                    put("naturalizeTranslationEnabled", preferences.naturalizeTranslationEnabled)
                    put("confirmLongTextEnabled", preferences.confirmLongTextEnabled)
                    put("confirmLongTextLimit", preferences.confirmLongTextLimit)
                    put("historyGlassEnabled", preferences.historyGlassEnabled)
                }
            )
            put(
                "translations",
                JSONArray().apply {
                    translations.forEach { item ->
                        put(
                            JSONObject().apply {
                                put("originalText", item.originalText)
                                put("translatedText", item.translatedText)
                                item.pronunciation?.let { put("pronunciation", it) }
                                put("sourceLanguage", item.sourceLanguage)
                                put("targetLanguage", item.targetLanguage)
                                put("detectedLanguage", item.detectedLanguage)
                                put("isSaved", item.isSaved)
                                put("timestampMs", item.timestamp)
                            }
                        )
                    }
                }
            )
            put(
                "dictionaryPhrases",
                JSONArray().apply {
                    dictionaryPhrases.forEach { phrase ->
                        put(
                            JSONObject().apply {
                                put("originalText", phrase.originalText)
                                put("translatedText", phrase.translatedText)
                                put("pronunciation", phrase.pronunciation)
                                put("sourceLanguage", phrase.sourceLanguage)
                                put("targetLanguage", phrase.targetLanguage)
                                put("createdAtMs", phrase.createdAt)
                            }
                        )
                    }
                }
            )
            put(
                "chatbotConversations",
                JSONArray().apply {
                    conversations.forEach { entry ->
                        put(
                            JSONObject().apply {
                                put("title", entry.conversation.title)
                                put("isPinned", entry.conversation.isPinned)
                                put("createdAtMs", entry.conversation.createdAt)
                                put("updatedAtMs", entry.conversation.updatedAt)
                                put(
                                    "messages",
                                    JSONArray().apply {
                                        entry.messages.sortedBy { it.orderIndex }.forEach { msg ->
                                            put(
                                                JSONObject().apply {
                                                    put("role", msg.role)
                                                    put("text", msg.text)
                                                    put("orderIndex", msg.orderIndex)
                                                    put("createdAtMs", msg.createdAt)
                                                }
                                            )
                                        }
                                    }
                                )
                            }
                        )
                    }
                }
            )
        }
        return root.toString(2)
    }
}
