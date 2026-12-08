package com.example.ui.components.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.TtsEngine
import com.example.audio.VoiceGender
import com.example.ui.TranslationUiState
import com.example.ui.TranslationViewModel

@Composable
internal fun AutoSpeakSettingCard(
    autoSpeakEnabled: Boolean,
    onToggle: () -> Unit
) {
    SettingsToggleRow(
        title = "Falar tradução automaticamente",
        subtitle = "Lê em voz alta ao concluir cada tradução",
        icon = Icons.AutoMirrored.Filled.VolumeUp,
        checked = autoSpeakEnabled,
        onCheckedChange = { onToggle() },
        rowTestTag = "settings_auto_speak_card",
        switchTestTag = "settings_auto_speak_switch"
    )
}

@Composable
internal fun VoiceSelectionCard(
    uiState: TranslationUiState,
    viewModel: TranslationViewModel
) {
    @Suppress("DEPRECATION")
    val isSystemVoiceSelected = uiState.ttsEngine == TtsEngine.SYSTEM_DEFAULT ||
        uiState.voiceGender == VoiceGender.SYSTEM_DEFAULT
    val isHelenaSelected = !isSystemVoiceSelected && uiState.voiceGender == VoiceGender.FEMALE
    val isLucasSelected = !isSystemVoiceSelected && uiState.voiceGender == VoiceGender.MALE

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_voice_selection_card")
    ) {
        Text(
            text = "Voz da tradução",
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Medium,
                color = SettingsPalette.TextPrimary,
                fontSize = 14.5.sp
            ),
            modifier = Modifier.padding(top = 6.dp)
        )
        Text(
            text = "Helena e Lucas usam voz natural online e o aparelho offline.",
            style = MaterialTheme.typography.bodySmall.copy(
                color = SettingsPalette.TextSecondary,
                fontSize = 12.sp
            ),
            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
        )

        VoiceOptionRow(
            name = "Helena",
            tag = "IA • Feminina",
            description = "Voz natural suave",
            isSelected = isHelenaSelected,
            rowTestTag = "voice_option_helena",
            previewTestTag = "voice_preview_helena",
            onSelect = {
                viewModel.setTtsEngine(TtsEngine.NATURAL_NEURAL)
                viewModel.setVoiceGender(VoiceGender.FEMALE)
                viewModel.resetSpeechSettings()
            },
            onPreview = {
                viewModel.setTtsEngine(TtsEngine.NATURAL_NEURAL)
                viewModel.setVoiceGender(VoiceGender.FEMALE)
                viewModel.resetSpeechSettings()
                viewModel.previewVoicePersona(VoiceGender.FEMALE)
            }
        )

        SettingsListDivider(modifier = Modifier.padding(start = 42.dp))

        VoiceOptionRow(
            name = "Lucas",
            tag = "IA • Masculina",
            description = "Voz natural clara",
            isSelected = isLucasSelected,
            rowTestTag = "voice_option_lucas",
            previewTestTag = "voice_preview_lucas",
            onSelect = {
                viewModel.setTtsEngine(TtsEngine.NATURAL_NEURAL)
                viewModel.setVoiceGender(VoiceGender.MALE)
                viewModel.resetSpeechSettings()
            },
            onPreview = {
                viewModel.setTtsEngine(TtsEngine.NATURAL_NEURAL)
                viewModel.setVoiceGender(VoiceGender.MALE)
                viewModel.resetSpeechSettings()
                viewModel.previewVoicePersona(VoiceGender.MALE)
            }
        )

        SettingsListDivider(modifier = Modifier.padding(start = 42.dp))

        VoiceOptionRow(
            name = "Voz do Aparelho",
            tag = "Offline",
            description = "Voz nativa do Android",
            isSelected = isSystemVoiceSelected,
            rowTestTag = "voice_option_system",
            previewTestTag = "voice_preview_system",
            onSelect = {
                viewModel.setTtsEngine(TtsEngine.SYSTEM_DEFAULT)
                viewModel.setVoiceGender(VoiceGender.SYSTEM_DEFAULT)
                viewModel.resetSpeechSettings()
            },
            onPreview = {
                viewModel.setTtsEngine(TtsEngine.SYSTEM_DEFAULT)
                viewModel.setVoiceGender(VoiceGender.SYSTEM_DEFAULT)
                viewModel.resetSpeechSettings()
                viewModel.previewVoicePersona(VoiceGender.SYSTEM_DEFAULT)
            }
        )
    }
}

@Composable
private fun VoiceOptionRow(
    name: String,
    tag: String,
    description: String,
    isSelected: Boolean,
    rowTestTag: String,
    previewTestTag: String,
    onSelect: () -> Unit,
    onPreview: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(settingsOptionContainerColor(isSelected))
            .testTag(rowTestTag)
            .clickable { onSelect() }
            .padding(vertical = 6.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            RadioButton(
                selected = isSelected,
                onClick = onSelect,
                colors = settingsRadioButtonColors()
            )
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = name,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = SettingsPalette.TextPrimary,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    SettingsPillBadge(
                        text = tag,
                        isHighlighted = isSelected
                    )
                }
                Text(
                    text = description,
                    color = SettingsPalette.TextSecondary,
                    fontSize = 12.sp
                )
            }
        }

        TextButton(
            onClick = onPreview,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .testTag(previewTestTag),
            colors = ButtonDefaults.textButtonColors(
                contentColor = SettingsPalette.CyanAccent
            )
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = "Ouvir $name",
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Ouvir", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
