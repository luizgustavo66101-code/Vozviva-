package com.example.audio

import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.Condition
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

enum class BottleneckReason {
    NONE,
    CAPACITY_OVERFLOW,
    CONSUMER_SLOW_DRAIN,
    CONSUMER_STALLED,
    DOWNSTREAM_BACKPRESSURE
}

data class CircularAudioBufferStats(
    val bufferedChunks: Int = 0,
    val bufferedBytes: Int = 0,
    val maxChunks: Int = CircularAudioBufferManager.DEFAULT_MAX_CHUNKS,
    val maxCapacityBytes: Int = CircularAudioBufferManager.DEFAULT_MAX_CAPACITY_BYTES,
    val totalEnqueuedChunks: Long = 0L,
    val totalConsumedChunks: Long = 0L,
    val discardedChunks: Long = 0L,
    val discardedBytes: Long = 0L,
    val bottleneckCount: Long = 0L,
    val isBottleneckActive: Boolean = false,
    val lastBottleneckReason: BottleneckReason = BottleneckReason.NONE,
    val lastDrainDurationMs: Long = 0L
) {
    val fillRatio: Float
        get() = if (maxCapacityBytes > 0) {
            (bufferedBytes.toFloat() / maxCapacityBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

/**
 * Thread-safe circular ring-buffer cache for real-time audio streaming.
 *
 * Producers never block: when capacity is reached or a downstream bottleneck is detected
 * (slow drain, consumer stall, or external backpressure), oldest samples are automatically
 * evicted so microphone capture continues without freezing during long streams.
 */
class CircularAudioBufferManager(
    val name: String = "AudioRingCache",
    val maxChunks: Int = DEFAULT_MAX_CHUNKS,
    val maxCapacityBytes: Int = DEFAULT_MAX_CAPACITY_BYTES,
    val highWaterRatio: Float = DEFAULT_HIGH_WATER_RATIO,
    val lowWaterRatio: Float = DEFAULT_LOW_WATER_RATIO,
    val bottleneckDrainLatencyMs: Long = DEFAULT_BOTTLENECK_DRAIN_LATENCY_MS,
    val bottleneckStallWindowMs: Long = DEFAULT_BOTTLENECK_STALL_WINDOW_MS,
    val externalBackpressureWindowMs: Long = DEFAULT_EXTERNAL_BACKPRESSURE_WINDOW_MS,
    private val alertLogThrottleMs: Long = DEFAULT_ALERT_LOG_THROTTLE_MS,
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val logWarn: (tag: String, message: String) -> Unit = { tag, msg -> Log.w(tag, msg) },
    private val logInfo: (tag: String, message: String) -> Unit = { tag, msg -> Log.i(tag, msg) }
) {

    companion object {
        const val TAG = "CircularAudioBuffer"
        const val DEFAULT_MAX_CHUNKS = 40 // ~4.0s at 100ms chunks
        const val DEFAULT_MAX_CAPACITY_BYTES = 128_000 // ~4.0s at 16kHz 16-bit mono PCM
        const val DEFAULT_HIGH_WATER_RATIO = 0.70f
        const val DEFAULT_LOW_WATER_RATIO = 0.35f
        const val DEFAULT_BOTTLENECK_DRAIN_LATENCY_MS = 250L
        const val DEFAULT_BOTTLENECK_STALL_WINDOW_MS = 450L
        const val DEFAULT_EXTERNAL_BACKPRESSURE_WINDOW_MS = 1_200L
        const val DEFAULT_ALERT_LOG_THROTTLE_MS = 3_000L
    }

    init {
        require(maxChunks > 0) { "maxChunks must be > 0" }
        require(maxCapacityBytes > 0) { "maxCapacityBytes must be > 0" }
        require(highWaterRatio in 0.1f..1.0f) { "highWaterRatio must be in 0.1..1.0" }
        require(lowWaterRatio in 0.0f..highWaterRatio) { "lowWaterRatio must be in 0.0..highWaterRatio" }
    }

    private val lock = ReentrantLock()
    private val notEmpty: Condition = lock.newCondition()

    private val ring: Array<ByteArray?> = arrayOfNulls(maxChunks)
    private var head: Int = 0
    private var tail: Int = 0
    private var size: Int = 0
    private var bufferedBytes: Int = 0

    private var totalEnqueuedChunks: Long = 0L
    private var totalConsumedChunks: Long = 0L
    private var discardedChunks: Long = 0L
    private var discardedBytes: Long = 0L
    private var bottleneckCount: Long = 0L
    private var isBottleneckActive: Boolean = false
    private var lastBottleneckReason: BottleneckReason = BottleneckReason.NONE
    private var lastDrainDurationMs: Long = 0L
    private var lastDrainTimestampMs: Long = 0L
    private var lastExternalBackpressureMs: Long = 0L
    private var lastWarnLogMs: Long = 0L

    private val highWaterChunks: Int = (maxChunks * highWaterRatio).toInt().coerceAtLeast(1)
    private val lowWaterChunks: Int = (maxChunks * lowWaterRatio).toInt().coerceAtLeast(1).coerceAtMost(maxChunks)
    private val highWaterBytes: Int = (maxCapacityBytes * highWaterRatio).toInt().coerceAtLeast(1)
    private val lowWaterBytes: Int = (maxCapacityBytes * lowWaterRatio).toInt().coerceAtLeast(1).coerceAtMost(maxCapacityBytes)

    private val _stats = MutableStateFlow(createStatsLocked())
    val stats: StateFlow<CircularAudioBufferStats> = _stats.asStateFlow()

    /**
     * Enqueues a newly captured audio chunk in O(1) without blocking.
     * Automatically drops oldest samples when capacity is exceeded or a bottleneck is detected.
     *
     * @return number of old chunks discarded during this enqueue operation.
     */
    fun enqueue(pcmChunk: ByteArray): Int {
        if (pcmChunk.isEmpty()) return 0

        val normalizedChunk = if (pcmChunk.size > maxCapacityBytes) {
            pcmChunk.copyOfRange(pcmChunk.size - maxCapacityBytes, pcmChunk.size)
        } else {
            pcmChunk
        }

        val now = clockMs()
        var droppedHere = 0
        var droppedBytesHere = 0
        var detectedReason: BottleneckReason? = null
        var shouldLogWarning = false
        var snapshot: CircularAudioBufferStats

        lock.withLock {
            // 1. Check proactive bottleneck triggers when buffer is already under high pressure
            val underHighWater = size >= highWaterChunks || (bufferedBytes + normalizedChunk.size) >= highWaterBytes
            if (underHighWater && size > 0) {
                val slowDrain = lastDrainDurationMs >= bottleneckDrainLatencyMs
                val consumerStalled = lastDrainTimestampMs > 0L && (now - lastDrainTimestampMs) >= bottleneckStallWindowMs
                val externalBackpressure = lastExternalBackpressureMs > 0L && (now - lastExternalBackpressureMs) <= externalBackpressureWindowMs

                val triggerReason = when {
                    externalBackpressure -> BottleneckReason.DOWNSTREAM_BACKPRESSURE
                    consumerStalled -> BottleneckReason.CONSUMER_STALLED
                    slowDrain -> BottleneckReason.CONSUMER_SLOW_DRAIN
                    else -> null
                }

                if (triggerReason != null) {
                    detectedReason = triggerReason
                    while (size > lowWaterChunks || (bufferedBytes + normalizedChunk.size) > lowWaterBytes) {
                        val dropped = evictOldestLocked() ?: break
                        droppedHere++
                        droppedBytesHere += dropped.size
                    }
                }
            }

            // 2. Enforce hard circular ring capacity (chunk count & total byte cap)
            while (size >= maxChunks || (bufferedBytes + normalizedChunk.size) > maxCapacityBytes) {
                val dropped = evictOldestLocked() ?: break
                droppedHere++
                droppedBytesHere += dropped.size
                if (detectedReason == null) {
                    detectedReason = BottleneckReason.CAPACITY_OVERFLOW
                }
            }

            // 3. Write fresh sample into circular ring tail
            ring[tail] = normalizedChunk
            tail = (tail + 1) % maxChunks
            size++
            bufferedBytes += normalizedChunk.size
            totalEnqueuedChunks++

            if (lastDrainTimestampMs == 0L) {
                lastDrainTimestampMs = now
            }

            if (droppedHere > 0) {
                discardedChunks += droppedHere
                discardedBytes += droppedBytesHere
                if (!isBottleneckActive) {
                    bottleneckCount++
                }
                isBottleneckActive = true
                lastBottleneckReason = detectedReason ?: BottleneckReason.CAPACITY_OVERFLOW
                if (lastWarnLogMs == 0L || now - lastWarnLogMs >= alertLogThrottleMs) {
                    lastWarnLogMs = now
                    shouldLogWarning = true
                }
            }

            snapshot = createStatsLocked()
            notEmpty.signal()
        }

        _stats.value = snapshot

        if (shouldLogWarning) {
            logWarn(
                TAG,
                "[$name] Gargalo detectado (${snapshot.lastBottleneckReason}): " +
                    "$droppedHere amostras antigas descartadas ($droppedBytesHere B) " +
                    "para evitar congelamento (fila=${snapshot.bufferedChunks}/${maxChunks}, " +
                    "${snapshot.bufferedBytes}/${maxCapacityBytes} B, totalDescartado=${snapshot.discardedChunks})"
            )
        }

        return droppedHere
    }

    /**
     * Non-blocking poll of the oldest buffered chunk, or null if empty.
     */
    fun poll(): ByteArray? {
        val now = clockMs()
        val chunk: ByteArray?
        val snapshot: CircularAudioBufferStats
        lock.withLock {
            chunk = dequeueOldestLocked()
            if (chunk != null) {
                totalConsumedChunks++
                lastDrainTimestampMs = now
            }
            snapshot = createStatsLocked()
        }
        _stats.value = snapshot
        return chunk
    }

    /**
     * Waits up to [timeoutMs] for an audio chunk to become available, returning null on timeout.
     */
    @Throws(InterruptedException::class)
    fun pollBlocking(timeoutMs: Long): ByteArray? {
        var remainingNanos = TimeUnit.MILLISECONDS.toNanos(timeoutMs.coerceAtLeast(0L))
        var chunk: ByteArray? = null
        var snapshot: CircularAudioBufferStats

        lock.withLock {
            while (size == 0) {
                if (remainingNanos <= 0L) {
                    return null
                }
                remainingNanos = notEmpty.awaitNanos(remainingNanos)
            }
            chunk = dequeueOldestLocked()
            if (chunk != null) {
                totalConsumedChunks++
                lastDrainTimestampMs = clockMs()
            }
            snapshot = createStatsLocked()
        }

        _stats.value = snapshot
        return chunk
    }

    /**
     * Records how long the downstream consumer took to process/send a chunk.
     * Detects slow-consumer bottlenecks or clears bottleneck status when flow normalizes.
     */
    fun recordConsumerDrain(durationMs: Long) {
        val now = clockMs()
        var recovered = false
        val snapshot: CircularAudioBufferStats

        lock.withLock {
            lastDrainDurationMs = durationMs.coerceAtLeast(0L)
            lastDrainTimestampMs = now

            if (durationMs >= bottleneckDrainLatencyMs) {
                if (!isBottleneckActive) {
                    bottleneckCount++
                }
                isBottleneckActive = true
                lastBottleneckReason = BottleneckReason.CONSUMER_SLOW_DRAIN
            } else if (isBottleneckActive && size < highWaterChunks && bufferedBytes < highWaterBytes) {
                val noRecentBackpressure = lastExternalBackpressureMs == 0L ||
                    (now - lastExternalBackpressureMs) > externalBackpressureWindowMs
                if (noRecentBackpressure) {
                    isBottleneckActive = false
                    lastBottleneckReason = BottleneckReason.NONE
                    recovered = true
                }
            }
            snapshot = createStatsLocked()
        }

        _stats.value = snapshot
        if (recovered) {
            logInfo(
                TAG,
                "[$name] Fluxo normalizado após gargalo (totalDescartado=${snapshot.discardedChunks}, " +
                    "consumidas=${snapshot.totalConsumedChunks})"
            )
        }
    }

    /**
     * Signals downstream congestion (e.g. WebSocket send queue saturation) and proactively
     * trims buffered stale samples down to low-water target.
     *
     * @return number of discarded chunks.
     */
    fun reportExternalBottleneck(detail: String = "downstream"): Int {
        val now = clockMs()
        var droppedHere = 0
        var droppedBytesHere = 0
        var shouldLogWarning = false
        val snapshot: CircularAudioBufferStats

        lock.withLock {
            lastExternalBackpressureMs = now
            if (!isBottleneckActive) {
                bottleneckCount++
            }
            isBottleneckActive = true
            lastBottleneckReason = BottleneckReason.DOWNSTREAM_BACKPRESSURE

            while (size > lowWaterChunks || bufferedBytes > lowWaterBytes) {
                val dropped = evictOldestLocked() ?: break
                droppedHere++
                droppedBytesHere += dropped.size
            }

            if (droppedHere > 0) {
                discardedChunks += droppedHere
                discardedBytes += droppedBytesHere
            }

            if (lastWarnLogMs == 0L || now - lastWarnLogMs >= alertLogThrottleMs) {
                lastWarnLogMs = now
                shouldLogWarning = true
            }
            snapshot = createStatsLocked()
        }

        _stats.value = snapshot
        if (shouldLogWarning) {
            logWarn(
                TAG,
                "[$name] Gargalo externo ($detail): descartadas $droppedHere amostras antigas " +
                    "($droppedBytesHere B), fila atual=${snapshot.bufferedChunks}/$maxChunks"
            )
        }
        return droppedHere
    }

    /**
     * Clears buffered samples while preserving cumulative lifetime counters if desired,
     * or resets all counters when starting a fresh capture session.
     */
    fun clearBufferedOnly() {
        val snapshot: CircularAudioBufferStats
        lock.withLock {
            clearRingLocked()
            isBottleneckActive = false
            lastBottleneckReason = BottleneckReason.NONE
            snapshot = createStatsLocked()
        }
        _stats.value = snapshot
    }

    fun reset() {
        val snapshot: CircularAudioBufferStats
        lock.withLock {
            clearRingLocked()
            totalEnqueuedChunks = 0L
            totalConsumedChunks = 0L
            discardedChunks = 0L
            discardedBytes = 0L
            bottleneckCount = 0L
            isBottleneckActive = false
            lastBottleneckReason = BottleneckReason.NONE
            lastDrainDurationMs = 0L
            lastDrainTimestampMs = 0L
            lastExternalBackpressureMs = 0L
            lastWarnLogMs = 0L
            snapshot = createStatsLocked()
        }
        _stats.value = snapshot
    }

    private fun clearRingLocked() {
        for (i in ring.indices) {
            ring[i] = null
        }
        head = 0
        tail = 0
        size = 0
        bufferedBytes = 0
    }

    private fun evictOldestLocked(): ByteArray? = dequeueOldestLocked()

    private fun dequeueOldestLocked(): ByteArray? {
        if (size == 0) return null
        val item = ring[head]
        ring[head] = null
        head = (head + 1) % maxChunks
        size--
        if (item != null) {
            bufferedBytes = (bufferedBytes - item.size).coerceAtLeast(0)
        }
        return item
    }

    private fun createStatsLocked(): CircularAudioBufferStats {
        return CircularAudioBufferStats(
            bufferedChunks = size,
            bufferedBytes = bufferedBytes,
            maxChunks = maxChunks,
            maxCapacityBytes = maxCapacityBytes,
            totalEnqueuedChunks = totalEnqueuedChunks,
            totalConsumedChunks = totalConsumedChunks,
            discardedChunks = discardedChunks,
            discardedBytes = discardedBytes,
            bottleneckCount = bottleneckCount,
            isBottleneckActive = isBottleneckActive,
            lastBottleneckReason = lastBottleneckReason,
            lastDrainDurationMs = lastDrainDurationMs
        )
    }
}
