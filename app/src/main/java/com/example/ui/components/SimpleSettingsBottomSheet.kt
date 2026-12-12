package com.example.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.TranslationViewModel
import com.example.ui.components.settings.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimpleSettingsBottomSheet(
    viewModel: TranslationViewModel,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var activeLegalTab by remember { mutableStateOf<LegalDocumentTab?>(null) }

    val exportDataLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val success = try {
                    val json = viewModel.buildUserDataExportJson()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(json.toByteArray(Charsets.UTF_8))
                            stream.flush()
                        } ?: error("OutputStream unavailable")
                    }
                    true
                } catch (_: Throwable) {
                    false
                }
                Toast.makeText(
                    context,
                    context.getString(
                        if (success) R.string.settings_export_data_success_toast
                        else R.string.settings_export_data_error_toast
                    ),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SettingsPalette.SheetSheenBrush)
                    .padding(horizontal = 20.dp)
            ) {
                SettingsHeaderRow(
                    onDismiss = onDismiss,
                    modifier = Modifier.padding(top = 4.dp)
                )
                SettingsListDivider()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 4.dp, bottom = 28.dp)
                        .navigationBarsPadding()
                ) {

                    // Voz & Reprodução
                    SettingsSectionLabel(title = "Voz")

                    VoiceSelectionCard(
                        uiState = uiState,
                        viewModel = viewModel
                    )

                    SettingsListDivider()

                    AutoSpeakSettingCard(
                        autoSpeakEnabled = uiState.autoSpeakVoiceTranslation,
                        onToggle = { viewModel.toggleAutoSpeakVoiceTranslation() }
                    )

                    SettingsListDivider()

                    // Tradução & Aparência
                    SettingsSectionLabel(title = "Tradução e Interface")

                    NaturalizeTranslationSettingCard(
                        uiState = uiState,
                        viewModel = viewModel
                    )

                    SettingsListDivider()

                    LongTextConfirmationSettingCard(
                        uiState = uiState,
                        viewModel = viewModel
                    )

                    SettingsListDivider()

                    HistoryGlassSettingCard(
                        isHistoryGlassEnabled = uiState.isHistoryGlassEnabled,
                        onToggle = { enabled -> viewModel.setHistoryGlassEnabled(enabled) }
                    )

                    SettingsListDivider()

                    // Conta e Sincronização
                    SettingsSectionLabel(title = stringResource(R.string.account_section_title))

                    SettingsAccountSection(
                        accountState = uiState.accountSync,
                        onSignInClick = { viewModel.signInWithGoogle(context) },
                        onSyncNowClick = { viewModel.syncAccountNow() },
                        onSignOutClick = { viewModel.signOutFromAccount() },
                        onDismissError = { viewModel.dismissAccountSyncError() },
                        onDeleteAccountClick = { viewModel.deleteAccountAndAllData(context) },
                        onOpenLegalDocument = { tab -> activeLegalTab = tab }
                    )

                    SettingsListDivider()

                    // Privacidade & Dados
                    SettingsSectionLabel(title = "Privacidade e Dados")

                    PrivacyAndDataSection(
                        onClearAllLocalData = { viewModel.clearAllLocalData() },
                        onOpenPrivacyPolicy = { activeLegalTab = LegalDocumentTab.PRIVACY_LGPD },
                        onOpenTerms = { activeLegalTab = LegalDocumentTab.TERMS_OF_USE },
                        onExportDataClick = {
                            try {
                                exportDataLauncher.launch("vozviva-dados.json")
                            } catch (_: Throwable) {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.settings_export_data_error_toast),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    )

                    SettingsListDivider()

                    // Sobre
                    SettingsSectionLabel(title = stringResource(R.string.settings_about_title))

                    AboutAppSettingCard()

                    SettingsListDivider()

                    SettingsInstitutionalFooter()
                }
            }
        }
    }

    activeLegalTab?.let { tab ->
        LegalDocumentsSheet(
            initialTab = tab,
            onDismiss = { activeLegalTab = null }
        )
    }
}
