package com.example.audio

import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.floor

enum class AudioBufferHealthLevel {
    HEALTHY,
    ELEVATED,
    CRITICAL
}

data class AudioBufferHealthState(
    val healthLevel: AudioBufferHealthLevel = AudioBufferHealthLevel.HEALTHY,
    val activeSampleRateHz: Int = AdaptiveSampleRateHealthMonitor.DEFAULT_BASE_SAMPLE_RATE_HZ,
    val baseSampleRateHz: Int = AdaptiveSampleRateHealthMonitor.DEFAULT_BASE_SAMPLE_RATE_HZ,
    val healthScore: Int = 100,
    val fillRatio: Float = 0f,
    val drainLatencyMs: Long = 0L,
    val recentDiscardsDelta: Long = 0L,
    val externalQueueBytes: Long = 0L,
    val rateAdjustmentCount: Long = 0L,
    val lastAdjustmentReason: String = "Nominal",
    val lastUpdatedMs: Long = 0L
)

/**
 * Pure Kotlin PCM-16 little-endian mono resampler for glitch-free adaptive sample-rate scaling
 * without stopping or recreating Android AudioRecord hardware streams.
 */
object PcmResampler {

    fun resamplePcm16Mono(
        pcmBytes: ByteArray,
        sourceRateHz: Int,
        targetRateHz: Int
    ): ByteArray {
        if (sourceRateHz <= 0 || targetRateHz <= 0 || sourceRateHz == targetRateHz || pcmBytes.size < 4) {
            return pcmBytes
        }

        val inSamples = pcmBytes.size / 2
        if (inSamples < 2) return pcmBytes

        // Fast exact 2:1 anti-aliased decimation (e.g. 16kHz -> 8kHz)
        if (sourceRateHz == targetRateHz * 2) {
            val outSamples = inSamples / 2
            if (outSamples <= 0) return pcmBytes
            val out = ByteArray(outSamples * 2)
            for (i in 0 until outSamples) {
                val idx0 = i * 4
                val s0 = ((pcmBytes[idx0 + 1].toInt() shl 8) or (pcmBytes[idx0].toInt() and 0xFF)).toShort().toInt()
                val s1 = ((pcmBytes[idx0 + 3].toInt() shl 8) or (pcmBytes[idx0 + 2].toInt() and 0xFF)).toShort().toInt()
                val avg = ((s0 + s1) / 2).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                out[i * 2] = (avg and 0xFF).toByte()
                out[i * 2 + 1] = ((avg shr 8) and 0xFF).toByte()
            }
            return out
        }

        // General linear interpolation with light box smoothing for intermediate ratios (e.g. 16kHz -> 12kHz)
        val outSamples = ((inSamples.toLong() * targetRateHz.toLong()) / sourceRateHz.toLong())
            .toInt()
            .coerceAtLeast(1)
        val out = ByteArray(outSamples * 2)
        val ratio = sourceRateHz.toDouble() / targetRateHz.toDouble()

        for (outIdx in 0 until outSamples) {
            val srcPos = outIdx * ratio
            val i0 = floor(srcPos).toInt().coerceIn(0, inSamples - 1)
            val i1 = (i0 + 1).coerceAtMost(inSamples - 1)
            val frac = srcPos - i0

            val b0 = i0 * 2
            val s0 = ((pcmBytes[b0 + 1].toInt() shl 8) or (pcmBytes[b0].toInt() and 0xFF)).toShort().toDouble()
            val b1 = i1 * 2
            val s1 = ((pcmBytes[b1 + 1].toInt() shl 8) or (pcmBytes[b1].toInt() and 0xFF)).toShort().toDouble()

            val interpolated = s0 + (s1 - s0) * frac
            val sampleInt = kotlin.math.round(interpolated).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[outIdx * 2] = (sampleInt and 0xFF).toByte()
            out[outIdx * 2 + 1] = ((sampleInt shr 8) and 0xFF).toByte()
        }
        return out
    }
}

/**
 * Lightweight 4-byte frame tagger so each circular-buffer entry retains its exact sample rate
 * even across arbitrary head evictions during load spikes.
 */
object PcmSampleRateFrameCodec {
    private const val MAGIC_0: Byte = 0x56 // 'V'
    private const val MAGIC_1: Byte = 0x53 // 'S'
    private const val HEADER_SIZE = 4

    fun encode(sampleRateHz: Int, pcmBytes: ByteArray): ByteArray {
        val packedRate = (sampleRateHz / 100).coerceIn(1, 65535)
        val frame = ByteArray(HEADER_SIZE + pcmBytes.size)
        frame[0] = MAGIC_0
        frame[1] = MAGIC_1
        frame[2] = (packedRate and 0xFF).toByte()
        frame[3] = ((packedRate shr 8) and 0xFF).toByte()
        System.arraycopy(pcmBytes, 0, frame, HEADER_SIZE, pcmBytes.size)
        return frame
    }

    fun decode(frame: ByteArray, fallbackSampleRateHz: Int): Pair<Int, ByteArray> {
        if (frame.size <= HEADER_SIZE || frame[0] != MAGIC_0 || frame[1] != MAGIC_1) {
            return fallbackSampleRateHz to frame
        }
        val packedRate = (frame[2].toInt() and 0xFF) or ((frame[3].toInt() and 0xFF) shl 8)
        val sampleRateHz = if (packedRate in 40..480) packedRate * 100 else fallbackSampleRateHz
        val pcm = frame.copyOfRange(HEADER_SIZE, frame.size)
        return sampleRateHz to pcm
    }
}

/**
 * Real-time audio buffer health monitor that evaluates buffer pressure, consumer drain latency,
 * downstream congestion, and sample eviction bursts, dynamically stepping the effective capture
 * sample rate across 16kHz -> 12kHz -> 8kHz during load spikes and recovering smoothly with hysteresis.
 */
class AdaptiveSampleRateHealthMonitor(
    val name: String = "MicBufferHealth",
    val baseSampleRateHz: Int = DEFAULT_BASE_SAMPLE_RATE_HZ,
    val mediumSampleRateHz: Int = DEFAULT_MEDIUM_SAMPLE_RATE_HZ,
    val lowSampleRateHz: Int = DEFAULT_LOW_SAMPLE_RATE_HZ,
    val elevatedLoadFillRatio: Float = DEFAULT_ELEVATED_FILL_RATIO,
    val criticalLoadFillRatio: Float = DEFAULT_CRITICAL_FILL_RATIO,
    val recoveryMaxFillRatio: Float = DEFAULT_RECOVERY_MAX_FILL_RATIO,
    val elevatedDrainLatencyMs: Long = DEFAULT_ELEVATED_DRAIN_MS,
    val criticalDrainLatencyMs: Long = DEFAULT_CRITICAL_DRAIN_MS,
    val elevatedExternalQueueBytes: Long = DEFAULT_ELEVATED_EXTERNAL_QUEUE_BYTES,
    val criticalExternalQueueBytes: Long = DEFAULT_CRITICAL_EXTERNAL_QUEUE_BYTES,
    val downgradeCooldownMs: Long = DEFAULT_DOWNGRADE_COOLDOWN_MS,
    val recoveryHoldMs: Long = DEFAULT_RECOVERY_HOLD_MS,
    val discardPenaltyWindowMs: Long = DEFAULT_DISCARD_PENALTY_WINDOW_MS,
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val logWarn: (tag: String, message: String) -> Unit = { tag, msg -> Log.w(tag, msg) },
    private val logInfo: (tag: String, message: String) -> Unit = { tag, msg -> Log.i(tag, msg) }
) {

    companion object {
        const val TAG = "AudioHealthMonitor"
        const val DEFAULT_BASE_SAMPLE_RATE_HZ = 16_000
        const val DEFAULT_MEDIUM_SAMPLE_RATE_HZ = 12_000
        const val DEFAULT_LOW_SAMPLE_RATE_HZ = 8_000
        const val DEFAULT_ELEVATED_FILL_RATIO = 0.50f
        const val DEFAULT_CRITICAL_FILL_RATIO = 0.75f
        const val DEFAULT_RECOVERY_MAX_FILL_RATIO = 0.30f
        const val DEFAULT_ELEVATED_DRAIN_MS = 140L
        const val DEFAULT_CRITICAL_DRAIN_MS = 250L
        const val DEFAULT_ELEVATED_EXTERNAL_QUEUE_BYTES = 48L * 1024L
        const val DEFAULT_CRITICAL_EXTERNAL_QUEUE_BYTES = 96L * 1024L
        const val DEFAULT_DOWNGRADE_COOLDOWN_MS = 350L
        const val DEFAULT_RECOVERY_HOLD_MS = 2_000L
        const val DEFAULT_DISCARD_PENALTY_WINDOW_MS = 1_500L
    }

    init {
        require(baseSampleRateHz >= mediumSampleRateHz && mediumSampleRateHz >= lowSampleRateHz && lowSampleRateHz > 0) {
            "Sample rate ladder must satisfy base >= medium >= low > 0"
        }
    }

    private val lock = ReentrantLock()
    private var currentSampleRateHz: Int = baseSampleRateHz
    private var lastObservedDiscardedChunks: Long = 0L
    private var lastDiscardTimestampMs: Long = 0L
    private var lastExternalQueueBytes: Long = 0L
    private var lastExternalQueueTimestampMs: Long = 0L
    private var lastRateChangeMs: Long = 0L
    private var healthySinceMs: Long = 0L
    private var rateAdjustmentCount: Long = 0L
    private var lastAdjustmentReason: String = "Nominal"

    private val _state = MutableStateFlow(
        AudioBufferHealthState(
            baseSampleRateHz = baseSampleRateHz,
            activeSampleRateHz = baseSampleRateHz
        )
    )
    val state: StateFlow<AudioBufferHealthState> = _state.asStateFlow()

    fun evaluate(
        stats: CircularAudioBufferStats,
        externalQueueBytes: Long? = null
    ): AudioBufferHealthState {
        val now = clockMs()
        var logLevelWarn: String? = null
        var logLevelInfo: String? = null
        val snapshot: AudioBufferHealthState

        lock.withLock {
            if (externalQueueBytes != null) {
                lastExternalQueueBytes = externalQueueBytes.coerceAtLeast(0L)
                lastExternalQueueTimestampMs = now
            } else if (lastExternalQueueTimestampMs > 0L && (now - lastExternalQueueTimestampMs) > discardPenaltyWindowMs) {
                lastExternalQueueBytes = 0L
            }
            val effectiveExternalQueue = lastExternalQueueBytes

            val discardDelta = if (stats.discardedChunks >= lastObservedDiscardedChunks) {
                stats.discardedChunks - lastObservedDiscardedChunks
            } else {
                stats.discardedChunks
            }
            lastObservedDiscardedChunks = stats.discardedChunks
            if (discardDelta > 0L) {
                lastDiscardTimestampMs = now
            }
            val recentDiscardWindow = lastDiscardTimestampMs > 0L &&
                (now - lastDiscardTimestampMs) <= discardPenaltyWindowMs

            val fillPenalty = ((stats.fillRatio / criticalLoadFillRatio).coerceIn(0f, 1.25f) * 32f).toInt()
            val drainPenalty = ((stats.lastDrainDurationMs.toFloat() / criticalDrainLatencyMs.toFloat()).coerceIn(0f, 1.2f) * 28f).toInt()
            val bottleneckPenalty = if (stats.isBottleneckActive) 20 else 0
            val discardPenalty = if (discardDelta > 0L || recentDiscardWindow) 15 else 0
            val externalPenalty = ((effectiveExternalQueue.toFloat() / criticalExternalQueueBytes.toFloat()).coerceIn(0f, 1.2f) * 20f).toInt()
            val healthScore = (100 - (fillPenalty + drainPenalty + bottleneckPenalty + discardPenalty + externalPenalty)).coerceIn(0, 100)

            val detectedLevel = when {
                stats.lastBottleneckReason == BottleneckReason.DOWNSTREAM_BACKPRESSURE ||
                    stats.lastBottleneckReason == BottleneckReason.CONSUMER_STALLED ||
                    stats.fillRatio >= criticalLoadFillRatio ||
                    stats.lastDrainDurationMs >= criticalDrainLatencyMs ||
                    discardDelta >= 2L ||
                    effectiveExternalQueue >= criticalExternalQueueBytes -> AudioBufferHealthLevel.CRITICAL

                stats.isBottleneckActive ||
                    stats.fillRatio >= elevatedLoadFillRatio ||
                    stats.lastDrainDurationMs >= elevatedDrainLatencyMs ||
                    discardDelta >= 1L ||
                    recentDiscardWindow ||
                    effectiveExternalQueue >= elevatedExternalQueueBytes -> AudioBufferHealthLevel.ELEVATED

                else -> AudioBufferHealthLevel.HEALTHY
            }

            val desiredRate = when (detectedLevel) {
                AudioBufferHealthLevel.HEALTHY -> baseSampleRateHz
                AudioBufferHealthLevel.ELEVATED -> mediumSampleRateHz
                AudioBufferHealthLevel.CRITICAL -> lowSampleRateHz
            }

            if (desiredRate < currentSampleRateHz) {
                healthySinceMs = 0L
                val isCriticalDrop = detectedLevel == AudioBufferHealthLevel.CRITICAL
                val cooldownElapsed = lastRateChangeMs == 0L || (now - lastRateChangeMs) >= downgradeCooldownMs
                if (isCriticalDrop || cooldownElapsed) {
                    val prevRate = currentSampleRateHz
                    currentSampleRateHz = desiredRate
                    lastRateChangeMs = now
                    rateAdjustmentCount++
                    lastAdjustmentReason = buildPressureReason(detectedLevel, stats, effectiveExternalQueue, discardDelta)
                    logLevelWarn = "[$name] Pico de carga ($detectedLevel, score=$healthScore%): " +
                        "reduzindo taxa de amostragem ${prevRate}Hz -> ${currentSampleRateHz}Hz " +
                        "($lastAdjustmentReason)"
                }
            } else if (desiredRate > currentSampleRateHz) {
                val eligibleForRecovery = detectedLevel == AudioBufferHealthLevel.HEALTHY &&
                    stats.fillRatio <= recoveryMaxFillRatio &&
                    stats.lastDrainDurationMs < elevatedDrainLatencyMs &&
                    !stats.isBottleneckActive &&
                    effectiveExternalQueue < elevatedExternalQueueBytes

                if (eligibleForRecovery) {
                    if (healthySinceMs == 0L) {
                        healthySinceMs = now
                    } else if ((now - healthySinceMs) >= recoveryHoldMs) {
                        val prevRate = currentSampleRateHz
                        val nextRate = when {
                            currentSampleRateHz < mediumSampleRateHz -> mediumSampleRateHz
                            else -> baseSampleRateHz
                        }
                        if (nextRate > prevRate) {
                            currentSampleRateHz = nextRate
                            lastRateChangeMs = now
                            healthySinceMs = if (nextRate < baseSampleRateHz) now else 0L
                            rateAdjustmentCount++
                            lastAdjustmentReason = "Recuperação estável (score=$healthScore%)"
                            logLevelInfo = "[$name] Carga normalizada: elevando taxa de amostragem " +
                                "${prevRate}Hz -> ${currentSampleRateHz}Hz ($lastAdjustmentReason)"
                        }
                    }
                } else {
                    healthySinceMs = 0L
                }
            } else if (detectedLevel == AudioBufferHealthLevel.HEALTHY) {
                healthySinceMs = 0L
            }

            snapshot = AudioBufferHealthState(
                healthLevel = detectedLevel,
                activeSampleRateHz = currentSampleRateHz,
                baseSampleRateHz = baseSampleRateHz,
                healthScore = healthScore,
                fillRatio = stats.fillRatio,
                drainLatencyMs = stats.lastDrainDurationMs,
                recentDiscardsDelta = discardDelta,
                externalQueueBytes = effectiveExternalQueue,
                rateAdjustmentCount = rateAdjustmentCount,
                lastAdjustmentReason = lastAdjustmentReason,
                lastUpdatedMs = now
            )
        }

        _state.value = snapshot
        logLevelWarn?.let { logWarn(TAG, it) }
        logLevelInfo?.let { logInfo(TAG, it) }
        return snapshot
    }

    fun reset() {
        val snapshot: AudioBufferHealthState
        lock.withLock {
            currentSampleRateHz = baseSampleRateHz
            lastObservedDiscardedChunks = 0L
            lastDiscardTimestampMs = 0L
            lastExternalQueueBytes = 0L
            lastExternalQueueTimestampMs = 0L
            lastRateChangeMs = 0L
            healthySinceMs = 0L
            rateAdjustmentCount = 0L
            lastAdjustmentReason = "Nominal"
            snapshot = AudioBufferHealthState(
                healthLevel = AudioBufferHealthLevel.HEALTHY,
                activeSampleRateHz = baseSampleRateHz,
                baseSampleRateHz = baseSampleRateHz,
                healthScore = 100,
                lastUpdatedMs = clockMs()
            )
        }
        _state.value = snapshot
    }

    private fun buildPressureReason(
        level: AudioBufferHealthLevel,
        stats: CircularAudioBufferStats,
        externalQueueBytes: Long,
        discardDelta: Long
    ): String {
        val reasons = mutableListOf<String>()
        if (stats.fillRatio >= elevatedLoadFillRatio) {
            reasons.add("fila ${(stats.fillRatio * 100).toInt()}%")
        }
        if (stats.lastDrainDurationMs >= elevatedDrainLatencyMs) {
            reasons.add("dreno ${stats.lastDrainDurationMs}ms")
        }
        if (externalQueueBytes >= elevatedExternalQueueBytes) {
            reasons.add("rede ${externalQueueBytes / 1024}KB")
        }
        if (discardDelta > 0L) {
            reasons.add("descartes +$discardDelta")
        }
        if (stats.isBottleneckActive && stats.lastBottleneckReason != BottleneckReason.NONE) {
            reasons.add(stats.lastBottleneckReason.name)
        }
        return if (reasons.isNotEmpty()) {
            reasons.joinToString(", ")
        } else {
            level.name
        }
    }
}
