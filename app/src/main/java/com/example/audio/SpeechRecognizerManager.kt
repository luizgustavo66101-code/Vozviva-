package com.example.audio

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

internal sealed interface RecognizerCandidate {
    data class ExplicitService(val componentName: ComponentName) : RecognizerCandidate
    data object OnDevice : RecognizerCandidate
    data object SystemDefault : RecognizerCandidate
}

data class SpeechRecognizerBufferSnapshot(
    val isListening: Boolean = false,
    val bufferCount: Long = 0L,
    val lastBufferBytes: Int = 0,
    val lastRmsAmplitude: Float = 0f,
    val lastActivityTimestampMs: Long = 0L,
    val lastActivitySource: String = "IDLE"
)

class SpeechRecognizerManager(private val context: Context) {

    companion object {
        private const val TAG = "SpeechRecognizerMgr"
        private const val MAX_CONSECUTIVE_TRANSIENT_RETRIES = 5
        private const val MAX_SINGLE_SHOT_BUSY_RETRIES = 2
        private const val READY_WATCHDOG_MS = 4500L
        private const val END_OF_SPEECH_WATCHDOG_MS = 6000L
        private const val CONTINUOUS_INACTIVITY_WATCHDOG_MS = 8500L
        private const val SINGLE_SHOT_INACTIVITY_WATCHDOG_MS = 12000L
        private const val INACTIVITY_REFRESH_THROTTLE_MS = 500L

        private val PREFERRED_RECOGNIZER_PACKAGES = mapOf(
            "com.google.android.tts" to 0,
            "com.google.android.as" to 1,
            "com.google.android.googlequicksearchbox" to 2
        )

        internal fun rankRecognitionService(serviceInfo: ServiceInfo): Int {
            val pkg = serviceInfo.packageName.orEmpty().lowercase()
            val cls = serviceInfo.name.orEmpty().lowercase()
            PREFERRED_RECOGNIZER_PACKAGES[pkg]?.let { return it }
            if (pkg.startsWith("com.google.android.")) return 3
            if (pkg.contains("openai") || pkg.contains("chatgpt") || cls.contains("voiceinteraction")) {
                return 10
            }
            return 5
        }

        internal fun isServiceBindable(context: Context, serviceInfo: ServiceInfo?): Boolean {
            if (serviceInfo == null || !serviceInfo.exported || !serviceInfo.enabled) return false
            val requiredPermission = serviceInfo.permission
            if (requiredPermission.isNullOrBlank()) return true
            return try {
                context.checkSelfPermission(requiredPermission) == PackageManager.PERMISSION_GRANTED
            } catch (_: Throwable) {
                false
            }
        }

        internal fun resolveBindableServiceComponents(context: Context): List<ComponentName> {
            return try {
                val queryIntent = Intent(RecognitionService.SERVICE_INTERFACE)
                val resolved = context.packageManager.queryIntentServices(queryIntent, 0)
                resolved.asSequence()
                    .mapNotNull { it.serviceInfo }
                    .filter { isServiceBindable(context, it) }
                    .sortedWith(
                        compareBy<ServiceInfo>(
                            { rankRecognitionService(it) },
                            { it.packageName.orEmpty() },
                            { it.name.orEmpty() }
                        )
                    )
                    .map { ComponentName(it.packageName, it.name) }
                    .distinct()
                    .toList()
            } catch (t: Throwable) {
                Log.w(TAG, "Unable to query bindable RecognitionService providers", t)
                emptyList()
            }
        }

        internal fun resolveRecognizerCandidates(context: Context): List<RecognizerCandidate> {
            val candidates = mutableListOf<RecognizerCandidate>()
            val bindableComponents = resolveBindableServiceComponents(context)
            bindableComponents.forEach { component ->
                candidates.add(RecognizerCandidate.ExplicitService(component))
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val onDeviceAvailable = try {
                    SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
                } catch (_: Throwable) {
                    false
                }
                if (onDeviceAvailable) {
                    candidates.add(RecognizerCandidate.OnDevice)
                }
            }
            if (bindableComponents.isEmpty()) {
                val systemAvailable = try {
                    SpeechRecognizer.isRecognitionAvailable(context)
                } catch (_: Throwable) {
                    false
                }
                if (systemAvailable) {
                    candidates.add(RecognizerCandidate.SystemDefault)
                }
            }
            return candidates
        }

        fun isAvailable(context: Context): Boolean {
            return try {
                if (resolveBindableServiceComponents(context).isNotEmpty()) return true
                if (SpeechRecognizer.isRecognitionAvailable(context)) return true
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            } catch (e: Exception) {
                false
            }
        }

        fun mapLanguageToTag(langCode: String): String {
            return when (langCode.lowercase()) {
                "pt" -> "pt-BR"
                "en" -> "en-US"
                "es" -> "es-ES"
                "fr" -> "fr-FR"
                "de" -> "de-DE"
                "it" -> "it-IT"
                "ja" -> "ja-JP"
                "ko" -> "ko-KR"
                "ru" -> "ru-RU"
                "hi" -> "hi-IN"
                "zh" -> "zh-CN"
                "ar" -> "ar-SA"
                else -> com.example.data.model.AvailableLanguages.find(langCode).code
            }
        }

        internal fun normalizeSpokenTranscript(raw: String): String {
            val collapsed = raw.trim().replace(Regex("[ \\t]{2,}"), " ")
            if (collapsed.isEmpty()) return collapsed
            val first = collapsed[0]
            return if (first.isLowerCase()) {
                collapsed.replaceFirstChar { ch -> ch.titlecase(Locale.getDefault()) }
            } else {
                collapsed
            }
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var activeCandidate: RecognizerCandidate? = null
    private var candidateQueue: List<RecognizerCandidate> = emptyList()
    private var candidateIndex: Int = 0
    internal var recognizerFactoryOverride: ((RecognizerCandidate) -> SpeechRecognizer?)? = null
    internal var candidatesProviderOverride: ((Context) -> List<RecognizerCandidate>)? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _currentRmsDb = MutableStateFlow(0)
    val currentRmsDb: StateFlow<Int> = _currentRmsDb.asStateFlow()

    private val _bufferSnapshot = MutableStateFlow(SpeechRecognizerBufferSnapshot())
    val bufferSnapshot: StateFlow<SpeechRecognizerBufferSnapshot> = _bufferSnapshot.asStateFlow()

    private var activeLanguageCode: String = "pt"
    private var isContinuousListening: Boolean = true
    private var enableAutoLanguageDetection: Boolean = false
    private var activeAllowedLanguageTags: List<String> = emptyList()
    private var lastDetectedLanguageTag: String? = null
    @Volatile
    private var shouldKeepListening: Boolean = false
    private var needsFreshRecognizer: Boolean = false
    private var hasEndedSpeech: Boolean = false
    private var sessionId: Long = 0L
    private var consecutiveTransientErrors: Int = 0
    private var restartRunnable: Runnable? = null
    private var readyWatchdogRunnable: Runnable? = null
    private var endOfSpeechWatchdogRunnable: Runnable? = null
    private var inactivityWatchdogRunnable: Runnable? = null
    private var lastInactivityWatchdogScheduleMs: Long = 0L

    var onPartialTranscript: ((String) -> Unit)? = null
    var onFinalTranscript: ((String) -> Unit)? = null
    var onDetectedLanguage: ((String) -> Unit)? = null
    var onErrorOccurred: ((String) -> Unit)? = null
    var onSpeechStarted: (() -> Unit)? = null
    var onSpeechEnded: (() -> Unit)? = null
    var onSessionEnded: (() -> Unit)? = null

    fun isSessionActive(): Boolean = shouldKeepListening || _isListening.value

    fun getLastDetectedLanguageTag(): String? = lastDetectedLanguageTag

    private fun createRecognitionListener(owner: SpeechRecognizer): RecognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (owner !== speechRecognizer) return
            cancelReadyAndEndOfSpeechWatchdogs()
            if (!shouldKeepListening) return
            Log.d(TAG, "onReadyForSpeech")
            hasEndedSpeech = false
            consecutiveTransientErrors = 0
            _isListening.value = true
            _bufferSnapshot.update {
                it.copy(
                    isListening = true,
                    lastActivityTimestampMs = SystemClock.elapsedRealtime(),
                    lastActivitySource = "onReadyForSpeech"
                )
            }
            scheduleInactivityWatchdog(sessionId, force = true)
        }

        override fun onBeginningOfSpeech() {
            if (owner !== speechRecognizer) return
            cancelReadyAndEndOfSpeechWatchdogs()
            if (!shouldKeepListening) return
            Log.d(TAG, "onBeginningOfSpeech")
            hasEndedSpeech = false
            consecutiveTransientErrors = 0
            _isListening.value = true
            _bufferSnapshot.update {
                it.copy(
                    isListening = true,
                    lastActivityTimestampMs = SystemClock.elapsedRealtime(),
                    lastActivitySource = "onBeginningOfSpeech"
                )
            }
            scheduleInactivityWatchdog(sessionId, force = true)
            onSpeechStarted?.invoke()
        }

        override fun onRmsChanged(rmsdB: Float) {
            if (owner !== speechRecognizer || !shouldKeepListening) return
            // rmsdB typically ranges from -2dB to 10dB
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            _amplitude.value = normalized
            val db = ((rmsdB + 2f) * 6.5f).toInt().coerceIn(0, 80)
            _currentRmsDb.value = db
            _bufferSnapshot.update {
                it.copy(
                    isListening = true,
                    bufferCount = it.bufferCount + 1L,
                    lastRmsAmplitude = normalized,
                    lastActivityTimestampMs = SystemClock.elapsedRealtime(),
                    lastActivitySource = "onRmsChanged"
                )
            }
            scheduleInactivityWatchdog(sessionId, force = false)
        }

        override fun onBufferReceived(buffer: ByteArray?) {
            if (owner !== speechRecognizer || !shouldKeepListening) return
            _bufferSnapshot.update {
                it.copy(
                    isListening = true,
                    bufferCount = it.bufferCount + 1L,
                    lastBufferBytes = buffer?.size ?: 0,
                    lastActivityTimestampMs = SystemClock.elapsedRealtime(),
                    lastActivitySource = "onBufferReceived"
                )
            }
            scheduleInactivityWatchdog(sessionId, force = false)
        }

        override fun onEndOfSpeech() {
            if (owner !== speechRecognizer) return
            Log.d(TAG, "onEndOfSpeech")
            cancelInactivityWatchdog()
            hasEndedSpeech = true
            _amplitude.value = 0f
            _currentRmsDb.value = 0
            onSpeechEnded?.invoke()
            if (shouldKeepListening && isContinuousListening) {
                scheduleEndOfSpeechWatchdog(sessionId)
            }
        }

        override fun onError(error: Int) {
            if (owner !== speechRecognizer) return
            cancelWatchdogs()
            val errorDescription = getErrorDescription(error)
            Log.w(TAG, "Speech recognition error ($error): $errorDescription")
            _amplitude.value = 0f
            _currentRmsDb.value = 0
            hasEndedSpeech = false

            if (!shouldKeepListening) {
                needsFreshRecognizer = true
                _isListening.value = false
                return
            }

            // In continuous listening mode, silence / no match / speech timeout are normal lifecycle pauses
            val isNormalSilence = error == SpeechRecognizer.ERROR_NO_MATCH ||
                    error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
            val isBusyOrClient = error == SpeechRecognizer.ERROR_CLIENT ||
                    error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
            val isContinuousTransient = isBusyOrClient ||
                    error == SpeechRecognizer.ERROR_AUDIO ||
                    error == SpeechRecognizer.ERROR_NETWORK ||
                    error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                    error == SpeechRecognizer.ERROR_SERVER ||
                    error == 11 // ERROR_SERVER_DISCONNECTED (API 31+)

            val canAdvanceCandidateOnError = (
                error == SpeechRecognizer.ERROR_CLIENT ||
                    error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ||
                    error == 12 || // ERROR_LANGUAGE_NOT_SUPPORTED (API 31+)
                    error == 13    // ERROR_LANGUAGE_UNAVAILABLE (API 31+)
                ) && candidateIndex + 1 < candidateQueue.size

            if (canAdvanceCandidateOnError) {
                candidateIndex++
                consecutiveTransientErrors = 0
                Log.w(TAG, "Recognizer candidate failed with error $error; switching to fallback candidate #$candidateIndex")
                destroyRecognizer()
                scheduleRestart(150L, expectedSessionId = sessionId)
            } else if (isContinuousListening && isNormalSilence) {
                consecutiveTransientErrors = 0
                needsFreshRecognizer = false
                scheduleRestart(140L, expectedSessionId = sessionId)
            } else if (isContinuousListening && isContinuousTransient && consecutiveTransientErrors < MAX_CONSECUTIVE_TRANSIENT_RETRIES) {
                consecutiveTransientErrors++
                val backoffMs = when (consecutiveTransientErrors) {
                    1 -> if (isBusyOrClient) 500L else 350L
                    2 -> 900L
                    3 -> 1400L
                    else -> 2000L
                }
                Log.w(TAG, "Recovering continuous capture after error $error (attempt $consecutiveTransientErrors/$MAX_CONSECUTIVE_TRANSIENT_RETRIES) in ${backoffMs}ms")
                destroyRecognizer()
                scheduleRestart(backoffMs, expectedSessionId = sessionId)
            } else if (!isContinuousListening && isBusyOrClient && consecutiveTransientErrors < MAX_SINGLE_SHOT_BUSY_RETRIES) {
                consecutiveTransientErrors++
                Log.w(TAG, "Recovering single-shot capture after error $error (attempt $consecutiveTransientErrors/$MAX_SINGLE_SHOT_BUSY_RETRIES)")
                destroyRecognizer()
                scheduleRestart(350L, expectedSessionId = sessionId)
            } else {
                shouldKeepListening = false
                _isListening.value = false
                _bufferSnapshot.update {
                    it.copy(
                        isListening = false,
                        lastRmsAmplitude = 0f,
                        lastActivitySource = "onError($error)"
                    )
                }
                destroyRecognizer()
                if (isNormalSilence) {
                    onSessionEnded?.invoke()
                } else {
                    onErrorOccurred?.invoke(errorDescription)
                }
            }
        }

        override fun onLanguageDetection(results: Bundle) {
            if (owner !== speechRecognizer || !shouldKeepListening) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val detected = results.getString(SpeechRecognizer.DETECTED_LANGUAGE)?.trim()
                if (!detected.isNullOrBlank()) {
                    lastDetectedLanguageTag = detected
                    Log.d(TAG, "Language detected by SpeechRecognizer: $detected")
                    onDetectedLanguage?.invoke(detected)
                }
            }
        }

        override fun onResults(results: Bundle?) {
            if (owner !== speechRecognizer) return
            cancelWatchdogs()
            _amplitude.value = 0f
            _currentRmsDb.value = 0
            consecutiveTransientErrors = 0
            hasEndedSpeech = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val detected = results?.getString(SpeechRecognizer.DETECTED_LANGUAGE)?.trim()
                if (!detected.isNullOrBlank()) {
                    lastDetectedLanguageTag = detected
                    onDetectedLanguage?.invoke(detected)
                }
            }
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val rawFinalSentence = matches?.firstOrNull()
            val finalSentence = rawFinalSentence?.let(::normalizeSpokenTranscript)

            if (!finalSentence.isNullOrBlank()) {
                Log.d(TAG, "Final transcript received (length=${finalSentence.length})")
                onFinalTranscript?.invoke(finalSentence)
            }
            lastDetectedLanguageTag = null

            if (shouldKeepListening && isContinuousListening) {
                needsFreshRecognizer = false
                _bufferSnapshot.update {
                    it.copy(
                        lastRmsAmplitude = 0f,
                        lastActivityTimestampMs = SystemClock.elapsedRealtime(),
                        lastActivitySource = "onResults(restarting)"
                    )
                }
                scheduleRestart(90L, expectedSessionId = sessionId)
            } else {
                shouldKeepListening = false
                _isListening.value = false
                needsFreshRecognizer = true
                _bufferSnapshot.update {
                    it.copy(
                        isListening = false,
                        lastRmsAmplitude = 0f,
                        lastActivityTimestampMs = SystemClock.elapsedRealtime(),
                        lastActivitySource = "onResults"
                    )
                }
                onSessionEnded?.invoke()
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (owner !== speechRecognizer) return
            cancelReadyAndEndOfSpeechWatchdogs()
            if (!shouldKeepListening) return
            consecutiveTransientErrors = 0
            scheduleInactivityWatchdog(sessionId, force = false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val detected = partialResults?.getString(SpeechRecognizer.DETECTED_LANGUAGE)?.trim()
                if (!detected.isNullOrBlank()) {
                    lastDetectedLanguageTag = detected
                    onDetectedLanguage?.invoke(detected)
                }
            }
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val rawPartialText = matches?.firstOrNull()
            val partialText = rawPartialText?.let(::normalizeSpokenTranscript)
            if (!partialText.isNullOrBlank()) {
                Log.d(TAG, "Partial transcript received (length=${partialText.length})")
                _bufferSnapshot.update {
                    it.copy(
                        isListening = true,
                        bufferCount = it.bufferCount + 1L,
                        lastActivityTimestampMs = SystemClock.elapsedRealtime(),
                        lastActivitySource = "onPartialResults"
                    )
                }
                onPartialTranscript?.invoke(partialText)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun runOnMainThread(action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action()
        } else {
            mainHandler.post(action)
        }
    }

    private fun createRecognizerForCandidate(candidate: RecognizerCandidate): SpeechRecognizer? {
        recognizerFactoryOverride?.let { override ->
            return override(candidate)
        }
        return when (candidate) {
            is RecognizerCandidate.ExplicitService -> {
                SpeechRecognizer.createSpeechRecognizer(context, candidate.componentName)
            }
            RecognizerCandidate.OnDevice -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                } else {
                    null
                }
            }
            RecognizerCandidate.SystemDefault -> {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        }
    }

    private fun ensureRecognizerForCandidate(candidate: RecognizerCandidate): SpeechRecognizer? {
        if (speechRecognizer != null && activeCandidate == candidate && !needsFreshRecognizer) {
            return speechRecognizer
        }
        if (speechRecognizer != null) {
            destroyRecognizer()
        }
        return try {
            val created = createRecognizerForCandidate(candidate)
            speechRecognizer = created
            activeCandidate = if (created != null) candidate else null
            created?.setRecognitionListener(createRecognitionListener(created))
            created
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create SpeechRecognizer for candidate $candidate", e)
            speechRecognizer = null
            activeCandidate = null
            null
        }
    }

    private fun destroyRecognizer() {
        val toDestroy = speechRecognizer
        speechRecognizer = null
        activeCandidate = null
        needsFreshRecognizer = false
        hasEndedSpeech = false
        try {
            toDestroy?.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "Error destroying speech recognizer", e)
        }
    }

    fun startListening(
        languageCode: String,
        continuous: Boolean,
        autoDetectLanguage: Boolean = false,
        allowedLanguageTags: List<String> = emptyList()
    ) {
        runOnMainThread {
            val normalizedAllowed = allowedLanguageTags
                .filter { it.isNotBlank() }
                .map { mapLanguageToTag(it) }
                .distinct()
            val alreadyListeningSameConfig = shouldKeepListening &&
                _isListening.value &&
                activeLanguageCode == languageCode &&
                enableAutoLanguageDetection == autoDetectLanguage &&
                activeAllowedLanguageTags == normalizedAllowed &&
                speechRecognizer != null &&
                !needsFreshRecognizer &&
                consecutiveTransientErrors == 0

            activeLanguageCode = languageCode
            isContinuousListening = continuous
            enableAutoLanguageDetection = autoDetectLanguage
            activeAllowedLanguageTags = normalizedAllowed
            shouldKeepListening = true

            if (alreadyListeningSameConfig) {
                // Seamlessly upgrade active walkie-talkie capture to continuous mode without restarting recognizer
                if (continuous && hasEndedSpeech && endOfSpeechWatchdogRunnable == null) {
                    scheduleEndOfSpeechWatchdog(sessionId)
                } else if (!hasEndedSpeech && readyWatchdogRunnable == null && inactivityWatchdogRunnable == null) {
                    scheduleInactivityWatchdog(sessionId, force = true)
                }
                return@runOnMainThread
            }

            sessionId++
            consecutiveTransientErrors = 0
            hasEndedSpeech = false
            lastDetectedLanguageTag = null
            candidateQueue = emptyList()
            candidateIndex = 0
            cancelScheduledRestart()
            cancelWatchdogs()
            startListeningInternal(sessionId)
        }
    }

    internal fun buildRecognizerIntent(): Intent {
        val languageTag = mapLanguageToTag(activeLanguageCode)
        val useAndroid14AutoDetect = enableAutoLanguageDetection &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            if (!useAndroid14AutoDetect) {
                putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, languageTag)
            } else {
                putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                val allowedList = (listOf(languageTag) + activeAllowedLanguageTags)
                    .filter { it.isNotBlank() }
                    .distinct()
                if (allowedList.size >= 2) {
                    putStringArrayListExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES,
                        ArrayList(allowedList)
                    )
                }
            }
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                putExtra(
                    RecognizerIntent.EXTRA_ENABLE_FORMATTING,
                    RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY
                )
                putExtra(RecognizerIntent.EXTRA_MASK_OFFENSIVE_WORDS, false)
            }
        }
    }

    private fun startListeningInternal(expectedSessionId: Long) {
        if (!shouldKeepListening || expectedSessionId != sessionId) return

        val resolvedCandidates = candidatesProviderOverride?.invoke(context)
            ?: resolveRecognizerCandidates(context)
        if (candidateQueue.isEmpty()) {
            candidateQueue = resolvedCandidates
            candidateIndex = 0
        }

        if (candidateQueue.isEmpty() || candidateIndex >= candidateQueue.size) {
            shouldKeepListening = false
            _isListening.value = false
            onErrorOccurred?.invoke(
                "Reconhecimento de voz indisponível neste dispositivo. Verifique se os Serviços de Fala do Google estão instalados."
            )
            return
        }

        if (needsFreshRecognizer) {
            destroyRecognizer()
        }

        lastDetectedLanguageTag = null
        val intent = buildRecognizerIntent()
        var started = false
        var lastFailure: Throwable? = null

        while (candidateIndex < candidateQueue.size) {
            val candidate = candidateQueue[candidateIndex]
            val recognizer = ensureRecognizerForCandidate(candidate)
            if (recognizer == null) {
                candidateIndex++
                continue
            }
            try {
                hasEndedSpeech = false
                recognizer.startListening(intent)
                started = true
                break
            } catch (e: SecurityException) {
                lastFailure = e
                Log.w(TAG, "SecurityException binding recognizer candidate $candidate; trying fallback", e)
                destroyRecognizer()
                candidateIndex++
            } catch (e: Exception) {
                lastFailure = e
                Log.w(TAG, "Failed starting recognizer candidate $candidate; trying fallback", e)
                destroyRecognizer()
                candidateIndex++
            }
        }

        if (started) {
            _isListening.value = true
            _bufferSnapshot.update {
                it.copy(
                    isListening = true,
                    lastRmsAmplitude = 0f,
                    lastActivityTimestampMs = SystemClock.elapsedRealtime(),
                    lastActivitySource = "startListening"
                )
            }
            scheduleReadyWatchdog(expectedSessionId)
        } else {
            Log.e(TAG, "All SpeechRecognizer candidates failed to start", lastFailure)
            shouldKeepListening = false
            _isListening.value = false
            _bufferSnapshot.update {
                it.copy(isListening = false, lastRmsAmplitude = 0f, lastActivitySource = "ERROR")
            }
            destroyRecognizer()
            val friendlyMessage = if (lastFailure is SecurityException) {
                "O serviço de voz padrão bloqueou o acesso ao microfone. Ative os Serviços de Fala do Google para usar o modo voz."
            } else {
                "Não foi possível iniciar o microfone neste aparelho. Tente novamente."
            }
            onErrorOccurred?.invoke(friendlyMessage)
        }
    }

    fun stopListening() {
        shouldKeepListening = false
        runOnMainThread {
            sessionId++
            shouldKeepListening = false
            needsFreshRecognizer = true
            hasEndedSpeech = false
            cancelScheduledRestart()
            cancelWatchdogs()
            _amplitude.value = 0f
            _currentRmsDb.value = 0
            _isListening.value = false
            _bufferSnapshot.update {
                it.copy(isListening = false, lastRmsAmplitude = 0f, lastActivitySource = "IDLE")
            }
            try {
                speechRecognizer?.stopListening()
            } catch (e: Exception) {
                Log.w(TAG, "Error stopping SpeechRecognizer", e)
            }
        }
    }

    fun pauseForTts() {
        shouldKeepListening = false
        runOnMainThread {
            sessionId++
            shouldKeepListening = false
            needsFreshRecognizer = true
            hasEndedSpeech = false
            cancelScheduledRestart()
            cancelWatchdogs()
            _amplitude.value = 0f
            _currentRmsDb.value = 0
            _isListening.value = false
            _bufferSnapshot.update {
                it.copy(isListening = false, lastRmsAmplitude = 0f, lastActivitySource = "PAUSED_FOR_TTS")
            }
            try {
                speechRecognizer?.cancel()
            } catch (e: Exception) {
                Log.w(TAG, "Error pausing SpeechRecognizer for TTS", e)
            }
        }
    }

    fun cancel() {
        shouldKeepListening = false
        runOnMainThread {
            sessionId++
            shouldKeepListening = false
            needsFreshRecognizer = true
            hasEndedSpeech = false
            cancelScheduledRestart()
            cancelWatchdogs()
            _amplitude.value = 0f
            _currentRmsDb.value = 0
            _isListening.value = false
            _bufferSnapshot.update {
                it.copy(isListening = false, lastRmsAmplitude = 0f, lastActivitySource = "IDLE")
            }
            try {
                speechRecognizer?.cancel()
            } catch (e: Exception) {
                Log.w(TAG, "Error cancelling SpeechRecognizer", e)
            }
        }
    }

    private fun scheduleRestart(delayMs: Long, expectedSessionId: Long) {
        cancelScheduledRestart()
        val runnable = Runnable {
            if (shouldKeepListening && expectedSessionId == sessionId) {
                startListeningInternal(expectedSessionId)
            }
        }
        restartRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun cancelScheduledRestart() {
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        restartRunnable = null
    }

    private fun scheduleReadyWatchdog(expectedSessionId: Long) {
        cancelReadyWatchdog()
        val runnable = Runnable {
            if (!shouldKeepListening || expectedSessionId != sessionId) return@Runnable
            Log.w(TAG, "Ready watchdog fired for session $expectedSessionId; recovering SpeechRecognizer")
            needsFreshRecognizer = true
            if (isContinuousListening && consecutiveTransientErrors < MAX_CONSECUTIVE_TRANSIENT_RETRIES) {
                consecutiveTransientErrors++
                destroyRecognizer()
                scheduleRestart(350L, expectedSessionId)
            } else if (!isContinuousListening && consecutiveTransientErrors < 1) {
                consecutiveTransientErrors++
                destroyRecognizer()
                scheduleRestart(250L, expectedSessionId)
            } else {
                shouldKeepListening = false
                _isListening.value = false
                destroyRecognizer()
                onErrorOccurred?.invoke("Serviço de reconhecimento de voz não respondeu")
            }
        }
        readyWatchdogRunnable = runnable
        mainHandler.postDelayed(runnable, READY_WATCHDOG_MS)
    }

    private fun cancelReadyWatchdog() {
        readyWatchdogRunnable?.let { mainHandler.removeCallbacks(it) }
        readyWatchdogRunnable = null
    }

    private fun scheduleEndOfSpeechWatchdog(expectedSessionId: Long) {
        cancelEndOfSpeechWatchdog()
        val runnable = Runnable {
            if (!shouldKeepListening || !isContinuousListening || expectedSessionId != sessionId) return@Runnable
            Log.w(TAG, "EndOfSpeech watchdog fired for session $expectedSessionId; restarting continuous listening")
            needsFreshRecognizer = true
            destroyRecognizer()
            scheduleRestart(200L, expectedSessionId)
        }
        endOfSpeechWatchdogRunnable = runnable
        mainHandler.postDelayed(runnable, END_OF_SPEECH_WATCHDOG_MS)
    }

    private fun cancelEndOfSpeechWatchdog() {
        endOfSpeechWatchdogRunnable?.let { mainHandler.removeCallbacks(it) }
        endOfSpeechWatchdogRunnable = null
    }

    private fun scheduleInactivityWatchdog(expectedSessionId: Long, force: Boolean) {
        if (!shouldKeepListening || expectedSessionId != sessionId) return
        val now = SystemClock.elapsedRealtime()
        if (!force &&
            inactivityWatchdogRunnable != null &&
            (now - lastInactivityWatchdogScheduleMs) < INACTIVITY_REFRESH_THROTTLE_MS
        ) {
            return
        }
        cancelInactivityWatchdog()
        lastInactivityWatchdogScheduleMs = now
        val timeoutMs = if (isContinuousListening) {
            CONTINUOUS_INACTIVITY_WATCHDOG_MS
        } else {
            SINGLE_SHOT_INACTIVITY_WATCHDOG_MS
        }
        val runnable = Runnable {
            if (!shouldKeepListening || expectedSessionId != sessionId) return@Runnable
            Log.w(TAG, "Audio inactivity watchdog fired for session $expectedSessionId after ${timeoutMs}ms; recovering SpeechRecognizer")
            needsFreshRecognizer = true
            _amplitude.value = 0f
            _currentRmsDb.value = 0
            if (isContinuousListening) {
                consecutiveTransientErrors = 0
                destroyRecognizer()
                scheduleRestart(250L, expectedSessionId)
            } else if (consecutiveTransientErrors < MAX_SINGLE_SHOT_BUSY_RETRIES) {
                consecutiveTransientErrors++
                destroyRecognizer()
                scheduleRestart(250L, expectedSessionId)
            } else {
                shouldKeepListening = false
                _isListening.value = false
                _bufferSnapshot.update {
                    it.copy(
                        isListening = false,
                        lastRmsAmplitude = 0f,
                        lastActivitySource = "INACTIVITY_TIMEOUT"
                    )
                }
                destroyRecognizer()
                onErrorOccurred?.invoke("O microfone parou de responder. Toque para tentar novamente.")
            }
        }
        inactivityWatchdogRunnable = runnable
        mainHandler.postDelayed(runnable, timeoutMs)
    }

    private fun cancelInactivityWatchdog() {
        inactivityWatchdogRunnable?.let { mainHandler.removeCallbacks(it) }
        inactivityWatchdogRunnable = null
        lastInactivityWatchdogScheduleMs = 0L
    }

    private fun cancelReadyAndEndOfSpeechWatchdogs() {
        cancelReadyWatchdog()
        cancelEndOfSpeechWatchdog()
    }

    private fun cancelWatchdogs() {
        cancelReadyWatchdog()
        cancelEndOfSpeechWatchdog()
        cancelInactivityWatchdog()
    }

    fun destroy() {
        shouldKeepListening = false
        lastDetectedLanguageTag = null
        onPartialTranscript = null
        onFinalTranscript = null
        onDetectedLanguage = null
        onErrorOccurred = null
        onSpeechStarted = null
        onSpeechEnded = null
        onSessionEnded = null

        runOnMainThread {
            sessionId++
            cancelScheduledRestart()
            cancelWatchdogs()
            mainHandler.removeCallbacksAndMessages(null)
            destroyRecognizer()
            _amplitude.value = 0f
            _currentRmsDb.value = 0
            _isListening.value = false
            _bufferSnapshot.update {
                it.copy(isListening = false, lastRmsAmplitude = 0f, lastActivitySource = "DESTROYED")
            }
        }
    }

    private fun getErrorDescription(error: Int): String {
        return when (error) {
            SpeechRecognizer.ERROR_AUDIO -> "Erro de captura de áudio"
            SpeechRecognizer.ERROR_CLIENT -> "Erro do cliente de voz"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permissão de microfone insuficiente"
            SpeechRecognizer.ERROR_NETWORK -> "Erro de rede no serviço de voz"
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Tempo esgotado de rede"
            SpeechRecognizer.ERROR_NO_MATCH -> "Nenhuma fala detectada"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Serviço de voz ocupado"
            SpeechRecognizer.ERROR_SERVER -> "Erro do servidor de voz"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Pausa detectada na fala"
            10 -> "Muitas solicitações de voz no momento"
            11 -> "Serviço de voz desconectado"
            12 -> "Idioma não suportado pelo reconhecimento de voz"
            13 -> "Idioma indisponível offline no serviço de voz"
            else -> "Erro desconhecido ($error)"
        }
    }
}
