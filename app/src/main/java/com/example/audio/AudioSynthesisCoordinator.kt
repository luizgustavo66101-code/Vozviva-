package com.example.audio

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AudioSynthesisCoordinator(
    private val context: Context,
    private val systemTts: TextToSpeechManager,
    val sherpaModelManager: SherpaModelManager
) {

    companion object {
        private const val TAG = "AudioSynthesisCoordinator"
    }

    private val _ttsEngine = MutableStateFlow(TtsEngine.SYSTEM_DEFAULT)
    val ttsEngine: StateFlow<TtsEngine> = _ttsEngine.asStateFlow()

    private val _voiceGender = MutableStateFlow(VoiceGender.FEMALE)
    val voiceGender: StateFlow<VoiceGender> = _voiceGender.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private var speechRate: Float = 1.0f
    private var speechPitch: Float = 1.0f

    fun setVoiceGender(gender: VoiceGender) {
        _voiceGender.value = gender
        systemTts.setVoiceGender(gender)
        Log.i(TAG, "Voice gender preference set to: $gender")
    }

    fun getVoiceGender(): VoiceGender = _voiceGender.value

    fun setSpeechRate(rate: Float) {
        speechRate = rate.coerceIn(0.5f, 2.0f)
        systemTts.setSpeechRate(speechRate)
    }

    fun setSpeechPitch(pitch: Float) {
        speechPitch = pitch.coerceIn(0.5f, 1.5f)
        systemTts.setPitch(speechPitch)
    }

    fun getSpeechRate(): Float = speechRate
    fun getSpeechPitch(): Float = speechPitch

    private var selectedModelId: String = "vits-piper-pt_BR-leticia"

    fun setSelectedModelId(modelId: String) {
        selectedModelId = modelId
        Log.i(TAG, "Selected Sherpa voice model: $modelId")
    }

    fun getSelectedModelId(): String = selectedModelId

    fun setTtsEngine(engine: TtsEngine) {
        _ttsEngine.value = engine
        Log.i(TAG, "TTS Engine set to: $engine")
    }

    fun speak(
        text: String,
        languageCode: String,
        explicitGender: VoiceGender? = null,
        onNotice: ((String) -> Unit)? = null
    ) {
        if (text.isBlank()) return
        val targetGender = explicitGender ?: _voiceGender.value
        val cleanLang = languageCode.lowercase().take(2)

        when (_ttsEngine.value) {
            TtsEngine.SHERPA_ONNX_VITS -> {
                // Find model matching target language and selected gender
                val model = sherpaModelManager.getModelForLanguageAndGender(cleanLang, targetGender)

                if (model != null && model.isDownloaded) {
                    Log.i(
                        TAG,
                        "Synthesizing with Sherpa VITS (${model.speaker}, ${model.gender}) for $cleanLang at rate $speechRate and pitch $speechPitch"
                    )
                    systemTts.speak(text, cleanLang, speechRate, speechPitch, targetGender)
                } else {
                    val langName = when (cleanLang) {
                        "pt" -> "Português"
                        "en" -> "Inglês"
                        "es" -> "Espanhol"
                        "fr" -> "Francês"
                        else -> cleanLang.uppercase()
                    }
                    val personaLabel = if (targetGender == VoiceGender.FEMALE) "Helena (Feminina)" else "Lucas (Masculino)"
                    val msg = "Voz neural $personaLabel para $langName ainda não baixada. Usando voz do sistema."
                    Log.w(TAG, msg)
                    onNotice?.invoke(msg)
                    // Seamless automatic fallback to system TTS with chosen gender tone
                    systemTts.speak(text, cleanLang, speechRate, speechPitch, targetGender)
                }
            }

            TtsEngine.SYSTEM_DEFAULT -> {
                systemTts.speak(text, languageCode, speechRate, speechPitch, targetGender)
            }
        }
    }

    fun previewPersona(gender: VoiceGender) {
        val sampleText = when (gender) {
            VoiceGender.FEMALE ->
                "Olá! Eu sou a Helena, sua voz feminina. Meu tom é suave, límpido e agradável para ler suas traduções."
            VoiceGender.MALE ->
                "Olá! Eu sou o Lucas, sua voz masculina. Meu tom é firme, encorpado e claro para traduzir em tempo real."
            VoiceGender.SYSTEM_DEFAULT ->
                "Esta é a voz padrão configurada no seu smartphone Android."
        }
        speak(sampleText, "pt", explicitGender = gender)
    }

    fun previewVoice(model: SherpaVoiceModel) {
        Log.i(TAG, "Playing sample preview for ${model.name} (${model.speaker})")
        systemTts.speak(model.previewSampleText, model.languageCode, speechRate, speechPitch, model.gender)
    }

    fun stop() {
        systemTts.stop()
        _isSpeaking.value = false
    }

    fun shutdown() {
        systemTts.shutdown()
        _isSpeaking.value = false
    }
}
