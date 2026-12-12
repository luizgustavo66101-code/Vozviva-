package com.example.data.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.security.MessageDigest
import java.util.UUID

data class AccountSyncUiState(
    val isSignedIn: Boolean = false,
    val userId: String? = null,
    val displayName: String? = null,
    val email: String? = null,
    val isAuthBusy: Boolean = false,
    val isSyncing: Boolean = false,
    val authErrorMessage: String? = null,
    val syncErrorMessage: String? = null,
    val lastSyncedAtMs: Long? = null,
    val accountActionNotice: String? = null
)

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String? = null,
    val email: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedTranslationDoc(
    @DocumentId val id: String = "",
    val originalText: String = "",
    val translatedText: String = "",
    val pronunciation: String? = null,
    val sourceLanguage: String = "auto",
    val targetLanguage: String = "en",
    val detectedLanguage: String = "Detectado",
    val clientCreatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DictionaryPhraseDoc(
    @DocumentId val id: String = "",
    val originalText: String = "",
    val translatedText: String = "",
    val pronunciation: String = "",
    val sourceLanguage: String = "pt-BR",
    val targetLanguage: String = "en-US",
    val clientCreatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatbotConversationDoc(
    @DocumentId val id: String = "",
    val title: String = "",
    val pinned: Boolean = false,
    val clientCreatedAtMs: Long = 0L,
    val clientUpdatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatbotMessageDoc(
    @DocumentId val id: String = "",
    val role: String = "USER",
    val text: String = "",
    val orderIndex: Long = 0L,
    val clientCreatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserPreferencesDoc(
    @DocumentId val id: String = "",
    val voiceSource: String? = null,
    val voiceTarget: String? = null,
    val voiceAnchor: String? = null,
    val voiceLastPartner: String? = null,
    val textSource: String? = null,
    val textTarget: String? = null,
    val textAnchor: String? = null,
    val textLastPartner: String? = null,
    val voiceGender: String = "FEMALE",
    val speechRate: Double = 1.0,
    val speechPitch: Double = 1.0,
    val autoSpeakVoiceTranslation: Boolean = false,
    val naturalizeTranslationEnabled: Boolean = true,
    val confirmLongTextEnabled: Boolean = false,
    val confirmLongTextLimit: Long = 300L,
    val historyGlassEnabled: Boolean = false,
    val clientUpdatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object SyncIdUtils {
    private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")

    fun savedTranslationDocId(
        sourceLanguage: String,
        targetLanguage: String,
        originalText: String,
        translatedText: String
    ): String {
        val canonical = buildString {
            append(sourceLanguage.trim().lowercase())
            append('|')
            append(targetLanguage.trim().lowercase())
            append('|')
            append(originalText.trim())
            append('|')
            append(translatedText.trim())
        }
        return "tr_${sha256Prefix(canonical, 24)}"
    }

    fun dictionaryPhraseDocId(
        originalText: String,
        translatedText: String
    ): String {
        val canonical = "${originalText.trim().lowercase()}|${translatedText.trim().lowercase()}"
        return "dict_${sha256Prefix(canonical, 24)}"
    }

    fun newConversationSyncId(): String =
        "conv_${UUID.randomUUID().toString().replace("-", "").take(24)}"

    fun sanitizeDocumentId(raw: String, prefix: String = "id"): String {
        val trimmed = raw.trim()
        return if (trimmed.isNotEmpty() && trimmed.length <= 128 && VALID_ID_REGEX.matches(trimmed)) {
            trimmed
        } else {
            "${prefix}_${sha256Prefix(raw, 24)}"
        }
    }

    private fun sha256Prefix(input: String, length: Int): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(length)
    }
}
