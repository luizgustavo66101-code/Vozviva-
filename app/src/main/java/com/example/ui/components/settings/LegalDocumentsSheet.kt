package com.example.ui.components.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

enum class LegalDocumentTab {
    PRIVACY_LGPD,
    TERMS_OF_USE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LegalDocumentsSheet(
    initialTab: LegalDocumentTab,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }

    BackHandler(onBack = onDismiss)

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
        modifier = modifier.testTag("legal_documents_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .background(SettingsPalette.SheetSheenBrush)
                .padding(horizontal = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.legal_sheet_title),
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = SettingsPalette.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                    )
                    Text(
                        text = stringResource(R.string.legal_sheet_subtitle),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = SettingsPalette.TextSecondary,
                            fontSize = 12.sp
                        )
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("legal_sheet_close")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.legal_sheet_close_desc),
                        tint = SettingsPalette.TextSecondary
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LegalTabChip(
                    label = stringResource(R.string.legal_tab_privacy),
                    selected = activeTab == LegalDocumentTab.PRIVACY_LGPD,
                    onClick = { activeTab = LegalDocumentTab.PRIVACY_LGPD },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("legal_tab_privacy")
                )
                LegalTabChip(
                    label = stringResource(R.string.legal_tab_terms),
                    selected = activeTab == LegalDocumentTab.TERMS_OF_USE,
                    onClick = { activeTab = LegalDocumentTab.TERMS_OF_USE },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("legal_tab_terms")
                )
            }

            SettingsListDivider()

            val scrollState = rememberScrollState()
            LaunchedEffect(activeTab) {
                scrollState.scrollTo(0)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(scrollState)
                    .padding(top = 12.dp, bottom = 28.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (activeTab == LegalDocumentTab.PRIVACY_LGPD) {
                    LegalClauseCard(
                        title = stringResource(R.string.legal_privacy_s1_title),
                        body = stringResource(R.string.legal_privacy_s1_body)
                    )
                    LegalClauseCard(
                        title = stringResource(R.string.legal_privacy_s2_title),
                        body = stringResource(R.string.legal_privacy_s2_body)
                    )
                    LegalClauseCard(
                        title = stringResource(R.string.legal_privacy_s3_title),
                        body = stringResource(R.string.legal_privacy_s3_body)
                    )
                    LegalClauseCard(
                        title = stringResource(R.string.legal_privacy_s4_title),
                        body = stringResource(R.string.legal_privacy_s4_body)
                    )
                    LegalClauseCard(
                        title = stringResource(R.string.legal_privacy_s5_title),
                        body = stringResource(R.string.legal_privacy_s5_body),
                        modifier = Modifier.testTag("legal_eca_digital_card")
                    )
                    LegalClauseCard(
                        title = stringResource(R.string.legal_privacy_s6_title),
                        body = stringResource(R.string.legal_privacy_s6_body)
                    )
                } else {
                    LegalClauseCard(
                        title = stringResource(R.string.legal_terms_s1_title),
                        body = stringResource(R.string.legal_terms_s1_body)
                    )
                    LegalClauseCard(
                        title = stringResource(R.string.legal_terms_s2_title),
                        body = stringResource(R.string.legal_terms_s2_body)
                    )
                    LegalClauseCard(
                        title = stringResource(R.string.legal_terms_s3_title),
                        body = stringResource(R.string.legal_terms_s3_body)
                    )
                    LegalClauseCard(
                        title = stringResource(R.string.legal_terms_s4_title),
                        body = stringResource(R.string.legal_terms_s4_body)
                    )
                    LegalClauseCard(
                        title = stringResource(R.string.legal_terms_s5_title),
                        body = stringResource(R.string.legal_terms_s5_body)
                    )
                }
            }
        }
    }
}

@Composable
private fun LegalTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            SettingsPalette.ElectricBlue.copy(alpha = 0.24f)
        } else {
            SettingsPalette.SecondarySurface.copy(alpha = 0.65f)
        },
        border = BorderStroke(
            width = 0.9.dp,
            color = if (selected) {
                SettingsPalette.CyanAccent.copy(alpha = 0.65f)
            } else {
                SettingsPalette.TextSecondary.copy(alpha = 0.2f)
            }
        ),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                color = if (selected) SettingsPalette.CyanAccent else SettingsPalette.TextSecondary,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 13.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LegalClauseCard(
    title: String,
    body: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SettingsPalette.SecondarySurface.copy(alpha = 0.72f),
        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                color = SettingsPalette.TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.5.sp
            )
            Text(
                text = body,
                color = SettingsPalette.TextSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        }
    }
}
