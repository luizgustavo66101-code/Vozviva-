package com.example.data.dictionary

import java.text.Normalizer

enum class PhraseCategory(
    val label: String,
    val emoji: String
) {
    GREETINGS("Saudações", "👋"),
    COMMUNICATION("Conversa", "💬"),
    RESTAURANT("Restaurante", "🍽️"),
    TRANSPORT("Transporte", "🚕"),
    HOTEL("Hotel", "🏨"),
    SHOPPING("Compras", "🛍️"),
    HEALTH("Saúde", "🏥"),
    DAILY("Dia a Dia", "🗓️")
}

sealed interface DictionaryCategoryFilter {
    data object All : DictionaryCategoryFilter
    data object Top20 : DictionaryCategoryFilter
    data object UserAdded : DictionaryCategoryFilter
    data class ByCategory(val category: PhraseCategory) : DictionaryCategoryFilter
}

data class PhrasebookEntry(
    val id: String,
    val rank: Int,
    val category: PhraseCategory,
    val translations: Map<String, String>
) {
    val isTop20: Boolean get() = rank in 1..20
}

data class DictionaryPhraseItem(
    val id: String,
    val rank: Int,
    val category: PhraseCategory,
    val sourceLanguage: String,
    val targetLanguage: String,
    val originalText: String,
    val translatedText: String,
    val pronunciation: String,
    val isSaved: Boolean = false,
    val isTranslatingOffline: Boolean = false,
    val isUserAdded: Boolean = false,
    val customDatabaseId: Long = 0L
) {
    val isTop20: Boolean get() = !isUserAdded && rank in 1..20

    fun matchesQuery(normalizedQuery: String): Boolean {
        if (normalizedQuery.isBlank()) return true
        return originalText.normalizeForSearch().contains(normalizedQuery) ||
            translatedText.normalizeForSearch().contains(normalizedQuery) ||
            pronunciation.normalizeForSearch().contains(normalizedQuery) ||
            (!isUserAdded && category.label.normalizeForSearch().contains(normalizedQuery)) ||
            (isUserAdded && "adicionada".contains(normalizedQuery))
    }
}

private val combiningMarksRegex = Regex("\\p{InCombiningDiacriticalMarks}+")

fun dictionaryPairSignature(original: String, translated: String): String =
    "${original.trim().lowercase()}||${translated.trim().lowercase()}"

fun String.normalizeForSearch(): String {
    if (isBlank()) return ""
    val decomposed = Normalizer.normalize(this, Normalizer.Form.NFD)
    return combiningMarksRegex.replace(decomposed, "")
        .lowercase()
        .trim()
}
