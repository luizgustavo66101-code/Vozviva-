package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.TranslationStatus
import com.example.ui.theme.*

@Composable
fun DynamicIslandPill(
    status: TranslationStatus,
    amplitude: Float,
    modifier: Modifier = Modifier
) {
    val pillBgColor by animateColorAsState(
        targetValue = when (status) {
            TranslationStatus.IDLE -> MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
            TranslationStatus.CONNECTING -> MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
            TranslationStatus.LISTENING -> MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
            TranslationStatus.TRANSLATING -> MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
            TranslationStatus.SPEAKING -> MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
            TranslationStatus.ERROR -> MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
        },
        label = "pill_bg"
    )

    val accentColor = when (status) {
        TranslationStatus.IDLE -> AppleTextSecondaryLight
        TranslationStatus.CONNECTING -> StatusAmber
        TranslationStatus.LISTENING -> StatusGreen
        TranslationStatus.TRANSLATING -> StatusAmber
        TranslationStatus.SPEAKING -> StatusBlue
        TranslationStatus.ERROR -> StatusRed
    }

    // Pulse animation for listening / speaking
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val rotateAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin"
    )

    Box(
        modifier = modifier
            .testTag("dynamic_island_pill")
            .clip(CircleShape)
            .background(pillBgColor)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), CircleShape)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            // Animated Status Indicator Dot / Icon
            Box(
                modifier = Modifier
                    .size(24.dp),
                contentAlignment = Alignment.Center
            ) {
                when (status) {
                    TranslationStatus.IDLE -> {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                    }
                    TranslationStatus.CONNECTING -> {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = "Conectando",
                            tint = accentColor,
                            modifier = Modifier
                                .size(16.dp)
                                .rotate(rotateAngle)
                        )
                    }
                    TranslationStatus.LISTENING -> {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .scale(1f + amplitude * 1.5f)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.35f))
                        )
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                    }
                    TranslationStatus.TRANSLATING -> {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = "Traduzindo",
                            tint = accentColor,
                            modifier = Modifier
                                .size(16.dp)
                                .rotate(rotateAngle)
                        )
                    }
                    TranslationStatus.SPEAKING -> {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Falando",
                            tint = accentColor,
                            modifier = Modifier
                                .size(16.dp)
                                .scale(pulseScale)
                        )
                    }
                    TranslationStatus.ERROR -> {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Erro",
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            AnimatedContent(
                targetState = status,
                label = "status_text"
            ) { targetStatus ->
                val label = when (targetStatus) {
                    TranslationStatus.IDLE -> stringResource(R.string.status_ready)
                    TranslationStatus.CONNECTING -> stringResource(R.string.status_connecting)
                    TranslationStatus.LISTENING -> stringResource(R.string.status_listening)
                    TranslationStatus.TRANSLATING -> stringResource(R.string.status_translating)
                    TranslationStatus.SPEAKING -> stringResource(R.string.status_speaking)
                    TranslationStatus.ERROR -> stringResource(R.string.status_error)
                }

                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                )
            }
        }
    }
}
