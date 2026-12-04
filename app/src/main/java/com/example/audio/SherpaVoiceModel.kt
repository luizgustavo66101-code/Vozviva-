package com.example.audio

enum class TtsEngine {
    NATURAL_NEURAL,
    SYSTEM_DEFAULT,
    @Deprecated("Substituído pela síntese neural de estúdio (NATURAL_NEURAL) com fallback nativo.")
    SHERPA_ONNX_VITS
}

enum class VoiceGender {
    FEMALE,
    MALE,
    SYSTEM_DEFAULT
}

data class VoicePersona(
    val id: String,
    val gender: VoiceGender,
    val name: String,
    val subtitle: String,
    val description: String,
    val previewText: String,
    val emoji: String
)

data class SherpaVoiceModel(
    val id: String,
    val name: String,
    val speaker: String,
    val gender: VoiceGender = VoiceGender.FEMALE,
    val languageCode: String,
    val flagEmoji: String,
    val sampleRate: Int = 22050,
    val sizeMb: Float,
    val previewSampleText: String,
    val isDownloaded: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f
)
