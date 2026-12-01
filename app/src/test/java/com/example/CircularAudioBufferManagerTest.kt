package com.example

import com.example.audio.BottleneckReason
import com.example.audio.CircularAudioBufferManager
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CircularAudioBufferManagerTest {

    @Test
    fun `evicts oldest chunks automatically on circular capacity overflow`() {
        var nowMs = 1_000L
        val warnings = mutableListOf<String>()
        val cache = CircularAudioBufferManager(
            name = "TestRing",
            maxChunks = 4,
            maxCapacityBytes = 64,
            highWaterRatio = 0.75f,
            lowWaterRatio = 0.50f,
            clockMs = { nowMs },
            logWarn = { _, msg -> warnings.add(msg) },
            logInfo = { _, _ -> }
        )

        // Enqueue 6 chunks of 8 bytes into a 4-slot ring -> slots 0 and 1 must be evicted
        for (i in 1..6) {
            cache.enqueue(ByteArray(8) { i.toByte() })
        }

        val stats = cache.stats.value
        assertEquals(4, stats.bufferedChunks)
        assertEquals(32, stats.bufferedBytes)
        assertEquals(6L, stats.totalEnqueuedChunks)
        assertEquals(2L, stats.discardedChunks)
        assertEquals(16L, stats.discardedBytes)
        assertTrue(stats.isBottleneckActive)
        assertEquals(BottleneckReason.CAPACITY_OVERFLOW, stats.lastBottleneckReason)
        assertTrue(warnings.isNotEmpty())

        // Remaining chunks must be the 4 most recent (3, 4, 5, 6)
        for (expected in 3..6) {
            val polled = cache.poll()
            assertArrayEquals(ByteArray(8) { expected.toByte() }, polled)
        }
        assertNull(cache.poll())
    }

    @Test
    fun `enforces byte capacity cap even when chunk count is below maxChunks`() {
        val nowMs = 1_000L
        val cache = CircularAudioBufferManager(
            name = "ByteCapRing",
            maxChunks = 10,
            maxCapacityBytes = 20,
            highWaterRatio = 0.8f,
            lowWaterRatio = 0.4f,
            clockMs = { nowMs },
            logWarn = { _, _ -> },
            logInfo = { _, _ -> }
        )

        cache.enqueue(ByteArray(10) { 1 })
        cache.enqueue(ByteArray(10) { 2 })
        // Adding 10 more bytes exceeds 20B cap -> oldest 10B chunk must be discarded
        val dropped = cache.enqueue(ByteArray(10) { 3 })

        assertEquals(1, dropped)
        assertEquals(2, cache.stats.value.bufferedChunks)
        assertEquals(20, cache.stats.value.bufferedBytes)
        assertArrayEquals(ByteArray(10) { 2 }, cache.poll())
        assertArrayEquals(ByteArray(10) { 3 }, cache.poll())
    }

    @Test
    fun `detects slow consumer drain bottleneck and trims stale samples to low water then recovers`() {
        var nowMs = 1_000L
        val warnings = mutableListOf<String>()
        val infos = mutableListOf<String>()
        val cache = CircularAudioBufferManager(
            name = "SlowConsumerRing",
            maxChunks = 10,
            maxCapacityBytes = 1000,
            highWaterRatio = 0.6f, // 6 chunks
            lowWaterRatio = 0.2f,  // 2 chunks
            bottleneckDrainLatencyMs = 200L,
            bottleneckStallWindowMs = 500L,
            clockMs = { nowMs },
            logWarn = { _, msg -> warnings.add(msg) },
            logInfo = { _, msg -> infos.add(msg) }
        )

        // Fill up to 6 chunks smoothly
        for (i in 1..6) {
            cache.enqueue(ByteArray(10) { i.toByte() })
        }
        assertEquals(0L, cache.stats.value.discardedChunks)

        // Consumer reports a slow 320ms drain
        nowMs = 1_320L
        cache.recordConsumerDrain(320L)
        assertTrue(cache.stats.value.isBottleneckActive)
        assertEquals(BottleneckReason.CONSUMER_SLOW_DRAIN, cache.stats.value.lastBottleneckReason)

        // Next enqueue arrives while under high water + slow drain -> automatically trims oldest down to low water (2 chunks including new one)
        nowMs = 1_350L
        val dropped = cache.enqueue(ByteArray(10) { 7 })
        assertTrue("Expected stale samples to be trimmed on slow drain", dropped >= 4)
        assertTrue(cache.stats.value.bufferedChunks <= 3)

        // Drain remaining items quickly -> bottleneck recovers
        while (cache.poll() != null) {
            nowMs += 20L
            cache.recordConsumerDrain(20L)
        }
        assertFalse(cache.stats.value.isBottleneckActive)
        assertEquals(BottleneckReason.NONE, cache.stats.value.lastBottleneckReason)
        assertTrue(infos.any { it.contains("Fluxo normalizado") })
    }

    @Test
    fun `detects stalled consumer window and external backpressure during long stream`() {
        var nowMs = 5_000L
        val cache = CircularAudioBufferManager(
            name = "StallRing",
            maxChunks = 20,
            maxCapacityBytes = 64_000,
            highWaterRatio = 0.5f, // 10 chunks
            lowWaterRatio = 0.25f, // 5 chunks
            bottleneckDrainLatencyMs = 250L,
            bottleneckStallWindowMs = 400L,
            externalBackpressureWindowMs = 1_000L,
            clockMs = { nowMs },
            logWarn = { _, _ -> },
            logInfo = { _, _ -> }
        )

        // Simulate 500-chunk long stream where consumer pauses periodically
        for (seq in 1..500) {
            nowMs += 100L
            cache.enqueue(ByteArray(160) { (seq % 127).toByte() })

            // Consumer works normally on most frames, stalls every 40..59 frames
            val isStalledWindow = (seq % 60) in 40..59
            if (!isStalledWindow) {
                cache.poll()?.let {
                    cache.recordConsumerDrain(15L)
                }
            } else if (seq % 60 == 55) {
                cache.reportExternalBottleneck("WebSocket queue=262144B")
            }
        }

        val stats = cache.stats.value
        assertEquals(500L, stats.totalEnqueuedChunks)
        assertTrue("Circular cache must have evicted stale samples during stalls", stats.discardedChunks > 0L)
        assertTrue("Bottleneck detector must have triggered", stats.bottleneckCount > 0L)
        assertTrue("Buffered chunks must always stay bounded <= maxChunks", stats.bufferedChunks <= 20)
        assertTrue("Buffered bytes must always stay bounded <= maxCapacityBytes", stats.bufferedBytes <= 64_000)
    }
}
