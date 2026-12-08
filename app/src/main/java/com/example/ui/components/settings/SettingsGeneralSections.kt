package com.example.ui.components.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Close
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
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = SettingsPalette.TextPrimary,
                letterSpacing = (-0.3).sp
            )
        )

        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .size(48.dp)
                .testTag("settings_close_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(R.string.settings_done),
                tint = SettingsPalette.TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun HistoryGlassSettingCard(
    isHistoryGlassEnabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    SettingsToggleRow(
        title = stringResource(R.string.settings_history_glass_title),
        subtitle = "Visual translúcido no painel de Histórico",
        icon = Icons.Outlined.AutoFixHigh,
        checked = isHistoryGlassEnabled,
        onCheckedChange = onToggle,
        rowTestTag = "settings_history_glass_card",
        switchTestTag = "settings_history_glass_switch"
    )
}

@Composable
internal fun LongTextConfirmationSettingCard(
    uiState: TranslationUiState,
    viewModel: TranslationViewModel
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsToggleRow(
            title = stringResource(R.string.settings_confirm_long_text_title),
            subtitle = "Pede confirmação acima de ${uiState.longTextCharLimit} caracteres",
            icon = Icons.AutoMirrored.Outlined.Notes,
            checked = uiState.isConfirmLongTextEnabled,
            onCheckedChange = { enabled -> viewModel.setConfirmLongTextEnabled(enabled) },
            rowTestTag = "settings_confirm_long_text_card",
            switchTestTag = "settings_confirm_long_text_switch"
        )

        AnimatedVisibility(
            visible = uiState.isConfirmLongTextEnabled,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 34.dp, bottom = 14.dp, top = 2.dp)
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
                            color = SettingsPalette.TextSecondary,
                            fontSize = 12.sp
                        )
                    )
                    Text(
                        text = stringResource(
                            R.string.settings_confirm_long_text_limit_value,
                            uiState.longTextCharLimit
                        ),
                        color = SettingsPalette.CyanAccent,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        modifier = Modifier.testTag("settings_long_text_limit_value")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                val quickPresets = listOf(100, 300, 500, 1000)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickPresets.forEach { preset ->
                        val isSelected = uiState.longTextCharLimit == preset
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) {
                                SettingsPalette.ElectricBlue.copy(alpha = 0.18f)
                            } else {
                                SettingsPalette.SecondarySurface.copy(alpha = 0.55f)
                            },
                            border = settingsOptionBorder(isSelected),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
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

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val canDecrease = uiState.longTextCharLimit > LongTextConfirmationPreferences.MIN_CHAR_LIMIT
                    val canIncrease = uiState.longTextCharLimit < LongTextConfirmationPreferences.MAX_CHAR_LIMIT

                    OutlinedIconButton(
                        onClick = { viewModel.setConfirmLongTextLimit(uiState.longTextCharLimit - 50) },
                        enabled = canDecrease,
                        border = BorderStroke(
                            0.75.dp,
                            SettingsPalette.TextSecondary.copy(alpha = if (canDecrease) 0.25f else 0.1f)
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("settings_long_text_limit_decrease")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Remove,
                            contentDescription = "Diminuir limite em 50 caracteres",
                            tint = if (canDecrease) SettingsPalette.CyanAccent else SettingsPalette.TextSecondary.copy(alpha = 0.35f),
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

                    OutlinedIconButton(
                        onClick = { viewModel.setConfirmLongTextLimit(uiState.longTextCharLimit + 50) },
                        enabled = canIncrease,
                        border = BorderStroke(
                            0.75.dp,
                            SettingsPalette.TextSecondary.copy(alpha = if (canIncrease) 0.25f else 0.1f)
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("settings_long_text_limit_increase")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Aumentar limite em 50 caracteres",
                            tint = if (canIncrease) SettingsPalette.CyanAccent else SettingsPalette.TextSecondary.copy(alpha = 0.35f),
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

    SettingsToggleRow(
        title = stringResource(R.string.settings_naturalize_title),
        subtitle = statusText,
        subtitleColor = statusColor,
        subtitleTestTag = "settings_naturalize_translation_status",
        icon = Icons.Default.AutoAwesome,
        checked = uiState.isNaturalizeTranslationEnabled,
        onCheckedChange = { enabled -> viewModel.setNaturalizeTranslationEnabled(enabled) },
        rowTestTag = "settings_naturalize_translation_card",
        switchTestTag = "settings_naturalize_translation_switch"
    )
}
