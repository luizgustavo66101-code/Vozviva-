package com.example.ui.components

import android.animation.ValueAnimator
import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.InterFontFamily
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Deep Slate (#090B10 / #121722 / #1A2230) + Electric Blue (#2563EB / #60A5FA) design tokens
 * for the V Fluent Voice AI Assistant, calibrated for WCAG AA readability.
 */
internal object ChatbotRefPalette {
    val CanvasBg = Color(0xFF090B10)
    val TopBarBg = Color(0xFF121722)
    val PanelSurface = Color(0xFF121722)
    val DrawerGlassBg = Color(0xEB16181D)
    val DrawerFrostedBase = Color(0xA616181D)
    val DrawerFrostedFallbackBg = Color(0xEC16181D)
    val DrawerFrostedOverlayTop = Color(0x28FFFFFF)
    val DrawerFrostedOverlayMid = Color(0x0EFFFFFF)
    val DrawerFrostedOverlayBottom = Color(0x260A0B0E)
    val DrawerSpecularBorderTop = Color(0x42FFFFFF)
    val DrawerSpecularBorderBottom = Color(0x1EFFFFFF)
    val ComposerSurface = Color(0xFF1A2230)
    val PillSurface = Color(0xFF1A2230)
    val PillGlassBg = Color(0xE61A2230)
    val CircleButtonSurface = Color(0xFF232D40)

    val TopBarBorder = Color(0xFF303B4D)
    val SubtleBorder = Color(0xFF303B4D)
    val HairlineDivider = Color(0xFF303B4D)
    val GlassHighlight = Color(0x1FF4F6FA)

    val UserPromptBg = Color(0xFF1A2230)
    val UserPromptBorder = Color(0xFF303B4D)

    val VibrantBlue = Color(0xFF2563EB)
    val ElectricBlueButton = Color(0xFF2563EB)
    val ElectricBlueText = Color(0xFF60A5FA)
    val FocusRingBlue = Color(0xFF60A5FA)

    val TextPrimary = Color(0xFFF4F6FA)
    val TextSecondary = Color(0xFFA7B0C0)
    val TextMuted = Color(0xFFA7B0C0)
    val IconDisabled = Color(0xFF8A95A8)

    val ScrimOverlay = Color(0xCC090B10)
    val DrawerScrimOverlay = Color(0x7A000000)
    val DestructiveRed = Color(0xFFFF4D57)
    val ErrorSurface = Color(0xFF2A141A)
    val ErrorAccent = Color(0xFFFF4D57)
    val NoticeSurface = Color(0xFF142033)
}

internal object ChatbotContrastUtils {
    fun relativeLuminance(color: Color): Double {
        fun channel(c: Float): Double {
            val v = c.toDouble().coerceIn(0.0, 1.0)
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) +
            0.7152 * channel(color.green) +
            0.0722 * channel(color.blue)
    }

    fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }
}

internal object ChatbotRefTypography {
    val AssistantBody = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.5.sp,
        lineHeight = 23.sp,
        letterSpacing = (-0.1).sp,
        color = ChatbotRefPalette.TextPrimary
    )

    val UserPromptText = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.1).sp,
        color = ChatbotRefPalette.TextPrimary
    )

    val SelectorLabel = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.1).sp,
        color = ChatbotRefPalette.TextPrimary
    )

    val ChipLabel = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.5.sp,
        lineHeight = 16.sp,
        color = ChatbotRefPalette.TextPrimary
    )

    val SecondaryMeta = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = ChatbotRefPalette.TextSecondary
    )
}

/**
 * Adds a high-contrast blue focus ring when an interactive control receives keyboard/D-pad focus.
 */
internal fun Modifier.chatbotFocusRing(shape: Shape): Modifier = composed {
    var isFocused by remember { mutableStateOf(false) }
    this
        .onFocusChanged { isFocused = it.isFocused }
        .then(
            if (isFocused) {
                Modifier.border(2.dp, ChatbotRefPalette.FocusRingBlue, shape)
            } else {
                Modifier
            }
        )
}

/**
 * Respects Android's reduced-motion / animator-scale preference so transitions snap cleanly when disabled.
 */
internal fun isReducedMotionEnabled(context: Context): Boolean {
    return try {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        scale == 0f || !ValueAnimator.areAnimatorsEnabled()
    } catch (_: Throwable) {
        false
    }
}

@Composable
internal fun rememberChatbotReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) { isReducedMotionEnabled(context) }
}
