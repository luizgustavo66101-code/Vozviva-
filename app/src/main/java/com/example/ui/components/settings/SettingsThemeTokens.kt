package com.example.ui.components.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Exact visual identity for the Fluent Voice Settings area:
 * Deep navy background (#071426), frosted secondary surfaces (#0D2038),
 * crisp cyan (#69DFFF) and electric blue (#168BFF) accents, and high-contrast typography.
 */
internal object SettingsPalette {
    val DeepNavyBg = Color(0xFF071426)
    val SecondarySurface = Color(0xFF0D2038)
    val CyanAccent = Color(0xFF69DFFF)
    val ElectricBlue = Color(0xFF168BFF)
    val TextPrimary = Color(0xFFF5FAFF)
    val TextSecondary = Color(0xFF8DAFCB)

    val ScrimOverlay = Color(0xB8030A14)
    val SubtleHairline = TextSecondary.copy(alpha = 0.13f)
    val CardContainer = SecondarySurface.copy(alpha = 0.78f)
    val NestedContainer = DeepNavyBg.copy(alpha = 0.56f)

    val SheetSheenBrush = Brush.verticalGradient(
        colors = listOf(
            SecondarySurface.copy(alpha = 0.42f),
            DeepNavyBg,
            Color(0xFF050F1D)
        )
    )

    val GlassCardSheenBrush = Brush.verticalGradient(
        colors = listOf(
            CyanAccent.copy(alpha = 0.055f),
            Color.Transparent,
            DeepNavyBg.copy(alpha = 0.18f)
        )
    )

    val DefaultGlassBorderBrush = Brush.verticalGradient(
        colors = listOf(
            CyanAccent.copy(alpha = 0.22f),
            TextSecondary.copy(alpha = 0.10f)
        )
    )
}

@Composable
internal fun SettingsGlassCard(
    modifier: Modifier = Modifier,
    borderBrush: Brush = SettingsPalette.DefaultGlassBorderBrush,
    accentBorderColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val cardShape = RoundedCornerShape(20.dp)
    val border = if (accentBorderColor != null) {
        BorderStroke(0.9.dp, accentBorderColor)
    } else {
        BorderStroke(0.85.dp, borderBrush)
    }

    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = SettingsPalette.CardContainer),
        border = border,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SettingsPalette.GlassCardSheenBrush),
            content = content
        )
    }
}

@Composable
internal fun SettingsSectionLabel(
    title: String,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(SettingsPalette.CyanAccent.copy(alpha = 0.85f))
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                color = SettingsPalette.TextSecondary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                letterSpacing = 1.1.sp
            )
        )
    }
}

@Composable
internal fun SettingsIconBadge(
    icon: ImageVector,
    isActive: Boolean = true,
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(11.dp))
            .background(
                if (isActive) {
                    SettingsPalette.ElectricBlue.copy(alpha = 0.18f)
                } else {
                    SettingsPalette.TextSecondary.copy(alpha = 0.10f)
                }
            )
            .border(
                width = 0.75.dp,
                color = if (isActive) {
                    SettingsPalette.CyanAccent.copy(alpha = 0.28f)
                } else {
                    SettingsPalette.TextSecondary.copy(alpha = 0.16f)
                },
                shape = RoundedCornerShape(11.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isActive) SettingsPalette.CyanAccent else SettingsPalette.TextSecondary,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
internal fun SettingsPillBadge(
    text: String,
    isHighlighted: Boolean = true,
    accentColor: Color = SettingsPalette.CyanAccent,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isHighlighted) {
            accentColor.copy(alpha = 0.14f)
        } else {
            SettingsPalette.TextSecondary.copy(alpha = 0.12f)
        },
        border = BorderStroke(
            width = 0.75.dp,
            color = if (isHighlighted) {
                accentColor.copy(alpha = 0.34f)
            } else {
                SettingsPalette.TextSecondary.copy(alpha = 0.22f)
            }
        ),
        modifier = modifier
    ) {
        Text(
            text = text,
            color = if (isHighlighted) accentColor else SettingsPalette.TextSecondary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
internal fun SettingsSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = SettingsPalette.TextPrimary,
            checkedTrackColor = SettingsPalette.ElectricBlue,
            checkedBorderColor = SettingsPalette.CyanAccent.copy(alpha = 0.45f),
            uncheckedThumbColor = SettingsPalette.TextSecondary,
            uncheckedTrackColor = SettingsPalette.DeepNavyBg,
            uncheckedBorderColor = SettingsPalette.TextSecondary.copy(alpha = 0.35f)
        ),
        modifier = modifier
    )
}

@Composable
internal fun settingsRadioButtonColors() = RadioButtonDefaults.colors(
    selectedColor = SettingsPalette.CyanAccent,
    unselectedColor = SettingsPalette.TextSecondary.copy(alpha = 0.75f)
)

@Composable
internal fun settingsSliderColors() = SliderDefaults.colors(
    thumbColor = SettingsPalette.CyanAccent,
    activeTrackColor = SettingsPalette.ElectricBlue,
    inactiveTrackColor = SettingsPalette.TextSecondary.copy(alpha = 0.22f),
    activeTickColor = SettingsPalette.CyanAccent.copy(alpha = 0.45f),
    inactiveTickColor = SettingsPalette.TextSecondary.copy(alpha = 0.18f)
)

internal fun settingsOptionContainerColor(selected: Boolean): Color =
    if (selected) SettingsPalette.ElectricBlue.copy(alpha = 0.16f) else SettingsPalette.NestedContainer

internal fun settingsOptionBorder(selected: Boolean): BorderStroke = BorderStroke(
    width = if (selected) 1.dp else 0.75.dp,
    color = if (selected) {
        SettingsPalette.CyanAccent.copy(alpha = 0.55f)
    } else {
        SettingsPalette.TextSecondary.copy(alpha = 0.15f)
    }
)
