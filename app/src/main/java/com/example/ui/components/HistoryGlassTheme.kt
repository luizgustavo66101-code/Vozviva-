package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AppleBlue

internal val HistoryGlassActiveKey = SemanticsPropertyKey<Boolean>("HistoryGlassActive")

/**
 * Scoped visual tokens exclusively for the Histórico de Traduções bottom sheet
 * (Todas, Salvas, and Dicionário tabs). Never leaks into global app themes or other screens.
 */
@Immutable
internal data class HistoryVisualTokens(
    val isGlass: Boolean,
    val accentBlue: Color,
    val accentGold: Color,
    val sheetContainerColor: Color,
    val sheetOverlayBrush: Brush?,
    val sheetBorder: BorderStroke?,
    val sheetScrimColor: Color?,
    val sheetDragHandleColor: Color?,
    val headerBadgeBackground: Color,
    val headerBadgeBorder: BorderStroke?,
    val chipSelectedAlpha: Float,
    val chipUnselectedColor: Color,
    val chipUnselectedBorderColor: Color,
    val chipSelectedBorderAlpha: Float,
    val dictChipSelectedAlpha: Float,
    val dictChipUnselectedColor: Color,
    val dictChipSelectedBorderAlpha: Float,
    val searchContainerColor: Color,
    val searchFocusedBorderColor: Color,
    val searchUnfocusedBorderColor: Color,
    val cardContainerDefault: Color,
    val cardContainerSaved: Color,
    val cardBorderDefault: BorderStroke,
    val cardBorderSaved: BorderStroke,
    val cardBorderTop20: BorderStroke,
    val cardBorderUserAdded: BorderStroke,
    val cardSheenBrush: Brush?,
    val cardShadowElevation: Dp,
    val actionCapsuleColor: Color,
    val actionCapsuleBorder: BorderStroke,
    val pairPillBackground: Color,
    val pairPillBorder: BorderStroke?,
    val speakerCircleColor: Color,
    val speakerCircleBorder: BorderStroke?,
    val bannerBackgroundAlpha: Float,
    val bannerBorderAlphaError: Float,
    val bannerBorderAlphaInfo: Float
) {
    companion object {
        val Standard = HistoryVisualTokens(
            isGlass = false,
            accentBlue = AppleBlue,
            accentGold = Color(0xFFFFD60A),
            sheetContainerColor = Color(0xFF141923),
            sheetOverlayBrush = null,
            sheetBorder = null,
            sheetScrimColor = null,
            sheetDragHandleColor = null,
            headerBadgeBackground = AppleBlue.copy(alpha = 0.15f),
            headerBadgeBorder = null,
            chipSelectedAlpha = 0.16f,
            chipUnselectedColor = Color.White.copy(alpha = 0.04f),
            chipUnselectedBorderColor = Color.White.copy(alpha = 0.12f),
            chipSelectedBorderAlpha = 0.55f,
            dictChipSelectedAlpha = 0.18f,
            dictChipUnselectedColor = Color.White.copy(alpha = 0.05f),
            dictChipSelectedBorderAlpha = 0.60f,
            searchContainerColor = Color(0xFF1E2532),
            searchFocusedBorderColor = AppleBlue.copy(alpha = 0.75f),
            searchUnfocusedBorderColor = Color.White.copy(alpha = 0.14f),
            cardContainerDefault = Color(0xFF1E2532),
            cardContainerSaved = Color(0xFF222B3A),
            cardBorderDefault = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            cardBorderSaved = BorderStroke(1.dp, Color(0xFFFFD60A).copy(alpha = 0.35f)),
            cardBorderTop20 = BorderStroke(1.dp, AppleBlue.copy(alpha = 0.25f)),
            cardBorderUserAdded = BorderStroke(1.dp, Color(0xFF30D158).copy(alpha = 0.35f)),
            cardSheenBrush = null,
            cardShadowElevation = 0.dp,
            actionCapsuleColor = Color.White.copy(alpha = 0.04f),
            actionCapsuleBorder = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.08f)),
            pairPillBackground = AppleBlue.copy(alpha = 0.14f),
            pairPillBorder = null,
            speakerCircleColor = AppleBlue.copy(alpha = 0.16f),
            speakerCircleBorder = null,
            bannerBackgroundAlpha = 0.12f,
            bannerBorderAlphaError = 0.35f,
            bannerBorderAlphaInfo = 0.28f
        )

        /**
         * Dark smoked-glass palette with deep sapphire-graphite tones, moderate translucency,
         * delicate specular contour highlights, and zero heavy blur.
         */
        val Glass = HistoryVisualTokens(
            isGlass = true,
            accentBlue = Color(0xFF3399FF),
            accentGold = Color(0xFFFFD60A),
            sheetContainerColor = Color(0xD40C1320), // 83% smoked dark graphite-navy
            sheetOverlayBrush = Brush.verticalGradient(
                colors = listOf(
                    Color(0x2E2A446E), // soft upper glass reflection with subtle sapphire tint
                    Color(0x12131E32),
                    Color(0x3B070B14)  // smoked graphite-black lower depth
                )
            ),
            sheetBorder = BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0x52BEDBFF), // delicate top glass rim reflection
                        Color(0x243399FF),
                        Color(0x0D0A1424)
                    )
                )
            ),
            sheetScrimColor = Color(0x7A050A14),
            sheetDragHandleColor = Color(0x73B7D2F5),
            headerBadgeBackground = Color(0xFF0A84FF).copy(alpha = 0.18f),
            headerBadgeBorder = BorderStroke(0.8.dp, Color(0xFF66B5FF).copy(alpha = 0.34f)),
            chipSelectedAlpha = 0.22f,
            chipUnselectedColor = Color(0xFF151F30).copy(alpha = 0.56f),
            chipUnselectedBorderColor = Color(0xFFA7C6F2).copy(alpha = 0.16f),
            chipSelectedBorderAlpha = 0.65f,
            dictChipSelectedAlpha = 0.22f,
            dictChipUnselectedColor = Color(0xFF151F30).copy(alpha = 0.56f),
            dictChipSelectedBorderAlpha = 0.65f,
            searchContainerColor = Color(0xFF121B2B).copy(alpha = 0.66f),
            searchFocusedBorderColor = Color(0xFF3399FF).copy(alpha = 0.80f),
            searchUnfocusedBorderColor = Color(0xFF9AC0F5).copy(alpha = 0.20f),
            cardContainerDefault = Color(0xFF131B2A).copy(alpha = 0.64f),
            cardContainerSaved = Color(0xFF182438).copy(alpha = 0.72f),
            cardBorderDefault = BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0x3DBAD7FF), // soft top light reflection
                        Color(0x1680A8E0),
                        Color(0x12FFFFFF)
                    )
                )
            ),
            cardBorderSaved = BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0x80FFE259),
                        Color(0x4DFFCA28)
                    )
                )
            ),
            cardBorderTop20 = BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0x665AC8FA),
                        Color(0x2E0A84FF)
                    )
                )
            ),
            cardBorderUserAdded = BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0x6E4ADE80),
                        Color(0x3330D158)
                    )
                )
            ),
            cardSheenBrush = Brush.verticalGradient(
                colors = listOf(
                    Color(0x1A9EC4FA), // discreet upper glass reflection
                    Color(0x05283E63),
                    Color(0x14070B12)
                )
            ),
            cardShadowElevation = 4.dp,
            actionCapsuleColor = Color(0xFF0C1320).copy(alpha = 0.58f),
            actionCapsuleBorder = BorderStroke(0.8.dp, Color(0xFF9EC5FA).copy(alpha = 0.20f)),
            pairPillBackground = Color(0xFF0A84FF).copy(alpha = 0.18f),
            pairPillBorder = BorderStroke(0.6.dp, Color(0xFF66B5FF).copy(alpha = 0.28f)),
            speakerCircleColor = Color(0xFF0A84FF).copy(alpha = 0.22f),
            speakerCircleBorder = BorderStroke(0.8.dp, Color(0xFF66B5FF).copy(alpha = 0.36f)),
            bannerBackgroundAlpha = 0.16f,
            bannerBorderAlphaError = 0.44f,
            bannerBorderAlphaInfo = 0.36f
        )

        fun forStyle(useGlass: Boolean): HistoryVisualTokens = if (useGlass) Glass else Standard
    }
}

internal val LocalHistoryVisualTokens = staticCompositionLocalOf {
    HistoryVisualTokens.Standard
}
