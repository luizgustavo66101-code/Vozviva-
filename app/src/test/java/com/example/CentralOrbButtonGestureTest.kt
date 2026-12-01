package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.example.data.model.TranslationMode
import com.example.data.model.TranslationStatus
import com.example.ui.components.CentralOrbButton
import com.example.ui.components.MicHapticFeedback
import com.example.ui.theme.VozVivaTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CentralOrbButtonGestureTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `quick tap triggers quickTap hint without starting push to talk`() {
        var pttStarted = 0
        var pttStopped = 0
        var quickTapped = 0

        composeTestRule.setContent {
            VozVivaTheme {
                CentralOrbButton(
                    status = TranslationStatus.IDLE,
                    mode = TranslationMode.CONTINUOUS,
                    amplitude = 0f,
                    isContinuousLocked = false,
                    hasMicPermission = true,
                    onToggleContinuous = {},
                    onStartPushToTalk = { pttStarted++ },
                    onStopPushToTalk = { pttStopped++ },
                    onQuickTap = { quickTapped++ },
                    onOpenHistory = {},
                    onOpenSettings = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("central_orb_action_button").performTouchInput {
            down(center)
            advanceEventTime(60L)
            up()
        }
        composeTestRule.waitForIdle()

        assertEquals("Quick tap must not start PTT", 0, pttStarted)
        assertEquals("Quick tap must not call stop PTT", 0, pttStopped)
        assertEquals("Quick tap must trigger hint", 1, quickTapped)
    }

    @Test
    fun `hold and release stops push to talk even when status changes to LISTENING`() {
        var status by mutableStateOf(TranslationStatus.IDLE)
        var mode by mutableStateOf(TranslationMode.CONTINUOUS)
        var isLocked by mutableStateOf(false)
        var pttStarted = 0
        var pttStopped = 0
        var lockCount = 0

        composeTestRule.setContent {
            VozVivaTheme {
                CentralOrbButton(
                    status = status,
                    mode = mode,
                    amplitude = 0f,
                    isContinuousLocked = isLocked,
                    hasMicPermission = true,
                    onToggleContinuous = {},
                    onStartPushToTalk = {
                        pttStarted++
                        mode = TranslationMode.WALKIE_TALKIE
                        status = TranslationStatus.LISTENING
                    },
                    onStopPushToTalk = {
                        pttStopped++
                        status = TranslationStatus.IDLE
                    },
                    onLockContinuous = {
                        lockCount++
                        isLocked = true
                        mode = TranslationMode.CONTINUOUS
                        status = TranslationStatus.LISTENING
                    },
                    onOpenHistory = {},
                    onOpenSettings = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("central_orb_action_button").performTouchInput {
            down(center)
        }
        composeTestRule.mainClock.advanceTimeBy(250L)
        composeTestRule.waitForIdle()

        assertEquals("Hold should start PTT", 1, pttStarted)
        assertEquals("Should still be listening while held", TranslationStatus.LISTENING, status)
        assertEquals("Should not lock without dragging", 0, lockCount)

        composeTestRule.onNodeWithTag("central_orb_action_button").performTouchInput {
            up()
        }
        composeTestRule.waitForIdle()

        assertEquals("Releasing hold must stop PTT", 1, pttStopped)
        assertEquals("Status must return to IDLE after release", TranslationStatus.IDLE, status)
        assertFalse("Must not stay locked", isLocked)
    }

    @Test
    fun `hold and drag up locks continuous mode and subsequent tap stops it`() {
        var status by mutableStateOf(TranslationStatus.IDLE)
        var mode by mutableStateOf(TranslationMode.CONTINUOUS)
        var isLocked by mutableStateOf(false)
        var pttStopped = 0
        var lockCount = 0
        var stopContinuousCount = 0

        composeTestRule.setContent {
            VozVivaTheme {
                CentralOrbButton(
                    status = status,
                    mode = mode,
                    amplitude = 0f,
                    isContinuousLocked = isLocked,
                    hasMicPermission = true,
                    onToggleContinuous = {},
                    onStartPushToTalk = {
                        mode = TranslationMode.WALKIE_TALKIE
                        status = TranslationStatus.LISTENING
                    },
                    onStopPushToTalk = {
                        pttStopped++
                        status = TranslationStatus.IDLE
                    },
                    onLockContinuous = {
                        lockCount++
                        isLocked = true
                        mode = TranslationMode.CONTINUOUS
                        status = TranslationStatus.LISTENING
                    },
                    onStopContinuous = {
                        stopContinuousCount++
                        isLocked = false
                        status = TranslationStatus.IDLE
                    },
                    onOpenHistory = {},
                    onOpenSettings = {}
                )
            }
        }

        // Drag up smoothly from center
        composeTestRule.onNodeWithTag("central_orb_action_button").performTouchInput {
            swipeUp(
                startY = centerY,
                endY = centerY - 250f,
                durationMillis = 300L
            )
        }
        composeTestRule.waitForIdle()

        assertEquals("Drag up must lock continuous mode", 1, lockCount)
        assertTrue("Continuous must stay locked after finger release", isLocked)
        assertEquals("Status must stay LISTENING after lock", TranslationStatus.LISTENING, status)
        assertEquals("Must not call stopPushToTalk when locked", 0, pttStopped)

        // Tap once to stop continuous mode
        composeTestRule.onNodeWithTag("central_orb_action_button").performTouchInput {
            down(center)
            advanceEventTime(50L)
            up()
        }
        composeTestRule.waitForIdle()

        assertEquals("Tap when locked must stop continuous mode", 1, stopContinuousCount)
        assertFalse("Must unlock after stopping", isLocked)
        assertEquals("Status must return to IDLE", TranslationStatus.IDLE, status)
    }

    @Test
    fun `jittery quick tap within drag slop triggers quickTap without starting hold or lock`() {
        var pttStarted = 0
        var pttStopped = 0
        var lockCount = 0
        var quickTapped = 0

        composeTestRule.setContent {
            VozVivaTheme {
                CentralOrbButton(
                    status = TranslationStatus.IDLE,
                    mode = TranslationMode.CONTINUOUS,
                    amplitude = 0f,
                    isContinuousLocked = false,
                    hasMicPermission = true,
                    onToggleContinuous = {},
                    onStartPushToTalk = { pttStarted++ },
                    onStopPushToTalk = { pttStopped++ },
                    onLockContinuous = { lockCount++ },
                    onQuickTap = { quickTapped++ },
                    onOpenHistory = {},
                    onOpenSettings = {}
                )
            }
        }

        // Quick tap with 18f upward finger roll (< 28dp strict drag slop)
        composeTestRule.onNodeWithTag("central_orb_action_button").performTouchInput {
            down(center)
            advanceEventTime(40L)
            moveTo(Offset(center.x, center.y - 18f))
            advanceEventTime(40L)
            up()
        }
        composeTestRule.waitForIdle()

        assertEquals("Imprecise quick tap must not start PTT", 0, pttStarted)
        assertEquals("Imprecise quick tap must not stop PTT", 0, pttStopped)
        assertEquals("Imprecise quick tap must not lock", 0, lockCount)
        assertEquals("Imprecise quick tap must trigger hint", 1, quickTapped)
    }

    @Test
    fun `hold with small wobble below drag slop stays walkie talkie and does not show drag lock`() {
        var status by mutableStateOf(TranslationStatus.IDLE)
        var pttStarted = 0
        var pttStopped = 0
        var lockCount = 0

        composeTestRule.setContent {
            VozVivaTheme {
                CentralOrbButton(
                    status = status,
                    mode = TranslationMode.WALKIE_TALKIE,
                    amplitude = 0f,
                    isContinuousLocked = false,
                    hasMicPermission = true,
                    onToggleContinuous = {},
                    onStartPushToTalk = {
                        pttStarted++
                        status = TranslationStatus.LISTENING
                    },
                    onStopPushToTalk = {
                        pttStopped++
                        status = TranslationStatus.IDLE
                    },
                    onLockContinuous = { lockCount++ },
                    onOpenHistory = {},
                    onOpenSettings = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("central_orb_action_button").performTouchInput {
            down(center)
        }
        composeTestRule.mainClock.advanceTimeBy(250L)
        composeTestRule.waitForIdle()

        // Slight 20f upward wobble while holding
        composeTestRule.onNodeWithTag("central_orb_action_button").performTouchInput {
            moveTo(Offset(center.x + 4f, center.y - 20f))
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("lock_drag_indicator").assertDoesNotExist()
        assertEquals(1, pttStarted)
        assertEquals(0, lockCount)

        composeTestRule.onNodeWithTag("central_orb_action_button").performTouchInput {
            up()
        }
        composeTestRule.waitForIdle()

        assertEquals(1, pttStopped)
        assertEquals(0, lockCount)
        assertEquals(TranslationStatus.IDLE, status)
    }

    @Test
    fun `sub-threshold upward drag shows lock indicator but stops cleanly on release without locking`() {
        var status by mutableStateOf(TranslationStatus.IDLE)
        var pttStarted = 0
        var pttStopped = 0
        var lockCount = 0

        composeTestRule.setContent {
            VozVivaTheme {
                CentralOrbButton(
                    status = status,
                    mode = TranslationMode.WALKIE_TALKIE,
                    amplitude = 0f,
                    isContinuousLocked = false,
                    hasMicPermission = true,
                    onToggleContinuous = {},
                    onStartPushToTalk = {
                        pttStarted++
                        status = TranslationStatus.LISTENING
                    },
                    onStopPushToTalk = {
                        pttStopped++
                        status = TranslationStatus.IDLE
                    },
                    onLockContinuous = { lockCount++ },
                    onOpenHistory = {},
                    onOpenSettings = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("central_orb_action_button").performTouchInput {
            down(center)
        }
        composeTestRule.mainClock.advanceTimeBy(220L)

        // Move 45f up: past 28dp drag slop, below 80dp lock threshold
        composeTestRule.onNodeWithTag("central_orb_action_button").performTouchInput {
            moveTo(Offset(center.x, center.y - 45f))
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("lock_drag_indicator").assertExists()
        assertEquals(0, lockCount)

        composeTestRule.onNodeWithTag("central_orb_action_button").performTouchInput {
            up()
        }
        composeTestRule.waitForIdle()

        assertEquals(1, pttStarted)
        assertEquals(1, pttStopped)
        assertEquals(0, lockCount)
        assertEquals(TranslationStatus.IDLE, status)
    }

    @Test
    fun `predominantly horizontal drift does not trigger drag lock`() {
        var status by mutableStateOf(TranslationStatus.IDLE)
        var pttStopped = 0
        var lockCount = 0

        composeTestRule.setContent {
            VozVivaTheme {
                CentralOrbButton(
                    status = status,
                    mode = TranslationMode.WALKIE_TALKIE,
                    amplitude = 0f,
                    isContinuousLocked = false,
                    hasMicPermission = true,
                    onToggleContinuous = {},
                    onStartPushToTalk = { status = TranslationStatus.LISTENING },
                    onStopPushToTalk = {
                        pttStopped++
                        status = TranslationStatus.IDLE
                    },
                    onLockContinuous = { lockCount++ },
                    onOpenHistory = {},
                    onOpenSettings = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("central_orb_action_button").performTouchInput {
            down(center)
        }
        composeTestRule.mainClock.advanceTimeBy(220L)

        // Large horizontal drift (120f) with moderate upward drift (85f): 85 is NOT > 120 * 1.25
        composeTestRule.onNodeWithTag("central_orb_action_button").performTouchInput {
            moveTo(Offset(center.x + 120f, center.y - 85f))
            up()
        }
        composeTestRule.waitForIdle()

        assertEquals("Horizontal-dominant drift must never lock", 0, lockCount)
        assertEquals("Release after horizontal drift must stop PTT", 1, pttStopped)
        assertEquals(TranslationStatus.IDLE, status)
    }

    @Test
    fun `haptic feedback fires softly when toggling hold and drag and firmly when locking mic`() {
        var status by mutableStateOf(TranslationStatus.IDLE)
        var isLocked by mutableStateOf(false)
        val haptics = mutableListOf<MicHapticFeedback>()

        composeTestRule.setContent {
            VozVivaTheme {
                CentralOrbButton(
                    status = status,
                    mode = TranslationMode.CONTINUOUS,
                    amplitude = 0f,
                    isContinuousLocked = isLocked,
                    hasMicPermission = true,
                    onToggleContinuous = {},
                    onStartPushToTalk = { status = TranslationStatus.LISTENING },
                    onStopPushToTalk = { status = TranslationStatus.IDLE },
                    onLockContinuous = {
                        isLocked = true
                        status = TranslationStatus.LISTENING
                    },
                    onHapticFeedback = { haptics.add(it) },
                    onOpenHistory = {},
                    onOpenSettings = {}
                )
            }
        }

        // Hold past 180ms -> HOLD_START soft haptic
        composeTestRule.onNodeWithTag("central_orb_action_button").performTouchInput {
            down(center)
        }
        composeTestRule.mainClock.advanceTimeBy(220L)
        composeTestRule.waitForIdle()
        assertEquals(listOf(MicHapticFeedback.HOLD_START), haptics)

        // Drag up past slop -> MODE_SWITCH_SOFT haptic (and animated drag lock indicator appears)
        composeTestRule.onNodeWithTag("central_orb_action_button").performTouchInput {
            moveTo(Offset(center.x, center.y - 45f))
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("lock_drag_indicator").assertExists()
        assertEquals(
            listOf(MicHapticFeedback.HOLD_START, MicHapticFeedback.MODE_SWITCH_SOFT),
            haptics
        )

        // Slide back down to hold -> second MODE_SWITCH_SOFT haptic
        composeTestRule.onNodeWithTag("central_orb_action_button").performTouchInput {
            moveTo(Offset(center.x, center.y - 5f))
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("lock_drag_indicator").assertDoesNotExist()
        assertEquals(
            listOf(
                MicHapticFeedback.HOLD_START,
                MicHapticFeedback.MODE_SWITCH_SOFT,
                MicHapticFeedback.MODE_SWITCH_SOFT
            ),
            haptics
        )

        // Drag up past drag slop and then past lock threshold -> MODE_SWITCH_SOFT followed by LOCK_CONFIRMED
        composeTestRule.onNodeWithTag("central_orb_action_button").performTouchInput {
            moveTo(Offset(center.x, center.y - 45f))
            moveTo(Offset(center.x, center.y - 120f))
            up()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("continuous_locked_badge").assertExists()

        assertEquals(
            listOf(
                MicHapticFeedback.HOLD_START,
                MicHapticFeedback.MODE_SWITCH_SOFT,
                MicHapticFeedback.MODE_SWITCH_SOFT,
                MicHapticFeedback.MODE_SWITCH_SOFT,
                MicHapticFeedback.LOCK_CONFIRMED
            ),
            haptics
        )
        assertTrue(
            "Lock haptic must be stronger and longer than mode switch haptic",
            MicHapticFeedback.LOCK_CONFIRMED.amplitude > MicHapticFeedback.MODE_SWITCH_SOFT.amplitude &&
                MicHapticFeedback.LOCK_CONFIRMED.durationMs > MicHapticFeedback.MODE_SWITCH_SOFT.durationMs
        )
    }
}
