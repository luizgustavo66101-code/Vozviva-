package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

internal val HistoryItemAlphaKey = SemanticsPropertyKey<Float>("HistoryItemAlpha")
internal val HistoryItemTranslationYKey = SemanticsPropertyKey<Float>("HistoryItemTranslationY")

/**
 * Tracks baseline item keys per list scope so pre-existing items appear crisp on open
 * while genuinely new items added to the list animate smoothly in once without re-triggering
 * during fast LazyColumn recycling or search filtering.
 */
@Stable
internal class HistoryEntranceTracker {
    private var baselineCaptured by mutableStateOf(false)
    private val seenKeys = mutableMapOf<Any, Boolean>()
    private val pendingEntranceKeys = mutableStateMapOf<Any, Boolean>()

    fun syncBaseKeys(baseKeys: List<Any>) {
        if (!baselineCaptured) {
            baseKeys.forEach { seenKeys[it] = true }
            baselineCaptured = true
            return
        }
        baseKeys.forEach { key ->
            if (!seenKeys.containsKey(key)) {
                seenKeys[key] = true
                pendingEntranceKeys[key] = true
            }
        }
    }

    fun shouldAnimateEntrance(key: Any): Boolean = pendingEntranceKeys.containsKey(key)

    fun consumeEntrance(key: Any) {
        pendingEntranceKeys.remove(key)
    }
}

@Composable
internal fun rememberHistoryEntranceTracker(
    scopeKey: Any,
    baseKeys: List<Any>
): HistoryEntranceTracker {
    val tracker = remember(scopeKey) { HistoryEntranceTracker() }
    tracker.syncBaseKeys(baseKeys)
    return tracker
}

@Composable
internal fun AnimatedHistoryEntry(
    itemKey: Any,
    shouldAnimateEntrance: Boolean,
    onEntranceStarted: () -> Unit,
    modifier: Modifier = Modifier,
    slideDistance: Dp = 16.dp,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val initialOffsetPx = with(density) { -slideDistance.toPx() }
    val animateOnEnter = remember(itemKey) { shouldAnimateEntrance }

    val alphaAnim = remember(itemKey) { Animatable(if (animateOnEnter) 0f else 1f) }
    val translationYAnim = remember(itemKey) { Animatable(if (animateOnEnter) initialOffsetPx else 0f) }

    LaunchedEffect(itemKey, animateOnEnter) {
        if (animateOnEnter) {
            onEntranceStarted()
            launch {
                alphaAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                )
            }
            launch {
                translationYAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
        }
    }

    Box(
        modifier = modifier
            .semantics {
                this[HistoryItemAlphaKey] = alphaAnim.value
                this[HistoryItemTranslationYKey] = translationYAnim.value
            }
            .graphicsLayer {
                alpha = alphaAnim.value
                translationY = translationYAnim.value
            }
    ) {
        content()
    }
}
