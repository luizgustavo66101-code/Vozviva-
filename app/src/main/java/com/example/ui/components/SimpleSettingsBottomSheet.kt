package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.TranslationViewModel
import com.example.ui.components.settings.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimpleSettingsBottomSheet(
    viewModel: TranslationViewModel,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SettingsPalette.DeepNavyBg,
        scrimColor = SettingsPalette.ScrimOverlay,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(SettingsPalette.TextSecondary.copy(alpha = 0.35f))
            )
        },
        modifier = modifier.testTag("simple_settings_bottom_sheet")
    ) {
        ProvideSafeTextToolbar {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SettingsPalette.SheetSheenBrush)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(top = 8.dp, bottom = 28.dp)
                        .navigationBarsPadding()
                ) {
                    SettingsHeaderRow(onDismiss = onDismiss)

                    Spacer(modifier = Modifier.height(22.dp))

                    // Grupo 1: Aparência & Texto
                    SettingsSectionLabel(title = "Aparência & Texto")
                    Spacer(modifier = Modifier.height(10.dp))

                    HistoryGlassSettingCard(
                        isHistoryGlassEnabled = uiState.isHistoryGlassEnabled,
                        onToggle = { enabled -> viewModel.setHistoryGlassEnabled(enabled) }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    LongTextConfirmationSettingCard(
                        uiState = uiState,
                        viewModel = viewModel
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    NaturalizeTranslationSettingCard(
                        uiState = uiState,
                        viewModel = viewModel
                    )

                    Spacer(modifier = Modifier.height(22.dp))

                    // Grupo 2: Voz & Síntese
                    SettingsSectionLabel(title = "Voz & Síntese")
                    Spacer(modifier = Modifier.height(10.dp))

                    VoiceEngineSelectorCard(
                        voiceEngine = uiState.voiceEngine,
                        onSelectEngine = { engine -> viewModel.setVoiceEngine(engine) }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    AutoSpeakSettingCard(
                        autoSpeakEnabled = uiState.autoSpeakVoiceTranslation,
                        onToggle = { viewModel.toggleAutoSpeakVoiceTranslation() }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    VoicePersonaSelectorCard(
                        selectedGender = uiState.voiceGender,
                        onSelectGender = { gender -> viewModel.setVoiceGender(gender) },
                        onPreviewGender = { gender -> viewModel.previewVoicePersona(gender) }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    VoiceTuningSettingCard(
                        uiState = uiState,
                        viewModel = viewModel
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    TtsSynthesisEngineCard(
                        uiState = uiState,
                        viewModel = viewModel
                    )

                    Spacer(modifier = Modifier.height(22.dp))

                    // Grupo 3: Conexão & Diagnóstico
                    SettingsSectionLabel(title = "Conexão & Diagnóstico")
                    Spacer(modifier = Modifier.height(10.dp))

                    GeminiApiKeySettingCard(
                        uiState = uiState,
                        viewModel = viewModel
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    AudioPipelineTestCard(viewModel = viewModel)

                    Spacer(modifier = Modifier.height(22.dp))

                    // Grupo 4: Sobre o aplicativo
                    SettingsSectionLabel(title = stringResource(R.string.settings_about_title))
                    Spacer(modifier = Modifier.height(10.dp))

                    AboutAppSettingCard()

                    Spacer(modifier = Modifier.height(22.dp))

                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SettingsPalette.ElectricBlue,
                            contentColor = SettingsPalette.TextPrimary
                        ),
                        border = BorderStroke(0.85.dp, SettingsPalette.CyanAccent.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("settings_done_button")
                    ) {
                        Text(
                            text = stringResource(R.string.settings_done),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = SettingsPalette.TextPrimary
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    SettingsInstitutionalFooter()
                }
            }
        }
    }
}
