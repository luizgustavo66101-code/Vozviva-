package com.example.ui.components.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.SettingsSuggest
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.TtsEngine
import com.example.audio.VoiceGender
import com.example.data.model.VoiceEngine
import com.example.ui.TranslationUiState
import com.example.ui.TranslationViewModel
import java.util.Locale

@Composable
internal fun VoiceEngineSelectorCard(
    voiceEngine: VoiceEngine,
    onSelectEngine: (VoiceEngine) -> Unit
) {
    SettingsGlassCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SettingsIconBadge(icon = Icons.Outlined.Memory)
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Motor de Reconhecimento e Tradução",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = SettingsPalette.TextPrimary,
                        fontSize = 14.sp
                    )
                )
            }
            Spacer(modifier = Modifier.height(12.dp))

            val isNative = voiceEngine == VoiceEngine.NATIVE_MLKIT
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = settingsOptionContainerColor(isNative),
                border = settingsOptionBorder(isNative),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelectEngine(VoiceEngine.NATIVE_MLKIT) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = isNative,
                        onClick = { onSelectEngine(VoiceEngine.NATIVE_MLKIT) },
                        colors = settingsRadioButtonColors()
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Android Nativo + ML Kit (Recomendado)",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = SettingsPalette.TextPrimary,
                                fontSize = 13.sp
                            )
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "100% On-Device, sem necessidade de chave de API, latência mínima e privacidade total.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = SettingsPalette.TextSecondary,
                                fontSize = 11.5.sp,
                                lineHeight = 15.5.sp
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val isGemini = voiceEngine == VoiceEngine.GEMINI_LIVE
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = settingsOptionContainerColor(isGemini),
                border = settingsOptionBorder(isGemini),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelectEngine(VoiceEngine.GEMINI_LIVE) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = isGemini,
                        onClick = { onSelectEngine(VoiceEngine.GEMINI_LIVE) },
                        colors = settingsRadioButtonColors()
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Gemini Live API (Nuvem)",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = SettingsPalette.TextPrimary,
                                    fontSize = 13.sp
                                )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Outlined.CloudQueue,
                                contentDescription = null,
                                tint = SettingsPalette.CyanAccent.copy(alpha = 0.85f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Streaming de voz neural via WebSocket (requer chave Gemini API).",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = SettingsPalette.TextSecondary,
                                fontSize = 11.5.sp,
                                lineHeight = 15.5.sp
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AutoSpeakSettingCard(
    autoSpeakEnabled: Boolean,
    onToggle: () -> Unit
) {
    SettingsGlassCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .clickable { onToggle() }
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
                    icon = Icons.AutoMirrored.Filled.VolumeUp,
                    isActive = autoSpeakEnabled
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Falar Tradução Automaticamente",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = SettingsPalette.TextPrimary,
                            fontSize = 14.sp
                        )
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Sintetiza em áudio cada frase traduzida usando o motor TTS do Android.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = SettingsPalette.TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.5.sp
                        )
                    )
                }
            }
            SettingsSwitch(
                checked = autoSpeakEnabled,
                onCheckedChange = { onToggle() }
            )
        }
    }
}

@Composable
internal fun VoicePersonaSelectorCard(
    selectedGender: VoiceGender,
    onSelectGender: (VoiceGender) -> Unit,
    onPreviewGender: (VoiceGender) -> Unit
) {
    SettingsGlassCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SettingsIconBadge(icon = Icons.Outlined.RecordVoiceOver)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Voz da Tradução",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = SettingsPalette.TextPrimary,
                            fontSize = 14.5.sp
                        )
                    )
                }
                SettingsPillBadge(
                    text = "Perfil Neural",
                    isHighlighted = true
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Escolha o tipo de voz que lerá suas traduções em voz alta. O gênero escolhido será usado em qualquer idioma traduzido.",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = SettingsPalette.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.5.sp
                )
            )

            Spacer(modifier = Modifier.height(14.dp))

            VoicePersonaOptionRow(
                name = "Helena",
                tag = "Feminina",
                description = "Voz suave, natural e expressiva",
                icon = Icons.Outlined.Person,
                isSelected = selectedGender == VoiceGender.FEMALE,
                onSelect = { onSelectGender(VoiceGender.FEMALE) },
                onPreview = { onPreviewGender(VoiceGender.FEMALE) }
            )

            Spacer(modifier = Modifier.height(8.dp))

            VoicePersonaOptionRow(
                name = "Lucas",
                tag = "Masculino",
                description = "Voz firme, clara e equilibrada",
                icon = Icons.Outlined.Person,
                isSelected = selectedGender == VoiceGender.MALE,
                onSelect = { onSelectGender(VoiceGender.MALE) },
                onPreview = { onPreviewGender(VoiceGender.MALE) }
            )

            Spacer(modifier = Modifier.height(8.dp))

            VoicePersonaOptionRow(
                name = "Padrão do Sistema",
                tag = null,
                description = "Voz original do seu dispositivo Android",
                icon = Icons.Outlined.SettingsSuggest,
                isSelected = selectedGender == VoiceGender.SYSTEM_DEFAULT,
                onSelect = { onSelectGender(VoiceGender.SYSTEM_DEFAULT) },
                onPreview = { onPreviewGender(VoiceGender.SYSTEM_DEFAULT) }
            )
        }
    }
}

@Composable
private fun VoicePersonaOptionRow(
    name: String,
    tag: String?,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onPreview: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = settingsOptionContainerColor(isSelected),
        border = settingsOptionBorder(isSelected),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onSelect() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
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
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isSelected) SettingsPalette.CyanAccent else SettingsPalette.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = name,
                            fontWeight = FontWeight.SemiBold,
                            color = SettingsPalette.TextPrimary,
                            fontSize = 13.5.sp
                        )
                        if (tag != null) {
                            Spacer(modifier = Modifier.width(6.dp))
                            SettingsPillBadge(
                                text = tag,
                                isHighlighted = isSelected
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = description,
                        color = SettingsPalette.TextSecondary,
                        fontSize = 11.5.sp
                    )
                }
            }

            OutlinedButton(
                onClick = onPreview,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.defaultMinSize(minHeight = 36.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = SettingsPalette.CyanAccent
                ),
                border = BorderStroke(0.85.dp, SettingsPalette.CyanAccent.copy(alpha = 0.42f))
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Ouvir", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
internal fun VoiceTuningSettingCard(
    uiState: TranslationUiState,
    viewModel: TranslationViewModel
) {
    SettingsGlassCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    SettingsIconBadge(icon = Icons.Outlined.Tune)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Ajustes de Voz (Velocidade & Tom)",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = SettingsPalette.TextPrimary,
                            fontSize = 14.sp
                        )
                    )
                }

                if (uiState.speechRate != 1.0f || uiState.speechPitch != 1.0f) {
                    TextButton(
                        onClick = { viewModel.resetSpeechSettings() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 36.dp)
                            .testTag("reset_speech_settings_btn")
                    ) {
                        Text(
                            text = "Restaurar 1.0x",
                            color = SettingsPalette.CyanAccent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Velocidade de Fala",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = SettingsPalette.TextSecondary,
                            fontSize = 12.sp
                        )
                    )
                    SettingsPillBadge(
                        text = String.format(Locale.US, "%.1fx", uiState.speechRate),
                        isHighlighted = true
                    )
                }

                Slider(
                    value = uiState.speechRate,
                    onValueChange = { viewModel.setSpeechRate(it) },
                    valueRange = 0.5f..2.0f,
                    steps = 14,
                    colors = settingsSliderColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("speech_rate_slider")
                )
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Tom da Voz (Grave / Agudo)",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = SettingsPalette.TextSecondary,
                            fontSize = 12.sp
                        )
                    )
                    SettingsPillBadge(
                        text = String.format(Locale.US, "%.1fx", uiState.speechPitch),
                        isHighlighted = true,
                        accentColor = SettingsPalette.ElectricBlue
                    )
                }

                Slider(
                    value = uiState.speechPitch,
                    onValueChange = { viewModel.setSpeechPitch(it) },
                    valueRange = 0.5f..1.5f,
                    steps = 9,
                    colors = settingsSliderColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("speech_pitch_slider")
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            OutlinedButton(
                onClick = { viewModel.previewVoicePersona(uiState.voiceGender) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 44.dp)
                    .testTag("test_voice_settings_btn"),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = SettingsPalette.NestedContainer,
                    contentColor = SettingsPalette.TextPrimary
                ),
                border = BorderStroke(0.9.dp, SettingsPalette.CyanAccent.copy(alpha = 0.42f))
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = null,
                    tint = SettingsPalette.CyanAccent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Testar Voz com Ajustes Atuais",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
internal fun TtsSynthesisEngineCard(
    uiState: TranslationUiState,
    viewModel: TranslationViewModel
) {
    var selectedGenderFilter by remember { mutableStateOf<VoiceGender?>(null) }

    SettingsGlassCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SettingsIconBadge(icon = Icons.Default.GraphicEq)
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Motor Tecnológico de Síntese",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = SettingsPalette.TextPrimary,
                        fontSize = 14.5.sp
                    )
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            val isSystemTts = uiState.ttsEngine == TtsEngine.SYSTEM_DEFAULT
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = settingsOptionContainerColor(isSystemTts),
                border = settingsOptionBorder(isSystemTts),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { viewModel.setTtsEngine(TtsEngine.SYSTEM_DEFAULT) }
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = isSystemTts,
                        onClick = { viewModel.setTtsEngine(TtsEngine.SYSTEM_DEFAULT) },
                        colors = settingsRadioButtonColors()
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Voz do Sistema (Android TTS Nativo)",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = SettingsPalette.TextPrimary,
                                fontSize = 13.sp
                            )
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Voz nativa do aparelho, rápida e sem necessidade de downloads de modelos.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = SettingsPalette.TextSecondary,
                                fontSize = 11.5.sp,
                                lineHeight = 15.5.sp
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val isSherpa = uiState.ttsEngine == TtsEngine.SHERPA_ONNX_VITS
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = settingsOptionContainerColor(isSherpa),
                border = settingsOptionBorder(isSherpa),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { viewModel.setTtsEngine(TtsEngine.SHERPA_ONNX_VITS) }
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = isSherpa,
                        onClick = { viewModel.setTtsEngine(TtsEngine.SHERPA_ONNX_VITS) },
                        colors = settingsRadioButtonColors()
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Vozes Neurais VITS (Sherpa-onnx)",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = SettingsPalette.TextPrimary,
                                    fontSize = 13.sp
                                ),
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            SettingsPillBadge(
                                text = "On-Device",
                                isHighlighted = isSherpa
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Modelos neurais avançados (18 a 22 MB). Voz ultra-realista 100% offline com fallback automático.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = SettingsPalette.TextSecondary,
                                fontSize = 11.5.sp,
                                lineHeight = 15.5.sp
                            )
                        )
                    }
                }
            }

            if (isSherpa) {
                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(thickness = 0.75.dp, color = SettingsPalette.SubtleHairline)
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Modelos Neurais Disponíveis",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = SettingsPalette.TextPrimary,
                        fontSize = 12.5.sp
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GenderFilterChip(
                        label = "Todas",
                        selected = selectedGenderFilter == null,
                        onClick = { selectedGenderFilter = null }
                    )
                    GenderFilterChip(
                        label = "Femininas",
                        selected = selectedGenderFilter == VoiceGender.FEMALE,
                        onClick = { selectedGenderFilter = VoiceGender.FEMALE }
                    )
                    GenderFilterChip(
                        label = "Masculinas",
                        selected = selectedGenderFilter == VoiceGender.MALE,
                        onClick = { selectedGenderFilter = VoiceGender.MALE }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                val filteredModels = uiState.sherpaModels.filter { model ->
                    selectedGenderFilter == null || model.gender == selectedGenderFilter
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filteredModels.forEach { model ->
                        val isModelSelected = uiState.selectedSherpaModelId == model.id && model.isDownloaded
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = settingsOptionContainerColor(isModelSelected),
                            border = settingsOptionBorder(isModelSelected),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = model.isDownloaded) {
                                    viewModel.selectSherpaModel(model.id)
                                }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    ) {
                                        Text(text = model.flagEmoji, fontSize = 16.sp)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = model.name,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = SettingsPalette.TextPrimary,
                                                    fontSize = 12.5.sp
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                SettingsPillBadge(
                                                    text = if (model.gender == VoiceGender.FEMALE) "Fem" else "Masc",
                                                    isHighlighted = isModelSelected
                                                )
                                            }
                                            Text(
                                                text = "${model.speaker} • ${model.sizeMb} MB",
                                                color = SettingsPalette.TextSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }

                                    if (model.isDownloading) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            CircularProgressIndicator(
                                                progress = { model.downloadProgress },
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = SettingsPalette.CyanAccent
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "${(model.downloadProgress * 100).toInt()}%",
                                                fontSize = 11.sp,
                                                color = SettingsPalette.CyanAccent,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    } else if (model.isDownloaded) {
                                        if (isModelSelected) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = SettingsPalette.CyanAccent.copy(alpha = 0.16f),
                                                border = BorderStroke(0.85.dp, SettingsPalette.CyanAccent.copy(alpha = 0.5f))
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = null,
                                                        tint = SettingsPalette.CyanAccent,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = "Voz Ativa",
                                                        color = SettingsPalette.CyanAccent,
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        } else {
                                            OutlinedButton(
                                                onClick = { viewModel.selectSherpaModel(model.id) },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(0.85.dp, SettingsPalette.TextSecondary.copy(alpha = 0.35f)),
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    contentColor = SettingsPalette.TextPrimary
                                                ),
                                                modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                                            ) {
                                                Text(
                                                    text = "Usar Voz",
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    } else {
                                        Button(
                                            onClick = { viewModel.downloadSherpaModel(model.id) },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(9.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = SettingsPalette.ElectricBlue,
                                                contentColor = SettingsPalette.TextPrimary
                                            ),
                                            modifier = Modifier.defaultMinSize(minHeight = 34.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Download,
                                                contentDescription = null,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Baixar", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }

                                if (model.isDownloaded) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            onClick = { viewModel.previewSherpaVoice(model) },
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            border = BorderStroke(0.75.dp, SettingsPalette.CyanAccent.copy(alpha = 0.36f)),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = SettingsPalette.CyanAccent
                                            ),
                                            modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Ouvir Prévia", fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                                        }

                                        IconButton(
                                            onClick = { viewModel.deleteSherpaModel(model.id) },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Excluir modelo",
                                                tint = SettingsPalette.TextSecondary.copy(alpha = 0.7f),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Nota: Se a voz neural de um idioma não estiver baixada, a tradução falará usando a voz nativa do sistema automaticamente no mesmo gênero configurado.",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = SettingsPalette.TextSecondary.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                )
            }
        }
    }
}

@Composable
private fun GenderFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = SettingsPalette.NestedContainer,
            labelColor = SettingsPalette.TextSecondary,
            selectedContainerColor = SettingsPalette.ElectricBlue.copy(alpha = 0.22f),
            selectedLabelColor = SettingsPalette.CyanAccent
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = SettingsPalette.TextSecondary.copy(alpha = 0.22f),
            selectedBorderColor = SettingsPalette.CyanAccent.copy(alpha = 0.55f)
        )
    )
}
