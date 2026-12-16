package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AvailableLanguages
import com.example.ui.theme.AppleBlue

data class FullScreenDisplayData(
    val originalText: String,
    val translatedText: String,
    val targetLanguageCode: String
)

private object FullScreenDisplayPalette {
    val DeepBackdrop = Color(0xFF07090D)
    val MarqueeBackdrop = Color(0xFF020306)
    val StageBorder = Color(0x30FFFFFF)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFFA8B3C5)
    val PillSurface = Color(0x660B111C)
    val SubtleControlSurface = Color(0x7A111826)
    val SubtleControlBorder = Color(0x36FFFFFF)
    val ActiveControlSurface = Color(0x8C0A3A6E)
    val ActiveSubtleSurface = Color(0x991E2A3D)
    val ActiveSubtleBorder = Color(0x99FFFFFF)
    val CyanAccent = Color(0xFF69DFFF)
}

@Composable
fun FullScreenCaptionOverlay(
    data: FullScreenDisplayData,
    isSpeakingTts: Boolean,
    onSpeakTranslation: () -> Unit,
    onStopSpeaking: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    isVoiceLiveSupported: Boolean = false,
    isMicListening: Boolean = false,
    onToggleLiveMic: (() -> Unit)? = null
) {
    BackHandler(onBack = onDismiss)

    var isMarqueeEnabled by remember { mutableStateOf(false) }
    var isMarqueePausedByUser by remember { mutableStateOf(false) }
    var isMarqueeTouchHolding by remember { mutableStateOf(false) }
    var marqueeSpeed by remember { mutableStateOf(MarqueeSpeed.NORMAL) }
    var textScale by remember { mutableStateOf(FullScreenTextScale.MEDIUM) }

    val targetLangInfo = remember(data.targetLanguageCode) {
        AvailableLanguages.find(data.targetLanguageCode)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("fullscreen_caption_overlay")
    ) {
        val outerIsLandscape = maxWidth > maxHeight
        val isCompactHeight = maxHeight < 430.dp

        LaunchedEffect(outerIsLandscape) {
            isMarqueeEnabled = outerIsLandscape
            isMarqueePausedByUser = false
            isMarqueeTouchHolding = false
        }

        val isMarqueeActive = isMarqueeEnabled
        val isPlaybackPaused = isMarqueePausedByUser || isMarqueeTouchHolding

        val stageText = remember(data.translatedText, isMarqueeActive) {
            if (isMarqueeActive) {
                data.translatedText.replace(Regex("[\\r\\n]+"), " ").trim()
            } else {
                data.translatedText.trim()
            }
        }

        val stageBrush = remember(isMarqueeActive) {
            if (isMarqueeActive) {
                Brush.verticalGradient(
                    colors = listOf(
                        FullScreenDisplayPalette.MarqueeBackdrop,
                        Color(0xFF04070D),
                        FullScreenDisplayPalette.MarqueeBackdrop
                    )
                )
            } else {
                Brush.verticalGradient(
                    colors = listOf(
                        FullScreenDisplayPalette.DeepBackdrop,
                        Color(0xFF0D121C),
                        FullScreenDisplayPalette.DeepBackdrop
                    )
                )
            }
        }

        // True edge-to-edge full-screen LED stage (zero outer card/margins)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(stageBrush)
                .ledMatrixStageBackdrop(isMarqueeActive = isMarqueeActive)
                .testTag("fullscreen_presentation_stage")
        ) {
            // Main full-bleed stage canvas
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (!isMarqueeActive || stageText.isBlank()) {
                            val horizPad = if (isCompactHeight) 20.dp else 24.dp
                            Modifier.padding(
                                start = horizPad,
                                end = horizPad,
                                top = if (isCompactHeight) 66.dp else 78.dp,
                                bottom = when {
                                    isMarqueeActive -> 74.dp
                                    data.originalText.isNotBlank() && !isCompactHeight -> 148.dp
                                    data.originalText.isNotBlank() -> 118.dp
                                    else -> 88.dp
                                }
                            )
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                val availableWidthPx = constraints.maxWidth
                val availableHeightPx = constraints.maxHeight

                when {
                    stageText.isBlank() -> {
                        LiveEmptyPrompt(
                            isMicListening = isMicListening,
                            isVoiceLiveSupported = isVoiceLiveSupported
                        )
                    }
                    isMarqueeActive -> {
                        SmoothLiveMarqueeCaption(
                            text = stageText,
                            textScale = textScale,
                            marqueeSpeed = marqueeSpeed,
                            isPaused = isMarqueePausedByUser,
                            availableWidthPx = availableWidthPx,
                            availableHeightPx = availableHeightPx,
                            onTouchHoldingChange = { holding -> isMarqueeTouchHolding = holding },
                            onTapTogglePause = { isMarqueePausedByUser = !isMarqueePausedByUser }
                        )
                    }
                    else -> {
                        AutoFitStaticCaption(
                            text = stageText,
                            textScale = textScale,
                            availableWidthPx = availableWidthPx,
                            availableHeightPx = availableHeightPx,
                            isMicListening = isMicListening
                        )
                    }
                }
            }

            // Floating translucent Top HUD (status bar & cutout safe insets only on HUD)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StageLanguageAndLivePill(
                        flagEmoji = targetLangInfo.flagEmoji,
                        languageName = targetLangInfo.nativeName.ifBlank { targetLangInfo.displayName },
                        isMicListening = isMicListening
                    )

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isMarqueeActive) {
                            FullScreenDisplayPalette.ActiveControlSurface
                        } else {
                            FullScreenDisplayPalette.PillSurface
                        },
                        border = BorderStroke(
                            0.8.dp,
                            if (isMarqueeActive) {
                                AppleBlue.copy(alpha = 0.72f)
                            } else {
                                FullScreenDisplayPalette.StageBorder
                            }
                        ),
                        onClick = {
                            isMarqueeEnabled = !isMarqueeEnabled
                            isMarqueePausedByUser = false
                            isMarqueeTouchHolding = false
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("fullscreen_marquee_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SwapHoriz,
                                contentDescription = stringResource(R.string.fullscreen_display_marquee_desc),
                                tint = if (isMarqueeActive) {
                                    FullScreenDisplayPalette.CyanAccent
                                } else {
                                    FullScreenDisplayPalette.TextPrimary
                                },
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.fullscreen_display_marquee_label),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = if (isMarqueeActive) {
                                        FullScreenDisplayPalette.CyanAccent
                                    } else {
                                        FullScreenDisplayPalette.TextPrimary
                                    }
                                )
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnimatedVisibility(
                        visible = isMarqueeActive && stageText.isNotBlank() && isPlaybackPaused,
                        enter = fadeIn(tween(120)),
                        exit = fadeOut(tween(150))
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0x991C273A),
                            border = BorderStroke(0.8.dp, FullScreenDisplayPalette.CyanAccent.copy(alpha = 0.65f)),
                            modifier = Modifier.testTag("fullscreen_marquee_status_badge")
                        ) {
                            Text(
                                text = stringResource(
                                    if (isMarqueeTouchHolding) R.string.fullscreen_marquee_holding_badge
                                    else R.string.fullscreen_marquee_paused_badge
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = FullScreenDisplayPalette.CyanAccent,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.5.sp
                                ),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(FullScreenDisplayPalette.PillSurface)
                            .testTag("fullscreen_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.fullscreen_display_close_desc),
                            tint = FullScreenDisplayPalette.TextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Floating translucent Bottom HUD (navigation bar safe insets only on HUD)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isMarqueeActive && data.originalText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = FullScreenDisplayPalette.PillSurface,
                        border = BorderStroke(0.75.dp, FullScreenDisplayPalette.StageBorder),
                        modifier = Modifier.widthIn(max = 620.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (!isCompactHeight) {
                                Text(
                                    text = stringResource(R.string.fullscreen_display_original_label),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = FullScreenDisplayPalette.TextSecondary.copy(alpha = 0.78f),
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 11.sp
                                    )
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                            }
                            Text(
                                text = data.originalText,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = FullScreenDisplayPalette.TextSecondary,
                                    fontSize = if (isCompactHeight) 12.sp else 13.sp,
                                    lineHeight = if (isCompactHeight) 16.sp else 18.sp
                                ),
                                textAlign = TextAlign.Center,
                                maxLines = if (isCompactHeight) 1 else 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isMarqueeActive && stageText.isNotBlank()) {
                        SubtleStageIconButton(
                            icon = if (isMarqueePausedByUser) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = stringResource(
                                if (isMarqueePausedByUser) R.string.fullscreen_marquee_play_desc
                                else R.string.fullscreen_marquee_pause_desc
                            ),
                            isActive = isMarqueePausedByUser,
                            enabled = true,
                            testTag = "fullscreen_play_pause_button",
                            onClick = { isMarqueePausedByUser = !isMarqueePausedByUser }
                        )

                        SubtleStagePillButton(
                            label = stringResource(marqueeSpeed.labelRes),
                            contentDescription = stringResource(R.string.fullscreen_speed_desc),
                            leadingIcon = Icons.Default.Speed,
                            isAmplified = marqueeSpeed != MarqueeSpeed.NORMAL,
                            testTag = "fullscreen_speed_button",
                            onClick = { marqueeSpeed = marqueeSpeed.next() }
                        )
                    }

                    SubtleStagePillButton(
                        label = stringResource(textScale.labelRes),
                        contentDescription = stringResource(R.string.fullscreen_display_size_desc),
                        isAmplified = textScale != FullScreenTextScale.MEDIUM,
                        testTag = "fullscreen_size_button",
                        onClick = { textScale = textScale.next() }
                    )

                    if (isVoiceLiveSupported && onToggleLiveMic != null) {
                        SubtleStageIconButton(
                            icon = Icons.Default.Mic,
                            contentDescription = stringResource(
                                if (isMicListening) R.string.fullscreen_display_mic_stop_desc
                                else R.string.fullscreen_display_mic_start_desc
                            ),
                            isActive = isMicListening,
                            enabled = true,
                            testTag = "fullscreen_mic_button",
                            onClick = onToggleLiveMic
                        )
                    }

                    SubtleStageIconButton(
                        icon = if (isSpeakingTts) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = stringResource(
                            if (isSpeakingTts) R.string.fullscreen_display_stop
                            else R.string.fullscreen_display_speak
                        ),
                        isActive = isSpeakingTts,
                        enabled = stageText.isNotBlank() || isSpeakingTts,
                        testTag = "fullscreen_speak_button",
                        onClick = {
                            if (isSpeakingTts) onStopSpeaking() else onSpeakTranslation()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun StageLanguageAndLivePill(
    flagEmoji: String,
    languageName: String,
    isMicListening: Boolean
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = FullScreenDisplayPalette.PillSurface,
        border = BorderStroke(0.75.dp, FullScreenDisplayPalette.StageBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(text = flagEmoji, fontSize = 14.sp)
            Text(
                text = languageName,
                style = MaterialTheme.typography.labelLarge.copy(
                    color = FullScreenDisplayPalette.TextSecondary,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 128.dp)
            )
            if (isMicListening) {
                LivePulseBadge()
            }
        }
    }
}

@Composable
private fun LivePulseBadge() {
    val infiniteTransition = rememberInfiniteTransition(label = "fullscreen_live_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "fullscreen_live_alpha"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(FullScreenDisplayPalette.CyanAccent.copy(alpha = pulseAlpha))
        )
        Text(
            text = stringResource(R.string.fullscreen_display_live_badge),
            style = MaterialTheme.typography.labelSmall.copy(
                color = FullScreenDisplayPalette.CyanAccent,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp
            )
        )
    }
}

@Composable
private fun SubtleStagePillButton(
    label: String,
    contentDescription: String,
    isAmplified: Boolean,
    testTag: String,
    onClick: () -> Unit,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    Box(
        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(999.dp),
            color = if (isAmplified) {
                FullScreenDisplayPalette.ActiveSubtleSurface
            } else {
                FullScreenDisplayPalette.SubtleControlSurface
            },
            border = BorderStroke(
                width = if (isAmplified) 1.dp else 0.75.dp,
                color = if (isAmplified) {
                    FullScreenDisplayPalette.ActiveSubtleBorder
                } else {
                    FullScreenDisplayPalette.SubtleControlBorder
                }
            ),
            modifier = Modifier
                .defaultMinSize(minWidth = 44.dp, minHeight = 40.dp)
                .semantics(mergeDescendants = true) {
                    this.contentDescription = contentDescription
                }
                .testTag(testTag)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = if (isAmplified) {
                            FullScreenDisplayPalette.CyanAccent
                        } else {
                            FullScreenDisplayPalette.TextSecondary.copy(alpha = 0.88f)
                        },
                        modifier = Modifier.size(15.dp)
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = 0.3.sp,
                        color = if (isAmplified) {
                            FullScreenDisplayPalette.TextPrimary
                        } else {
                            FullScreenDisplayPalette.TextSecondary.copy(alpha = 0.90f)
                        }
                    )
                )
            }
        }
    }
}

@Composable
private fun SubtleStageIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    isActive: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier.size(48.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            color = if (isActive) {
                FullScreenDisplayPalette.ActiveSubtleSurface
            } else {
                FullScreenDisplayPalette.SubtleControlSurface
            },
            border = BorderStroke(
                width = if (isActive) 1.dp else 0.75.dp,
                color = if (isActive) {
                    FullScreenDisplayPalette.ActiveSubtleBorder
                } else {
                    FullScreenDisplayPalette.SubtleControlBorder
                }
            ),
            modifier = Modifier
                .size(40.dp)
                .testTag(testTag)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = when {
                        !enabled -> FullScreenDisplayPalette.TextSecondary.copy(alpha = 0.30f)
                        isActive -> FullScreenDisplayPalette.CyanAccent
                        else -> FullScreenDisplayPalette.TextSecondary.copy(alpha = 0.88f)
                    },
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun LiveEmptyPrompt(
    isMicListening: Boolean,
    isVoiceLiveSupported: Boolean
) {
    Text(
        text = when {
            isMicListening -> stringResource(R.string.fullscreen_display_live_listening_hint)
            isVoiceLiveSupported -> stringResource(R.string.fullscreen_display_live_idle_hint)
            else -> ""
        },
        style = MaterialTheme.typography.titleLarge.copy(
            color = FullScreenDisplayPalette.TextSecondary.copy(alpha = 0.72f),
            fontWeight = FontWeight.Medium,
            fontSize = 22.sp,
            lineHeight = 30.sp
        ),
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("fullscreen_empty_hint")
    )
}
