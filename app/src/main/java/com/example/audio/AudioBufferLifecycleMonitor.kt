package com.example.audio

import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Real-time snapshot of the active microphone audio buffer pipeline.
 */
data class AudioBufferMonitorState(
    val isMicActive: Boolean = false,
    val engine: String = "IDLE",
    val bufferCount: Long = 0L,
    val lastBufferBytes: Int = 0,
    val lastRmsAmplitude: Float = 0f,
    val lastBufferTimestampMs: Long = 0L,
    val lastActivitySource: String = "IDLE",
    val bufferedChunks: Int = 0,
    val discardedChunks: Long = 0L,
    val isBottleneckActive: Boolean = false,
    val healthLevel: AudioBufferHealthLevel = AudioBufferHealthLevel.HEALTHY,
    val healthScore: Int = 100,
    val activeSampleRateHz: Int = AdaptiveSampleRateHealthMonitor.DEFAULT_BASE_SAMPLE_RATE_HZ
)

/**
 * UI lifecycle observer that monitors real-time audio buffer state while the UI is started
 * and emits diagnostic logs whenever microphone capture remains idle for more than [idleThresholdMs].
 */
class AudioBufferLifecycleObserver(
    private val bufferStateFlow: StateFlow<AudioBufferMonitorState>,
    private val scope: CoroutineScope,
    private val onAppBackgrounded: () -> Unit,
    private val isChangingConfigurations: () -> Boolean,
    private val idleThresholdMs: Long = DEFAULT_IDLE_THRESHOLD_MS,
    private val checkIntervalMs: Long = DEFAULT_CHECK_INTERVAL_MS,
    private val alertThrottleMs: Long = DEFAULT_ALERT_THROTTLE_MS,
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val logWarn: (tag: String, message: String) -> Unit = { tag, msg -> Log.w(tag, msg) },
    private val logInfo: (tag: String, message: String) -> Unit = { tag, msg -> Log.i(tag, msg) }
) : LifecycleEventObserver {

    companion object {
        const val TAG = "AudioBufferMonitor"
        const val DEFAULT_IDLE_THRESHOLD_MS = 5_000L
        const val DEFAULT_CHECK_INTERVAL_MS = 500L
        const val DEFAULT_ALERT_THROTTLE_MS = 5_000L
    }

    private var monitorJob: Job? = null
    private var collectorJob: Job? = null
    private var currentLifecycleState: Lifecycle.State = Lifecycle.State.INITIALIZED

    private var micActiveSinceMs: Long = 0L
    private var lastObservedBufferCount: Long = -1L
    private var lastObservedTimestampMs: Long = 0L
    private var stallLoggedForCurrentIdle: Boolean = false
    private var lastAlertLogMs: Long = 0L

    override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
        currentLifecycleState = source.lifecycle.currentState
        when (event) {
            Lifecycle.Event.ON_START -> startMonitoring()
            Lifecycle.Event.ON_STOP -> {
                stopMonitoring()
                if (!isChangingConfigurations()) {
                    onAppBackgrounded()
                }
            }
            Lifecycle.Event.ON_DESTROY -> stopMonitoring()
            else -> Unit
        }
    }

    private fun startMonitoring() {
        if (monitorJob?.isActive == true) return

        resetTrackingState()

        collectorJob = scope.launch {
            bufferStateFlow.collect { state ->
                handleStateUpdate(state)
            }
        }

        monitorJob = scope.launch {
            while (isActive) {
                evaluateIdleDiagnostic(bufferStateFlow.value)
                delay(checkIntervalMs)
            }
        }
    }

    private fun handleStateUpdate(state: AudioBufferMonitorState) {
        val now = clockMs()
        if (!state.isMicActive) {
            resetTrackingState()
            return
        }

        if (micActiveSinceMs == 0L) {
            micActiveSinceMs = now
            lastObservedBufferCount = state.bufferCount
            lastObservedTimestampMs = state.lastBufferTimestampMs
            stallLoggedForCurrentIdle = false
            return
        }

        val bufferProgressed = state.bufferCount > lastObservedBufferCount ||
            state.lastBufferTimestampMs > lastObservedTimestampMs

        if (bufferProgressed) {
            if (stallLoggedForCurrentIdle) {
                logInfo(
                    TAG,
                    "[DIAGNÓSTICO DE ÁUDIO] Captura retomada no engine=${state.engine} " +
                        "(buffers=${state.bufferCount}, bytes=${state.lastBufferBytes}, origem=${state.lastActivitySource}, " +
                        "lifecycle=$currentLifecycleState)"
                )
            }
            lastObservedBufferCount = state.bufferCount
            lastObservedTimestampMs = state.lastBufferTimestampMs
            stallLoggedForCurrentIdle = false
        }
    }

    private fun evaluateIdleDiagnostic(state: AudioBufferMonitorState) {
        if (!state.isMicActive) {
            resetTrackingState()
            return
        }

        val now = clockMs()
        if (micActiveSinceMs == 0L) {
            micActiveSinceMs = now
        }

        val referenceTimestamp = maxOf(state.lastBufferTimestampMs, lastObservedTimestampMs, micActiveSinceMs)
        val idleMs = (now - referenceTimestamp).coerceAtLeast(0L)

        if (idleMs > idleThresholdMs) {
            val shouldLog = !stallLoggedForCurrentIdle || (now - lastAlertLogMs >= alertThrottleMs)
            if (shouldLog) {
                stallLoggedForCurrentIdle = true
                lastAlertLogMs = now
                logWarn(
                    TAG,
                    "[DIAGNÓSTICO DE ÁUDIO] Captura ociosa há ${idleMs}ms (>${idleThresholdMs}ms) com microfone ativo! " +
                        "engine=${state.engine}, buffers=${state.bufferCount}, lastBytes=${state.lastBufferBytes}, " +
                        "rms=${"%.4f".format(state.lastRmsAmplitude)}, origem=${state.lastActivitySource}, " +
                        "cacheFila=${state.bufferedChunks}, descartados=${state.discardedChunks}, " +
                        "gargalo=${state.isBottleneckActive}, saude=${state.healthLevel}(${state.healthScore}%), " +
                        "taxa=${state.activeSampleRateHz}Hz, lifecycle=$currentLifecycleState"
                )
            }
        }
    }

    private fun resetTrackingState() {
        micActiveSinceMs = 0L
        lastObservedBufferCount = -1L
        lastObservedTimestampMs = 0L
        stallLoggedForCurrentIdle = false
        lastAlertLogMs = 0L
    }

    fun stopMonitoring() {
        monitorJob?.cancel()
        monitorJob = null
        collectorJob?.cancel()
        collectorJob = null
        resetTrackingState()
    }
}
