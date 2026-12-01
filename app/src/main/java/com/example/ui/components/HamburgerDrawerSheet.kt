package com.example.ui.components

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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

private object DrawerPalette {
    val DeepNavyBg = Color(0xFF071426)
    val SecondarySurface = Color(0xFF0D2038)
    val CyanAccent = Color(0xFF69DFFF)
    val ElectricBlue = Color(0xFF168BFF)
    val TextPrimary = Color(0xFFF5FAFF)
    val TextSecondary = Color(0xFF8DAFCB)
    val Hairline = TextSecondary.copy(alpha = 0.14f)

    val HighlightCardBrush = Brush.linearGradient(
        colors = listOf(
            ElectricBlue.copy(alpha = 0.24f),
            CyanAccent.copy(alpha = 0.12f)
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
    modifier: Modifier = Modifier
) {
    ModalDrawerSheet(
        drawerContainerColor = DrawerPalette.DeepNavyBg,
        drawerContentColor = DrawerPalette.TextPrimary,
        windowInsets = WindowInsets.safeDrawing,
        modifier = modifier
            .widthIn(max = 320.dp)
            .testTag("hamburger_drawer_sheet")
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
                color = DrawerPalette.SecondarySurface,
                border = BorderStroke(1.dp, DrawerPalette.CyanAccent.copy(alpha = 0.45f)),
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
                            .background(DrawerPalette.ElectricBlue.copy(alpha = 0.25f))
                            .border(
                                width = 0.8.dp,
                                color = DrawerPalette.CyanAccent.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(12.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = DrawerPalette.CyanAccent,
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
            DrawerPalette.ElectricBlue.copy(alpha = 0.16f)
        } else {
            DrawerPalette.SecondarySurface.copy(alpha = 0.56f)
        },
        border = BorderStroke(
            width = if (selected) 0.95.dp else 0.75.dp,
            color = if (selected) {
                DrawerPalette.CyanAccent.copy(alpha = 0.48f)
            } else {
                DrawerPalette.TextSecondary.copy(alpha = 0.14f)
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
                            DrawerPalette.ElectricBlue.copy(alpha = 0.22f)
                        } else {
                            DrawerPalette.DeepNavyBg.copy(alpha = 0.65f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) DrawerPalette.CyanAccent else DrawerPalette.TextSecondary,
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
