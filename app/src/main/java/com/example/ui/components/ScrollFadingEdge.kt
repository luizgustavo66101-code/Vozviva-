package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal val TopFadingEdgeVisibleKey = SemanticsPropertyKey<Boolean>("TopFadingEdgeVisible")
internal val BottomFadingEdgeVisibleKey = SemanticsPropertyKey<Boolean>("BottomFadingEdgeVisible")

/**
 * Applies a subtle, scroll-aware vertical alpha fading edge (~20dp) strictly on the top and bottom
 * bounds of a [LazyColumn] whenever overflow content exists in that direction.
 */
@Composable
internal fun Modifier.verticalFadingEdge(
    listState: LazyListState,
    edgeHeight: Dp = 20.dp
): Modifier {
    val showTopFade by remember(listState) {
        derivedStateOf { listState.canScrollBackward }
    }
    val showBottomFade by remember(listState) {
        derivedStateOf { listState.canScrollForward }
    }

    return applyVerticalFadingEdge(
        showTopFade = showTopFade,
        showBottomFade = showBottomFade,
        edgeHeight = edgeHeight,
        publishSemantics = true
    )
}

/**
 * Scroll-aware vertical alpha fading edge for regular vertically scrollable containers ([ScrollState]).
 */
@Composable
internal fun Modifier.verticalFadingEdge(
    scrollState: ScrollState,
    edgeHeight: Dp = 14.dp
): Modifier {
    val showTopFade by remember(scrollState) {
        derivedStateOf { scrollState.canScrollBackward }
    }
    val showBottomFade by remember(scrollState) {
        derivedStateOf { scrollState.canScrollForward }
    }

    return applyVerticalFadingEdge(
        showTopFade = showTopFade,
        showBottomFade = showBottomFade,
        edgeHeight = edgeHeight,
        publishSemantics = false
    )
}

@Composable
private fun Modifier.applyVerticalFadingEdge(
    showTopFade: Boolean,
    showBottomFade: Boolean,
    edgeHeight: Dp,
    publishSemantics: Boolean
): Modifier {
    val topFadeAlpha by animateFloatAsState(
        targetValue = if (showTopFade) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "vertical_fade_top"
    )
    val bottomFadeAlpha by animateFloatAsState(
        targetValue = if (showBottomFade) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "vertical_fade_bottom"
    )

    val hasAnyFade = topFadeAlpha > 0.01f || bottomFadeAlpha > 0.01f

    val base = if (publishSemantics) {
        this.semantics {
            this[TopFadingEdgeVisibleKey] = showTopFade
            this[BottomFadingEdgeVisibleKey] = showBottomFade
        }
    } else {
        this
    }

    return base
        .clipToBounds()
        .graphicsLayer {
            compositingStrategy = if (hasAnyFade) {
                CompositingStrategy.Offscreen
            } else {
                CompositingStrategy.Auto
            }
        }
        .drawWithContent {
            drawContent()
            if (hasAnyFade && size.height > 1f) {
                val fadePx = minOf(edgeHeight.toPx(), size.height * 0.4f)
                val topStop = (fadePx / size.height).coerceIn(0.001f, 0.45f)
                val bottomStop = (1f - topStop).coerceIn(0.55f, 0.999f)
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 1f - topFadeAlpha),
                        topStop to Color.Black,
                        bottomStop to Color.Black,
                        1f to Color.Black.copy(alpha = 1f - bottomFadeAlpha)
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
        }
}
