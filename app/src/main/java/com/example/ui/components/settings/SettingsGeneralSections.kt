package com.example.ui.components.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.LongTextConfirmationPreferences
import com.example.ui.TranslationUiState
import com.example.ui.TranslationViewModel
import com.example.ui.theme.StatusAmber

@Composable
internal fun SettingsHeaderRow(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SettingsIconBadge(
                icon = Icons.Outlined.Settings,
                isActive = true,
                size = 40.dp,
                iconSize = 20.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 21.sp,
                            color = SettingsPalette.TextPrimary,
                            letterSpacing = (-0.3).sp
                        )
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(SettingsPalette.CyanAccent)
                    )
                }
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = SettingsPalette.TextSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }

        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(SettingsPalette.SecondarySurface.copy(alpha = 0.72f))
                .border(
                    width = 0.75.dp,
                    color = SettingsPalette.TextSecondary.copy(alpha = 0.18f),
                    shape = CircleShape
                )
                .testTag("settings_close_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(R.string.settings_done),
                tint = SettingsPalette.TextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
internal fun HistoryGlassSettingCard(
    isHistoryGlassEnabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    SettingsGlassCard(
        modifier = Modifier.testTag("settings_history_glass_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .clickable { onToggle(!isHistoryGlassEnabled) }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalAlignment = Alignment.Top
            ) {
                SettingsIconBadge(
                    icon = Icons.Outlined.AutoFixHigh,
                    isActive = isHistoryGlassEnabled
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = stringResource(R.string.settings_history_glass_title),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = SettingsPalette.TextPrimary,
                            fontSize = 14.sp
                        )
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = stringResource(R.string.settings_history_glass_desc),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = SettingsPalette.TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.5.sp
                        )
                    )
                }
            }
            SettingsSwitch(
                checked = isHistoryGlassEnabled,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag("settings_history_glass_switch")
            )
        }
    }
}

@Composable
internal fun LongTextConfirmationSettingCard(
    uiState: TranslationUiState,
    viewModel: TranslationViewModel
) {
    SettingsGlassCard(
        modifier = Modifier.testTag("settings_confirm_long_text_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .clickable { viewModel.setConfirmLongTextEnabled(!uiState.isConfirmLongTextEnabled) }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    SettingsIconBadge(
                        icon = Icons.AutoMirrored.Outlined.Notes,
                        isActive = uiState.isConfirmLongTextEnabled
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.settings_confirm_long_text_title),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = SettingsPalette.TextPrimary,
                                fontSize = 14.sp
                            )
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = stringResource(R.string.settings_confirm_long_text_desc),
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = SettingsPalette.TextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.5.sp
                            )
                        )
                    }
                }
                SettingsSwitch(
                    checked = uiState.isConfirmLongTextEnabled,
                    onCheckedChange = { enabled -> viewModel.setConfirmLongTextEnabled(enabled) },
                    modifier = Modifier.testTag("settings_confirm_long_text_switch")
                )
            }

            HorizontalDivider(
                thickness = 0.75.dp,
                color = SettingsPalette.SubtleHairline,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("settings_long_text_limit_section")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_confirm_long_text_limit_label),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = SettingsPalette.TextPrimary.copy(alpha = 0.90f),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SettingsPalette.CyanAccent.copy(alpha = 0.14f),
                        border = BorderStroke(0.75.dp, SettingsPalette.CyanAccent.copy(alpha = 0.36f))
                    ) {
                        Text(
                            text = stringResource(
                                R.string.settings_confirm_long_text_limit_value,
                                uiState.longTextCharLimit
                            ),
                            color = SettingsPalette.CyanAccent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                .testTag("settings_long_text_limit_value")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                val quickPresets = listOf(100, 300, 500, 1000)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickPresets.forEach { preset ->
                        val isSelected = uiState.longTextCharLimit == preset
                        Surface(
                            shape = RoundedCornerShape(11.dp),
                            color = settingsOptionContainerColor(isSelected),
                            border = settingsOptionBorder(isSelected),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .clickable { viewModel.setConfirmLongTextLimit(preset) }
                                .testTag("settings_long_text_preset_$preset")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "$preset",
                                    color = if (isSelected) SettingsPalette.TextPrimary else SettingsPalette.TextSecondary,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.5.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val canDecrease = uiState.longTextCharLimit > LongTextConfirmationPreferences.MIN_CHAR_LIMIT
                    val canIncrease = uiState.longTextCharLimit < LongTextConfirmationPreferences.MAX_CHAR_LIMIT

                    FilledTonalIconButton(
                        onClick = { viewModel.setConfirmLongTextLimit(uiState.longTextCharLimit - 50) },
                        enabled = canDecrease,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = SettingsPalette.NestedContainer,
                            contentColor = SettingsPalette.CyanAccent,
                            disabledContainerColor = SettingsPalette.NestedContainer.copy(alpha = 0.45f),
                            disabledContentColor = SettingsPalette.TextSecondary.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("settings_long_text_limit_decrease")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Remove,
                            contentDescription = "Diminuir limite em 50 caracteres",
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Text(
                        text = "Ajuste fino (±50 • 100 a 1000)",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = SettingsPalette.TextSecondary,
                            fontSize = 11.5.sp
                        )
                    )

                    FilledTonalIconButton(
                        onClick = { viewModel.setConfirmLongTextLimit(uiState.longTextCharLimit + 50) },
                        enabled = canIncrease,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = SettingsPalette.NestedContainer,
                            contentColor = SettingsPalette.CyanAccent,
                            disabledContainerColor = SettingsPalette.NestedContainer.copy(alpha = 0.45f),
                            disabledContentColor = SettingsPalette.TextSecondary.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("settings_long_text_limit_increase")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Aumentar limite em 50 caracteres",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun NaturalizeTranslationSettingCard(
    uiState: TranslationUiState,
    viewModel: TranslationViewModel
) {
    SettingsGlassCard(
        modifier = Modifier.testTag("settings_naturalize_translation_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .clickable {
                    viewModel.setNaturalizeTranslationEnabled(!uiState.isNaturalizeTranslationEnabled)
                }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalAlignment = Alignment.Top
            ) {
                SettingsIconBadge(
                    icon = Icons.Default.AutoAwesome,
                    isActive = uiState.isNaturalizeTranslationEnabled
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_naturalize_title),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = SettingsPalette.TextPrimary,
                            fontSize = 14.sp
                        )
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = stringResource(R.string.settings_naturalize_desc),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = SettingsPalette.TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.5.sp
                        )
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val statusText = when {
                        uiState.isNaturalizeTranslationEnabled && uiState.isNetworkOnline ->
                            stringResource(R.string.settings_naturalize_status_auto)
                        uiState.isNaturalizeTranslationEnabled ->
                            stringResource(R.string.settings_naturalize_status_auto_offline)
                        else ->
                            stringResource(R.string.settings_naturalize_status_manual)
                    }
                    val statusColor = when {
                        uiState.isNaturalizeTranslationEnabled && uiState.isNetworkOnline ->
                            SettingsPalette.CyanAccent
                        uiState.isNaturalizeTranslationEnabled -> StatusAmber
                        else -> SettingsPalette.TextSecondary
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = statusColor,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        ),
                        modifier = Modifier.testTag("settings_naturalize_translation_status")
                    )
                }
            }
            SettingsSwitch(
                checked = uiState.isNaturalizeTranslationEnabled,
                onCheckedChange = { enabled ->
                    viewModel.setNaturalizeTranslationEnabled(enabled)
                },
                modifier = Modifier.testTag("settings_naturalize_translation_switch")
            )
        }
    }
}
