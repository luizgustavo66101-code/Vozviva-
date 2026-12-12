package com.example.ui.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * Computed presentation dimensions for Telegram-style channel media.
 */
data class TelegramMediaDimensions(
    val displayWidthPx: Float,
    val displayHeightPx: Float,
    val isSmallMedia: Boolean,
    val requiresCrop: Boolean
)

/**
 * Computes Telegram Android channel (`ChatMessageCell`) media dimensions:
 * - Preserves true intrinsic aspect ratio (no forced 16:9 crop).
 * - Never artificially upscales small images beyond their intrinsic pixel dimensions.
 * - Clamps extreme portrait (> min(maxWidth * 1.35, 420dp)) and ultra-wide (< 140dp) assets
 *   for ergonomic vertical scrolling without distorting proportions.
 */
fun calculateTelegramMediaSize(
    availableWidthPx: Float,
    intrinsicWidthPx: Float,
    intrinsicHeightPx: Float,
    density: Float,
    maxHeightDp: Float = 420f,
    minHeightDp: Float = 140f,
    maxPortraitHeightRatio: Float = 1.35f,
    defaultAspectRatio: Float = 16f / 9f
): TelegramMediaDimensions {
    val safeWidthPx = availableWidthPx.coerceAtLeast(1f)
    val safeDensity = density.coerceAtLeast(0.5f)
    val maxHeightPx = min(safeWidthPx * maxPortraitHeightRatio, maxHeightDp * safeDensity)
        .coerceAtLeast(minHeightDp * safeDensity)
    val minHeightPx = (minHeightDp * safeDensity).coerceAtMost(maxHeightPx)

    if (intrinsicWidthPx <= 0f || intrinsicHeightPx <= 0f) {
        val fallbackHeight = (safeWidthPx / defaultAspectRatio).coerceIn(minHeightPx, maxHeightPx)
        return TelegramMediaDimensions(
            displayWidthPx = safeWidthPx,
            displayHeightPx = fallbackHeight,
            isSmallMedia = false,
            requiresCrop = false
        )
    }

    // Small media protection: never artificially upscale images smaller than available container width
    if (intrinsicWidthPx < safeWidthPx) {
        return if (intrinsicHeightPx <= maxHeightPx) {
            TelegramMediaDimensions(
                displayWidthPx = intrinsicWidthPx,
                displayHeightPx = intrinsicHeightPx,
                isSmallMedia = true,
                requiresCrop = false
            )
        } else {
            val scaleDown = maxHeightPx / intrinsicHeightPx
            TelegramMediaDimensions(
                displayWidthPx = (intrinsicWidthPx * scaleDown).coerceAtLeast(1f),
                displayHeightPx = maxHeightPx,
                isSmallMedia = true,
                requiresCrop = false
            )
        }
    }

    // Full-bleed edge-to-edge width preserving intrinsic aspect ratio
    val aspectRatio = intrinsicWidthPx / intrinsicHeightPx
    val naturalHeightPx = safeWidthPx / aspectRatio

    return when {
        naturalHeightPx > maxHeightPx -> TelegramMediaDimensions(
            displayWidthPx = safeWidthPx,
            displayHeightPx = maxHeightPx,
            isSmallMedia = false,
            requiresCrop = true
        )
        naturalHeightPx < minHeightPx -> TelegramMediaDimensions(
            displayWidthPx = safeWidthPx,
            displayHeightPx = minHeightPx,
            isSmallMedia = false,
            requiresCrop = true
        )
        else -> TelegramMediaDimensions(
            displayWidthPx = safeWidthPx,
            displayHeightPx = naturalHeightPx,
            isSmallMedia = false,
            requiresCrop = false
        )
    }
}

/**
 * Subtle translucent external-link button anchored in the top-right corner of full-bleed
 * photos and videos (48dp accessible touch target with a discreet 30dp visual circle).
 */
@Composable
fun TelegramExternalLinkCornerButton(
    onClick: () -> Unit,
    contentDescription: String,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Color(0x8A09101D)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                contentDescription = contentDescription,
                tint = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.size(15.dp)
            )
        }
    }
}
