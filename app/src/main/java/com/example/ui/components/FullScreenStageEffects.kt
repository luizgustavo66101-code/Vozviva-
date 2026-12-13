package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

internal enum class FullScreenTextScale(
    val labelRes: Int,
    val marqueeHeightFraction: Float,
    val staticCapFraction: Float,
    val maxStaticSp: Float
) {
    MEDIUM(
        labelRes = R.string.fullscreen_size_medium,
        marqueeHeightFraction = 0.58f,
        staticCapFraction = 0.46f,
        maxStaticSp = 112f
    ),
    LARGE(
        labelRes = R.string.fullscreen_size_large,
        marqueeHeightFraction = 0.74f,
        staticCapFraction = 0.65f,
        maxStaticSp = 160f
    ),
    MAX(
        labelRes = R.string.fullscreen_size_max,
        marqueeHeightFraction = 0.89f,
        staticCapFraction = 0.84f,
        maxStaticSp = 228f
    );

    fun next(): FullScreenTextScale = when (this) {
        MEDIUM -> LARGE
        LARGE -> MAX
        MAX -> MEDIUM
    }
}

internal fun Modifier.ledMatrixStageBackdrop(isMarqueeActive: Boolean): Modifier = drawWithCache {
    val stepPx = (if (isMarqueeActive) 5.5.dp else 7.dp).toPx().coerceAtLeast(4f)
    val radiusPx = (if (isMarqueeActive) 1.35.dp else 1.1.dp).toPx()
    val dotPath = Path()
    var y = stepPx * 0.5f
    while (y < size.height) {
        var x = stepPx * 0.5f
        while (x < size.width) {
            dotPath.addOval(
                Rect(
                    left = x - radiusPx,
                    top = y - radiusPx,
                    right = x + radiusPx,
                    bottom = y + radiusPx
                )
            )
            x += stepPx
        }
        y += stepPx
    }
    val dotColor = if (isMarqueeActive) {
        Color(0xFF16273E).copy(alpha = 0.68f)
    } else {
        Color(0xFF1C2638).copy(alpha = 0.34f)
    }
    onDrawBehind {
        drawPath(path = dotPath, color = dotColor)
    }
}

internal fun Modifier.ledPixelMaskOverlay(enabled: Boolean): Modifier {
    if (!enabled) return this
    return drawWithCache {
        val stepPx = 4.5.dp.toPx().coerceAtLeast(3.5f)
        val strokePx = 0.95.dp.toPx().coerceAtLeast(1f)
        val gridPath = Path()
        var x = stepPx
        while (x < size.width) {
            gridPath.moveTo(x, 0f)
            gridPath.lineTo(x, size.height)
            x += stepPx
        }
        var y = stepPx
        while (y < size.height) {
            gridPath.moveTo(0f, y)
            gridPath.lineTo(size.width, y)
            y += stepPx
        }
        val maskColor = Color(0xFF020408).copy(alpha = 0.28f)
        onDrawWithContent {
            drawContent()
            drawPath(
                path = gridPath,
                color = maskColor,
                style = Stroke(width = strokePx)
            )
        }
    }
}

@Composable
internal fun AutoFitStaticCaption(
    text: String,
    textScale: FullScreenTextScale,
    availableWidthPx: Int,
    availableHeightPx: Int,
    isMicListening: Boolean
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val baseStyle = MaterialTheme.typography.headlineLarge.copy(
        fontWeight = FontWeight.Bold,
        color = Color(0xFFF8FAFC),
        letterSpacing = (-0.6).sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false)
    )

    val (fittedFontSp, needsVerticalScroll) = remember(
        text,
        textScale,
        availableWidthPx,
        availableHeightPx
    ) {
        if (availableWidthPx <= 0 || availableHeightPx <= 0) {
            34f to false
        } else {
            val minSp = when (textScale) {
                FullScreenTextScale.MEDIUM -> 22f
                FullScreenTextScale.LARGE -> 28f
                FullScreenTextScale.MAX -> 36f
            }
            val heightCapSp = with(density) {
                (availableHeightPx * textScale.staticCapFraction).toDp().value
            }.coerceIn(minSp + 8f, textScale.maxStaticSp)

            var low = minSp
            var high = heightCapSp
            var best = minSp
            var fitsAtMin = false

            repeat(9) {
                val mid = (low + high) * 0.5f
                val result = textMeasurer.measure(
                    text = AnnotatedString(text),
                    style = baseStyle.copy(
                        fontSize = mid.sp,
                        lineHeight = (mid * 1.1f).sp
                    ),
                    constraints = Constraints(maxWidth = availableWidthPx)
                )
                val fits = result.size.height <= availableHeightPx && !result.didOverflowWidth
                if (fits) {
                    best = mid
                    low = mid
                    fitsAtMin = true
                } else {
                    high = mid
                }
            }

            if (!fitsAtMin) {
                val minCheck = textMeasurer.measure(
                    text = AnnotatedString(text),
                    style = baseStyle.copy(
                        fontSize = minSp.sp,
                        lineHeight = (minSp * 1.1f).sp
                    ),
                    constraints = Constraints(maxWidth = availableWidthPx)
                )
                minSp to (minCheck.size.height > availableHeightPx)
            } else {
                best to false
            }
        }
    }

    val scrollState = rememberScrollState()
    LaunchedEffect(text, isMicListening, needsVerticalScroll) {
        if (isMicListening && needsVerticalScroll) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (needsVerticalScroll) Modifier.verticalScroll(scrollState) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = baseStyle.copy(
                fontSize = fittedFontSp.sp,
                lineHeight = (fittedFontSp * 1.1f).sp
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("fullscreen_translated_text")
        )
    }
}

private class MarqueeScrollTracker {
    var initialized: Boolean = false
    var offsetPx: Float = 0f
    var lastSec: Float = -1f
    var lastText: String = ""
}

@Composable
internal fun SmoothLiveMarqueeCaption(
    text: String,
    textScale: FullScreenTextScale,
    availableWidthPx: Int,
    availableHeightPx: Int
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()

    val availableHeightDp = with(density) { availableHeightPx.coerceAtLeast(1).toDp().value }
    val marqueeFontSp = (availableHeightDp * textScale.marqueeHeightFraction).coerceIn(56f, 240f)
    val lineHeightMultiplier = if (textScale == FullScreenTextScale.MAX) 1.0f else 1.05f
    val marqueeStyle: TextStyle = MaterialTheme.typography.displayLarge.copy(
        fontSize = marqueeFontSp.sp,
        lineHeight = (marqueeFontSp * lineHeightMultiplier).sp,
        fontWeight = FontWeight.Black,
        color = Color(0xFFF8FAFC),
        letterSpacing = (-1.0).sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        shadow = Shadow(
            color = Color(0xFF69DFFF).copy(alpha = 0.45f),
            offset = Offset.Zero,
            blurRadius = 18f
        )
    )

    val textWidthPx = remember(text, marqueeFontSp) {
        textMeasurer.measure(
            text = AnnotatedString(text),
            style = marqueeStyle,
            maxLines = 1,
            softWrap = false,
            constraints = Constraints()
        ).size.width.toFloat()
    }

    val containerWidthPx = availableWidthPx.coerceAtLeast(1).toFloat()
    val speedPxPerSec = with(density) { 114.dp.toPx() }
    val tracker = remember { MarqueeScrollTracker() }

    val infiniteTransition = rememberInfiniteTransition(label = "fullscreen_marquee_clock")
    val elapsedSeconds by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 60f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = 60_000,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "fullscreen_marquee_seconds"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .ledPixelMaskOverlay(enabled = true),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = text,
            style = marqueeStyle,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .wrapContentWidth(unbounded = true, align = Alignment.Start)
                .graphicsLayer {
                    val currentSec = elapsedSeconds
                    if (!tracker.initialized || (tracker.lastText != text && !isLiveTextContinuation(tracker.lastText, text))) {
                        tracker.offsetPx = containerWidthPx * 0.35f
                        tracker.initialized = true
                    } else if (tracker.lastSec >= 0f && text.isNotBlank() && textWidthPx > 0f) {
                        val dtSec = if (currentSec >= tracker.lastSec) {
                            currentSec - tracker.lastSec
                        } else {
                            (60f - tracker.lastSec) + currentSec
                        }.coerceIn(0f, 0.1f)
                        val nextOffset = tracker.offsetPx - speedPxPerSec * dtSec
                        tracker.offsetPx = if (nextOffset < -textWidthPx) containerWidthPx else nextOffset
                    }
                    tracker.lastSec = currentSec
                    tracker.lastText = text
                    translationX = tracker.offsetPx
                }
                .testTag("fullscreen_translated_text")
        )
    }
}

private fun isLiveTextContinuation(previous: String, current: String): Boolean {
    if (previous.isBlank() || current.isBlank()) return false
    if (current.startsWith(previous) || previous.startsWith(current)) return true
    if (previous.commonPrefixWith(current, ignoreCase = true).length >= 3) return true
    val prevFirstWord = previous.trimStart().substringBefore(' ')
    val currFirstWord = current.trimStart().substringBefore(' ')
    return prevFirstWord.isNotEmpty() && prevFirstWord.equals(currFirstWord, ignoreCase = true)
}
