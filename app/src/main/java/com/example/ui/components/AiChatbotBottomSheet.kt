package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.data.ai.ChatbotMessage
import com.example.data.ai.ChatbotRole
import com.example.data.local.ChatbotConversationSummary
import com.example.data.model.AvailableLanguages
import com.example.ui.AiChatbotUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private object ChatbotPalette {
    val DeepNavyBg = Color(0xFF071426)
    val SecondarySurface = Color(0xFF0D2038)
    val CyanAccent = Color(0xFF69DFFF)
    val ElectricBlue = Color(0xFF168BFF)
    val TextPrimary = Color(0xFFF5FAFF)
    val TextSecondary = Color(0xFF8DAFCB)
    val ScrimOverlay = Color(0xB8030A14)
    val ErrorSurface = Color(0xFF3A1219)
    val ErrorAccent = Color(0xFFFF7A8A)
    val NoticeSurface = Color(0xFF0F2944)

    val SheetSheenBrush = Brush.verticalGradient(
        colors = listOf(
            SecondarySurface.copy(alpha = 0.56f),
            DeepNavyBg,
            Color(0xFF050E1B)
        )
    )
}

@Composable
fun AiChatbotBottomSheet(
    state: AiChatbotUiState,
    sourceLanguageCode: String,
    targetLanguageCode: String,
    onDraftChange: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onRegenerateMessage: (String) -> Unit,
    onRetryLastMessage: () -> Unit,
    onToggleDictation: () -> Unit,
    onToggleSpeakMessage: (messageId: String, text: String, languageCode: String) -> Unit,
    onStartNewConversation: () -> Unit,
    onSelectConversation: (Long) -> Unit,
    onDeleteConversation: (Long) -> Unit,
    onClearConversation: () -> Unit,
    onSetExpanded: (Boolean) -> Unit,
    onDismissError: () -> Unit,
    onDismissAudioNotice: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val density = LocalDensity.current

    var showSavedConversations by remember { mutableStateOf(false) }

    BackHandler(enabled = true) {
        when {
            showSavedConversations -> showSavedConversations = false
            state.isExpanded -> onSetExpanded(false)
            else -> onDismiss()
        }
    }

    val isNearBottom by remember(state.messages.size) {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            state.messages.isEmpty() ||
                lastVisible >= state.messages.lastIndex - 1 ||
                !listState.canScrollForward
        }
    }

    val lastMessage = state.messages.lastOrNull()
    LaunchedEffect(state.messages.size, lastMessage?.text?.length ?: 0) {
        if (state.messages.isNotEmpty() && (isNearBottom || lastMessage?.role == ChatbotRole.USER)) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    val starterPrompts = listOf(
        stringResource(R.string.chatbot_chip_slang),
        stringResource(R.string.chatbot_chip_practice),
        stringResource(R.string.chatbot_chip_pronunciation),
        stringResource(R.string.chatbot_chip_grammar)
    )

    val submitCurrentInput: () -> Unit = {
        val trimmed = state.draftText.trim()
        if (trimmed.isNotEmpty() && !state.isSending) {
            onSendMessage(trimmed)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(20f)
            .testTag("ai_chatbot_bottom_sheet")
    ) {
        // Scrim behind drawer; clicking outside drawer closes cleanly.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ChatbotPalette.ScrimOverlay)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = !state.isExpanded
                ) {
                    onDismiss()
                }
        )

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val maxHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
            val minDrawerHeightPx = with(density) { 400.dp.toPx() }.coerceAtMost(maxHeightPx)
            val drawerHeightPx = (maxHeightPx * 0.68f).coerceAtLeast(minDrawerHeightPx)
            val targetHeightPx = if (state.isExpanded) maxHeightPx else drawerHeightPx

            var isDragging by remember { mutableStateOf(false) }
            var dragDeltaY by remember { mutableFloatStateOf(0f) }

            val animatedHeightPx by animateFloatAsState(
                targetValue = targetHeightPx,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "chatbot_container_height"
            )
            val currentHeightPx = if (isDragging) {
                (targetHeightPx - dragDeltaY).coerceIn(maxHeightPx * 0.25f, maxHeightPx)
            } else {
                animatedHeightPx
            }
            val currentHeightDp = with(density) { currentHeightPx.toDp() }

            val topCornerRadius by animateDpAsState(
                targetValue = if (state.isExpanded && !isDragging) 0.dp else 28.dp,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "chatbot_top_corner"
            )

            val expandThresholdPx = with(density) { 64.dp.toPx() }
            val collapseThresholdPx = with(density) { 78.dp.toPx() }
            val dismissThresholdPx = with(density) { 108.dp.toPx() }

            Surface(
                shape = RoundedCornerShape(topStart = topCornerRadius, topEnd = topCornerRadius),
                color = ChatbotPalette.DeepNavyBg,
                tonalElevation = 8.dp,
                shadowElevation = 16.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(currentHeightDp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { /* Consume background clicks inside sheet */ }
            ) {
                ProvideSafeTextToolbar {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ChatbotPalette.SheetSheenBrush),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 680.dp)
                                .then(if (state.isExpanded) Modifier.statusBarsPadding() else Modifier)
                                .imePadding()
                                .navigationBarsPadding()
                        ) {
                            // Drag zone: Handle + Header bar allow dragging drawer <-> fullscreen smoothly.
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerInput(state.isExpanded, maxHeightPx) {
                                        detectVerticalDragGestures(
                                            onDragStart = {
                                                isDragging = true
                                                dragDeltaY = 0f
                                            },
                                            onVerticalDrag = { _, dragAmount ->
                                                dragDeltaY += dragAmount
                                            },
                                            onDragCancel = {
                                                isDragging = false
                                                dragDeltaY = 0f
                                            },
                                            onDragEnd = {
                                                val totalDelta = dragDeltaY
                                                isDragging = false
                                                dragDeltaY = 0f
                                                when {
                                                    !state.isExpanded && totalDelta < -expandThresholdPx -> {
                                                        onSetExpanded(true)
                                                    }
                                                    state.isExpanded && totalDelta > collapseThresholdPx -> {
                                                        onSetExpanded(false)
                                                    }
                                                    !state.isExpanded && totalDelta > dismissThresholdPx -> {
                                                        onDismiss()
                                                    }
                                                }
                                            }
                                        )
                                    }
                                    .padding(horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 10.dp, bottom = 6.dp)
                                        .width(42.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(ChatbotPalette.TextSecondary.copy(alpha = 0.38f))
                                        .testTag("chatbot_drag_handle")
                                )

                                ChatbotHeaderBar(
                                    sourceLanguageCode = sourceLanguageCode,
                                    targetLanguageCode = targetLanguageCode,
                                    isExpanded = state.isExpanded,
                                    hasMessagesOrError = state.messages.isNotEmpty() || state.errorMessage != null,
                                    isSending = state.isSending,
                                    savedConversationsCount = state.conversations.size,
                                    showSavedConversations = showSavedConversations,
                                    onToggleSavedConversations = {
                                        showSavedConversations = !showSavedConversations
                                    },
                                    onToggleExpand = {
                                        onSetExpanded(!state.isExpanded)
                                    },
                                    onClearConversation = {
                                        showSavedConversations = false
                                        onClearConversation()
                                    },
                                    onDismiss = onDismiss
                                )
                            }

                            HorizontalDivider(
                                color = ChatbotPalette.TextSecondary.copy(alpha = 0.12f),
                                thickness = 0.75.dp
                            )

                            AnimatedVisibility(
                                visible = showSavedConversations,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                ChatbotSavedConversationsDrawer(
                                    conversations = state.conversations,
                                    activeConversationId = state.activeConversationId,
                                    onStartNewConversation = {
                                        showSavedConversations = false
                                        onStartNewConversation()
                                    },
                                    onSelectConversation = { convId ->
                                        showSavedConversations = false
                                        onSelectConversation(convId)
                                    },
                                    onDeleteConversation = onDeleteConversation
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                if (state.messages.isEmpty()) {
                                    ChatbotWelcomeEmptyState(
                                        starterPrompts = starterPrompts,
                                        enabled = !state.isSending,
                                        isExpanded = state.isExpanded,
                                        onSelectPrompt = { prompt ->
                                            onSendMessage(prompt)
                                        },
                                        modifier = Modifier.align(Alignment.Center)
                                    )
                                } else {
                                    LazyColumn(
                                        state = listState,
                                        contentPadding = PaddingValues(top = 14.dp, bottom = 22.dp),
                                        verticalArrangement = Arrangement.spacedBy(18.dp),
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .testTag("chatbot_messages_list")
                                    ) {
                                        itemsIndexed(
                                            items = state.messages,
                                            key = { _, msg -> msg.id }
                                        ) { index, message ->
                                            val isSynthesizing = state.synthesizingMessageId == message.id
                                            val isPlaying = state.playingMessageId == message.id
                                            ChatbotMessageItem(
                                                index = index,
                                                message = message,
                                                isSynthesizingAudio = isSynthesizing,
                                                isPlayingAudio = isPlaying,
                                                canRegenerate = !state.isSending,
                                                onCopy = {
                                                    val cleanText = ChatbotMarkdownFormatter.stripMarkdownForClipboard(message.text)
                                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                    clipboard?.setPrimaryClip(
                                                        ClipData.newPlainText("Assistente de IA", cleanText)
                                                    )
                                                    Toast.makeText(
                                                        context,
                                                        context.getString(R.string.chatbot_copied_toast),
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                },
                                                onToggleSpeak = {
                                                    onToggleSpeakMessage(
                                                        message.id,
                                                        message.text,
                                                        inferChatbotSpeechLanguage(
                                                            text = message.text,
                                                            targetLanguageCode = targetLanguageCode
                                                        )
                                                    )
                                                },
                                                onRegenerate = {
                                                    onRegenerateMessage(message.id)
                                                }
                                            )
                                        }
                                    }

                                    // Floating scroll-to-bottom pill when user scrolls up to inspect older turns.
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = !isNearBottom && state.messages.isNotEmpty(),
                                        enter = fadeIn(),
                                        exit = fadeOut(),
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 10.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = ChatbotPalette.SecondarySurface,
                                            border = BorderStroke(1.dp, ChatbotPalette.CyanAccent.copy(alpha = 0.45f)),
                                            shadowElevation = 6.dp,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    coroutineScope.launch {
                                                        listState.animateScrollToItem(state.messages.lastIndex)
                                                    }
                                                }
                                                .testTag("btn_chatbot_scroll_bottom")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Default.KeyboardArrowDown,
                                                    contentDescription = stringResource(R.string.chatbot_scroll_bottom_desc),
                                                    tint = ChatbotPalette.CyanAccent,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                val audioBannerText = state.ttsErrorMessage ?: state.ttsNoticeMessage
                                AnimatedVisibility(
                                    visible = audioBannerText != null,
                                    enter = fadeIn() + expandVertically(),
                                    exit = fadeOut() + shrinkVertically()
                                ) {
                                    audioBannerText?.let { banner ->
                                        ChatbotAudioBanner(
                                            message = banner,
                                            isError = state.ttsErrorMessage != null,
                                            onDismiss = onDismissAudioNotice
                                        )
                                    }
                                }

                                AnimatedVisibility(
                                    visible = state.errorMessage != null,
                                    enter = fadeIn() + expandVertically(),
                                    exit = fadeOut() + shrinkVertically()
                                ) {
                                    state.errorMessage?.let { errorMsg ->
                                        ChatbotErrorBanner(
                                            message = errorMsg,
                                            canRetry = state.lastFailedPrompt != null && !state.isSending,
                                            onRetry = onRetryLastMessage,
                                            onDismissError = onDismissError
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                ChatbotComposerRow(
                                    text = state.draftText,
                                    onTextChange = onDraftChange,
                                    isSending = state.isSending,
                                    isDictating = state.isDictating,
                                    onToggleDictation = onToggleDictation,
                                    onSend = submitCurrentInput,
                                    onStopGeneration = onStopGeneration
                                )

                                Spacer(modifier = Modifier.height(10.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatbotHeaderBar(
    sourceLanguageCode: String,
    targetLanguageCode: String,
    isExpanded: Boolean,
    hasMessagesOrError: Boolean,
    isSending: Boolean,
    savedConversationsCount: Int,
    showSavedConversations: Boolean,
    onToggleSavedConversations: () -> Unit,
    onToggleExpand: () -> Unit,
    onClearConversation: () -> Unit,
    onDismiss: () -> Unit
) {
    val srcLang = AvailableLanguages.find(sourceLanguageCode)
    val tgtLang = AvailableLanguages.find(targetLanguageCode)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .testTag("chatbot_header_bar"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = ChatbotPalette.CyanAccent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.chatbot_title),
                    color = ChatbotPalette.TextPrimary,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ChatbotPalette.CyanAccent.copy(alpha = 0.14f),
                    border = BorderStroke(0.75.dp, ChatbotPalette.CyanAccent.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = stringResource(R.string.menu_item_chatbot_badge),
                        color = ChatbotPalette.CyanAccent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = "${srcLang.displayName} → ${tgtLang.displayName} • ${stringResource(R.string.chatbot_subtitle)}",
                color = ChatbotPalette.TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (savedConversationsCount > 0 || showSavedConversations) {
            IconButton(
                onClick = onToggleSavedConversations,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("btn_chatbot_conversations")
            ) {
                Icon(
                    imageVector = Icons.Outlined.History,
                    contentDescription = stringResource(R.string.chatbot_conversations_desc),
                    tint = if (showSavedConversations) ChatbotPalette.CyanAccent else ChatbotPalette.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        IconButton(
            onClick = onClearConversation,
            enabled = hasMessagesOrError && !isSending,
            modifier = Modifier
                .size(48.dp)
                .testTag("btn_chatbot_clear")
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = stringResource(R.string.chatbot_delete_chat_desc),
                tint = if (hasMessagesOrError && !isSending) {
                    ChatbotPalette.CyanAccent
                } else {
                    ChatbotPalette.TextSecondary.copy(alpha = 0.32f)
                },
                modifier = Modifier.size(20.dp)
            )
        }

        IconButton(
            onClick = onToggleExpand,
            modifier = Modifier
                .size(48.dp)
                .testTag("btn_chatbot_expand_toggle")
        ) {
            Icon(
                imageVector = if (isExpanded) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
                contentDescription = if (isExpanded) {
                    stringResource(R.string.chatbot_collapse_desc)
                } else {
                    stringResource(R.string.chatbot_expand_desc)
                },
                tint = ChatbotPalette.CyanAccent,
                modifier = Modifier.size(20.dp)
            )
        }

        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .size(48.dp)
                .testTag("btn_chatbot_close")
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.chatbot_close_desc),
                tint = ChatbotPalette.TextPrimary,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
private fun ChatbotSavedConversationsDrawer(
    conversations: List<ChatbotConversationSummary>,
    activeConversationId: Long?,
    onStartNewConversation: () -> Unit,
    onSelectConversation: (Long) -> Unit,
    onDeleteConversation: (Long) -> Unit
) {
    Surface(
        color = ChatbotPalette.SecondarySurface.copy(alpha = 0.94f),
        border = BorderStroke(0.8.dp, ChatbotPalette.CyanAccent.copy(alpha = 0.25f)),
        shape = RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .testTag("chatbot_conversations_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.chatbot_saved_chats_title),
                    color = ChatbotPalette.TextPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(
                    onClick = onStartNewConversation,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_chatbot_new_chat")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AddComment,
                        contentDescription = null,
                        tint = ChatbotPalette.CyanAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.chatbot_new_chat_desc),
                        color = ChatbotPalette.CyanAccent,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (conversations.isEmpty()) {
                Text(
                    text = stringResource(R.string.chatbot_saved_chats_empty),
                    color = ChatbotPalette.TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 180.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(conversations, key = { it.id }) { summary ->
                        val isActive = summary.id == activeConversationId
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isActive) {
                                ChatbotPalette.ElectricBlue.copy(alpha = 0.22f)
                            } else {
                                ChatbotPalette.DeepNavyBg.copy(alpha = 0.55f)
                            },
                            border = BorderStroke(
                                width = 0.75.dp,
                                color = if (isActive) {
                                    ChatbotPalette.CyanAccent.copy(alpha = 0.45f)
                                } else {
                                    ChatbotPalette.TextSecondary.copy(alpha = 0.16f)
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectConversation(summary.id) }
                                .testTag("chatbot_saved_chat_${summary.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = summary.title,
                                    color = ChatbotPalette.TextPrimary,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onDeleteConversation(summary.id) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = stringResource(R.string.chatbot_delete_chat_desc),
                                        tint = ChatbotPalette.TextSecondary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatbotWelcomeEmptyState(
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
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            ChatbotPalette.ElectricBlue.copy(alpha = 0.28f),
                            ChatbotPalette.CyanAccent.copy(alpha = 0.22f)
                        )
                    )
                )
                .border(1.dp, ChatbotPalette.CyanAccent.copy(alpha = 0.42f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = ChatbotPalette.CyanAccent,
                modifier = Modifier.size(20.dp)
            )
        }

        Text(
            text = stringResource(R.string.chatbot_welcome_title),
            color = ChatbotPalette.TextPrimary,
            fontSize = 17.5.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        if (isExpanded) {
            Text(
                text = stringResource(R.string.chatbot_welcome_desc),
                color = ChatbotPalette.TextSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }

        starterPrompts.forEachIndexed { idx, prompt ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ChatbotPalette.SecondarySurface.copy(alpha = 0.72f),
                border = BorderStroke(0.85.dp, ChatbotPalette.TextSecondary.copy(alpha = 0.20f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(16.dp))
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
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = ChatbotPalette.CyanAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = prompt,
                        color = ChatbotPalette.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.chatbot_privacy_note),
            color = ChatbotPalette.TextSecondary.copy(alpha = 0.78f),
            fontSize = 11.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ChatbotMessageItem(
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
        // Right-aligned user prompt pill (ChatGPT style)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("chatbot_message_item_$index"),
            horizontalArrangement = Arrangement.End
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ChatbotPalette.ElectricBlue.copy(alpha = 0.26f),
                border = BorderStroke(0.85.dp, ChatbotPalette.ElectricBlue.copy(alpha = 0.45f)),
                modifier = Modifier.widthIn(max = 330.dp)
            ) {
                SelectionContainer {
                    Text(
                        text = message.text,
                        color = ChatbotPalette.TextPrimary,
                        fontSize = 14.5.sp,
                        lineHeight = 21.sp,
                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp)
                    )
                }
            }
        }
    } else {
        // Open editorial assistant reply (no heavy enclosing card box, clean parsed Markdown)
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
                textPrimary = ChatbotPalette.TextPrimary,
                textSecondary = ChatbotPalette.TextSecondary,
                accentColor = ChatbotPalette.CyanAccent,
                codeBackground = ChatbotPalette.CyanAccent.copy(alpha = 0.14f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp)
                .testTag("chatbot_message_item_$index"),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = ChatbotPalette.CyanAccent,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = stringResource(R.string.chatbot_title),
                    color = ChatbotPalette.CyanAccent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (message.text.isBlank() && message.isStreaming) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = ChatbotPalette.CyanAccent
                    )
                    Text(
                        text = stringResource(R.string.chatbot_thinking),
                        color = ChatbotPalette.TextSecondary,
                        fontSize = 13.5.sp
                    )
                }
            } else {
                SelectionContainer {
                    Text(
                        text = formattedBody,
                        color = ChatbotPalette.TextPrimary,
                        fontSize = 15.sp,
                        lineHeight = 23.sp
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
                    // 1. On-demand female voice synthesis / playback toggle
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isPlayingAudio || isSynthesizingAudio) {
                            ChatbotPalette.CyanAccent.copy(alpha = 0.16f)
                        } else {
                            ChatbotPalette.SecondarySurface.copy(alpha = 0.65f)
                        },
                        border = BorderStroke(
                            width = 0.8.dp,
                            color = if (isPlayingAudio || isSynthesizingAudio) {
                                ChatbotPalette.CyanAccent.copy(alpha = 0.45f)
                            } else {
                                ChatbotPalette.TextSecondary.copy(alpha = 0.18f)
                            }
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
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
                                        color = ChatbotPalette.CyanAccent
                                    )
                                    Text(
                                        text = stringResource(R.string.chatbot_preparing_audio_label),
                                        color = ChatbotPalette.CyanAccent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                isPlayingAudio -> {
                                    Icon(
                                        imageVector = Icons.Default.Stop,
                                        contentDescription = stringResource(R.string.chatbot_stop_listen_desc),
                                        tint = ChatbotPalette.CyanAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.chatbot_stop_listen_label),
                                        color = ChatbotPalette.CyanAccent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                else -> {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = stringResource(R.string.chatbot_listen_desc),
                                        tint = ChatbotPalette.TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.chatbot_listen_label),
                                        color = ChatbotPalette.TextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    // 2. Copy clean text
                    IconButton(
                        onClick = {
                            onCopy()
                            showCopiedCheck = true
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_chatbot_copy_${message.id}")
                    ) {
                        Icon(
                            imageVector = if (showCopiedCheck) Icons.Default.Check else Icons.Outlined.ContentCopy,
                            contentDescription = if (showCopiedCheck) {
                                stringResource(R.string.chatbot_copied_desc)
                            } else {
                                stringResource(R.string.chatbot_copy_desc)
                            },
                            tint = if (showCopiedCheck) ChatbotPalette.CyanAccent else ChatbotPalette.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // 3. Regenerate response
                    IconButton(
                        onClick = onRegenerate,
                        enabled = canRegenerate,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_chatbot_regenerate_${message.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.chatbot_regenerate_desc),
                            tint = if (canRegenerate) {
                                ChatbotPalette.TextSecondary
                            } else {
                                ChatbotPalette.TextSecondary.copy(alpha = 0.35f)
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatbotAudioBanner(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isError) ChatbotPalette.ErrorSurface else ChatbotPalette.NoticeSurface,
        border = BorderStroke(
            width = 0.85.dp,
            color = if (isError) {
                ChatbotPalette.ErrorAccent.copy(alpha = 0.45f)
            } else {
                ChatbotPalette.CyanAccent.copy(alpha = 0.35f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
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
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = if (isError) ChatbotPalette.ErrorAccent else ChatbotPalette.CyanAccent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = message,
                color = ChatbotPalette.TextPrimary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.chatbot_close_desc),
                    tint = ChatbotPalette.TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatbotErrorBanner(
    message: String,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onDismissError: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ChatbotPalette.ErrorSurface,
        border = BorderStroke(0.9.dp, ChatbotPalette.ErrorAccent.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .testTag("chatbot_error_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.WifiOff,
                contentDescription = null,
                tint = ChatbotPalette.ErrorAccent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                color = ChatbotPalette.TextPrimary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                modifier = Modifier.weight(1f)
            )
            if (canRetry) {
                TextButton(
                    onClick = onRetry,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_chatbot_retry")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        tint = ChatbotPalette.CyanAccent,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.chatbot_retry),
                        color = ChatbotPalette.CyanAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                IconButton(
                    onClick = onDismissError,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.chatbot_close_desc),
                        tint = ChatbotPalette.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatbotComposerRow(
    text: String,
    onTextChange: (String) -> Unit,
    isSending: Boolean,
    isDictating: Boolean,
    onToggleDictation: () -> Unit,
    onSend: () -> Unit,
    onStopGeneration: () -> Unit
) {
    val canSend = text.trim().isNotEmpty() && !isSending

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = ChatbotPalette.SecondarySurface.copy(alpha = 0.94f),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isDictating -> ChatbotPalette.CyanAccent.copy(alpha = 0.72f)
                canSend -> ChatbotPalette.CyanAccent.copy(alpha = 0.42f)
                else -> ChatbotPalette.TextSecondary.copy(alpha = 0.24f)
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextField(
                value = text,
                onValueChange = onTextChange,
                placeholder = {
                    Text(
                        text = if (isDictating) {
                            stringResource(R.string.chatbot_dictating_hint)
                        } else {
                            stringResource(R.string.chatbot_input_placeholder)
                        },
                        color = if (isDictating) {
                            ChatbotPalette.CyanAccent
                        } else {
                            ChatbotPalette.TextSecondary.copy(alpha = 0.78f)
                        },
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                maxLines = 5,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Send
                ),
                keyboardActions = KeyboardActions(
                    onSend = { if (canSend) onSend() }
                ),
                colors = TextFieldDefaults.colors(
                    focusedTextColor = ChatbotPalette.TextPrimary,
                    unfocusedTextColor = ChatbotPalette.TextPrimary,
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = ChatbotPalette.CyanAccent
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("chatbot_input_field")
            )

            // Voice dictation button (fills draft for review — never auto-sends)
            IconButton(
                onClick = onToggleDictation,
                enabled = !isSending,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("btn_chatbot_mic")
            ) {
                Icon(
                    imageVector = if (isDictating) Icons.Default.Stop else Icons.Default.Mic,
                    contentDescription = if (isDictating) {
                        stringResource(R.string.chatbot_stop_dictate_desc)
                    } else {
                        stringResource(R.string.chatbot_dictate_desc)
                    },
                    tint = when {
                        isDictating -> ChatbotPalette.CyanAccent
                        isSending -> ChatbotPalette.TextSecondary.copy(alpha = 0.35f)
                        else -> ChatbotPalette.TextSecondary
                    },
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(2.dp))

            // Dynamic Send / Stop Generation button
            if (isSending) {
                IconButton(
                    onClick = onStopGeneration,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_chatbot_stop")
                        .clip(CircleShape)
                        .background(ChatbotPalette.ElectricBlue.copy(alpha = 0.32f))
                        .border(1.dp, ChatbotPalette.CyanAccent.copy(alpha = 0.65f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = stringResource(R.string.chatbot_stop_gen_desc),
                        tint = ChatbotPalette.TextPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            } else {
                IconButton(
                    onClick = onSend,
                    enabled = canSend,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_chatbot_send")
                        .clip(CircleShape)
                        .background(
                            if (canSend) ChatbotPalette.ElectricBlue else ChatbotPalette.DeepNavyBg.copy(alpha = 0.65f)
                        )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.chatbot_send_desc),
                        tint = if (canSend) Color.White else ChatbotPalette.TextSecondary.copy(alpha = 0.45f),
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

internal fun inferChatbotSpeechLanguage(text: String, targetLanguageCode: String): String {
    if (targetLanguageCode.startsWith("pt", ignoreCase = true)) return targetLanguageCode
    val sample = text.lowercase()
    val hasPortugueseMarkers = sample.contains('ã') ||
        sample.contains('õ') ||
        sample.contains('ç') ||
        sample.contains(" você ") ||
        sample.contains(" para ") ||
        sample.contains(" significa ") ||
        sample.contains(" tradução ") ||
        sample.contains(" em português")
    return if (hasPortugueseMarkers) "pt-BR" else targetLanguageCode
}
