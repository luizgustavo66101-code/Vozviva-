package com.example.ui.components.settings

import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.ui.TranslationUiState
import com.example.ui.TranslationViewModel
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusRed

@Composable
internal fun GeminiApiKeySettingCard(
    uiState: TranslationUiState,
    viewModel: TranslationViewModel
) {
    var inputKey by remember { mutableStateOf("") }
    var isApiKeyVisible by remember { mutableStateOf(false) }
    var saveSuccessMessage by remember { mutableStateOf<String?>(null) }

    SettingsGlassCard(
        accentBorderColor = if (uiState.hasValidApiKey) {
            SettingsPalette.CyanAccent.copy(alpha = 0.34f)
        } else {
            StatusAmber.copy(alpha = 0.35f)
        }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SettingsIconBadge(
                        icon = Icons.Outlined.VpnKey,
                        isActive = uiState.hasValidApiKey
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.api_key_title),
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = SettingsPalette.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (uiState.hasValidApiKey) SettingsPalette.CyanAccent else StatusAmber)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (uiState.hasValidApiKey) "Ativa" else "Opcional",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (uiState.hasValidApiKey) SettingsPalette.CyanAccent else StatusAmber,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (uiState.hasValidApiKey) {
                Text(
                    text = "Chave conectada: ${uiState.currentApiKeyMasked}",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = SettingsPalette.TextPrimary,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp
                    )
                )
            } else {
                Text(
                    text = "Chave Gemini não configurada (opcional para o modo nuvem).",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = SettingsPalette.TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.5.sp
                    )
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = inputKey,
                onValueChange = { inputKey = it },
                placeholder = {
                    Text(
                        text = if (uiState.hasValidApiKey) "Substituir chave (AIzaSy...)" else "Cole sua chave (AIzaSy...)",
                        color = SettingsPalette.TextSecondary.copy(alpha = 0.6f),
                        fontSize = 13.sp
                    )
                },
                singleLine = true,
                visualTransformation = if (isApiKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Password
                ),
                trailingIcon = {
                    IconButton(
                        onClick = { isApiKeyVisible = !isApiKeyVisible },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (isApiKeyVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (isApiKeyVisible) "Ocultar chave da API" else "Mostrar chave da API",
                            tint = SettingsPalette.TextSecondary
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SettingsPalette.NestedContainer,
                    unfocusedContainerColor = SettingsPalette.NestedContainer,
                    focusedBorderColor = SettingsPalette.CyanAccent,
                    unfocusedBorderColor = SettingsPalette.TextSecondary.copy(alpha = 0.24f),
                    focusedTextColor = SettingsPalette.TextPrimary,
                    unfocusedTextColor = SettingsPalette.TextPrimary,
                    cursorColor = SettingsPalette.CyanAccent
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("api_key_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (inputKey.isNotBlank()) {
                            viewModel.saveApiKey(inputKey)
                            inputKey = ""
                            saveSuccessMessage = "Chave salva com sucesso!"
                        }
                    },
                    enabled = inputKey.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SettingsPalette.ElectricBlue,
                        contentColor = SettingsPalette.TextPrimary,
                        disabledContainerColor = SettingsPalette.ElectricBlue.copy(alpha = 0.28f),
                        disabledContentColor = SettingsPalette.TextSecondary.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 44.dp)
                ) {
                    Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.api_key_save), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                if (uiState.hasValidApiKey) {
                    OutlinedButton(
                        onClick = {
                            viewModel.clearApiKey()
                            saveSuccessMessage = "Chave removida."
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusRed.copy(alpha = 0.9f)),
                        border = BorderStroke(0.9.dp, StatusRed.copy(alpha = 0.42f)),
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                    ) {
                        Text("Remover", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            saveSuccessMessage?.let { msg ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = msg,
                    color = StatusGreen,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
internal fun AudioPipelineTestCard(
    viewModel: TranslationViewModel
) {
    SettingsGlassCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsIconBadge(icon = Icons.Outlined.GraphicEq)
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Teste do Pipeline de Áudio",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = SettingsPalette.TextPrimary,
                        fontSize = 14.sp
                    )
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Teste a reprodução do sintetizador e a animação de legendas em tempo real.",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    color = SettingsPalette.TextSecondary,
                    lineHeight = 16.5.sp
                )
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = {
                    viewModel.testDemoPhrase(
                        original = "Testing audio synthesizer and live transcription...",
                        translation = "Sintetizador e transcrição de áudio testados com sucesso!"
                    )
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = SettingsPalette.NestedContainer,
                    contentColor = SettingsPalette.TextPrimary
                ),
                border = BorderStroke(0.9.dp, SettingsPalette.CyanAccent.copy(alpha = 0.42f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 44.dp)
                    .testTag("settings_audio_pipeline_test_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = null,
                    tint = SettingsPalette.CyanAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Executar Teste de Áudio e Fala",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
internal fun AboutAppSettingCard(
    modifier: Modifier = Modifier
) {
    SettingsGlassCard(
        modifier = modifier.testTag("settings_about_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    SettingsIconBadge(icon = Icons.Outlined.Info)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = SettingsPalette.TextPrimary,
                                fontSize = 14.5.sp
                            )
                        )
                        Text(
                            text = stringResource(R.string.settings_about_title),
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = SettingsPalette.TextSecondary,
                                fontSize = 11.5.sp
                            )
                        )
                    }
                }
                SettingsPillBadge(
                    text = stringResource(R.string.settings_about_version, BuildConfig.VERSION_NAME),
                    isHighlighted = true,
                    modifier = Modifier.testTag("settings_about_version")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = stringResource(R.string.settings_about_tagline),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = SettingsPalette.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.5.sp
                )
            )

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(thickness = 0.75.dp, color = SettingsPalette.SubtleHairline)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_about_architecture_label),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = SettingsPalette.TextSecondary,
                        fontSize = 11.5.sp
                    )
                )
                Text(
                    text = stringResource(R.string.settings_about_architecture_value),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = SettingsPalette.CyanAccent,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp
                    )
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_about_privacy_label),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = SettingsPalette.TextSecondary,
                        fontSize = 11.5.sp
                    )
                )
                Text(
                    text = stringResource(R.string.settings_about_privacy_value),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = SettingsPalette.TextPrimary.copy(alpha = 0.90f),
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.5.sp
                    )
                )
            }
        }
    }
}

@Composable
internal fun SettingsInstitutionalFooter(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val installedVersion = remember(context) {
        try {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            packageInfo.versionName?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
        } catch (_: Throwable) {
            BuildConfig.VERSION_NAME
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .testTag("settings_institutional_footer")
    ) {
        HorizontalDivider(
            thickness = 0.75.dp,
            color = SettingsPalette.SubtleHairline,
            modifier = Modifier.padding(horizontal = 24.dp)
        )

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(SettingsPalette.CyanAccent.copy(alpha = 0.85f))
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = stringResource(R.string.settings_institutional_brand),
                style = MaterialTheme.typography.labelMedium.copy(
                    color = SettingsPalette.TextPrimary.copy(alpha = 0.90f),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    letterSpacing = 2.2.sp
                ),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.width(7.dp))
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(SettingsPalette.CyanAccent.copy(alpha = 0.85f))
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = stringResource(R.string.settings_institutional_slogan),
            style = MaterialTheme.typography.bodySmall.copy(
                color = SettingsPalette.CyanAccent.copy(alpha = 0.85f),
                fontWeight = FontWeight.Medium,
                fontSize = 11.5.sp,
                letterSpacing = 0.4.sp
            ),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = stringResource(R.string.settings_about_version, installedVersion),
            style = MaterialTheme.typography.bodySmall.copy(
                color = SettingsPalette.TextSecondary.copy(alpha = 0.92f),
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("settings_institutional_version")
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = stringResource(R.string.settings_institutional_product),
            style = MaterialTheme.typography.bodySmall.copy(
                color = SettingsPalette.TextSecondary.copy(alpha = 0.85f),
                fontSize = 11.sp
            ),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = stringResource(R.string.settings_institutional_developer),
            style = MaterialTheme.typography.bodySmall.copy(
                color = SettingsPalette.TextSecondary.copy(alpha = 0.85f),
                fontSize = 11.sp
            ),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.settings_institutional_copyright),
            style = MaterialTheme.typography.labelSmall.copy(
                color = SettingsPalette.TextSecondary.copy(alpha = 0.68f),
                fontSize = 10.5.sp
            ),
            textAlign = TextAlign.Center
        )
    }
}
