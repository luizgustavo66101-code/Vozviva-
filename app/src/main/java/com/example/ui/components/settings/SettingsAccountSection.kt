package com.example.ui.components.settings

import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.cloud.AccountSyncUiState
import java.util.Date

@Composable
internal fun SettingsAccountSection(
    accountState: AccountSyncUiState,
    onSignInClick: () -> Unit,
    onSyncNowClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onDismissError: () -> Unit,
    onDeleteAccountClick: () -> Unit = {},
    onOpenLegalDocument: (LegalDocumentTab) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showSignOutDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

    LaunchedEffect(accountState.accountActionNotice) {
        val notice = accountState.accountActionNotice
        if (!notice.isNullOrBlank()) {
            Toast.makeText(context, notice, Toast.LENGTH_LONG).show()
            onDismissError()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .testTag("settings_account_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!accountState.isSignedIn) {
            val disclosurePrefix = stringResource(R.string.account_legal_disclosure_prefix)
            val disclosureTerms = stringResource(R.string.account_legal_disclosure_terms)
            val disclosureAnd = stringResource(R.string.account_legal_disclosure_and)
            val disclosurePrivacy = stringResource(R.string.account_legal_disclosure_privacy)
            val linkStyle = TextLinkStyles(
                style = SpanStyle(
                    color = SettingsPalette.CyanAccent,
                    fontWeight = FontWeight.Medium,
                    textDecoration = TextDecoration.Underline
                )
            )
            val legalDisclosure = remember(
                disclosurePrefix,
                disclosureTerms,
                disclosureAnd,
                disclosurePrivacy
            ) {
                buildAnnotatedString {
                    append(disclosurePrefix)
                    pushLink(
                        LinkAnnotation.Clickable(
                            tag = "legal_terms",
                            styles = linkStyle,
                            linkInteractionListener = { onOpenLegalDocument(LegalDocumentTab.TERMS_OF_USE) }
                        )
                    )
                    append(disclosureTerms)
                    pop()
                    append(disclosureAnd)
                    pushLink(
                        LinkAnnotation.Clickable(
                            tag = "legal_privacy",
                            styles = linkStyle,
                            linkInteractionListener = { onOpenLegalDocument(LegalDocumentTab.PRIVACY_LGPD) }
                        )
                    )
                    append(disclosurePrivacy)
                    pop()
                    append(".")
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SettingsPalette.SecondarySurface.copy(alpha = 0.72f),
                border = BorderStroke(0.85.dp, SettingsPalette.TextSecondary.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(SettingsPalette.ElectricBlue.copy(alpha = 0.16f))
                                .border(0.8.dp, SettingsPalette.CyanAccent.copy(alpha = 0.35f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AccountCircle,
                                contentDescription = null,
                                tint = SettingsPalette.CyanAccent,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.account_signed_out_title),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = SettingsPalette.TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.5.sp
                                )
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.account_signed_out_desc),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = SettingsPalette.TextSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp
                                )
                            )
                        }
                    }

                    Button(
                        onClick = onSignInClick,
                        enabled = !accountState.isAuthBusy,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SettingsPalette.ElectricBlue,
                            contentColor = Color.White,
                            disabledContainerColor = SettingsPalette.ElectricBlue.copy(alpha = 0.45f),
                            disabledContentColor = Color.White.copy(alpha = 0.75f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_account_google_sign_in")
                    ) {
                        if (accountState.isAuthBusy) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.account_google_signing_in),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.account_google_sign_in_cta),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp
                            )
                        }
                    }

                    Text(
                        text = legalDisclosure,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = SettingsPalette.TextSecondary,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp
                        ),
                        modifier = Modifier.testTag("account_legal_disclosure")
                    )
                }
            }
        } else {
            val formattedSyncTime = remember(accountState.lastSyncedAtMs) {
                accountState.lastSyncedAtMs?.let { ts ->
                    DateFormat.getTimeFormat(context).format(Date(ts))
                }
            }
            val syncLabel = when {
                accountState.isSyncing -> stringResource(R.string.account_sync_status_syncing)
                accountState.syncErrorMessage != null -> stringResource(R.string.account_sync_status_error)
                formattedSyncTime != null -> stringResource(R.string.account_sync_status_synced_time, formattedSyncTime)
                else -> stringResource(R.string.account_sync_status_synced)
            }
            val initials = remember(accountState.displayName, accountState.email) {
                val base = accountState.displayName?.trim().takeIf { !it.isNullOrEmpty() }
                    ?: accountState.email?.trim().orEmpty()
                base.take(1).uppercase().ifBlank { "V" }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SettingsPalette.SecondarySurface.copy(alpha = 0.85f),
                border = BorderStroke(0.9.dp, SettingsPalette.CyanAccent.copy(alpha = 0.28f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("account_signed_in_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(SettingsPalette.ElectricBlue.copy(alpha = 0.24f))
                                .border(1.dp, SettingsPalette.CyanAccent.copy(alpha = 0.55f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initials,
                                color = SettingsPalette.CyanAccent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = accountState.displayName?.takeIf { it.isNotBlank() }
                                    ?: stringResource(R.string.account_signed_in_fallback_name),
                                color = SettingsPalette.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!accountState.email.isNullOrBlank()) {
                                Text(
                                    text = accountState.email,
                                    color = SettingsPalette.TextSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = when {
                                        accountState.syncErrorMessage != null -> Icons.Outlined.CloudOff
                                        else -> Icons.Outlined.CloudDone
                                    },
                                    contentDescription = null,
                                    tint = if (accountState.syncErrorMessage != null) {
                                        SettingsPalette.DestructiveRed
                                    } else {
                                        SettingsPalette.CyanAccent
                                    },
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = syncLabel,
                                    color = if (accountState.syncErrorMessage != null) {
                                        SettingsPalette.DestructiveRed
                                    } else {
                                        SettingsPalette.CyanAccent
                                    },
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.testTag("account_sync_status_text")
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onSyncNowClick,
                            enabled = !accountState.isSyncing && !accountState.isAuthBusy,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.85.dp, SettingsPalette.CyanAccent.copy(alpha = 0.4f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = SettingsPalette.CyanAccent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_account_sync_now")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Sync,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.account_sync_now_cta),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }

                        OutlinedButton(
                            onClick = { showSignOutDialog = true },
                            enabled = !accountState.isAuthBusy,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.85.dp, SettingsPalette.TextSecondary.copy(alpha = 0.4f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = SettingsPalette.TextPrimary
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_account_sign_out")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.account_sign_out_cta),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                    }

                    TextButton(
                        onClick = { showDeleteAccountDialog = true },
                        enabled = !accountState.isAuthBusy,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = SettingsPalette.DestructiveRed
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_account_delete")
                    ) {
                        if (accountState.isAuthBusy) {
                            CircularProgressIndicator(
                                color = SettingsPalette.DestructiveRed,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.DeleteForever,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = stringResource(R.string.account_delete_cta),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        val activeError = accountState.authErrorMessage ?: accountState.syncErrorMessage
        AnimatedVisibility(visible = !activeError.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SettingsPalette.DestructiveRed.copy(alpha = 0.14f),
                border = BorderStroke(0.75.dp, SettingsPalette.DestructiveRed.copy(alpha = 0.4f)),
                onClick = onDismissError,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("account_error_banner")
            ) {
                Text(
                    text = activeError.orEmpty(),
                    color = SettingsPalette.DestructiveRed,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            containerColor = SettingsPalette.SecondarySurface,
            titleContentColor = SettingsPalette.TextPrimary,
            textContentColor = SettingsPalette.TextSecondary,
            title = {
                Text(
                    text = stringResource(R.string.account_sign_out_confirm_title),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.account_sign_out_confirm_desc),
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showSignOutDialog = false },
                    modifier = Modifier.testTag("btn_account_sign_out_cancel")
                ) {
                    Text(
                        text = stringResource(R.string.account_sign_out_cancel),
                        color = SettingsPalette.TextSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutDialog = false
                        onSignOutClick()
                    },
                    modifier = Modifier.testTag("btn_account_sign_out_confirm")
                ) {
                    Text(
                        text = stringResource(R.string.account_sign_out_confirm_action),
                        color = SettingsPalette.DestructiveRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            modifier = Modifier.testTag("account_sign_out_dialog")
        )
    }

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountDialog = false },
            containerColor = SettingsPalette.SecondarySurface,
            titleContentColor = SettingsPalette.TextPrimary,
            textContentColor = SettingsPalette.TextSecondary,
            title = {
                Text(
                    text = stringResource(R.string.account_delete_confirm_title),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.account_delete_confirm_desc),
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteAccountDialog = false },
                    modifier = Modifier.testTag("btn_account_delete_cancel")
                ) {
                    Text(
                        text = stringResource(R.string.account_delete_cancel),
                        color = SettingsPalette.TextSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteAccountDialog = false
                        onDeleteAccountClick()
                    },
                    modifier = Modifier.testTag("btn_account_delete_confirm")
                ) {
                    Text(
                        text = stringResource(R.string.account_delete_confirm_action),
                        color = SettingsPalette.DestructiveRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            modifier = Modifier.testTag("account_delete_dialog")
        )
    }
}
