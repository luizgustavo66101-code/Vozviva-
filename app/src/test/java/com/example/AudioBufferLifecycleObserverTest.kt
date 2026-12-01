package com.example

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.example.audio.AudioBufferLifecycleObserver
import com.example.audio.AudioBufferMonitorState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AudioBufferLifecycleObserverTest {

    private class FakeLifecycleOwner : LifecycleOwner {
        val registry: LifecycleRegistry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry
    }

    @Test
    fun `emits diagnostic warning log when audio capture stays idle over 5 seconds while mic active`() = runTest {
        var nowMs = 1_000L
        val bufferState = MutableStateFlow(
            AudioBufferMonitorState(
                isMicActive = true,
                engine = "GEMINI_LIVE",
                bufferCount = 3L,
                lastBufferBytes = 3200,
                lastRmsAmplitude = 0.08f,
                lastBufferTimestampMs = 1_000L,
                lastActivitySource = "AudioRecord.read"
            )
        )
        val warnings = mutableListOf<String>()
        val infos = mutableListOf<String>()
        var backgroundCalls = 0

        val owner = FakeLifecycleOwner()
        val observer = AudioBufferLifecycleObserver(
            bufferStateFlow = bufferState,
            scope = this,
            onAppBackgrounded = { backgroundCalls++ },
            isChangingConfigurations = { false },
            idleThresholdMs = 5_000L,
            checkIntervalMs = 500L,
            alertThrottleMs = 5_000L,
            clockMs = { nowMs },
            logWarn = { _, msg -> warnings.add(msg) },
            logInfo = { _, msg -> infos.add(msg) }
        )

        owner.registry.addObserver(observer)
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        runCurrent()

        // 4.5s elapsed -> should NOT fire diagnostic yet
        nowMs = 5_500L
        advanceTimeBy(4_500L)
        runCurrent()
        assertTrue("Must not emit warning at <=5000ms idle", warnings.isEmpty())

        // 5.5s elapsed -> >5000ms idle with mic active, must emit diagnostic log
        nowMs = 6_500L
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(1, warnings.size)
        assertTrue(warnings.first().contains("Captura ociosa"))
        assertTrue(warnings.first().contains("engine=GEMINI_LIVE"))

        // When buffers resume, logs recovery info
        nowMs = 7_000L
        bufferState.value = bufferState.value.copy(
            bufferCount = 4L,
            lastBufferTimestampMs = 7_000L
        )
        runCurrent()
        assertEquals(1, infos.size)
        assertTrue(infos.first().contains("Captura retomada"))

        observer.stopMonitoring()
        assertEquals(0, backgroundCalls)
    }

    @Test
    fun `does not emit diagnostic warning when buffers arrive continuously`() = runTest {
        var nowMs = 1_000L
        val bufferState = MutableStateFlow(
            AudioBufferMonitorState(
                isMicActive = true,
                engine = "NATIVE_MLKIT",
                bufferCount = 1L,
                lastBufferTimestampMs = 1_000L,
                lastActivitySource = "onRmsChanged"
            )
        )
        val warnings = mutableListOf<String>()

        val owner = FakeLifecycleOwner()
        val observer = AudioBufferLifecycleObserver(
            bufferStateFlow = bufferState,
            scope = this,
            onAppBackgrounded = {},
            isChangingConfigurations = { false },
            clockMs = { nowMs },
            logWarn = { _, msg -> warnings.add(msg) }
        )

        owner.registry.addObserver(observer)
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        runCurrent()

        // Simulate buffer updates every 2 seconds for 10 seconds total
        repeat(5) { step ->
            nowMs += 2_000L
            advanceTimeBy(2_000L)
            bufferState.value = bufferState.value.copy(
                bufferCount = (step + 2).toLong(),
                lastBufferTimestampMs = nowMs
            )
            runCurrent()
        }

        assertTrue("No idle warnings should be emitted when buffers flow normally", warnings.isEmpty())
        observer.stopMonitoring()
    }

    @Test
    fun `onStop stops monitoring and respects configuration change flag`() = runTest {
        var nowMs = 1_000L
        var isRotating = true
        var backgroundCalls = 0
        val warnings = mutableListOf<String>()
        val bufferState = MutableStateFlow(
            AudioBufferMonitorState(
                isMicActive = true,
                engine = "GEMINI_LIVE",
                bufferCount = 1L,
                lastBufferTimestampMs = 1_000L
            )
        )

        val owner = FakeLifecycleOwner()
        val observer = AudioBufferLifecycleObserver(
            bufferStateFlow = bufferState,
            scope = this,
            onAppBackgrounded = { backgroundCalls++ },
            isChangingConfigurations = { isRotating },
            clockMs = { nowMs },
            logWarn = { _, msg -> warnings.add(msg) }
        )

        owner.registry.addObserver(observer)
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        runCurrent()

        // ON_STOP during rotation: stops monitor, does NOT trigger onAppBackgrounded
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        runCurrent()
        assertEquals(0, backgroundCalls)

        // Advance time well past 5s while UI is stopped -> must NOT log while stopped
        nowMs = 15_000L
        advanceTimeBy(10_000L)
        runCurrent()
        assertTrue(warnings.isEmpty())

        // Restart UI, then ON_STOP without rotation -> triggers onAppBackgrounded
        isRotating = false
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        runCurrent()
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        runCurrent()
        assertEquals(1, backgroundCalls)
    }
}
