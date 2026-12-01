package com.example.ui.components

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.TranslationMode
import com.example.data.model.TranslationStatus
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class MicHapticFeedback(val durationMs: Long, val amplitude: Int) {
    HOLD_START(durationMs = 20L, amplitude = 75),
    MODE_SWITCH_SOFT(durationMs = 16L, amplitude = 60),
    LOCK_CONFIRMED(durationMs = 60L, amplitude = 235),
    RELEASE_STOP(durationMs = 28L, amplitude = 115)
}

@Composable
fun CentralOrbButton(
    status: TranslationStatus,
    mode: TranslationMode,
    amplitude: Float,
    isContinuousLocked: Boolean = false,
    quickTapHintVisible: Boolean = false,
    hasMicPermission: Boolean = true,
    onRequestMicPermission: () -> Unit = {},
    onToggleContinuous: () -> Unit,
    onStartPushToTalk: () -> Unit,
    onStopPushToTalk: () -> Unit,
    onLockContinuous: () -> Unit = onToggleContinuous,
    onStopContinuous: () -> Unit = onToggleContinuous,
    onQuickTap: () -> Unit = {},
    onSelectMode: (TranslationMode) -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onHapticFeedback: (MicHapticFeedback) -> Unit = {},
    onOrbTouchActiveChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isListening = status == TranslationStatus.LISTENING
    val isSpeaking = status == TranslationStatus.SPEAKING
    val isTranslating = status == TranslationStatus.TRANSLATING

    // Isolated gesture tracking states:
    // - isHoldingActive: finger held past hold delay (or deliberate drag started) -> Walkie-Talkie active
    // - isDraggingToLock: upward displacement strictly passed drag slop with vertical dominance
    // - dragProgress: 0f..1f progress from drag slop to lock trigger threshold
    var isHoldingActive by remember { mutableStateOf(false) }
    var isDraggingToLock by remember { mutableStateOf(false) }
    var isOrbPointerDown by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }

    // Unscaled hit-box coordinates for root-relative delta math (immune to orb pulse scale or layout shifts)
    var orbCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    // Keep latest state and callbacks inside pointerInput(Unit) so recomposition NEVER cancels an active gesture
    val currentIsContinuousLocked by rememberUpdatedState(isContinuousLocked)
    val currentHasMicPermission by rememberUpdatedState(hasMicPermission)
    val currentOnRequestMicPermission by rememberUpdatedState(onRequestMicPermission)
    val currentOnStartPushToTalk by rememberUpdatedState(onStartPushToTalk)
    val currentOnStopPushToTalk by rememberUpdatedState(onStopPushToTalk)
    val currentOnLockContinuous by rememberUpdatedState(onLockContinuous)
    val currentOnStopContinuous by rememberUpdatedState(onStopContinuous)
    val currentOnQuickTap by rememberUpdatedState(onQuickTap)
    val currentOnHapticFeedback by rememberUpdatedState(onHapticFeedback)
    val currentOnOrbTouchActiveChanged by rememberUpdatedState(onOrbTouchActiveChanged)

    LaunchedEffect(isOrbPointerDown, isHoldingActive, isDraggingToLock) {
        currentOnOrbTouchActiveChanged(isOrbPointerDown || isHoldingActive || isDraggingToLock)
    }
    DisposableEffect(Unit) {
        onDispose { currentOnOrbTouchActiveChanged(false) }
    }

    // Differentiated haptic feedback: subtle pulse when alternating hold/drag, firm click when lock triggers
    fun triggerHaptic(cue: MicHapticFeedback) {
        currentOnHapticFeedback(cue)
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val effectiveAmplitude = if (vibrator.hasAmplitudeControl()) {
                        cue.amplitude
                    } else {
                        VibrationEffect.DEFAULT_AMPLITUDE
                    }
                    vibrator.vibrate(VibrationEffect.createOneShot(cue.durationMs, effectiveAmplitude))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(cue.durationMs)
                }
            }
        } catch (_: Throwable) {}
    }

    // Dynamic multi-layer animated wave rings & pulses
    val infiniteTransition = rememberInfiniteTransition(label = "orb_waves")

    // Wave 1
    val waveScale1 by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = EaseOutQuad),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_scale_1"
    )
    val waveAlpha1 by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = EaseOutQuad),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_alpha_1"
    )

    // Wave 2 (delayed phase)
    val waveScale2 by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, delayMillis = 300, easing = EaseOutQuad),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_scale_2"
    )
    val waveAlpha2 by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, delayMillis = 300, easing = EaseOutQuad),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_alpha_2"
    )

    // Live recording badge blink
    val liveBlinkAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live_blink"
    )

    val orbColor by animateColorAsState(
        targetValue = when {
            isListening -> StatusGreen
            isTranslating -> MaterialTheme.colorScheme.primary
            isSpeaking -> AppleBlue
            status == TranslationStatus.ERROR -> StatusRed
            else -> MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(300),
        label = "orb_color"
    )

    val isNearLock = dragProgress >= 0.85f

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Fixed-height status/hint/lock slot prevents vertical layout jumps while touching the orb
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(bottom = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            // 1. Animated Drag-to-Lock Rail (only after passing strict upward drag slop)
            androidx.compose.animation.AnimatedVisibility(
                visible = isDraggingToLock && !isContinuousLocked,
                enter = fadeIn(tween(150)) + slideInVertically(initialOffsetY = { 16 }),
                exit = fadeOut(tween(150)) + slideOutVertically(targetOffsetY = { 16 })
            ) {
                val railBgColor = if (isNearLock) StatusGreen.copy(alpha = 0.28f) else Color(0xFF1B2230).copy(alpha = 0.95f)
                val railBorderColor = if (isNearLock) StatusGreen else Color.White.copy(alpha = 0.28f)
                val lockTint = if (isNearLock) StatusGreen else AppleBlue

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = railBgColor,
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, railBorderColor),
                    modifier = Modifier.testTag("lock_drag_indicator")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isNearLock) Icons.Default.Lock else Icons.Outlined.Lock,
                            contentDescription = "Arraste para travar",
                            tint = lockTint,
                            modifier = Modifier
                                .size(18.dp)
                                .scale(1f + (dragProgress * 0.25f))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowUp,
                            contentDescription = null,
                            tint = lockTint.copy(alpha = 0.85f),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isNearLock) "Quase travado… ↑" else "Arraste para travar",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        )
                    }
                }
            }

            // 2. Continuous Mode Locked Badge
            androidx.compose.animation.AnimatedVisibility(
                visible = isContinuousLocked && !isDraggingToLock,
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(200))
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = StatusGreen.copy(alpha = 0.2f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StatusGreen.copy(alpha = 0.55f)),
                    modifier = Modifier.testTag("continuous_locked_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Microfone Travado",
                            tint = StatusGreen,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Modo Contínuo Travado • Toque para parar",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = StatusGreen,
                                fontSize = 12.sp
                            )
                        )
                    }
                }
            }

            // 3. Quick Tap Hint Pill
            androidx.compose.animation.AnimatedVisibility(
                visible = quickTapHintVisible && !isDraggingToLock && !isContinuousLocked && !isHoldingActive,
                enter = fadeIn(tween(150)) + slideInVertically(initialOffsetY = { 16 }),
                exit = fadeOut(tween(200)) + slideOutVertically(targetOffsetY = { -16 })
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF1B2230),
                    border = androidx.compose.foundation.BorderStroke(1.dp, AppleBlue.copy(alpha = 0.55f)),
                    modifier = Modifier.testTag("quick_tap_hint_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = AppleBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Segure para falar ou arraste para travar",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                fontSize = 12.sp
                            )
                        )
                    }
                }
            }

            // 4. Active Voice Capture Indicator Pill (Walkie-Talkie Holding)
            androidx.compose.animation.AnimatedVisibility(
                visible = (isListening || isHoldingActive) && !isDraggingToLock && !isContinuousLocked,
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(200))
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StatusGreen.copy(alpha = 0.18f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StatusGreen.copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("listening_pulse_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(StatusGreen.copy(alpha = liveBlinkAlpha))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Voz ativa • Solte para traduzir",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = StatusGreen,
                                fontSize = 12.sp
                            )
                        )
                    }
                }
            }
        }

        // Main Action Area: Large Mic Orb (Strictly Centered & Free)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            // Center Large Mic Orb with Audio Wave Visualizer & Isolated Hold / Drag-to-Lock Gestures
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(144.dp)
                    .clipToBounds(),
                contentAlignment = Alignment.Center
            ) {
                // Outer ripple wave 2 (wider, safely constrained)
                if (isListening) {
                    val safeWave2Scale = (waveScale2 + (amplitude * 0.25f)).coerceIn(1.0f, 1.25f)
                    val safeWave1Scale = (waveScale1 + (amplitude * 0.18f)).coerceIn(1.0f, 1.15f)
                    val safeAuraScale = (1f + (amplitude * 0.12f)).coerceIn(1.0f, 1.10f)

                    Box(
                        modifier = Modifier
                            .size(105.dp)
                            .scale(safeWave2Scale)
                            .clip(CircleShape)
                            .background(orbColor.copy(alpha = waveAlpha2))
                    )
                    // Outer ripple wave 1
                    Box(
                        modifier = Modifier
                            .size(100.dp)
                            .scale(safeWave1Scale)
                            .clip(CircleShape)
                            .background(orbColor.copy(alpha = waveAlpha1))
                    )
                    // Inner aura glow
                    Box(
                        modifier = Modifier
                            .size(112.dp)
                            .scale(safeAuraScale)
                            .clip(CircleShape)
                            .background(orbColor.copy(alpha = 0.22f))
                    )
                }

                // Core orb button scale responds smoothly to voice amplitude
                val orbScale = if (isListening) 1f + (amplitude * 0.12f).coerceIn(0f, 0.18f) else 1f

                // Unscaled hit-box holds pointerInput(Unit) so amplitude scaling never alters touch coordinates
                Box(
                    modifier = Modifier
                        .testTag("central_orb_action_button")
                        .size(92.dp)
                        .onGloballyPositioned { orbCoordinates = it }
                        .pointerInput(Unit) {
                            // Strict slop thresholds isolating Tap, Hold, and Drag-to-Lock
                            val holdTimeoutMs = 180L
                            val dragActivationSlopPx = maxOf(viewConfiguration.touchSlop * 2.5f, 28.dp.toPx())
                            val lockThresholdPx = 80.dp.toPx()

                            fun toRoot(localOffset: Offset): Offset {
                                val coords = orbCoordinates
                                return if (coords != null && coords.isAttached) {
                                    coords.localToRoot(localOffset)
                                } else {
                                    localOffset
                                }
                            }

                            awaitPointerEventScope {
                                while (true) {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()
                                    isOrbPointerDown = true

                                    // 1. If already locked in continuous mode, wait for tap release to stop recording
                                    if (currentIsContinuousLocked) {
                                        try {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == down.id }
                                                if (change == null || !change.pressed) {
                                                    break
                                                }
                                                change.consume()
                                            }
                                            triggerHaptic(MicHapticFeedback.RELEASE_STOP)
                                            currentOnStopContinuous()
                                        } finally {
                                            isOrbPointerDown = false
                                        }
                                        continue
                                    }

                                    // 2. If mic permission is not granted yet, wait for release and request permission only
                                    if (!currentHasMicPermission) {
                                        try {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == down.id }
                                                if (change == null || !change.pressed) {
                                                    break
                                                }
                                                change.consume()
                                            }
                                            currentOnRequestMicPermission()
                                        } finally {
                                            isOrbPointerDown = false
                                        }
                                        continue
                                    }

                                    // 3. Idle -> Isolated state machine:
                                    //    - Tap (< 180ms & within drag slop) -> Quick tap hint
                                    //    - Hold (>= 180ms) -> Walkie-Talkie active while pressed
                                    //    - Drag Up (>= dragActivationSlopPx with vertical dominance) -> Drag-to-Lock track
                                    //    - Drag Up (>= lockThresholdPx) -> Lock Continuous mode
                                    val startRootPos = toRoot(down.position)
                                    var holdActivated = false
                                    var dragActivated = false
                                    var lockedThisGesture = false
                                    var gestureFinished = false

                                    val holdStartJob = coroutineScope.launch {
                                        delay(holdTimeoutMs)
                                        if (!gestureFinished && !holdActivated) {
                                            holdActivated = true
                                            isHoldingActive = true
                                            triggerHaptic(MicHapticFeedback.HOLD_START)
                                            currentOnStartPushToTalk()
                                        }
                                    }

                                    try {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id }
                                            if (change == null || !change.pressed) {
                                                gestureFinished = true
                                                holdStartJob.cancel()
                                                isHoldingActive = false
                                                isDraggingToLock = false
                                                dragProgress = 0f

                                                if (lockedThisGesture) {
                                                    // Locked into continuous mode: keep listening!
                                                } else if (!holdActivated) {
                                                    // Released quickly without holding or crossing drag slop -> Quick tap hint
                                                    currentOnQuickTap()
                                                } else {
                                                    // Walkie-Talkie release: stop capturing and translate
                                                    triggerHaptic(MicHapticFeedback.RELEASE_STOP)
                                                    currentOnStopPushToTalk()
                                                }
                                                break
                                            } else {
                                                val currentRootPos = toRoot(change.position)
                                                val totalDelta = currentRootPos - startRootPos
                                                val upwardDistance = (-totalDelta.y).coerceAtLeast(0f)
                                                val horizontalDistance = abs(totalDelta.x)
                                                val isPredominantlyUpward = upwardDistance > horizontalDistance * 1.25f

                                                if (!dragActivated) {
                                                    if (upwardDistance >= dragActivationSlopPx && isPredominantlyUpward) {
                                                        dragActivated = true
                                                        isDraggingToLock = true
                                                        // Soft haptic when alternating from hold to drag-to-lock track
                                                        triggerHaptic(MicHapticFeedback.MODE_SWITCH_SOFT)

                                                        // If user deliberately swiped up past slop before holdTimeoutMs, activate PTT too
                                                        if (!holdActivated) {
                                                            holdActivated = true
                                                            holdStartJob.cancel()
                                                            isHoldingActive = true
                                                            currentOnStartPushToTalk()
                                                        }
                                                    }
                                                } else {
                                                    // If user slides back below drag slop before locking, cancel drag state cleanly
                                                    if (upwardDistance < dragActivationSlopPx * 0.75f || !isPredominantlyUpward) {
                                                        dragActivated = false
                                                        isDraggingToLock = false
                                                        dragProgress = 0f
                                                        // Soft haptic when returning from drag back to hold mode
                                                        triggerHaptic(MicHapticFeedback.MODE_SWITCH_SOFT)
                                                    }
                                                }

                                                if (dragActivated && !lockedThisGesture) {
                                                    val effectiveDrag = (upwardDistance - dragActivationSlopPx).coerceAtLeast(0f)
                                                    val dragSpan = (lockThresholdPx - dragActivationSlopPx).coerceAtLeast(1f)
                                                    dragProgress = (effectiveDrag / dragSpan).coerceIn(0f, 1f)

                                                    if (upwardDistance >= lockThresholdPx && isPredominantlyUpward) {
                                                        lockedThisGesture = true
                                                        isDraggingToLock = false
                                                        isHoldingActive = false
                                                        dragProgress = 1f
                                                        // Firm haptic at the exact moment microphone locks & animated lock badge appears
                                                        triggerHaptic(MicHapticFeedback.LOCK_CONFIRMED)
                                                        currentOnLockContinuous()
                                                    }
                                                }

                                                change.consume()
                                            }
                                        }
                                    } finally {
                                        val abortedDuringActiveHold = !gestureFinished && holdActivated && !lockedThisGesture
                                        gestureFinished = true
                                        holdStartJob.cancel()
                                        isOrbPointerDown = false
                                        isHoldingActive = false
                                        isDraggingToLock = false
                                        dragProgress = 0f
                                        if (abortedDuringActiveHold) {
                                            currentOnStopPushToTalk()
                                        }
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    // Visual scaled orb inside the fixed hit-box
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .scale(orbScale)
                            .shadow(
                                elevation = if (isListening) 24.dp else 10.dp,
                                shape = CircleShape,
                                spotColor = orbColor.copy(alpha = 0.65f)
                            )
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        orbColor,
                                        orbColor.copy(alpha = 0.85f)
                                    )
                                )
                            )
                            .border(
                                width = if (isListening) 2.5.dp else 1.8.dp,
                                color = Color.White.copy(alpha = if (isListening) 0.6f else 0.35f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isListening) {
                            // Dancing Audio Equalizer Waveform inside the active orb
                            AudioWaveformEqualizer(
                                amplitude = amplitude,
                                modifier = Modifier
                                    .testTag("audio_waveform_indicator")
                                    .size(48.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Botão de Ação do Microfone",
                                tint = Color.White,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }
                }
            }
        }

        // Subtitle status prompt (High-contrast emerald green for WCAG AAA compliance)
        Text(
            text = when {
                isListening && isContinuousLocked -> "Gravando continuamente • Toque para parar"
                isListening -> "Solte para traduzir • Arraste ↑ para travar"
                else -> "segure/arraste 🔒"
            },
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                color = if (isListening) Color(0xFF4ADE80) else Color.White.copy(alpha = 0.78f),
                fontWeight = if (isListening) FontWeight.Bold else FontWeight.Medium
            ),
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

/**
 * 5-bar live audio equalizer waveform that responds in real-time to microphone amplitude and speech.
 */
@Composable
private fun AudioWaveformEqualizer(
    amplitude: Float,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "waveform_anim")

    // Wave multipliers for varied natural motion across the 5 bars
    val wave1 by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(350, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "w1"
    )
    val wave2 by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "w2"
    )
    val wave3 by infiniteTransition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(300, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "w3"
    )
    val wave4 by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(480, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "w4"
    )
    val wave5 by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(380, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "w5"
    )

    val factors = listOf(wave1, wave2, wave3, wave4, wave5)
    val baseHeights = listOf(14.dp, 24.dp, 34.dp, 22.dp, 12.dp)

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        factors.forEachIndexed { index, factor ->
            val dynamicHeight = (baseHeights[index] * factor) + (28.dp * amplitude)
            Box(
                modifier = Modifier
                    .width(4.5.dp)
                    .height(dynamicHeight.coerceIn(8.dp, 40.dp))
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White)
            )
        }
    }
}
