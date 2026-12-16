package com.example.ui.components

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronsLeft
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.EllipsisVertical
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquare
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Pin
import com.composables.icons.lucide.PinOff
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Square
import com.composables.icons.lucide.SquarePen
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Volume2
import com.composables.icons.lucide.WifiOff
import com.composables.icons.lucide.X
import com.example.R
import com.example.data.ai.ChatbotAttachmentKind
import com.example.data.ai.ChatbotMessage
import com.example.data.ai.ChatbotRole
import com.example.data.local.ChatbotConversationSummary
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
internal fun ChatbotWelcomeEmptyState(
    starterPrompts: List<String>,
    enabled: Boolean,
    isExpanded: Boolean,
    onSelectPrompt: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 520.dp)
            .testTag("chatbot_welcome_card")
            .verticalScroll(rememberScrollState())
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(ChatbotRefPalette.PillSurface)
                .border(1.dp, ChatbotRefPalette.SubtleBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Lucide.Sparkles,
                contentDescription = null,
                tint = ChatbotRefPalette.ElectricBlueText,
                modifier = Modifier.size(19.dp)
            )
        }

        Text(
            text = stringResource(R.string.chatbot_welcome_title),
            style = ChatbotRefTypography.SelectorLabel.copy(
                fontSize = 17.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = ChatbotRefPalette.TextPrimary
            ),
            textAlign = TextAlign.Center
        )

        if (isExpanded) {
            Text(
                text = stringResource(R.string.chatbot_welcome_desc),
                style = ChatbotRefTypography.SecondaryMeta.copy(lineHeight = 18.sp),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }

        starterPrompts.forEachIndexed { idx, prompt ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ChatbotRefPalette.ComposerSurface,
                border = BorderStroke(1.dp, ChatbotRefPalette.SubtleBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .chatbotFocusRing(RoundedCornerShape(16.dp))
                    .clickable(enabled = enabled) { onSelectPrompt(prompt) }
                    .testTag("chatbot_chip_$idx")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Lucide.Sparkles,
                        contentDescription = null,
                        tint = ChatbotRefPalette.ElectricBlueText,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = prompt,
                        style = ChatbotRefTypography.ChipLabel.copy(fontSize = 13.sp),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.chatbot_privacy_note),
            style = ChatbotRefTypography.SecondaryMeta.copy(
                fontSize = 11.sp,
                color = ChatbotRefPalette.TextMuted
            ),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun ChatbotMessageItem(
    index: Int,
    message: ChatbotMessage,
    isSynthesizingAudio: Boolean,
    isPlayingAudio: Boolean,
    canRegenerate: Boolean,
    onCopy: () -> Unit,
    onToggleSpeak: () -> Unit,
    onRegenerate: () -> Unit
) {
    val isUser = message.role == ChatbotRole.USER

    if (isUser) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ChatbotRefPalette.UserPromptBg,
            border = BorderStroke(1.dp, ChatbotRefPalette.SubtleBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("chatbot_message_item_$index")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (message.attachments.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.testTag("chatbot_message_attachments_$index")
                    ) {
                        items(message.attachments) { attachment ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF1A2538),
                                border = BorderStroke(1.dp, Color(0xFF303B4D))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (attachment.kind == ChatbotAttachmentKind.IMAGE) {
                                            Icons.Outlined.Image
                                        } else {
                                            Icons.Outlined.GraphicEq
                                        },
                                        contentDescription = null,
                                        tint = Color(0xFF5AC8FA),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    val badgeText = if (attachment.detail.isNotBlank()) {
                                        "${attachment.label} • ${attachment.detail}"
                                    } else {
                                        attachment.label
                                    }
                                    Text(
                                        text = badgeText,
                                        style = ChatbotRefTypography.SecondaryMeta.copy(
                                            color = ChatbotRefPalette.TextPrimary,
                                            fontSize = 11.5.sp
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
                if (message.text.isNotBlank()) {
                    SelectionContainer {
                        Text(
                            text = message.text,
                            style = ChatbotRefTypography.UserPromptText
                        )
                    }
                }
            }
        }
    } else {
        var showCopiedCheck by remember { mutableStateOf(false) }
        LaunchedEffect(showCopiedCheck) {
            if (showCopiedCheck) {
                delay(1800)
                showCopiedCheck = false
            }
        }

        val formattedBody = remember(message.text) {
            ChatbotMarkdownFormatter.parseToAnnotatedString(
                rawMarkdown = message.text,
                textPrimary = ChatbotRefPalette.TextPrimary,
                textSecondary = ChatbotRefPalette.TextSecondary,
                accentColor = ChatbotRefPalette.ElectricBlueText,
                codeBackground = ChatbotRefPalette.ComposerSurface
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp)
                .testTag("chatbot_message_item_$index"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (message.text.isBlank() && message.isStreaming) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = ChatbotRefPalette.VibrantBlue
                    )
                    Text(
                        text = stringResource(R.string.chatbot_thinking),
                        style = ChatbotRefTypography.SecondaryMeta.copy(fontSize = 13.5.sp)
                    )
                }
            } else {
                SelectionContainer {
                    Text(
                        text = formattedBody,
                        style = ChatbotRefTypography.AssistantBody
                    )
                }
            }

            if (!message.isStreaming && message.text.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isPlayingAudio || isSynthesizingAudio) {
                            ChatbotRefPalette.VibrantBlue.copy(alpha = 0.20f)
                        } else {
                            ChatbotRefPalette.PillSurface
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isPlayingAudio || isSynthesizingAudio) {
                                ChatbotRefPalette.ElectricBlueText.copy(alpha = 0.55f)
                            } else {
                                ChatbotRefPalette.SubtleBorder
                            }
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .chatbotFocusRing(RoundedCornerShape(16.dp))
                            .clickable { onToggleSpeak() }
                            .testTag("btn_chatbot_speak_${message.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            when {
                                isSynthesizingAudio -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = ChatbotRefPalette.ElectricBlueText
                                    )
                                    Text(
                                        text = stringResource(R.string.chatbot_preparing_audio_label),
                                        style = ChatbotRefTypography.ChipLabel.copy(
                                            fontSize = 12.sp,
                                            color = ChatbotRefPalette.ElectricBlueText
                                        )
                                    )
                                }
                                isPlayingAudio -> {
                                    Icon(
                                        imageVector = Lucide.Square,
                                        contentDescription = stringResource(R.string.chatbot_stop_listen_desc),
                                        tint = ChatbotRefPalette.ElectricBlueText,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.chatbot_stop_listen_label),
                                        style = ChatbotRefTypography.ChipLabel.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ChatbotRefPalette.ElectricBlueText
                                        )
                                    )
                                }
                                else -> {
                                    Icon(
                                        imageVector = Lucide.Volume2,
                                        contentDescription = stringResource(R.string.chatbot_listen_desc),
                                        tint = ChatbotRefPalette.TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.chatbot_listen_label),
                                        style = ChatbotRefTypography.ChipLabel.copy(
                                            fontSize = 12.sp,
                                            color = ChatbotRefPalette.TextSecondary
                                        )
                                    )
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            onCopy()
                            showCopiedCheck = true
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .chatbotFocusRing(CircleShape)
                            .testTag("btn_chatbot_copy_${message.id}")
                    ) {
                        Icon(
                            imageVector = if (showCopiedCheck) Lucide.Check else Lucide.Copy,
                            contentDescription = if (showCopiedCheck) {
                                stringResource(R.string.chatbot_copied_desc)
                            } else {
                                stringResource(R.string.chatbot_copy_desc)
                            },
                            tint = if (showCopiedCheck) ChatbotRefPalette.ElectricBlueText else ChatbotRefPalette.TextSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    IconButton(
                        onClick = onRegenerate,
                        enabled = canRegenerate,
                        modifier = Modifier
                            .size(48.dp)
                            .chatbotFocusRing(CircleShape)
                            .testTag("btn_chatbot_regenerate_${message.id}")
                    ) {
                        Icon(
                            imageVector = Lucide.RefreshCw,
                            contentDescription = stringResource(R.string.chatbot_regenerate_desc),
                            tint = if (canRegenerate) {
                                ChatbotRefPalette.TextSecondary
                            } else {
                                ChatbotRefPalette.IconDisabled
                            },
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ChatbotConversationsSideDrawer(
    conversations: List<ChatbotConversationSummary>,
    activeConversationId: Long?,
    listState: LazyListState,
    onStartNewConversation: () -> Unit,
    onSelectConversation: (Long) -> Unit,
    onTogglePinConversation: (Long) -> Unit,
    onRequestRenameConversation: (ChatbotConversationSummary) -> Unit,
    onDeleteConversation: (Long) -> Unit,
    onCloseDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val closeThresholdPx = with(density) { 72.dp.toPx() }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }

    val pinnedConversations = remember(conversations) {
        conversations.filter { it.isPinned }
    }
    val unpinnedConversations = remember(conversations) {
        conversations.filterNot { it.isPinned }
    }

    val drawerShape = RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp)
    val frostedBorderBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                ChatbotRefPalette.DrawerSpecularBorderTop,
                Color.White.copy(alpha = 0.14f),
                ChatbotRefPalette.DrawerSpecularBorderBottom
            )
        )
    }
    val frostedOverlayBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                ChatbotRefPalette.DrawerFrostedOverlayTop,
                ChatbotRefPalette.DrawerFrostedOverlayMid,
                ChatbotRefPalette.DrawerFrostedOverlayBottom
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .fillMaxWidth(0.80f)
            .widthIn(min = 240.dp, max = 380.dp)
            .offset { IntOffset(dragOffsetX.roundToInt(), 0) }
            .clip(drawerShape)
            .border(1.dp, frostedBorderBrush, drawerShape)
            .pointerInput(Unit) {
                detectTapGestures { }
            }
            .pointerInput(closeThresholdPx) {
                detectHorizontalDragGestures(
                    onDragStart = { dragOffsetX = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        val next = dragOffsetX + dragAmount
                        dragOffsetX = next.coerceAtMost(0f)
                    },
                    onDragCancel = { dragOffsetX = 0f },
                    onDragEnd = {
                        val shouldClose = dragOffsetX <= -closeThresholdPx
                        dragOffsetX = 0f
                        if (shouldClose) {
                            onCloseDrawer()
                        }
                    }
                )
            }
            .testTag("chatbot_conversations_panel")
    ) {
        val isBlurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    if (isBlurSupported) {
                        ChatbotRefPalette.DrawerFrostedBase
                    } else {
                        ChatbotRefPalette.DrawerFrostedFallbackBg
                    }
                )
                .background(frostedOverlayBrush)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Drawer Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(start = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(ChatbotRefPalette.ComposerSurface)
                            .border(1.dp, ChatbotRefPalette.SubtleBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Lucide.Sparkles,
                            contentDescription = null,
                            tint = ChatbotRefPalette.ElectricBlueText,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.chatbot_title),
                        style = ChatbotRefTypography.SelectorLabel.copy(
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onCloseDrawer,
                    modifier = Modifier
                        .size(48.dp)
                        .chatbotFocusRing(CircleShape)
                        .testTag("btn_chatbot_drawer_close")
                ) {
                    Icon(
                        imageVector = Lucide.ChevronsLeft,
                        contentDescription = stringResource(R.string.chatbot_drawer_close_desc),
                        tint = ChatbotRefPalette.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Section 1: Novo chat (always first)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.11f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .chatbotFocusRing(RoundedCornerShape(14.dp))
                    .clickable {
                        onStartNewConversation()
                        onCloseDrawer()
                    }
                    .testTag("btn_chatbot_drawer_new_chat")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Lucide.SquarePen,
                        contentDescription = null,
                        tint = ChatbotRefPalette.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.chatbot_drawer_new_chat),
                        style = ChatbotRefTypography.SelectorLabel.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = ChatbotRefPalette.TextPrimary
                        )
                    )
                }
            }

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.12f),
                thickness = 0.85.dp
            )

            // Hoisted LazyListState keeps exact organization and scroll position when reopened
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("chatbot_drawer_list"),
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Section 2: Fixados (only when pinned conversations exist)
                if (pinnedConversations.isNotEmpty()) {
                    item(key = "section_pinned_header") {
                        DrawerSectionHeader(
                            title = stringResource(R.string.chatbot_drawer_pinned_section),
                            tag = "chatbot_drawer_pinned_header"
                        )
                    }
                    items(
                        items = pinnedConversations,
                        key = { "pinned_${it.id}" }
                    ) { summary ->
                        ChatbotDrawerConversationRow(
                            summary = summary,
                            isActive = summary.id == activeConversationId,
                            onSelect = {
                                onSelectConversation(summary.id)
                                onCloseDrawer()
                            },
                            onTogglePin = { onTogglePinConversation(summary.id) },
                            onRequestRename = { onRequestRenameConversation(summary) },
                            onDelete = { onDeleteConversation(summary.id) }
                        )
                    }
                    item(key = "section_pinned_spacer") {
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }

                // Section 3: Chats
                item(key = "section_chats_header") {
                    DrawerSectionHeader(
                        title = stringResource(R.string.chatbot_drawer_chats_section),
                        tag = "chatbot_drawer_chats_header"
                    )
                }

                if (conversations.isEmpty()) {
                    item(key = "section_chats_empty") {
                        Text(
                            text = stringResource(R.string.chatbot_drawer_empty_chats),
                            style = ChatbotRefTypography.SecondaryMeta,
                            modifier = Modifier
                                .padding(horizontal = 6.dp, vertical = 8.dp)
                                .testTag("chatbot_saved_chats_empty")
                        )
                    }
                } else if (unpinnedConversations.isNotEmpty()) {
                    items(
                        items = unpinnedConversations,
                        key = { "chat_${it.id}" }
                    ) { summary ->
                        ChatbotDrawerConversationRow(
                            summary = summary,
                            isActive = summary.id == activeConversationId,
                            onSelect = {
                                onSelectConversation(summary.id)
                                onCloseDrawer()
                            },
                            onTogglePin = { onTogglePinConversation(summary.id) },
                            onRequestRename = { onRequestRenameConversation(summary) },
                            onDelete = { onDeleteConversation(summary.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerSectionHeader(
    title: String,
    tag: String
) {
    Text(
        text = title,
        style = ChatbotRefTypography.SecondaryMeta.copy(
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.4.sp,
            color = ChatbotRefPalette.TextSecondary
        ),
        modifier = Modifier
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag(tag)
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatbotDrawerConversationRow(
    summary: ChatbotConversationSummary,
    isActive: Boolean,
    onSelect: () -> Unit,
    onTogglePin: () -> Unit,
    onRequestRename: () -> Unit,
    onDelete: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var showItemMenu by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isActive) {
            Color.White.copy(alpha = 0.15f)
        } else {
            Color.White.copy(alpha = 0.05f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isActive) {
                Color.White.copy(alpha = 0.34f)
            } else {
                Color.White.copy(alpha = 0.10f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .chatbotFocusRing(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onSelect,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    showItemMenu = true
                }
            )
            .testTag("chatbot_saved_chat_${summary.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (summary.isPinned) Lucide.Pin else Lucide.MessageSquare,
                contentDescription = null,
                tint = when {
                    summary.isPinned -> ChatbotRefPalette.ElectricBlueText
                    isActive -> ChatbotRefPalette.ElectricBlueText
                    else -> ChatbotRefPalette.TextSecondary
                },
                modifier = Modifier.size(15.dp)
            )

            Text(
                text = summary.title,
                style = ChatbotRefTypography.ChipLabel.copy(
                    color = ChatbotRefPalette.TextPrimary,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Box {
                IconButton(
                    onClick = { showItemMenu = true },
                    modifier = Modifier
                        .size(48.dp)
                        .chatbotFocusRing(CircleShape)
                        .testTag("btn_chatbot_chat_menu_${summary.id}")
                ) {
                    Icon(
                        imageVector = Lucide.EllipsisVertical,
                        contentDescription = stringResource(R.string.chatbot_drawer_item_options_desc),
                        tint = ChatbotRefPalette.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                DropdownMenu(
                    expanded = showItemMenu,
                    onDismissRequest = { showItemMenu = false },
                    containerColor = ChatbotRefPalette.PanelSurface,
                    border = BorderStroke(1.dp, ChatbotRefPalette.SubtleBorder)
                ) {
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                imageVector = if (summary.isPinned) Lucide.PinOff else Lucide.Pin,
                                contentDescription = null,
                                tint = ChatbotRefPalette.ElectricBlueText,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        text = {
                            Text(
                                text = if (summary.isPinned) {
                                    stringResource(R.string.chatbot_drawer_unpin_action)
                                } else {
                                    stringResource(R.string.chatbot_drawer_pin_action)
                                },
                                style = ChatbotRefTypography.SelectorLabel
                            )
                        },
                        onClick = {
                            showItemMenu = false
                            onTogglePin()
                        },
                        modifier = Modifier.testTag("menu_item_pin_${summary.id}")
                    )
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                imageVector = Lucide.Pencil,
                                contentDescription = null,
                                tint = ChatbotRefPalette.TextPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.chatbot_drawer_rename_action),
                                style = ChatbotRefTypography.SelectorLabel
                            )
                        },
                        onClick = {
                            showItemMenu = false
                            onRequestRename()
                        },
                        modifier = Modifier.testTag("menu_item_rename_${summary.id}")
                    )
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                imageVector = Lucide.Trash2,
                                contentDescription = null,
                                tint = ChatbotRefPalette.DestructiveRed,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.chatbot_drawer_delete_action),
                                style = ChatbotRefTypography.SelectorLabel.copy(
                                    color = ChatbotRefPalette.DestructiveRed
                                )
                            )
                        },
                        onClick = {
                            showItemMenu = false
                            onDelete()
                        },
                        modifier = Modifier.testTag("menu_item_delete_${summary.id}")
                    )
                }
            }
        }
    }
}

@Composable
internal fun ChatbotRenameConversationDialog(
    initialTitle: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var editedTitle by remember(initialTitle) { mutableStateOf(initialTitle) }
    val canSave = editedTitle.trim().isNotEmpty()

    BackHandler(enabled = true) { onDismiss() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(30f),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ChatbotRefPalette.ScrimOverlay)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() }
        )

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = ChatbotRefPalette.PanelSurface,
            border = BorderStroke(1.dp, ChatbotRefPalette.SubtleBorder),
            tonalElevation = 8.dp,
            shadowElevation = 20.dp,
            modifier = Modifier
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .pointerInput(Unit) { detectTapGestures { } }
                .testTag("chatbot_rename_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.chatbot_drawer_rename_title),
                    style = ChatbotRefTypography.SelectorLabel.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ChatbotRefPalette.TextPrimary
                    )
                )

                OutlinedTextField(
                    value = editedTitle,
                    onValueChange = { editedTitle = it.take(80) },
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.chatbot_drawer_rename_placeholder),
                            style = ChatbotRefTypography.SecondaryMeta
                        )
                    },
                    textStyle = ChatbotRefTypography.UserPromptText,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { if (canSave) onConfirm(editedTitle) }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = ChatbotRefPalette.TextPrimary,
                        unfocusedTextColor = ChatbotRefPalette.TextPrimary,
                        focusedContainerColor = ChatbotRefPalette.ComposerSurface,
                        unfocusedContainerColor = ChatbotRefPalette.ComposerSurface,
                        focusedBorderColor = ChatbotRefPalette.ElectricBlueText,
                        unfocusedBorderColor = ChatbotRefPalette.SubtleBorder,
                        cursorColor = ChatbotRefPalette.ElectricBlueText
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chatbot_rename_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_chatbot_rename_cancel")
                    ) {
                        Text(
                            text = stringResource(R.string.chatbot_drawer_rename_cancel),
                            style = ChatbotRefTypography.ChipLabel.copy(
                                color = ChatbotRefPalette.TextSecondary
                            )
                        )
                    }

                    TextButton(
                        onClick = { onConfirm(editedTitle) },
                        enabled = canSave,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_chatbot_rename_confirm")
                    ) {
                        Text(
                            text = stringResource(R.string.chatbot_drawer_rename_save),
                            style = ChatbotRefTypography.ChipLabel.copy(
                                color = if (canSave) ChatbotRefPalette.ElectricBlueText else ChatbotRefPalette.IconDisabled,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ChatbotAudioBanner(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isError) ChatbotRefPalette.ErrorSurface else ChatbotRefPalette.NoticeSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isError) {
                ChatbotRefPalette.ErrorAccent.copy(alpha = 0.55f)
            } else {
                ChatbotRefPalette.SubtleBorder
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .testTag(if (isError) "chatbot_tts_error_banner" else "chatbot_tts_notice_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Lucide.Info,
                contentDescription = null,
                tint = if (isError) ChatbotRefPalette.ErrorAccent else ChatbotRefPalette.ElectricBlueText,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = message,
                style = ChatbotRefTypography.SecondaryMeta.copy(color = ChatbotRefPalette.TextPrimary),
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(48.dp)
                    .chatbotFocusRing(CircleShape)
            ) {
                Icon(
                    imageVector = Lucide.X,
                    contentDescription = stringResource(R.string.chatbot_close_desc),
                    tint = ChatbotRefPalette.TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
internal fun ChatbotErrorBanner(
    message: String,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onDismissError: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ChatbotRefPalette.ErrorSurface,
        border = BorderStroke(1.dp, ChatbotRefPalette.ErrorAccent.copy(alpha = 0.60f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .testTag("chatbot_error_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Lucide.WifiOff,
                contentDescription = null,
                tint = ChatbotRefPalette.ErrorAccent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                style = ChatbotRefTypography.SecondaryMeta.copy(color = ChatbotRefPalette.TextPrimary),
                modifier = Modifier.weight(1f)
            )
            if (canRetry) {
                TextButton(
                    onClick = onRetry,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .chatbotFocusRing(RoundedCornerShape(12.dp))
                        .testTag("btn_chatbot_retry")
                ) {
                    Icon(
                        imageVector = Lucide.RefreshCw,
                        contentDescription = null,
                        tint = ChatbotRefPalette.ElectricBlueText,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.chatbot_retry),
                        style = ChatbotRefTypography.ChipLabel.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ChatbotRefPalette.ElectricBlueText
                        )
                    )
                }
            } else {
                IconButton(
                    onClick = onDismissError,
                    modifier = Modifier
                        .size(48.dp)
                        .chatbotFocusRing(CircleShape)
                ) {
                    Icon(
                        imageVector = Lucide.X,
                        contentDescription = stringResource(R.string.chatbot_close_desc),
                        tint = ChatbotRefPalette.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
