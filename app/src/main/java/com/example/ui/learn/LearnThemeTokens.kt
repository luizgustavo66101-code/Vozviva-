package com.example.ui.learn

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.learn.LearnEditorialPalette
import com.example.data.learn.LearnThemeConfig
import com.example.data.learn.LearnWallpaperType
import com.example.data.learn.SpatialPose
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class LearnThemePreset(
    val id: String,
    val labelPt: String,
    val isDark: Boolean,
    val canvasBg: Color,
    val canvasBgEnd: Color,
    val chromeBg: Color,
    val bubbleBg: Color,
    val bubbleBorder: Color,
    val innerSurface: Color,
    val pillBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val doodleColor: Color
)

data class LearnAccentPreset(
    val id: String,
    val labelPt: String,
    val primary: Color,
    val soft: Color,
    val onPrimary: Color = Color.White
)

data class LearnResolvedTheme(
    val preset: LearnThemePreset,
    val accent: LearnAccentPreset
) {
    val isDark: Boolean get() = preset.isDark
    val canvasBg: Color get() = preset.canvasBg
    val canvasBgEnd: Color get() = preset.canvasBgEnd
    val chromeBg: Color get() = preset.chromeBg
    val bubbleBg: Color get() = preset.bubbleBg
    val bubbleBorder: Color get() = preset.bubbleBorder
    val innerSurface: Color get() = preset.innerSurface
    val pillBg: Color get() = preset.pillBg
    val textPrimary: Color get() = preset.textPrimary
    val textSecondary: Color get() = preset.textSecondary
    val textMuted: Color get() = preset.textMuted
    val doodleColor: Color get() = preset.doodleColor
    val accentColor: Color get() = accent.primary
    val accentSoft: Color get() = accent.soft
    val onAccent: Color get() = accent.onPrimary
}

data class EditorialBoardColors(
    val containerBg: Color,
    val containerBorder: Color,
    val itemBg: Color,
    val itemHighlightBg: Color,
    val badgeBg: Color,
    val badgeText: Color,
    val titleText: Color,
    val bodyText: Color,
    val secondaryText: Color,
    val accent: Color,
    val divider: Color,
    val isLight: Boolean
)

object LearnThemeCatalog {

    val themes: List<LearnThemePreset> = listOf(
        LearnThemePreset(
            id = "midnight_navy",
            labelPt = "Meia-noite",
            isDark = true,
            canvasBg = Color(0xFF09101D),
            canvasBgEnd = Color(0xFF060B14),
            chromeBg = Color(0xFF0E1728),
            bubbleBg = Color(0xFF131F33),
            bubbleBorder = Color(0xFF1F314D),
            innerSurface = Color(0xFF0C1524),
            pillBg = Color(0xFF16243B),
            textPrimary = Color(0xFFF1F5F9),
            textSecondary = Color(0xFF94A3B8),
            textMuted = Color(0xFF64748B),
            doodleColor = Color(0xFF476999)
        ),
        LearnThemePreset(
            id = "obsidian_amoled",
            labelPt = "Obsidiana",
            isDark = true,
            canvasBg = Color(0xFF050608),
            canvasBgEnd = Color(0xFF000000),
            chromeBg = Color(0xFF0D0F14),
            bubbleBg = Color(0xFF141821),
            bubbleBorder = Color(0xFF232938),
            innerSurface = Color(0xFF0B0E14),
            pillBg = Color(0xFF1B202C),
            textPrimary = Color(0xFFF8FAFC),
            textSecondary = Color(0xFFA1A1AA),
            textMuted = Color(0xFF71717A),
            doodleColor = Color(0xFF52525B)
        ),
        LearnThemePreset(
            id = "whatsapp_dark",
            labelPt = "Canal Escuro",
            isDark = true,
            canvasBg = Color(0xFF0B141A),
            canvasBgEnd = Color(0xFF081014),
            chromeBg = Color(0xFF1F2C34),
            bubbleBg = Color(0xFF1F2C34),
            bubbleBorder = Color(0xFF2A3942),
            innerSurface = Color(0xFF111B21),
            pillBg = Color(0xFF182229),
            textPrimary = Color(0xFFE9EDEF),
            textSecondary = Color(0xFF8696A0),
            textMuted = Color(0xFF667781),
            doodleColor = Color(0xFF3E5563)
        ),
        LearnThemePreset(
            id = "slate_editorial",
            labelPt = "Ardósia",
            isDark = true,
            canvasBg = Color(0xFF111827),
            canvasBgEnd = Color(0xFF0B1120),
            chromeBg = Color(0xFF1E293B),
            bubbleBg = Color(0xFF1E293B),
            bubbleBorder = Color(0xFF334155),
            innerSurface = Color(0xFF0F172A),
            pillBg = Color(0xFF243247),
            textPrimary = Color(0xFFF8FAFC),
            textSecondary = Color(0xFF94A3B8),
            textMuted = Color(0xFF64748B),
            doodleColor = Color(0xFF475569)
        ),
        LearnThemePreset(
            id = "ocean_abyss",
            labelPt = "Oceano",
            isDark = true,
            canvasBg = Color(0xFF071B26),
            canvasBgEnd = Color(0xFF041118),
            chromeBg = Color(0xFF0C2736),
            bubbleBg = Color(0xFF103245),
            bubbleBorder = Color(0xFF1A4B66),
            innerSurface = Color(0xFF082230),
            pillBg = Color(0xFF133C52),
            textPrimary = Color(0xFFECFEFF),
            textSecondary = Color(0xFF99D6EA),
            textMuted = Color(0xFF5FA2B8),
            doodleColor = Color(0xFF287499)
        ),
        LearnThemePreset(
            id = "crisp_light",
            labelPt = "Claro Limpo",
            isDark = false,
            canvasBg = Color(0xFFF1F5F9),
            canvasBgEnd = Color(0xFFE2E8F0),
            chromeBg = Color(0xFFFFFFFF),
            bubbleBg = Color(0xFFFFFFFF),
            bubbleBorder = Color(0xFFE2E8F0),
            innerSurface = Color(0xFFF8FAFC),
            pillBg = Color(0xFFE2E8F0),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF475569),
            textMuted = Color(0xFF64748B),
            doodleColor = Color(0xFF94A3B8)
        ),
        LearnThemePreset(
            id = "warm_parchment",
            labelPt = "Pergaminho",
            isDark = false,
            canvasBg = Color(0xFFF6EFE6),
            canvasBgEnd = Color(0xFFECE2D4),
            chromeBg = Color(0xFFFFFCF7),
            bubbleBg = Color(0xFFFFFCF7),
            bubbleBorder = Color(0xFFE6D9C7),
            innerSurface = Color(0xFFF9F3EA),
            pillBg = Color(0xFFEAE0D1),
            textPrimary = Color(0xFF292018),
            textSecondary = Color(0xFF68594A),
            textMuted = Color(0xFF8C7B6B),
            doodleColor = Color(0xFFBBA992)
        ),
        LearnThemePreset(
            id = "sage_daylight",
            labelPt = "Sálvia",
            isDark = false,
            canvasBg = Color(0xFFECF3EE),
            canvasBgEnd = Color(0xFFDFEBE3),
            chromeBg = Color(0xFFF9FCFA),
            bubbleBg = Color(0xFFFFFFFF),
            bubbleBorder = Color(0xFFD2E3D7),
            innerSurface = Color(0xFFF3F8F4),
            pillBg = Color(0xFFDCEAE0),
            textPrimary = Color(0xFF14281D),
            textSecondary = Color(0xFF41614E),
            textMuted = Color(0xFF688574),
            doodleColor = Color(0xFF8AB09A)
        )
    )

    val accents: List<LearnAccentPreset> = listOf(
        LearnAccentPreset("vozviva_blue", "Azul VozViva", Color(0xFF3B82F6), Color(0xFF60A5FA)),
        LearnAccentPreset("emerald_mint", "Esmeralda", Color(0xFF10B981), Color(0xFF34D399)),
        LearnAccentPreset("indigo_iris", "Índigo", Color(0xFF6366F1), Color(0xFF818CF8)),
        LearnAccentPreset("amber_gold", "Âmbar", Color(0xFFF59E0B), Color(0xFFFBBF24), Color(0xFF1E1B16)),
        LearnAccentPreset("coral_rose", "Coral", Color(0xFFF43F5E), Color(0xFFFB7185)),
        LearnAccentPreset("teal_lagoon", "Turquesa", Color(0xFF14B8A6), Color(0xFF2DD4BF)),
        LearnAccentPreset("violet_spark", "Violeta", Color(0xFF8B5CF6), Color(0xFFA78BFA)),
        LearnAccentPreset("slate_mono", "Grafite", Color(0xFF64748B), Color(0xFF94A3B8))
    )

    fun resolve(config: LearnThemeConfig): LearnResolvedTheme {
        val preset = themes.firstOrNull { it.id == config.themeId } ?: themes.first()
        val accent = accents.firstOrNull { it.id == config.accentId } ?: accents.first()
        return LearnResolvedTheme(preset = preset, accent = accent)
    }

    fun resolveBoardPalette(palette: LearnEditorialPalette): EditorialBoardColors = when (palette) {
        LearnEditorialPalette.EDITORIAL_DARK -> EditorialBoardColors(
            containerBg = Color(0xFF0C1524),
            containerBorder = Color(0xFF1E3252),
            itemBg = Color(0xFF142238),
            itemHighlightBg = Color(0xFF1C3559),
            badgeBg = Color(0xFF1D4ED8).copy(alpha = 0.25f),
            badgeText = Color(0xFF93C5FD),
            titleText = Color(0xFFF8FAFC),
            bodyText = Color(0xFFE2E8F0),
            secondaryText = Color(0xFF94A3B8),
            accent = Color(0xFF60A5FA),
            divider = Color(0xFF1E2F4B),
            isLight = false
        )
        LearnEditorialPalette.WARM_CREAM -> EditorialBoardColors(
            containerBg = Color(0xFFFAF3E6),
            containerBorder = Color(0xFFE7D7BC),
            itemBg = Color(0xFFFFFFFF),
            itemHighlightBg = Color(0xFFFFF3D6),
            badgeBg = Color(0xFFD97706).copy(alpha = 0.14f),
            badgeText = Color(0xFFB45309),
            titleText = Color(0xFF291D12),
            bodyText = Color(0xFF3E2E1E),
            secondaryText = Color(0xFF78614A),
            accent = Color(0xFFD97706),
            divider = Color(0xFFEADBC4),
            isLight = true
        )
        LearnEditorialPalette.LILAC_SCHEME -> EditorialBoardColors(
            containerBg = Color(0xFFF4F1FC),
            containerBorder = Color(0xFFDDD4F7),
            itemBg = Color(0xFFFFFFFF),
            itemHighlightBg = Color(0xFFEDE7FE),
            badgeBg = Color(0xFF7C3AED).copy(alpha = 0.14f),
            badgeText = Color(0xFF6D28D9),
            titleText = Color(0xFF1E1338),
            bodyText = Color(0xFF312154),
            secondaryText = Color(0xFF6B5B95),
            accent = Color(0xFF7C3AED),
            divider = Color(0xFFE2DAF7),
            isLight = true
        )
        LearnEditorialPalette.CRISP_LIGHT -> EditorialBoardColors(
            containerBg = Color(0xFFFFFFFF),
            containerBorder = Color(0xFFE2E8F0),
            itemBg = Color(0xFFF8FAFC),
            itemHighlightBg = Color(0xFFEFF6FF),
            badgeBg = Color(0xFF2563EB).copy(alpha = 0.12f),
            badgeText = Color(0xFF1D4ED8),
            titleText = Color(0xFF0F172A),
            bodyText = Color(0xFF1E293B),
            secondaryText = Color(0xFF475569),
            accent = Color(0xFF2563EB),
            divider = Color(0xFFE2E8F0),
            isLight = true
        )
        LearnEditorialPalette.FLAGS_COMPARE -> EditorialBoardColors(
            containerBg = Color(0xFF111C2E),
            containerBorder = Color(0xFF263B5E),
            itemBg = Color(0xFF182842),
            itemHighlightBg = Color(0xFF223C63),
            badgeBg = Color(0xFF10B981).copy(alpha = 0.18f),
            badgeText = Color(0xFF6EE7B7),
            titleText = Color(0xFFF8FAFC),
            bodyText = Color(0xFFE2E8F0),
            secondaryText = Color(0xFF94A3B8),
            accent = Color(0xFF34D399),
            divider = Color(0xFF243857),
            isLight = false
        )
        LearnEditorialPalette.OCEAN_MIND -> EditorialBoardColors(
            containerBg = Color(0xFF0A2233),
            containerBorder = Color(0xFF174561),
            itemBg = Color(0xFF0F3147),
            itemHighlightBg = Color(0xFF174B6B),
            badgeBg = Color(0xFF06B6D4).copy(alpha = 0.22f),
            badgeText = Color(0xFF67E8F9),
            titleText = Color(0xFFECFEFF),
            bodyText = Color(0xFFCFFAFE),
            secondaryText = Color(0xFF8BC8DC),
            accent = Color(0xFF22D3EE),
            divider = Color(0xFF18445E),
            isLight = false
        )
    }
}

/**
 * Channel background renderer supporting all 4 LearnWallpaperType options:
 * DOODLES (custom subtle Compose Canvas vector motifs), SOLID, GRADIENT, and CUSTOM_PHOTO.
 */
@Composable
fun LearnChannelWallpaperBackground(
    config: LearnThemeConfig,
    theme: LearnResolvedTheme,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Box(modifier = modifier.fillMaxSize()) {
        when (config.wallpaperType) {
            LearnWallpaperType.SOLID -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(theme.canvasBg)
                )
            }
            LearnWallpaperType.GRADIENT -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    theme.canvasBg,
                                    theme.accentColor.copy(alpha = if (theme.isDark) 0.14f else 0.10f),
                                    theme.canvasBgEnd
                                )
                            )
                        )
                )
            }
            LearnWallpaperType.CUSTOM_PHOTO -> {
                val photoFile = config.customPhotoPath?.let { File(it) }?.takeIf { it.exists() }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(theme.canvasBg)
                )
                if (photoFile != null) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(photoFile)
                            .crossfade(true)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    val dimAlpha = (1f - config.wallpaperBrightness.coerceIn(0.15f, 1f)) * 0.78f
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                (if (theme.isDark) Color.Black else Color.White).copy(alpha = dimAlpha)
                            )
                    )
                }
            }
            LearnWallpaperType.DOODLES -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(theme.canvasBg, theme.canvasBgEnd)
                            )
                        )
                )
                val motifAlpha = config.wallpaperOpacity.coerceIn(0.06f, 0.45f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawLearnDoodlePattern(
                        color = theme.doodleColor.copy(alpha = motifAlpha)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawLearnDoodlePattern(color: Color) {
    val stepX = 110f * density
    val stepY = 110f * density
    val stroke = Stroke(width = 1.35f * density, cap = StrokeCap.Round)
    val cols = (size.width / stepX).toInt() + 2
    val rows = (size.height / stepY).toInt() + 2

    for (r in 0..rows) {
        for (c in 0..cols) {
            val offsetX = if (r % 2 == 1) stepX * 0.48f else 0f
            val cx = c * stepX + offsetX + 24f * density
            val cy = r * stepY + 28f * density
            when ((r * 3 + c) % 4) {
                0 -> {
                    // Speech bubble doodle
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(cx - 14f * density, cy - 10f * density),
                        size = Size(28f * density, 19f * density),
                        cornerRadius = CornerRadius(6f * density, 6f * density),
                        style = stroke
                    )
                    drawLine(
                        color = color,
                        start = Offset(cx - 7f * density, cy - 2f * density),
                        end = Offset(cx + 7f * density, cy - 2f * density),
                        strokeWidth = 1.2f * density,
                        cap = StrokeCap.Round
                    )
                }
                1 -> {
                    // Sound wave doodle
                    for (bar in -1..1) {
                        val h = if (bar == 0) 14f * density else 8f * density
                        drawLine(
                            color = color,
                            start = Offset(cx + bar * 6f * density, cy - h / 2f),
                            end = Offset(cx + bar * 6f * density, cy + h / 2f),
                            strokeWidth = 1.5f * density,
                            cap = StrokeCap.Round
                        )
                    }
                }
                2 -> {
                    // Globe circle doodle
                    val radius = 11f * density
                    drawCircle(color = color, radius = radius, center = Offset(cx, cy), style = stroke)
                    drawLine(
                        color = color,
                        start = Offset(cx - radius, cy),
                        end = Offset(cx + radius, cy),
                        strokeWidth = 1.1f * density
                    )
                    drawLine(
                        color = color,
                        start = Offset(cx, cy - radius),
                        end = Offset(cx, cy + radius),
                        strokeWidth = 1.1f * density
                    )
                }
                else -> {
                    // Sparkle / book star doodle
                    val arm = 8f * density
                    drawLine(
                        color = color,
                        start = Offset(cx - arm, cy),
                        end = Offset(cx + arm, cy),
                        strokeWidth = 1.3f * density,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = color,
                        start = Offset(cx, cy - arm),
                        end = Offset(cx, cy + arm),
                        strokeWidth = 1.3f * density,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

/**
 * Vector box + sphere spatial diagram supporting all 12 SpatialPose values for PREPOSITION_DIAGRAM.
 */
@Composable
fun LearnSpatialCanvas(
    pose: SpatialPose,
    palette: EditorialBoardColors,
    isHighlighted: Boolean = false,
    modifier: Modifier = Modifier
) {
    val boxFill = if (palette.isLight) Color(0xFFE9DEC8) else Color(0xFF1F3654)
    val boxStroke = if (palette.isLight) Color(0xFF9A7B56) else Color(0xFF60A5FA)
    val sphereFill = if (isHighlighted) Color(0xFF22C55E) else palette.accent
    val sphereGlow = sphereFill.copy(alpha = 0.28f)
    val arrowColor = if (palette.isLight) Color(0xFFB45309) else Color(0xFFFBBF24)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val boxW = w * 0.34f
        val boxH = h * 0.34f
        val center = Offset(w * 0.50f, h * 0.56f)
        val sphereR = (minOf(w, h) * 0.115f).coerceAtLeast(6f)
        val dashed = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)

        fun drawBox(topLeft: Offset, boxSize: Size = Size(boxW, boxH), alpha: Float = 1f) {
            drawRoundRect(
                color = boxFill.copy(alpha = alpha),
                topLeft = topLeft,
                size = boxSize,
                cornerRadius = CornerRadius(8f, 8f)
            )
            drawRoundRect(
                color = boxStroke.copy(alpha = alpha),
                topLeft = topLeft,
                size = boxSize,
                cornerRadius = CornerRadius(8f, 8f),
                style = Stroke(width = 2.2f)
            )
        }

        fun drawSphere(pos: Offset) {
            drawCircle(color = sphereGlow, radius = sphereR * 1.48f, center = pos)
            drawCircle(color = sphereFill, radius = sphereR, center = pos)
            drawCircle(
                color = Color.White.copy(alpha = 0.45f),
                radius = sphereR * 0.32f,
                center = Offset(pos.x - sphereR * 0.3f, pos.y - sphereR * 0.3f)
            )
        }

        fun drawArrowHead(tip: Offset, angleRad: Double) {
            val headLen = sphereR * 0.9f
            val a1 = angleRad + PI * 0.82
            val a2 = angleRad - PI * 0.82
            val p1 = Offset(tip.x + (cos(a1) * headLen).toFloat(), tip.y + (sin(a1) * headLen).toFloat())
            val p2 = Offset(tip.x + (cos(a2) * headLen).toFloat(), tip.y + (sin(a2) * headLen).toFloat())
            drawLine(arrowColor, tip, p1, strokeWidth = 2.6f, cap = StrokeCap.Round)
            drawLine(arrowColor, tip, p2, strokeWidth = 2.6f, cap = StrokeCap.Round)
        }

        val defaultBoxTopLeft = Offset(center.x - boxW / 2f, center.y - boxH / 2f)

        when (pose) {
            SpatialPose.IN -> {
                drawBox(defaultBoxTopLeft, alpha = 0.55f)
                drawSphere(center)
            }
            SpatialPose.ON -> {
                drawBox(Offset(center.x - boxW / 2f, h * 0.52f))
                drawSphere(Offset(center.x, h * 0.52f - sphereR - 2f))
            }
            SpatialPose.UNDER -> {
                drawBox(Offset(center.x - boxW / 2f, h * 0.18f))
                drawSphere(Offset(center.x, h * 0.18f + boxH + sphereR + 5f))
            }
            SpatialPose.OVER -> {
                drawBox(Offset(center.x - boxW / 2f, h * 0.54f))
                val arcPath = Path().apply {
                    moveTo(w * 0.22f, h * 0.42f)
                    quadraticTo(w * 0.50f, h * 0.06f, w * 0.78f, h * 0.42f)
                }
                drawPath(arcPath, color = arrowColor, style = Stroke(width = 2.4f, pathEffect = dashed))
                drawSphere(Offset(center.x, h * 0.22f))
            }
            SpatialPose.NEXT_TO -> {
                val leftBox = Offset(w * 0.22f, center.y - boxH / 2f)
                drawBox(leftBox)
                drawSphere(Offset(leftBox.x + boxW + sphereR + 10f, center.y))
            }
            SpatialPose.BETWEEN -> {
                val smallBox = Size(boxW * 0.72f, boxH * 0.88f)
                drawBox(Offset(w * 0.10f, center.y - smallBox.height / 2f), smallBox)
                drawBox(Offset(w * 0.90f - smallBox.width, center.y - smallBox.height / 2f), smallBox)
                drawSphere(center)
            }
            SpatialPose.BEHIND -> {
                drawSphere(Offset(center.x + boxW * 0.34f, center.y - boxH * 0.34f))
                drawBox(Offset(center.x - boxW * 0.55f, center.y - boxH * 0.35f))
            }
            SpatialPose.IN_FRONT_OF -> {
                drawBox(Offset(center.x - boxW * 0.42f, center.y - boxH * 0.62f), alpha = 0.78f)
                drawSphere(Offset(center.x - boxW * 0.12f, center.y + boxH * 0.34f))
            }
            SpatialPose.INTO -> {
                val rightBox = Offset(w * 0.48f, center.y - boxH / 2f)
                drawBox(rightBox, alpha = 0.65f)
                val start = Offset(w * 0.18f, center.y)
                val end = Offset(rightBox.x + boxW * 0.46f, center.y)
                drawLine(arrowColor, start, end, strokeWidth = 2.6f, pathEffect = dashed, cap = StrokeCap.Round)
                drawArrowHead(end, 0.0)
                drawSphere(Offset(w * 0.22f, center.y))
            }
            SpatialPose.OUT_OF -> {
                val leftBox = Offset(w * 0.16f, center.y - boxH / 2f)
                drawBox(leftBox, alpha = 0.65f)
                val start = Offset(leftBox.x + boxW * 0.52f, center.y)
                val end = Offset(w * 0.78f, center.y)
                drawLine(arrowColor, start, end, strokeWidth = 2.6f, pathEffect = dashed, cap = StrokeCap.Round)
                drawArrowHead(end, 0.0)
                drawSphere(Offset(w * 0.80f, center.y))
            }
            SpatialPose.THROUGH -> {
                val midBox = Offset(center.x - boxW * 0.40f, center.y - boxH / 2f)
                drawBox(midBox, Size(boxW * 0.80f, boxH), alpha = 0.55f)
                val start = Offset(w * 0.12f, center.y)
                val end = Offset(w * 0.86f, center.y)
                drawLine(arrowColor, start, end, strokeWidth = 2.6f, pathEffect = dashed, cap = StrokeCap.Round)
                drawArrowHead(end, 0.0)
                drawSphere(Offset(w * 0.84f, center.y))
            }
            SpatialPose.AROUND -> {
                drawBox(defaultBoxTopLeft)
                drawOval(
                    color = arrowColor,
                    topLeft = Offset(center.x - boxW * 0.88f, center.y - boxH * 0.74f),
                    size = Size(boxW * 1.76f, boxH * 1.48f),
                    style = Stroke(width = 2.4f, pathEffect = dashed)
                )
                drawSphere(Offset(center.x + boxW * 0.88f, center.y))
            }
        }
    }
}
