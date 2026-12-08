package com.example.ui.components.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Minimalist dark-navy Settings design tokens and flat-list row primitives for VozViva.
 */
internal object SettingsPalette {
    val DeepNavyBg = Color(0xFF071426)
    val SecondarySurface = Color(0xFF0D2038)
    val CyanAccent = Color(0xFF69DFFF)
    val ElectricBlue = Color(0xFF168BFF)
    val TextPrimary = Color(0xFFF5FAFF)
    val TextSecondary = Color(0xFF8DAFCB)
    val DestructiveRed = Color(0xFFFF6B73)

    val ScrimOverlay = Color(0xB8030A14)
    val SubtleHairline = TextSecondary.copy(alpha = 0.14f)
    val NestedContainer = DeepNavyBg.copy(alpha = 0.56f)

    val SheetSheenBrush = Brush.verticalGradient(
        colors = listOf(
            SecondarySurface.copy(alpha = 0.35f),
            DeepNavyBg,
            Color(0xFF050F1D)
        )
    )
}

@Composable
internal fun SettingsSectionLabel(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(
            color = SettingsPalette.CyanAccent.copy(alpha = 0.85f),
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            letterSpacing = 1.1.sp
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 18.dp, bottom = 6.dp)
    )
}

@Composable
internal fun SettingsListDivider(
    modifier: Modifier = Modifier
) {
    HorizontalDivider(
        thickness = 0.75.dp,
        color = SettingsPalette.SubtleHairline,
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
internal fun SettingsToggleRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    rowTestTag: String,
    switchTestTag: String,
    modifier: Modifier = Modifier,
    subtitleColor: Color = SettingsPalette.TextSecondary,
    subtitleTestTag: String? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .testTag(rowTestTag)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 12.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) SettingsPalette.CyanAccent else SettingsPalette.TextSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                        color = SettingsPalette.TextPrimary,
                        fontSize = 14.5.sp
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = subtitleColor,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    ),
                    modifier = if (subtitleTestTag != null) {
                        Modifier.testTag(subtitleTestTag)
                    } else {
                        Modifier
                    }
                )
            }
        }
        SettingsSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(switchTestTag)
        )
    }
}

@Composable
internal fun SettingsActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    rowTestTag: String,
    modifier: Modifier = Modifier,
    iconTint: Color = SettingsPalette.TextSecondary,
    titleColor: Color = SettingsPalette.TextPrimary,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .testTag(rowTestTag)
            .clickable { onClick() }
            .padding(vertical = 12.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                        color = titleColor,
                        fontSize = 14.5.sp
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = SettingsPalette.TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                )
            }
        }
        trailing?.invoke()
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
        shape = RoundedCornerShape(6.dp),
        color = if (isHighlighted) {
            accentColor.copy(alpha = 0.14f)
        } else {
            SettingsPalette.TextSecondary.copy(alpha = 0.12f)
        },
        modifier = modifier
    ) {
        Text(
            text = text,
            color = if (isHighlighted) accentColor else SettingsPalette.TextSecondary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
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

internal fun settingsOptionContainerColor(selected: Boolean): Color =
    if (selected) SettingsPalette.ElectricBlue.copy(alpha = 0.14f) else Color.Transparent

internal fun settingsOptionBorder(selected: Boolean): BorderStroke = BorderStroke(
    width = if (selected) 1.dp else 0.75.dp,
    color = if (selected) {
        SettingsPalette.CyanAccent.copy(alpha = 0.55f)
    } else {
        SettingsPalette.TextSecondary.copy(alpha = 0.18f)
    }
)
