package com.example.data.model

import com.example.data.input.DictationStatus
import com.example.data.input.SmartInputReviewUiState
import java.text.Normalizer

enum class TranslationStatus {
    IDLE,
    CONNECTING,
    LISTENING,
    TRANSLATING,
    SPEAKING,
    ERROR
}

enum class TranslationMode {
    CONTINUOUS,
    WALKIE_TALKIE,
    TEXT
}

enum class VoiceEngine {
    NATIVE_MLKIT,
    GEMINI_LIVE
}

enum class LanguagePickerTarget {
    VOICE_SOURCE,
    VOICE_TARGET,
    TEXT_SOURCE,
    TEXT_TARGET,
    DICTIONARY_SOURCE,
    DICTIONARY_TARGET
}

enum class PackageDownloadState {
    NOT_DOWNLOADED,
    DOWNLOADING,
    DOWNLOADED
}

data class SupportedLanguage(
    val code: String,
    val displayName: String,
    val nativeName: String,
    val flagEmoji: String,
    val countryName: String? = null,
    val baseCode: String = code.substringBefore('-').lowercase(),
    val isPopular: Boolean = false
) {
    fun matchesQuery(query: String): Boolean {
        if (query.isBlank()) return true
        val cleanQuery = query.trim().unaccent().lowercase()
        return code.lowercase().contains(cleanQuery) ||
                baseCode.lowercase().contains(cleanQuery) ||
                displayName.unaccent().lowercase().contains(cleanQuery) ||
                nativeName.unaccent().lowercase().contains(cleanQuery) ||
                (countryName != null && countryName.unaccent().lowercase().contains(cleanQuery))
    }
}

private fun String.unaccent(): String {
    val temp = Normalizer.normalize(this, Normalizer.Form.NFD)
    return Regex("\\p{InCombiningDiacriticalMarks}+").replace(temp, "")
}

object AvailableLanguages {
    val list: List<SupportedLanguage> = listOf(
        // Português e variações
        SupportedLanguage("pt-BR", "Português", "Português (Brasil)", "🇧🇷", countryName = "Brasil", isPopular = true),
        SupportedLanguage("pt-PT", "Português", "Português (Portugal)", "🇵🇹", countryName = "Portugal", isPopular = true),
        SupportedLanguage("pt-MZ", "Português", "Português (Moçambique)", "🇲🇿", countryName = "Moçambique"),
        SupportedLanguage("pt-AO", "Português", "Português (Angola)", "🇦🇴", countryName = "Angola"),

        // Inglês e variações
        SupportedLanguage("en-US", "Inglês", "English (US)", "🇺🇸", countryName = "Estados Unidos", isPopular = true),
        SupportedLanguage("en-GB", "Inglês", "English (UK)", "🇬🇧", countryName = "Reino Unido", isPopular = true),
        SupportedLanguage("en-AU", "Inglês", "English (Australia)", "🇦🇺", countryName = "Austrália", isPopular = true),
        SupportedLanguage("en-CA", "Inglês", "English (Canada)", "🇨🇦", countryName = "Canadá"),
        SupportedLanguage("en-IN", "Inglês", "English (India)", "🇮🇳", countryName = "Índia"),
        SupportedLanguage("en-IE", "Inglês", "English (Ireland)", "🇮🇪", countryName = "Irlanda"),
        SupportedLanguage("en-ZA", "Inglês", "English (South Africa)", "🇿🇦", countryName = "África do Sul"),
        SupportedLanguage("en-NZ", "Inglês", "English (New Zealand)", "🇳🇿", countryName = "Nova Zelândia"),

        // Espanhol e variações
        SupportedLanguage("es-ES", "Espanhol", "Español (España)", "🇪🇸", countryName = "Espanha", isPopular = true),
        SupportedLanguage("es-AR", "Espanhol", "Español (Argentina)", "🇦🇷", countryName = "Argentina", isPopular = true),
        SupportedLanguage("es-MX", "Espanhol", "Español (México)", "🇲🇽", countryName = "México", isPopular = true),
        SupportedLanguage("es-CO", "Espanhol", "Español (Colombia)", "🇨🇴", countryName = "Colômbia"),
        SupportedLanguage("es-CL", "Espanhol", "Español (Chile)", "🇨🇱", countryName = "Chile"),
        SupportedLanguage("es-CU", "Espanhol", "Español (Cuba)", "🇨🇺", countryName = "Cuba"),
        SupportedLanguage("es-PE", "Espanhol", "Español (Perú)", "🇵🇪", countryName = "Peru"),
        SupportedLanguage("es-UY", "Espanhol", "Español (Uruguay)", "🇺🇾", countryName = "Uruguai"),
        SupportedLanguage("es-VE", "Espanhol", "Español (Venezuela)", "🇻🇪", countryName = "Venezuela"),

        // Francês e variações
        SupportedLanguage("fr-FR", "Francês", "Français (France)", "🇫🇷", countryName = "França", isPopular = true),
        SupportedLanguage("fr-CA", "Francês", "Français (Canada)", "🇨🇦", countryName = "Canadá"),
        SupportedLanguage("fr-BE", "Francês", "Français (Belgique)", "🇧🇪", countryName = "Bélgica"),
        SupportedLanguage("fr-CH", "Francês", "Français (Suisse)", "🇨🇭", countryName = "Suíça"),

        // Alemão e variações
        SupportedLanguage("de-DE", "Alemão", "Deutsch (Deutschland)", "🇩🇪", countryName = "Alemanha", isPopular = true),
        SupportedLanguage("de-AT", "Alemão", "Deutsch (Österreich)", "🇦🇹", countryName = "Áustria"),
        SupportedLanguage("de-CH", "Alemão", "Deutsch (Schweiz)", "🇨🇭", countryName = "Suíça"),

        // Italiano e variações
        SupportedLanguage("it-IT", "Italiano", "Italiano (Italia)", "🇮🇹", countryName = "Itália", isPopular = true),
        SupportedLanguage("it-CH", "Italiano", "Italiano (Svizzera)", "🇨🇭", countryName = "Suíça"),

        // Chinês e variações
        SupportedLanguage("zh-CN", "Chinês", "中文 (简体 - China)", "🇨🇳", countryName = "China", isPopular = true),
        SupportedLanguage("zh-TW", "Chinês", "中文 (繁體 - Taiwan)", "🇹🇼", countryName = "Taiwan"),
        SupportedLanguage("zh-HK", "Chinês", "中文 (繁體 - Hong Kong)", "🇭🇰", countryName = "Hong Kong"),

        // Árabe e variações
        SupportedLanguage("ar-SA", "Árabe", "العربية (السعودية)", "🇸🇦", countryName = "Arábia Saudita", isPopular = true),
        SupportedLanguage("ar-EG", "Árabe", "العربية (مصر)", "🇪🇬", countryName = "Egito"),
        SupportedLanguage("ar-AE", "Árabe", "العربية (الإمارات)", "🇦🇪", countryName = "Emirados Árabes"),

        // Demais idiomas populares
        SupportedLanguage("ja", "Japonês", "日本語", "🇯🇵", countryName = "Japão", isPopular = true),
        SupportedLanguage("ru", "Russo", "Русский", "🇷🇺", countryName = "Rússia", isPopular = true),
        SupportedLanguage("ko", "Coreano", "한국어", "🇰🇷", countryName = "Coreia do Sul", isPopular = true),
        SupportedLanguage("hi", "Hindi", "हिन्दी", "🇮🇳", countryName = "Índia", isPopular = true),

        // Catálogo global completo A-Z
        SupportedLanguage("af", "Africâner", "Afrikaans", "🇿🇦", countryName = "África do Sul"),
        SupportedLanguage("sq", "Albanês", "Shqip", "🇦🇱", countryName = "Albânia"),
        SupportedLanguage("be", "Bielorruso", "Беларуская", "🇧🇾", countryName = "Bielorrússia"),
        SupportedLanguage("bg", "Búlgaro", "Български", "🇧🇬", countryName = "Bulgária"),
        SupportedLanguage("bn", "Bengali", "বাংলা", "🇧🇩", countryName = "Bangladesh"),
        SupportedLanguage("ca", "Catalão", "Català", "🇪🇸", countryName = "Espanha"),
        SupportedLanguage("hr", "Croata", "Hrvatski", "🇭🇷", countryName = "Croácia"),
        SupportedLanguage("cs", "Tcheco", "Čeština", "🇨🇿", countryName = "República Tcheca"),
        SupportedLanguage("da", "Dinamarquês", "Dansk", "🇩🇰", countryName = "Dinamarca"),
        SupportedLanguage("nl", "Holandês", "Nederlands", "🇳🇱", countryName = "Países Baixos"),
        SupportedLanguage("eo", "Esperanto", "Esperanto", "🌐"),
        SupportedLanguage("et", "Estoniano", "Eesti", "🇪🇪", countryName = "Estônia"),
        SupportedLanguage("fi", "Finlandês", "Suomi", "🇫🇮", countryName = "Finlândia"),
        SupportedLanguage("gl", "Galego", "Galego", "🇪🇸", countryName = "Espanha"),
        SupportedLanguage("ka", "Georgiano", "ქართული", "🇬🇪", countryName = "Geórgia"),
        SupportedLanguage("el", "Grego", "Ελληνικά", "🇬🇷", countryName = "Grécia"),
        SupportedLanguage("gu", "Guzerate", "ગુજરાતી", "🇮🇳", countryName = "Índia"),
        SupportedLanguage("ht", "Crioulo Haitiano", "Kreyòl Ayisyen", "🇭🇹", countryName = "Haiti"),
        SupportedLanguage("he", "Hebraico", "עברית", "🇮🇱", countryName = "Israel"),
        SupportedLanguage("hu", "Húngaro", "Magyar", "🇭🇺", countryName = "Hungria"),
        SupportedLanguage("is", "Islandês", "Íslenska", "🇮🇸", countryName = "Islândia"),
        SupportedLanguage("id", "Indonésio", "Bahasa Indonesia", "🇮🇩", countryName = "Indonésia"),
        SupportedLanguage("ga", "Irlandês", "Gaeilge", "🇮🇪", countryName = "Irlanda"),
        SupportedLanguage("kn", "Canarim", "ಕನ್ನಡ", "🇮🇳", countryName = "Índia"),
        SupportedLanguage("lv", "Letão", "Latviešu", "🇱🇻", countryName = "Letônia"),
        SupportedLanguage("lt", "Lituano", "Lietuvių", "🇱🇹", countryName = "Lituânia"),
        SupportedLanguage("mk", "Macedônio", "Македонски", "🇲🇰", countryName = "Macedônia do Norte"),
        SupportedLanguage("ms", "Malaio", "Bahasa Melayu", "🇲🇾", countryName = "Malásia"),
        SupportedLanguage("mt", "Maltês", "Malti", "🇲🇹", countryName = "Malta"),
        SupportedLanguage("mr", "Marata", "मराठी", "🇮🇳", countryName = "Índia"),
        SupportedLanguage("no", "Norueguês", "Norsk", "🇳🇴", countryName = "Noruega"),
        SupportedLanguage("fa", "Persa", "فارسی", "🇮🇷", countryName = "Irã"),
        SupportedLanguage("pl", "Polonês", "Polski", "🇵🇱", countryName = "Polônia"),
        SupportedLanguage("ro", "Romeno", "Română", "🇷🇴", countryName = "Romênia"),
        SupportedLanguage("sk", "Eslovaco", "Slovenčina", "🇸🇰", countryName = "Eslováquia"),
        SupportedLanguage("sl", "Esloveno", "Slovenščina", "🇸🇮", countryName = "Eslovênia"),
        SupportedLanguage("sw", "Suaíli", "Kiswahili", "🇰🇪", countryName = "Quênia"),
        SupportedLanguage("sv", "Sueco", "Svenska", "🇸🇪", countryName = "Suécia"),
        SupportedLanguage("tl", "Tagalo", "Tagalog", "🇵🇭", countryName = "Filipinas"),
        SupportedLanguage("ta", "Tâmil", "தமிழ்", "🇮🇳", countryName = "Índia"),
        SupportedLanguage("te", "Télugo", "తెలుగు", "🇮🇳", countryName = "Índia"),
        SupportedLanguage("th", "Tailandês", "ไทย", "🇹🇭", countryName = "Tailândia"),
        SupportedLanguage("tr", "Turco", "Türkçe", "🇹🇷", countryName = "Turquia"),
        SupportedLanguage("uk", "Ucraniano", "Українська", "🇺🇦", countryName = "Ucrânia"),
        SupportedLanguage("ur", "Urdu", "اردو", "🇵🇰", countryName = "Paquistão"),
        SupportedLanguage("vi", "Vietnamita", "Tiếng Việt", "🇻🇳", countryName = "Vietnã"),
        SupportedLanguage("cy", "Galês", "Cymraeg", "🏴󠁧󠁢󠁷󠁬󠁳󠁿", countryName = "País de Gales")
    )

    const val AUTO_DETECT_LANGUAGE_CODE = "auto"

    val AutoDetectLanguage = SupportedLanguage(
        code = AUTO_DETECT_LANGUAGE_CODE,
        displayName = "Detectar idioma",
        nativeName = "Detecção automática",
        flagEmoji = "🌐",
        baseCode = "AUTO"
    )

    val popularList: List<SupportedLanguage> = list.filter { it.isPopular }

    val alphabeticalList: List<SupportedLanguage> = list.sortedBy { it.displayName }

    fun find(code: String): SupportedLanguage {
        if (code.equals(AUTO_DETECT_LANGUAGE_CODE, ignoreCase = true)) {
            return AutoDetectLanguage
        }
        return list.find { it.code.equals(code, ignoreCase = true) }
            ?: list.find { it.baseCode.equals(code.substringBefore('-'), ignoreCase = true) }
            ?: SupportedLanguage(code, code.uppercase(), code.uppercase(), "🌐")
    }
}

enum class ChatInputOrigin {
    TYPED,
    PASTED,
    VOICE_DICTATION,
    IMAGE_OCR
}

data class TextTranslationState(
    val sourceText: String = "",
    val lastOriginalText: String = "",
    val translatedText: String = "",
    val sourceLanguage: String = AvailableLanguages.AUTO_DETECT_LANGUAGE_CODE,
    val targetLanguage: String = "en-US",
    val detectedSourceLanguage: String? = null,
    val isDownloadingModel: Boolean = false,
    val isModelReady: Boolean = false,
    val isTranslating: Boolean = false,
    val isNaturalizing: Boolean = false,
    val isProcessingImage: Boolean = false,
    val imageProcessingStatus: String? = null,
    val manualNaturalizeEventId: Long = 0L,
    val isManualNaturalizeConfirmed: Boolean = false,
    val isDictating: Boolean = false,
    val dictationStatus: DictationStatus = DictationStatus.IDLE,
    val reviewState: SmartInputReviewUiState = SmartInputReviewUiState(),
    val isAwaitingLongTextConfirmation: Boolean = false,
    val lastInputOrigin: ChatInputOrigin = ChatInputOrigin.TYPED,
    val errorMessage: String? = null,
    val latencyMs: Long? = null
)

data class TranslationItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val databaseId: Long = 0L,
    val originalText: String,
    val translatedText: String,
    val pronunciation: String? = null,
    val sourceLanguage: String = "auto",
    val targetLanguage: String = "en",
    val detectedLanguage: String = "Detectado",
    val timestamp: Long = System.currentTimeMillis(),
    val isSaved: Boolean = false
)
