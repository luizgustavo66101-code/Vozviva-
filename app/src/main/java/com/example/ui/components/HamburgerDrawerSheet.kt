package com.example.ui.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.cloud.AccountSyncUiState

private object DrawerPalette {
    val FrostedBase = Color(0xA816181D)
    val FrostedFallbackBg = Color(0xED16181D)
    val GlassCardSurface = Color(0x14FFFFFF)
    val SelectedGlassSurface = Color(0x26FFFFFF)
    val IconContainerSurface = Color(0x14FFFFFF)
    val SpecularEdge = Color(0x38FFFFFF)
    val CyanAccent = Color(0xFF69DFFF)
    val ErrorRed = Color(0xFFFF6961)
    val TextPrimary = Color(0xFFF5F6F8)
    val TextSecondary = Color(0xFFB4BAC5)
    val Hairline = Color.White.copy(alpha = 0.12f)

    val FrostedSheenBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0x26FFFFFF),
            Color(0x0CFFFFFF),
            Color(0x220A0B0E)
        )
    )

    val HighlightCardBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.14f),
            Color.White.copy(alpha = 0.05f)
        )
    )
}

@Composable
fun HamburgerDrawerSheet(
    isVoiceModeActive: Boolean,
    isChatModeActive: Boolean,
    onOpenAiChatbot: () -> Unit,
    onSelectVoiceMode: () -> Unit,
    onSelectChatMode: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onCloseDrawer: () -> Unit,
    onOpenChannels: () -> Unit = {},
    accountSync: AccountSyncUiState = AccountSyncUiState(),
    onAccountClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val containerColor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        DrawerPalette.FrostedBase
    } else {
        DrawerPalette.FrostedFallbackBg
    }

    ModalDrawerSheet(
        drawerContainerColor = containerColor,
        drawerContentColor = DrawerPalette.TextPrimary,
        windowInsets = WindowInsets.safeDrawing,
        modifier = modifier
            .widthIn(max = 320.dp)
            .testTag("hamburger_drawer_sheet")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DrawerPalette.FrostedSheenBrush)
                .drawBehind {
                    drawLine(
                        color = DrawerPalette.SpecularEdge,
                        start = Offset(size.width - 0.5.dp.toPx(), 0f),
                        end = Offset(size.width - 0.5.dp.toPx(), size.height),
                        strokeWidth = 1.dp.toPx()
                    )
                }
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Drawer Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.app_name),
                            color = DrawerPalette.TextPrimary,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(DrawerPalette.CyanAccent)
                        )
                    }
                    Text(
                        text = stringResource(R.string.menu_drawer_subtitle),
                        color = DrawerPalette.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onCloseDrawer,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("drawer_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.menu_drawer_close_desc),
                        tint = DrawerPalette.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            HorizontalDivider(color = DrawerPalette.Hairline, thickness = 0.8.dp)

            Spacer(modifier = Modifier.height(2.dp))

            // Highlighted Free AI Chatbot Entry
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = DrawerPalette.GlassCardSurface,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenAiChatbot)
                    .testTag("menu_item_ai_chatbot")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DrawerPalette.HighlightCardBrush)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(
                                width = 0.8.dp,
                                color = Color.White.copy(alpha = 0.28f),
                                shape = RoundedCornerShape(12.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = DrawerPalette.TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.menu_item_chatbot_title),
                                color = DrawerPalette.TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = DrawerPalette.CyanAccent.copy(alpha = 0.16f),
                                border = BorderStroke(0.75.dp, DrawerPalette.CyanAccent.copy(alpha = 0.40f))
                            ) {
                                Text(
                                    text = stringResource(R.string.menu_item_chatbot_badge),
                                    color = DrawerPalette.CyanAccent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.menu_item_chatbot_desc),
                            color = DrawerPalette.TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            HorizontalDivider(color = DrawerPalette.Hairline, thickness = 0.8.dp)
            Spacer(modifier = Modifier.height(2.dp))

            DrawerNavRow(
                icon = Icons.Outlined.AutoStories,
                title = stringResource(R.string.menu_item_channels),
                subtitle = stringResource(R.string.menu_item_channels_desc),
                selected = false,
                tag = "menu_item_nav_channels",
                onClick = onOpenChannels
            )

            DrawerNavRow(
                icon = Icons.Default.Mic,
                title = stringResource(R.string.menu_item_voice),
                subtitle = stringResource(R.string.menu_item_voice_desc),
                selected = isVoiceModeActive,
                tag = "menu_item_nav_voice",
                onClick = onSelectVoiceMode
            )

            DrawerNavRow(
                icon = Icons.Outlined.ChatBubbleOutline,
                title = stringResource(R.string.menu_item_chat),
                subtitle = stringResource(R.string.menu_item_chat_desc),
                selected = isChatModeActive,
                tag = "menu_item_nav_chat",
                onClick = onSelectChatMode
            )

            DrawerNavRow(
                icon = Icons.Outlined.History,
                title = stringResource(R.string.menu_item_history),
                subtitle = stringResource(R.string.menu_item_history_desc),
                selected = false,
                tag = "menu_item_nav_history",
                onClick = onOpenHistory
            )

            DrawerNavRow(
                icon = Icons.Outlined.Settings,
                title = stringResource(R.string.menu_item_settings),
                subtitle = stringResource(R.string.menu_item_settings_desc),
                selected = false,
                tag = "menu_item_nav_settings",
                onClick = onOpenSettings
            )

            Spacer(modifier = Modifier.height(4.dp))
            HorizontalDivider(color = DrawerPalette.Hairline, thickness = 0.8.dp)
            Spacer(modifier = Modifier.height(2.dp))

            DrawerAccountCard(
                accountSync = accountSync,
                onClick = onAccountClick
            )
        }
        }
    }
}

@Composable
private fun DrawerNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(15.dp),
        color = if (selected) {
            DrawerPalette.SelectedGlassSurface
        } else {
            Color.White.copy(alpha = 0.05f)
        },
        border = BorderStroke(
            width = if (selected) 0.95.dp else 0.75.dp,
            color = if (selected) {
                Color.White.copy(alpha = 0.32f)
            } else {
                Color.White.copy(alpha = 0.10f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(15.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (selected) {
                            Color.White.copy(alpha = 0.16f)
                        } else {
                            DrawerPalette.IconContainerSurface
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) DrawerPalette.TextPrimary else DrawerPalette.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = DrawerPalette.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = DrawerPalette.TextSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DrawerAccountCard(
    accountSync: AccountSyncUiState,
    onClick: () -> Unit
) {
    val hasSyncError = accountSync.isSignedIn && accountSync.syncErrorMessage != null
    val hasAuthError = !accountSync.isSignedIn && !accountSync.authErrorMessage.isNullOrBlank()
    val hasAnyError = hasSyncError || hasAuthError
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = when {
            hasAnyError -> DrawerPalette.ErrorRed.copy(alpha = 0.12f)
            accountSync.isSignedIn -> DrawerPalette.CyanAccent.copy(alpha = 0.10f)
            else -> DrawerPalette.GlassCardSurface
        },
        border = BorderStroke(
            width = 0.85.dp,
            color = when {
                hasAnyError -> DrawerPalette.ErrorRed.copy(alpha = 0.40f)
                accountSync.isSignedIn -> DrawerPalette.CyanAccent.copy(alpha = 0.32f)
                else -> Color.White.copy(alpha = 0.14f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = !accountSync.isAuthBusy, onClick = onClick)
            .testTag("drawer_account_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            hasAnyError -> DrawerPalette.ErrorRed.copy(alpha = 0.20f)
                            accountSync.isSignedIn -> DrawerPalette.CyanAccent.copy(alpha = 0.18f)
                            else -> DrawerPalette.IconContainerSurface
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (accountSync.isAuthBusy) {
                    CircularProgressIndicator(
                        color = DrawerPalette.CyanAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(17.dp)
                    )
                } else {
                    Icon(
                        imageVector = when {
                            hasAnyError -> Icons.Outlined.CloudOff
                            accountSync.isSignedIn -> Icons.Outlined.CloudDone
                            else -> Icons.Outlined.AccountCircle
                        },
                        contentDescription = null,
                        tint = when {
                            hasAnyError -> DrawerPalette.ErrorRed
                            accountSync.isSignedIn -> DrawerPalette.CyanAccent
                            else -> DrawerPalette.TextSecondary
                        },
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (accountSync.isSignedIn) {
                        accountStateDisplayName(accountSync)
                    } else if (accountSync.isAuthBusy) {
                        stringResource(R.string.account_google_signing_in)
                    } else {
                        stringResource(R.string.account_drawer_sign_in_title)
                    },
                    color = DrawerPalette.TextPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (accountSync.isSignedIn) {
                        when {
                            accountSync.isSyncing -> stringResource(R.string.account_drawer_syncing_badge)
                            hasSyncError -> stringResource(R.string.account_sync_status_error)
                            !accountSync.email.isNullOrBlank() -> accountSync.email
                            else -> stringResource(R.string.account_drawer_synced_badge)
                        }
                    } else if (hasAuthError) {
                        stringResource(R.string.account_drawer_auth_error_badge)
                    } else {
                        stringResource(R.string.account_drawer_sign_in_desc)
                    },
                    color = when {
                        accountSync.isSignedIn && accountSync.isSyncing -> DrawerPalette.CyanAccent
                        hasAnyError -> DrawerPalette.ErrorRed
                        else -> DrawerPalette.TextSecondary
                    },
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun accountStateDisplayName(accountSync: AccountSyncUiState): String =
    accountSync.displayName?.takeIf { it.isNotBlank() }
        ?: accountSync.email?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.account_signed_in_fallback_name)
