package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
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
    val StageSurface = Color(0xFF10141D)
    val MarqueeStageSurface = Color(0xFF04060A)
    val StageBorder = Color(0x28FFFFFF)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFFA8B3C5)
    val PillSurface = Color(0x16FFFFFF)
    val SubtleControlSurface = Color(0x1EFFFFFF)
    val SubtleControlBorder = Color(0x30FFFFFF)
    val ActiveControlSurface = Color(0x2E0A84FF)
    val ActiveSubtleSurface = Color(0x36FFFFFF)
    val ActiveSubtleBorder = Color(0x88FFFFFF)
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

    var rotationQuarterTurns by remember { mutableIntStateOf(0) }
    var isMarqueePausedByUser by remember { mutableStateOf(false) }
    var textScale by remember { mutableStateOf(FullScreenTextScale.MEDIUM) }

    val normalizedQuarterTurns = rotationQuarterTurns % 4
    val displayAngleDegrees = normalizedQuarterTurns * 90
    val isRotated = displayAngleDegrees != 0
    val isQuarterTurnRotated = normalizedQuarterTurns % 2 == 1

    val animatedRotation by animateFloatAsState(
        targetValue = rotationQuarterTurns * 90f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "fullscreen_stage_rotation"
    )

    val targetLangInfo = remember(data.targetLanguageCode) {
        AvailableLanguages.find(data.targetLanguageCode)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("fullscreen_caption_overlay")
    ) {
        val outerIsLandscape = maxWidth > maxHeight
        val isLandscapeStage = isQuarterTurnRotated || outerIsLandscape

        LaunchedEffect(isLandscapeStage) {
            if (!isLandscapeStage) {
                isMarqueePausedByUser = false
            }
        }

        val isMarqueeActive = isLandscapeStage && !isMarqueePausedByUser

        val stageText = remember(data.translatedText, isMarqueeActive) {
            if (isMarqueeActive) {
                data.translatedText.replace(Regex("[\\r\\n]+"), " ").trim()
            } else {
                data.translatedText.trim()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (isMarqueeActive) {
                        Brush.verticalGradient(
                            colors = listOf(
                                FullScreenDisplayPalette.MarqueeBackdrop,
                                FullScreenDisplayPalette.MarqueeBackdrop
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            colors = listOf(
                                FullScreenDisplayPalette.DeepBackdrop,
                                Color(0xFF0C1018),
                                FullScreenDisplayPalette.DeepBackdrop
                            )
                        )
                    }
                )
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Fixed Owner Utility Bar: Rotate (0/90/180/270), Letreiro (only when horizontal), Close
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isRotated) {
                                FullScreenDisplayPalette.ActiveControlSurface
                            } else {
                                FullScreenDisplayPalette.PillSurface
                            },
                            border = BorderStroke(
                                0.8.dp,
                                if (isRotated) {
                                    AppleBlue.copy(alpha = 0.6f)
                                } else {
                                    FullScreenDisplayPalette.StageBorder
                                }
                            ),
                            onClick = { rotationQuarterTurns += 1 },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("fullscreen_rotate_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ScreenRotation,
                                    contentDescription = stringResource(R.string.fullscreen_display_rotate_desc),
                                    tint = if (isRotated) {
                                        FullScreenDisplayPalette.CyanAccent
                                    } else {
                                        FullScreenDisplayPalette.TextPrimary
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "${stringResource(R.string.fullscreen_display_rotate_label)} · ${displayAngleDegrees}°",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        color = if (isRotated) {
                                            FullScreenDisplayPalette.CyanAccent
                                        } else {
                                            FullScreenDisplayPalette.TextPrimary
                                        }
                                    )
                                )
                            }
                        }

                        if (isLandscapeStage) {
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
                                        AppleBlue.copy(alpha = 0.6f)
                                    } else {
                                        FullScreenDisplayPalette.StageBorder
                                    }
                                ),
                                onClick = { isMarqueePausedByUser = !isMarqueePausedByUser },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("fullscreen_marquee_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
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

                // Multi-Angle High-Contrast LED Presentation Stage with Layout Swapping at 90°/270°
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    val effectiveStageWidth = if (isQuarterTurnRotated) maxHeight else maxWidth
                    val effectiveStageHeight = if (isQuarterTurnRotated) maxWidth else maxHeight
                    val isCompactHeight = effectiveStageHeight < 430.dp
                    val isMaxMarquee = isMarqueeActive && textScale == FullScreenTextScale.MAX

                    Surface(
                        shape = RoundedCornerShape(if (isMarqueeActive) 24.dp else 28.dp),
                        color = if (isMarqueeActive) {
                            FullScreenDisplayPalette.MarqueeStageSurface
                        } else {
                            FullScreenDisplayPalette.StageSurface
                        },
                        border = BorderStroke(
                            width = if (isMarqueeActive) 1.2.dp else 1.dp,
                            color = if (isMarqueeActive) {
                                AppleBlue.copy(alpha = 0.48f)
                            } else {
                                FullScreenDisplayPalette.StageBorder
                            }
                        ),
                        modifier = Modifier
                            .layout { measurable, constraints ->
                                val canSwap = isQuarterTurnRotated &&
                                    constraints.hasBoundedWidth &&
                                    constraints.hasBoundedHeight
                                val stageConstraints = if (canSwap) {
                                    constraints.copy(
                                        minWidth = constraints.minHeight,
                                        maxWidth = constraints.maxHeight,
                                        minHeight = constraints.minWidth,
                                        maxHeight = constraints.maxWidth
                                    )
                                } else {
                                    constraints
                                }
                                val placeable = measurable.measure(stageConstraints)
                                val layoutWidth = if (canSwap) placeable.height else placeable.width
                                val layoutHeight = if (canSwap) placeable.width else placeable.height
                                layout(layoutWidth, layoutHeight) {
                                    val offsetX = (layoutWidth - placeable.width) / 2
                                    val offsetY = (layoutHeight - placeable.height) / 2
                                    placeable.placeWithLayer(x = offsetX, y = offsetY) {
                                        rotationZ = animatedRotation
                                    }
                                }
                            }
                            .fillMaxSize()
                            .testTag("fullscreen_presentation_stage")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .ledMatrixStageBackdrop(isMarqueeActive = isMarqueeActive)
                                .padding(
                                    horizontal = if (isMarqueeActive) 14.dp else if (isCompactHeight) 18.dp else 22.dp,
                                    vertical = when {
                                        isMaxMarquee -> 6.dp
                                        isMarqueeActive -> 10.dp
                                        isCompactHeight -> 12.dp
                                        else -> 18.dp
                                    }
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            if (!isMarqueeActive) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    StageLanguageAndLivePill(
                                        flagEmoji = targetLangInfo.flagEmoji,
                                        languageName = targetLangInfo.nativeName.ifBlank { targetLangInfo.displayName },
                                        isMicListening = isMicListening
                                    )
                                }
                            }

                            // Center Presentation Stage: Continuous LED Event Marquee OR Auto-Fit Static Typography
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(
                                        vertical = when {
                                            isMaxMarquee -> 0.dp
                                            isMarqueeActive -> 2.dp
                                            else -> 8.dp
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
                                            availableWidthPx = availableWidthPx,
                                            availableHeightPx = availableHeightPx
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

                            // Slim Footer: subtle original text (static mode only) + subtle monochrome Size / Mic / Speak controls
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(if (isMaxMarquee) 2.dp else 6.dp)
                            ) {
                                if (!isMarqueeActive && data.originalText.isNotBlank()) {
                                    HorizontalDivider(
                                        color = FullScreenDisplayPalette.StageBorder,
                                        thickness = 0.8.dp
                                    )
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        if (!isCompactHeight) {
                                            Text(
                                                text = stringResource(R.string.fullscreen_display_original_label),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = FullScreenDisplayPalette.TextSecondary.copy(alpha = 0.72f),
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

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = if (isMarqueeActive) {
                                        Arrangement.SpaceBetween
                                    } else {
                                        Arrangement.Center
                                    }
                                ) {
                                    if (isMarqueeActive) {
                                        StageLanguageAndLivePill(
                                            flagEmoji = targetLangInfo.flagEmoji,
                                            languageName = targetLangInfo.nativeName.ifBlank { targetLangInfo.displayName },
                                            isMicListening = isMicListening
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        SubtleStageSizeButton(
                                            label = stringResource(textScale.labelRes),
                                            contentDescription = stringResource(R.string.fullscreen_display_size_desc),
                                            isAmplified = textScale != FullScreenTextScale.MEDIUM,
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
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Text(text = flagEmoji, fontSize = 14.sp)
            Text(
                text = languageName,
                style = MaterialTheme.typography.labelLarge.copy(
                    color = FullScreenDisplayPalette.TextSecondary,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.5.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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
private fun SubtleStageSizeButton(
    label: String,
    contentDescription: String,
    isAmplified: Boolean,
    onClick: () -> Unit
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
                .testTag("fullscreen_size_button")
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = 0.4.sp,
                        color = if (isAmplified) {
                            FullScreenDisplayPalette.TextPrimary
                        } else {
                            FullScreenDisplayPalette.TextSecondary.copy(alpha = 0.88f)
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
                        isActive -> FullScreenDisplayPalette.TextPrimary
                        else -> FullScreenDisplayPalette.TextSecondary.copy(alpha = 0.85f)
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
