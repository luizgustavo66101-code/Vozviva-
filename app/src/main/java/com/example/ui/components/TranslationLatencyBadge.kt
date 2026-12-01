package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun TranslationLatencyBadge(
    latencyMs: Long?,
    modifier: Modifier = Modifier,
    isTranslating: Boolean = false
) {
    val isVisible = latencyMs != null || isTranslating

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(animationSpec = tween(200)) + scaleIn(initialScale = 0.9f),
        exit = fadeOut(animationSpec = tween(200)) + scaleOut(targetScale = 0.9f),
        modifier = modifier
    ) {
        val targetDotColor = when {
            isTranslating && latencyMs == null -> MaterialTheme.colorScheme.primary
            latencyMs == null -> Color.Gray
            latencyMs <= 300L -> Color(0xFF34C759) // Fast / Excellent (Green)
            latencyMs <= 750L -> Color(0xFFFF9500) // Moderate / Cloud streaming (Amber)
            else -> Color(0xFFFF3B30) // High latency (Coral/Red)
        }

        val dotColor by animateColorAsState(
            targetValue = targetDotColor,
            animationSpec = tween(durationMillis = 300),
            label = "latencyDotColor"
        )

        // Subtle pulsing effect when actively translating
        val pulseAlpha by if (isTranslating) {
            val infiniteTransition = rememberInfiniteTransition(label = "pulseTransition")
            infiniteTransition.animateFloat(
                initialValue = 0.4f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(600),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "pulseAlpha"
            )
        } else {
            androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(1.0f) }
        }

        val latencyText = when {
            isTranslating && latencyMs == null -> "Medindo…"
            latencyMs != null -> "${latencyMs} ms"
            else -> "-- ms"
        }

        val statusDescription = when {
            isTranslating && latencyMs == null -> "Medindo latência de tradução"
            latencyMs == null -> "Latência indisponível"
            latencyMs <= 300L -> "Latência de $latencyMs milissegundos, velocidade ultrarrápida"
            latencyMs <= 750L -> "Latência de $latencyMs milissegundos, velocidade moderada"
            else -> "Latência de $latencyMs milissegundos, velocidade reduzida"
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
            modifier = Modifier
                .testTag("translation_latency_badge")
                .semantics {
                    contentDescription = statusDescription
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                // Status dot indicator
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .alpha(pulseAlpha)
                        .background(dotColor, CircleShape)
                )

                Spacer(modifier = Modifier.width(6.dp))

                // Numerical latency readout
                Text(
                    text = latencyText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        }
    }
}
