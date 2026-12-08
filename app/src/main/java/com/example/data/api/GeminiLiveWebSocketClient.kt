package com.example.data.api

import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.data.mlkit.BilateralLanguageResolver
import com.example.data.model.AvailableLanguages
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.sin

interface GeminiLiveListener {
    fun onConnected()
    fun onSetupCompleted()
    fun onDisconnected(reason: String)
    fun onAudioChunkReceived(pcmBytes: ByteArray)
    fun onTextReceived(text: String)
    fun onInputTranscriptionReceived(text: String) {}
    fun onTurnCompleted()
    fun onInterrupted()
    fun onError(errorMessage: String)
    fun onSpeechSimulated(original: String, translation: String) {}
}

class GeminiLiveWebSocketClient {

    companion object {
        private const val TAG = "GeminiLiveClient"
        private const val WS_URL =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContent"
        private const val MODEL_NAME = "models/gemini-2.0-flash-exp"
        private const val MAX_OUTBOUND_QUEUE_BYTES = 128L * 1024L
    }

    @Volatile
    var configuredForeignLanguageCode: String = BilateralLanguageResolver.DEFAULT_FOREIGN_LANGUAGE
        private set

    @Volatile
    var configuredPortugueseLanguageCode: String = BilateralLanguageResolver.DEFAULT_PORTUGUESE_LANGUAGE
        private set

    fun buildBilateralSystemInstruction(
        foreignLanguageCode: String = configuredForeignLanguageCode,
        portugueseLanguageCode: String = configuredPortugueseLanguageCode
    ): String {
        val anchorCode = portugueseLanguageCode.takeIf { BilateralLanguageResolver.isSupported(it) }
            ?: BilateralLanguageResolver.DEFAULT_PORTUGUESE_LANGUAGE
        val partnerFallback = BilateralLanguageResolver.defaultPartnerForAnchor(anchorCode)
        val partnerCode = foreignLanguageCode.takeIf {
            BilateralLanguageResolver.isSupported(it) &&
                !BilateralLanguageResolver.isSameBaseLanguage(it, anchorCode)
        } ?: partnerFallback

        val foreignInfo = AvailableLanguages.find(partnerCode)
        val anchorInfo = AvailableLanguages.find(anchorCode)
        return "Você é um intérprete simultâneo bilateral profissional. " +
            "Sua única função é traduzir falas em tempo real em áudio com naturalidade e fidelidade:\n" +
            "1. Quando ouvir ${anchorInfo.displayName} (${anchorInfo.nativeName} / ${anchorInfo.code}), traduza imediatamente em áudio para ${foreignInfo.displayName} (${foreignInfo.nativeName} / ${foreignInfo.code}).\n" +
            "2. Quando ouvir ${foreignInfo.displayName} (${foreignInfo.code}) ou qualquer outro idioma diferente de ${anchorInfo.displayName}, traduza imediatamente em áudio para ${anchorInfo.nativeName} (${anchorInfo.code}).\n" +
            "Preserve o tom, a intenção e o contexto natural da conversa. Nunca responda ao falante, não explique, não comente e não adicione notas."
    }

    fun configureBilateralLanguages(
        foreignLanguageCode: String,
        portugueseLanguageCode: String = BilateralLanguageResolver.DEFAULT_PORTUGUESE_LANGUAGE,
        reconnectIfNeeded: Boolean = false
    ) {
        val nextAnchor = if (BilateralLanguageResolver.isSupported(portugueseLanguageCode)) {
            AvailableLanguages.find(portugueseLanguageCode).code
        } else {
            configuredPortugueseLanguageCode
        }
        val nextForeign = if (BilateralLanguageResolver.isSupported(foreignLanguageCode) &&
            !BilateralLanguageResolver.isSameBaseLanguage(foreignLanguageCode, nextAnchor)
        ) {
            AvailableLanguages.find(foreignLanguageCode).code
        } else if (!BilateralLanguageResolver.isSameBaseLanguage(configuredForeignLanguageCode, nextAnchor)) {
            configuredForeignLanguageCode
        } else {
            BilateralLanguageResolver.defaultPartnerForAnchor(nextAnchor)
        }

        val foreignBaseChanged = BilateralLanguageResolver.normalizeBaseCode(nextForeign) !=
            BilateralLanguageResolver.normalizeBaseCode(configuredForeignLanguageCode)
        val anchorChanged = !nextAnchor.equals(configuredPortugueseLanguageCode, ignoreCase = true)

        configuredForeignLanguageCode = nextForeign
        configuredPortugueseLanguageCode = nextAnchor

        if (reconnectIfNeeded && (foreignBaseChanged || anchorChanged) &&
            _isConnected.value && hasValidApiKey && webSocket != null
        ) {
            Log.d(TAG, "Reconnecting Gemini Live session to apply bilateral languages ($nextAnchor <-> $nextForeign)")
            disconnect()
            connect()
        }
    }

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // Keep-alive indefinitely
        .writeTimeout(25, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var demoTurnJob: Job? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _isSetupCompleted = MutableStateFlow(false)
    val isSetupCompleted: StateFlow<Boolean> = _isSetupCompleted.asStateFlow()

    var apiKeyProvider: (() -> String)? = null

    val currentApiKey: String
        get() = apiKeyProvider?.invoke()?.trim() ?: BuildConfig.GEMINI_API_KEY.trim()

    val hasValidApiKey: Boolean
        get() {
            val key = currentApiKey
            return key.isNotBlank() && key != "MY_GEMINI_API_KEY"
        }

    var listener: GeminiLiveListener? = null
    var onQueuePressure: ((queuedBytes: Long) -> Unit)? = null
    var onUploadBottleneck: ((queuedBytes: Long) -> Unit)? = null

    fun connect() {
        if (_isConnected.value && webSocket != null) return

        val key = currentApiKey
        val isValid = key.isNotBlank() && key != "MY_GEMINI_API_KEY"

        if (!isValid) {
            Log.w(TAG, "GEMINI_API_KEY is not configured. Running in Demo/Simulation mode.")
            _isConnected.value = true
            _isSetupCompleted.value = true
            scope.launch(Dispatchers.Main) {
                listener?.onConnected()
                listener?.onSetupCompleted()
            }
            return
        }

        disconnect()

        val sanitizedKey = sanitizeApiKey(key)
        val request = Request.Builder()
            .url(WS_URL)
            .addHeader("x-goog-api-key", sanitizedKey)
            .build()

        webSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "Gemini Live WebSocket opened successfully")
                _isConnected.value = true
                _isSetupCompleted.value = false
                sendSetupMessage()
                scope.launch(Dispatchers.Main) {
                    listener?.onConnected()
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleServerMessage(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                Log.d(TAG, "WebSocket closing: $code / $reason")
                webSocket.close(1000, null)
                _isConnected.value = false
                _isSetupCompleted.value = false
                scope.launch(Dispatchers.Main) {
                    listener?.onDisconnected(reason)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val safeMessage = sanitizeSensitiveText(t.message)
                Log.e(TAG, "WebSocket failure: $safeMessage")
                _isConnected.value = false
                _isSetupCompleted.value = false
                scope.launch(Dispatchers.Main) {
                    val localized = sanitizeSensitiveText(t.localizedMessage)
                    val errorDetail = when {
                        safeMessage.contains("400") -> "Erro 400: Parâmetros ou Chave inválida da API."
                        safeMessage.contains("403") -> "Erro 403: Chave sem permissão para a Live API."
                        safeMessage.contains("Unable to resolve host") -> "Sem conexão à internet."
                        else -> "Falha WebSocket: ${localized.ifBlank { "Erro de conexão" }}"
                    }
                    listener?.onError(errorDetail)
                }
            }
        })
    }

    internal fun sanitizeApiKey(rawKey: String): String =
        rawKey.filter { !it.isISOControl() }.trim()

    internal fun sanitizeSensitiveText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw.replace(Regex("([?&]key=)[^&\\s]+", RegexOption.IGNORE_CASE), "$1[REDACTED]")
    }

    internal fun buildSetupPayloadJson(): JSONObject {
        return JSONObject().apply {
            put("setup", JSONObject().apply {
                put("model", MODEL_NAME)
                put("generationConfig", JSONObject().apply {
                    put("responseModalities", JSONArray().apply {
                        put("AUDIO")
                    })
                    put("speechConfig", JSONObject().apply {
                        put("voiceConfig", JSONObject().apply {
                            put("prebuiltVoiceConfig", JSONObject().apply {
                                put("voiceName", "Aoede")
                            })
                        })
                    })
                })
                put("inputAudioTranscription", JSONObject())
                put("outputAudioTranscription", JSONObject())
                put("systemInstruction", JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply {
                            put("text", buildBilateralSystemInstruction())
                        })
                    })
                })
            })
        }
    }

    private fun sendSetupMessage() {
        try {
            val setupJson = buildSetupPayloadJson()
            webSocket?.send(setupJson.toString())
            Log.d(TAG, "Bilateral setup message sent to Gemini Live ($configuredPortugueseLanguageCode <-> $configuredForeignLanguageCode)")
        } catch (e: Exception) {
            Log.e(TAG, "Error building setup message: ${e.message}", e)
        }
    }

    fun sendAudioChunk(pcmBytes: ByteArray, sampleRateHz: Int = 16000) {
        if (!_isConnected.value || pcmBytes.isEmpty()) return

        // If in demo mode without valid key, speech simulation is handled in ViewModel
        if (!hasValidApiKey || webSocket == null) {
            return
        }

        // Wait until server has confirmed setupComplete
        if (!_isSetupCompleted.value) {
            Log.v(TAG, "Waiting for setupComplete before sending audio...")
            return
        }

        val activeSocket = webSocket ?: return
        val queuedBytes = activeSocket.queueSize()
        onQueuePressure?.invoke(queuedBytes)
        if (queuedBytes > MAX_OUTBOUND_QUEUE_BYTES) {
            Log.w(TAG, "WebSocket upload bottleneck detected (queueSize=${queuedBytes}B); dropping stale audio chunk")
            onUploadBottleneck?.invoke(queuedBytes)
            return
        }

        val normalizedRateHz = sampleRateHz.coerceIn(8000, 48000)
        try {
            val base64Data = Base64.encodeToString(pcmBytes, Base64.NO_WRAP)
            val mediaChunkJson = JSONObject().apply {
                put("realtimeInput", JSONObject().apply {
                    put("mediaChunks", JSONArray().apply {
                        put(JSONObject().apply {
                            put("mimeType", "audio/pcm;rate=$normalizedRateHz")
                            put("data", base64Data)
                        })
                    })
                })
            }
            activeSocket.send(mediaChunkJson.toString())
        } catch (e: Exception) {
            Log.e(TAG, "Error sending audio chunk: ${e.message}")
        }
    }

    internal fun handleServerMessage(jsonString: String) {
        try {
            val root = JSONObject(jsonString)

            // Check setupComplete handshake
            if (root.has("setupComplete")) {
                Log.d(TAG, "Handshake completed: setupComplete received from Gemini Live API")
                _isSetupCompleted.value = true
                scope.launch(Dispatchers.Main) {
                    listener?.onSetupCompleted()
                }
                return
            }

            if (root.has("serverContent")) {
                val serverContent = root.getJSONObject("serverContent")

                // Handle model interruption
                if (serverContent.optBoolean("interrupted", false)) {
                    Log.d(TAG, "User interrupted translation")
                    scope.launch(Dispatchers.Main) {
                        listener?.onInterrupted()
                    }
                }

                // Spoken input transcription (allows live UI display + bilateral foreign language detection)
                val inputTranscription = serverContent.optJSONObject("inputTranscription")
                val inputText = inputTranscription?.optString("text").orEmpty()
                if (inputText.isNotEmpty()) {
                    scope.launch(Dispatchers.Main) {
                        listener?.onInputTranscriptionReceived(inputText)
                    }
                }

                // Spoken output transcription (translated speech transcript)
                val outputTranscription = serverContent.optJSONObject("outputTranscription")
                val outputTranscriptionText = outputTranscription?.optString("text").orEmpty()
                if (outputTranscriptionText.isNotEmpty()) {
                    scope.launch(Dispatchers.Main) {
                        listener?.onTextReceived(outputTranscriptionText)
                    }
                }

                if (serverContent.has("modelTurn")) {
                    val modelTurn = serverContent.getJSONObject("modelTurn")
                    val parts = modelTurn.optJSONArray("parts")
                    if (parts != null) {
                        for (i in 0 until parts.length()) {
                            val part = parts.getJSONObject(i)

                            // Audio streaming chunk
                            if (part.has("inlineData")) {
                                val inlineData = part.getJSONObject("inlineData")
                                val base64Audio = inlineData.optString("data")
                                if (base64Audio.isNotEmpty()) {
                                    val rawPcmBytes = Base64.decode(base64Audio, Base64.DEFAULT)
                                    scope.launch(Dispatchers.Main) {
                                        listener?.onAudioChunkReceived(rawPcmBytes)
                                    }
                                }
                            }

                            // Text transcription chunk if provided and not already delivered by outputTranscription
                            if (part.has("text") && outputTranscriptionText.isEmpty()) {
                                val textChunk = part.optString("text")
                                if (textChunk.isNotEmpty()) {
                                    scope.launch(Dispatchers.Main) {
                                        listener?.onTextReceived(textChunk)
                                    }
                                }
                            }
                        }
                    }
                }

                if (serverContent.optBoolean("turnComplete", false)) {
                    scope.launch(Dispatchers.Main) {
                        listener?.onTurnCompleted()
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing server message: ${e.message}", e)
        }
    }

    fun simulateDemoTurn(originalPhrase: String, portugueseTranslation: String) {
        demoTurnJob?.cancel()
        demoTurnJob = scope.launch {
            val words = portugueseTranslation.split(" ")
            for (word in words) {
                withContext(Dispatchers.Main) {
                    listener?.onTextReceived("$word ")
                }
                val pcmTone = generateTonePcm24k(frequency = 440.0, durationMs = 110)
                withContext(Dispatchers.Main) {
                    listener?.onAudioChunkReceived(pcmTone)
                }
                delay(120)
            }
            delay(80)
            withContext(Dispatchers.Main) {
                listener?.onTurnCompleted()
            }
        }
    }

    fun generateTonePcm24k(frequency: Double, durationMs: Int): ByteArray {
        val sampleRate = 24000
        val numSamples = (sampleRate * (durationMs / 1000.0)).toInt()
        val pcm = ByteArray(numSamples * 2)
        for (i in 0 until numSamples) {
            val angle = 2.0 * Math.PI * i / (sampleRate / frequency)
            val sample = (sin(angle) * 11000.0).toInt().toShort()
            pcm[i * 2] = (sample.toInt() and 0xFF).toByte()
            pcm[i * 2 + 1] = ((sample.toInt() shr 8) and 0xFF).toByte()
        }
        return pcm
    }

    fun disconnect() {
        demoTurnJob?.cancel()
        demoTurnJob = null
        try {
            webSocket?.close(1000, "User disconnected")
        } catch (e: Exception) {
            Log.e(TAG, "Error closing webSocket: ${e.message}")
        } finally {
            webSocket = null
            _isConnected.value = false
            _isSetupCompleted.value = false
        }
    }

    fun release() {
        disconnect()
        listener = null
        onQueuePressure = null
        onUploadBottleneck = null
        apiKeyProvider = null
        scope.cancel()
        try {
            okHttpClient.dispatcher.executorService.shutdown()
            okHttpClient.connectionPool.evictAll()
        } catch (e: Exception) {
            Log.w(TAG, "Error shutting down OkHttpClient: ${e.message}")
        }
    }
}
