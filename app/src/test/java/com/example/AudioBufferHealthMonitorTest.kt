package com.example

import com.example.audio.AdaptiveSampleRateHealthMonitor
import com.example.audio.AudioBufferHealthLevel
import com.example.audio.BottleneckReason
import com.example.audio.CircularAudioBufferManager
import com.example.audio.CircularAudioBufferStats
import com.example.audio.PcmResampler
import com.example.audio.PcmSampleRateFrameCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioBufferHealthMonitorTest {

    @Test
    fun `resampler downsamples 16kHz to 8kHz with anti-alias averaging and 12kHz accurately`() {
        // 4 samples at 16kHz: [1000, 3000, -2000, -4000]
        val samples = shortArrayOf(1000, 3000, -2000, -4000)
        val pcm16 = ByteArray(samples.size * 2)
        for (i in samples.indices) {
            pcm16[i * 2] = (samples[i].toInt() and 0xFF).toByte()
            pcm16[i * 2 + 1] = ((samples[i].toInt() shr 8) and 0xFF).toByte()
        }

        // 16kHz -> 8kHz should halve byte count and average pairs: [2000, -3000]
        val down8k = PcmResampler.resamplePcm16Mono(pcm16, 16_000, 8_000)
        assertEquals(4, down8k.size)
        val out0 = ((down8k[1].toInt() shl 8) or (down8k[0].toInt() and 0xFF)).toShort().toInt()
        val out1 = ((down8k[3].toInt() shl 8) or (down8k[2].toInt() and 0xFF)).toShort().toInt()
        assertEquals(2000, out0)
        assertEquals(-3000, out1)

        // 100ms 16kHz chunk (3200 bytes) -> 12kHz (2400 bytes)
        val chunk100ms = ByteArray(3200)
        val down12k = PcmResampler.resamplePcm16Mono(chunk100ms, 16_000, 12_000)
        assertEquals(2400, down12k.size)
    }

    @Test
    fun `frame codec encodes and decodes sample rate metadata accurately`() {
        val payload = ByteArray(1600) { (it % 97).toByte() }
        val encoded = PcmSampleRateFrameCodec.encode(12_000, payload)
        val (rate, decoded) = PcmSampleRateFrameCodec.decode(encoded, 16_000)

        assertEquals(12_000, rate)
        assertArrayEquals(payload, decoded)
    }

    @Test
    fun `health monitor steps sample rate down on load spikes and recovers smoothly with hysteresis`() {
        var nowMs = 1_000L
        val warnings = mutableListOf<String>()
        val infos = mutableListOf<String>()
        val monitor = AdaptiveSampleRateHealthMonitor(
            name = "TestHealth",
            downgradeCooldownMs = 300L,
            recoveryHoldMs = 2_000L,
            clockMs = { nowMs },
            logWarn = { _, msg -> warnings.add(msg) },
            logInfo = { _, msg -> infos.add(msg) }
        )

        // 1. Healthy baseline -> 16kHz
        val nominal = monitor.evaluate(
            CircularAudioBufferStats(bufferedChunks = 2, bufferedBytes = 6_400, maxChunks = 40, maxCapacityBytes = 128_000, lastDrainDurationMs = 12L)
        )
        assertEquals(AudioBufferHealthLevel.HEALTHY, nominal.healthLevel)
        assertEquals(16_000, nominal.activeSampleRateHz)
        assertTrue(nominal.healthScore >= 90)

        // 2. Elevated load (fill >= 50% or drain >= 140ms) -> steps down to 12kHz
        nowMs += 400L
        val elevated = monitor.evaluate(
            CircularAudioBufferStats(bufferedChunks = 22, bufferedBytes = 70_400, maxChunks = 40, maxCapacityBytes = 128_000, lastDrainDurationMs = 160L)
        )
        assertEquals(AudioBufferHealthLevel.ELEVATED, elevated.healthLevel)
        assertEquals(12_000, elevated.activeSampleRateHz)

        // 3. Critical load spike (external congestion / slow drain / critical fill) -> steps down to 8kHz immediately
        nowMs += 100L
        val critical = monitor.evaluate(
            CircularAudioBufferStats(
                bufferedChunks = 32,
                bufferedBytes = 102_400,
                maxChunks = 40,
                maxCapacityBytes = 128_000,
                isBottleneckActive = true,
                lastBottleneckReason = BottleneckReason.DOWNSTREAM_BACKPRESSURE,
                lastDrainDurationMs = 310L
            ),
            externalQueueBytes = 100_000L
        )
        assertEquals(AudioBufferHealthLevel.CRITICAL, critical.healthLevel)
        assertEquals(8_000, critical.activeSampleRateHz)
        assertTrue(critical.healthScore < 40)

        // 4. Immediately after load clears (< recoveryHoldMs), hysteresis keeps 8kHz to prevent oscillation
        nowMs += 1_000L
        val earlyHealthy = monitor.evaluate(
            CircularAudioBufferStats(bufferedChunks = 1, bufferedBytes = 3_200, maxChunks = 40, maxCapacityBytes = 128_000, lastDrainDurationMs = 10L),
            externalQueueBytes = 0L
        )
        assertEquals(AudioBufferHealthLevel.HEALTHY, earlyHealthy.healthLevel)
        assertEquals(8_000, earlyHealthy.activeSampleRateHz)

        // Advance past first recoveryHoldMs -> steps up 8kHz -> 12kHz
        nowMs += 2_100L
        val step1Recovery = monitor.evaluate(
            CircularAudioBufferStats(bufferedChunks = 1, bufferedBytes = 3_200, maxChunks = 40, maxCapacityBytes = 128_000, lastDrainDurationMs = 10L),
            externalQueueBytes = 0L
        )
        assertEquals(12_000, step1Recovery.activeSampleRateHz)

        // Advance past second recoveryHoldMs -> steps up 12kHz -> 16kHz
        nowMs += 2_100L
        val fullRecovery = monitor.evaluate(
            CircularAudioBufferStats(bufferedChunks = 1, bufferedBytes = 3_200, maxChunks = 40, maxCapacityBytes = 128_000, lastDrainDurationMs = 10L),
            externalQueueBytes = 0L
        )
        assertEquals(16_000, fullRecovery.activeSampleRateHz)
        assertTrue(warnings.isNotEmpty())
        assertTrue(infos.size >= 2)
    }

    @Test
    fun `integrates circular buffer and adaptive sample rate across spike and recovery stream`() {
        var nowMs = 10_000L
        val cache = CircularAudioBufferManager(
            name = "IntegratedRing",
            maxChunks = 20,
            maxCapacityBytes = 64_000,
            highWaterRatio = 0.65f,
            lowWaterRatio = 0.30f,
            bottleneckDrainLatencyMs = 240L,
            bottleneckStallWindowMs = 450L,
            clockMs = { nowMs },
            logWarn = { _, _ -> },
            logInfo = { _, _ -> }
        )
        val monitor = AdaptiveSampleRateHealthMonitor(
            name = "IntegratedHealth",
            downgradeCooldownMs = 300L,
            recoveryHoldMs = 1_500L,
            clockMs = { nowMs },
            logWarn = { _, _ -> },
            logInfo = { _, _ -> }
        )

        var sawReducedRate = false
        val rawChunk16k = ByteArray(3200) { (it % 64).toByte() }

        for (tick in 1..120) {
            nowMs += 100L
            val pre = monitor.evaluate(cache.stats.value)
            val resampled = PcmResampler.resamplePcm16Mono(rawChunk16k, 16_000, pre.activeSampleRateHz)
            cache.enqueue(PcmSampleRateFrameCodec.encode(pre.activeSampleRateHz, resampled))

            if (pre.activeSampleRateHz < 16_000) {
                sawReducedRate = true
            }

            // Simulate heavy consumer load spike between ticks 20..55
            if (tick in 20..55) {
                if (tick % 4 == 0) {
                    cache.poll()
                    cache.recordConsumerDrain(280L)
                }
            } else {
                // Normal fast draining outside spike
                while (cache.poll() != null) {
                    cache.recordConsumerDrain(12L)
                }
            }
            monitor.evaluate(cache.stats.value)
        }

        val finalState = monitor.state.value
        assertTrue("Expected adaptive monitor to reduce sample rate during load spike", sawReducedRate)
        assertEquals(16_000, finalState.activeSampleRateHz)
        assertEquals(AudioBufferHealthLevel.HEALTHY, finalState.healthLevel)
    }
}
