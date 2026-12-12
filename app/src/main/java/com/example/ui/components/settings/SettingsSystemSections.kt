package com.example.ui.components.settings

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R

@Composable
internal fun PrivacyAndDataSection(
    onClearAllLocalData: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit = {},
    onOpenTerms: () -> Unit = {},
    onExportDataClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        SettingsActionRow(
            title = stringResource(R.string.settings_privacy_title),
            subtitle = stringResource(R.string.settings_privacy_subtitle),
            icon = Icons.Outlined.PrivacyTip,
            onClick = { showPrivacyDialog = true },
            rowTestTag = "settings_privacy_row",
            trailing = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = SettingsPalette.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        )

        SettingsListDivider()

        SettingsActionRow(
            title = stringResource(R.string.settings_privacy_policy_title),
            subtitle = stringResource(R.string.settings_privacy_policy_subtitle),
            icon = Icons.Outlined.VerifiedUser,
            onClick = onOpenPrivacyPolicy,
            rowTestTag = "settings_privacy_policy_row",
            trailing = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = SettingsPalette.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        )

        SettingsListDivider()

        SettingsActionRow(
            title = stringResource(R.string.settings_terms_title),
            subtitle = stringResource(R.string.settings_terms_subtitle),
            icon = Icons.Outlined.Description,
            onClick = onOpenTerms,
            rowTestTag = "settings_terms_row",
            trailing = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = SettingsPalette.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        )

        SettingsListDivider()

        SettingsActionRow(
            title = stringResource(R.string.settings_export_data_title),
            subtitle = stringResource(R.string.settings_export_data_subtitle),
            icon = Icons.Outlined.Download,
            onClick = onExportDataClick,
            rowTestTag = "settings_export_data_row",
            trailing = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = SettingsPalette.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        )

        SettingsListDivider()

        SettingsActionRow(
            title = stringResource(R.string.settings_clear_data_title),
            subtitle = stringResource(R.string.settings_clear_data_subtitle),
            icon = Icons.Outlined.DeleteOutline,
            iconTint = SettingsPalette.DestructiveRed,
            titleColor = SettingsPalette.DestructiveRed,
            onClick = { showClearConfirmDialog = true },
            rowTestTag = "settings_clear_data_row"
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            containerColor = SettingsPalette.SecondarySurface,
            titleContentColor = SettingsPalette.TextPrimary,
            textContentColor = SettingsPalette.TextSecondary,
            title = {
                Text(
                    text = stringResource(R.string.settings_privacy_title),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp
                )
            },
            text = {
                Text(
                    text = "${stringResource(R.string.settings_privacy_dialog_body)}\n\n• ${stringResource(R.string.account_privacy_cloud_note)}",
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { showPrivacyDialog = false },
                    modifier = Modifier.testTag("settings_privacy_close")
                ) {
                    Text(
                        text = stringResource(R.string.settings_privacy_dialog_close),
                        color = SettingsPalette.CyanAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            modifier = Modifier.testTag("settings_privacy_dialog")
        )
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            containerColor = SettingsPalette.SecondarySurface,
            titleContentColor = SettingsPalette.TextPrimary,
            textContentColor = SettingsPalette.TextSecondary,
            title = {
                Text(
                    text = stringResource(R.string.settings_clear_data_confirm_title),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.settings_clear_data_confirm_desc),
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearConfirmDialog = false },
                    modifier = Modifier.testTag("settings_clear_data_cancel")
                ) {
                    Text(
                        text = stringResource(R.string.settings_clear_data_cancel),
                        color = SettingsPalette.TextSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirmDialog = false
                        onClearAllLocalData()
                        Toast.makeText(
                            context,
                            context.getString(R.string.settings_clear_data_done_toast),
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.testTag("settings_clear_data_confirm")
                ) {
                    Text(
                        text = stringResource(R.string.settings_clear_data_confirm_action),
                        color = SettingsPalette.DestructiveRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            modifier = Modifier.testTag("settings_clear_data_dialog")
        )
    }
}

@Composable
internal fun AboutAppSettingCard(
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp, horizontal = 2.dp)
            .testTag("settings_about_card"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = SettingsPalette.TextSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = SettingsPalette.TextPrimary,
                        fontSize = 14.5.sp
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${stringResource(R.string.settings_about_architecture_value)} • ${stringResource(R.string.settings_about_privacy_value)}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = SettingsPalette.TextSecondary,
                        fontSize = 12.sp
                    )
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        SettingsPillBadge(
            text = stringResource(R.string.settings_about_version, BuildConfig.VERSION_NAME),
            isHighlighted = true,
            modifier = Modifier.testTag("settings_about_version")
        )
    }
}

@Composable
internal fun SettingsInstitutionalFooter(
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 18.dp, bottom = 6.dp)
            .testTag("settings_institutional_footer")
    ) {
        Text(
            text = "${stringResource(R.string.settings_institutional_brand)} • ${stringResource(R.string.settings_institutional_slogan)}",
            style = MaterialTheme.typography.labelSmall.copy(
                color = SettingsPalette.TextSecondary.copy(alpha = 0.82f),
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                letterSpacing = 0.6.sp
            ),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(3.dp))

        Text(
            text = stringResource(R.string.settings_institutional_developer),
            style = MaterialTheme.typography.labelSmall.copy(
                color = SettingsPalette.TextSecondary.copy(alpha = 0.68f),
                fontSize = 10.5.sp
            ),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = stringResource(R.string.settings_institutional_copyright),
            style = MaterialTheme.typography.labelSmall.copy(
                color = SettingsPalette.TextSecondary.copy(alpha = 0.62f),
                fontSize = 10.5.sp
            ),
            textAlign = TextAlign.Center
        )
    }
}
