package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.ChevronsLeft
import com.composables.icons.lucide.ChevronsRight
import com.composables.icons.lucide.EllipsisVertical
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Maximize2
import com.composables.icons.lucide.Mic
import com.composables.icons.lucide.Minimize2
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Square
import com.composables.icons.lucide.SquarePen
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Volume2
import com.composables.icons.lucide.VolumeX
import com.composables.icons.lucide.X
import com.example.R
import com.example.data.ai.ChatbotRole
import com.example.data.input.AudioClipRecordingState
import com.example.data.input.DictationStatus
import com.example.data.input.SmartInputAttachment
import com.example.data.local.ChatbotConversationSummary
import com.example.ui.AiChatbotUiState
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.StatusGreen
import kotlinx.coroutines.launch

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
    onTogglePinConversation: (Long) -> Unit,
    onRenameConversation: (Long, String) -> Unit,
    onDeleteConversation: (Long) -> Unit,
    onClearConversation: () -> Unit,
    onSetExpanded: (Boolean) -> Unit,
    onDismissError: () -> Unit,
    onDismissAudioNotice: () -> Unit,
    onDismiss: () -> Unit,
    onTogglePauseResumeDictation: () -> Unit = {},
    onFinishDictation: () -> Unit = {},
    onRequestReview: () -> Unit = {},
    onApplyReview: (String) -> Unit = {},
    onDismissReview: () -> Unit = {},
    onOpenCamera: () -> Unit = {},
    onOpenGallery: () -> Unit = {},
    onStartAudioRecording: () -> Unit = {},
    onCancelAudioRecording: () -> Unit = {},
    onAttachAudioRecording: () -> Unit = {},
    onTogglePlayAttachment: (SmartInputAttachment.AudioAttachment) -> Unit = {},
    onRemoveAttachment: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val drawerListState = rememberLazyListState()
    val density = LocalDensity.current
    val reduceMotion = rememberChatbotReducedMotion()

    var showSavedConversations by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var isComposerExpanded by remember { mutableStateOf(false) }
    var renamingTarget by remember { mutableStateOf<ChatbotConversationSummary?>(null) }

    BackHandler(enabled = true) {
        when {
            renamingTarget != null -> renamingTarget = null
            showMoreMenu -> showMoreMenu = false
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
    LaunchedEffect(state.messages.size, lastMessage?.text?.length ?: 0, reduceMotion) {
        if (state.messages.isNotEmpty() && (isNearBottom || lastMessage?.role == ChatbotRole.USER)) {
            if (reduceMotion) {
                listState.scrollToItem(state.messages.lastIndex)
            } else {
                listState.animateScrollToItem(state.messages.lastIndex)
            }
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
        if ((trimmed.isNotEmpty() || state.pendingAttachments.isNotEmpty()) &&
            !state.isSending &&
            !state.audioClipRecording.isRecording
        ) {
            onSendMessage(trimmed)
        }
    }

    val latestSpeakableAssistant = state.messages.lastOrNull {
        it.role == ChatbotRole.ASSISTANT && !it.isStreaming && it.text.isNotBlank()
    }
    val isAnyAudioActive = state.playingMessageId != null || state.synthesizingMessageId != null

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(20f)
            .testTag("ai_chatbot_bottom_sheet")
    ) {
        // Dark translucent scrim behind assistant; tap outside closes assistant cleanly.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ChatbotRefPalette.ScrimOverlay)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = true
                ) {
                    onDismiss()
                }
                .testTag("chatbot_sheet_scrim")
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
                .padding(top = 4.dp)
        ) {
            val maxHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
            val minDrawerHeightPx = with(density) { 420.dp.toPx() }.coerceAtMost(maxHeightPx)
            val drawerHeightPx = (maxHeightPx * 0.68f).coerceAtLeast(minDrawerHeightPx)
            val targetHeightPx = if (state.isExpanded) maxHeightPx else drawerHeightPx

            var isDragging by remember { mutableStateOf(false) }
            var dragDeltaY by remember { mutableFloatStateOf(0f) }

            val animatedHeightPx by animateFloatAsState(
                targetValue = targetHeightPx,
                animationSpec = if (reduceMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
                label = "chatbot_container_height"
            )
            val currentHeightPx = if (isDragging) {
                (targetHeightPx - dragDeltaY).coerceIn(maxHeightPx * 0.25f, maxHeightPx)
            } else {
                animatedHeightPx
            }
            val currentHeightDp = with(density) { currentHeightPx.toDp() }

            val topCornerRadius by animateDpAsState(
                targetValue = if (state.isExpanded && !isDragging) 16.dp else 24.dp,
                animationSpec = if (reduceMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
                label = "chatbot_top_corner"
            )

            val expandThresholdPx = with(density) { 64.dp.toPx() }
            val collapseThresholdPx = with(density) { 78.dp.toPx() }
            val dismissThresholdPx = with(density) { 108.dp.toPx() }

            Surface(
                shape = RoundedCornerShape(topStart = topCornerRadius, topEnd = topCornerRadius),
                color = ChatbotRefPalette.CanvasBg,
                tonalElevation = 6.dp,
                shadowElevation = 16.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(currentHeightDp)
                    .pointerInput(Unit) {
                        // Consume taps inside the sheet without creating clickable/mergeDescendants semantics
                        detectTapGestures { }
                    }
            ) {
                ProvideSafeTextToolbar {
                    val drawerBackdropBlur by animateDpAsState(
                        targetValue = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && showSavedConversations) 18.dp else 0.dp,
                        animationSpec = if (reduceMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
                        label = "chatbot_drawer_backdrop_blur"
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ChatbotRefPalette.CanvasBg),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 680.dp)
                                .then(
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && drawerBackdropBlur > 0.dp) {
                                        Modifier.blur(drawerBackdropBlur, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                                    } else {
                                        Modifier
                                    }
                                )
                                .imePadding()
                                .navigationBarsPadding()
                        ) {
                            // Top Bar + Drag zone (matches reference dark top header)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(ChatbotRefPalette.TopBarBg)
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
                                                    !state.isExpanded && totalDelta < -expandThresholdPx ->
                                                        onSetExpanded(true)
                                                    state.isExpanded && totalDelta > collapseThresholdPx ->
                                                        onSetExpanded(false)
                                                    !state.isExpanded && totalDelta > dismissThresholdPx ->
                                                        onDismiss()
                                                }
                                            }
                                        )
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                if (!state.isExpanded) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 8.dp, bottom = 2.dp)
                                            .width(38.dp)
                                            .height(3.5.dp)
                                            .clip(CircleShape)
                                            .background(ChatbotRefPalette.SubtleBorder)
                                            .testTag("chatbot_drag_handle")
                                    )
                                }

                                ChatbotReferenceTopHeader(
                                    showSavedConversations = showSavedConversations,
                                    hasMessagesOrError = state.messages.isNotEmpty() || state.errorMessage != null,
                                    isSending = state.isSending,
                                    isAnyAudioActive = isAnyAudioActive,
                                    hasSpeakableReply = latestSpeakableAssistant != null,
                                    showMoreMenu = showMoreMenu,
                                    onToggleSavedConversations = {
                                        showSavedConversations = !showSavedConversations
                                    },
                                    onStartNewConversation = {
                                        showSavedConversations = false
                                        onStartNewConversation()
                                    },
                                    onClearConversation = {
                                        showSavedConversations = false
                                        onClearConversation()
                                    },
                                    onToggleHeaderAudio = {
                                        val activeId = state.playingMessageId ?: state.synthesizingMessageId
                                        if (activeId != null) {
                                            onToggleSpeakMessage(activeId, "", targetLanguageCode)
                                        } else if (latestSpeakableAssistant != null) {
                                            onToggleSpeakMessage(
                                                latestSpeakableAssistant.id,
                                                latestSpeakableAssistant.text,
                                                inferChatbotSpeechLanguage(
                                                    text = latestSpeakableAssistant.text,
                                                    targetLanguageCode = targetLanguageCode
                                                )
                                            )
                                        }
                                    },
                                    onToggleMoreMenu = { showMoreMenu = !showMoreMenu },
                                    onDismissMoreMenu = { showMoreMenu = false },
                                    onDismissSheet = {
                                        showMoreMenu = false
                                        onDismiss()
                                    }
                                )
                            }

                            HorizontalDivider(
                                color = ChatbotRefPalette.TopBarBorder,
                                thickness = 0.85.dp
                            )

                            // Main Conversation Area + Floating ↑|↓ Navigation Pill
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp)
                            ) {
                                if (state.messages.isEmpty()) {
                                    ChatbotWelcomeEmptyState(
                                        starterPrompts = starterPrompts,
                                        enabled = !state.isSending,
                                        isExpanded = state.isExpanded,
                                        onSelectPrompt = { prompt -> onSendMessage(prompt) },
                                        modifier = Modifier.align(Alignment.Center)
                                    )
                                } else {
                                    LazyColumn(
                                        state = listState,
                                        contentPadding = PaddingValues(top = 14.dp, bottom = 46.dp),
                                        verticalArrangement = Arrangement.spacedBy(16.dp),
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

                                    // Dual floating scroll pill (↓ | ↑) matching reference right edge
                                    val showScrollPill = !isNearBottom || listState.canScrollBackward || state.messages.size >= 2
                                    if (showScrollPill) {
                                        ChatbotFloatingScrollPill(
                                            onScrollBottom = {
                                                coroutineScope.launch {
                                                    if (reduceMotion) {
                                                        listState.scrollToItem(state.messages.lastIndex)
                                                    } else {
                                                        listState.animateScrollToItem(state.messages.lastIndex)
                                                    }
                                                }
                                            },
                                            onScrollTop = {
                                                coroutineScope.launch {
                                                    if (reduceMotion) {
                                                        listState.scrollToItem(0)
                                                    } else {
                                                        listState.animateScrollToItem(0)
                                                    }
                                                }
                                            },
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(bottom = 8.dp)
                                        )
                                    }
                                }
                            }

                            // Bottom Region: Banners + Context Chip + Multi-Layer Composer + Corner Close Circle
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                val audioBannerText = state.ttsErrorMessage ?: state.ttsNoticeMessage
                                if (audioBannerText != null) {
                                    ChatbotAudioBanner(
                                        message = audioBannerText,
                                        isError = state.ttsErrorMessage != null,
                                        onDismiss = onDismissAudioNotice
                                    )
                                }

                                val errorMsg = state.errorMessage
                                if (errorMsg != null) {
                                    ChatbotErrorBanner(
                                        message = errorMsg,
                                        canRetry = state.lastFailedPrompt != null && !state.isSending,
                                        onRetry = onRetryLastMessage,
                                        onDismissError = onDismissError
                                    )
                                }

                                SmartInputDictationBanner(
                                    status = state.dictationStatus,
                                    tagPrefix = "chatbot",
                                    onPauseOrResume = onTogglePauseResumeDictation,
                                    onFinish = onFinishDictation
                                )

                                SmartInputAudioClipBar(
                                    recordingState = state.audioClipRecording,
                                    onCancel = onCancelAudioRecording,
                                    onFinishAttach = onAttachAudioRecording
                                )

                                SmartInputAttachmentStrip(
                                    attachments = state.pendingAttachments,
                                    playingAttachmentId = state.playingAttachmentId,
                                    onTogglePlayAudio = onTogglePlayAttachment,
                                    onRemoveAttachment = onRemoveAttachment
                                )

                                SmartInputReviewCard(
                                    reviewState = state.reviewState,
                                    tagPrefix = "chatbot",
                                    onApplyCorrected = onApplyReview,
                                    onApplyReformulated = onApplyReview,
                                    onDismiss = onDismissReview
                                )

                                ChatbotReferenceComposer(
                                    text = state.draftText,
                                    pendingAttachmentsCount = state.pendingAttachments.size,
                                    detectedLanguageName = state.detectedInputLanguageName,
                                    isReviewing = state.reviewState.isReviewing,
                                    isComposerExpanded = isComposerExpanded,
                                    isSending = state.isSending,
                                    isDictating = state.isDictating,
                                    dictationStatus = state.dictationStatus,
                                    audioClipRecording = state.audioClipRecording,
                                    reduceMotion = reduceMotion,
                                    onTextChange = onDraftChange,
                                    onToggleComposerExpand = { isComposerExpanded = !isComposerExpanded },
                                    onToggleDictation = onToggleDictation,
                                    onRequestReview = onRequestReview,
                                    onOpenCamera = onOpenCamera,
                                    onOpenGallery = onOpenGallery,
                                    onStartAudioRecording = onStartAudioRecording,
                                    onSend = submitCurrentInput,
                                    onStopGeneration = onStopGeneration
                                )

                                Spacer(modifier = Modifier.height(10.dp))
                            }
                        }

                        // Translucent scrim behind left-to-right sliding drawer; tap outside closes drawer
                        AnimatedVisibility(
                            visible = showSavedConversations,
                            enter = if (reduceMotion) EnterTransition.None else fadeIn(),
                            exit = if (reduceMotion) ExitTransition.None else fadeOut(),
                            modifier = Modifier.matchParentSize()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(ChatbotRefPalette.DrawerScrimOverlay)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        showSavedConversations = false
                                    }
                                    .testTag("chatbot_drawer_scrim")
                            )
                        }

                        // Left-to-right sliding frosted-glass conversations drawer (~80% width, hoisted scroll state)
                        AnimatedVisibility(
                            visible = showSavedConversations,
                            enter = if (reduceMotion) {
                                EnterTransition.None
                            } else {
                                slideInHorizontally(
                                    initialOffsetX = { -it },
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                ) + fadeIn()
                            },
                            exit = if (reduceMotion) {
                                ExitTransition.None
                            } else {
                                slideOutHorizontally(
                                    targetOffsetX = { -it },
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                ) + fadeOut()
                            },
                            modifier = Modifier.align(Alignment.CenterStart)
                        ) {
                            ChatbotConversationsSideDrawer(
                                conversations = state.conversations,
                                activeConversationId = state.activeConversationId,
                                listState = drawerListState,
                                onStartNewConversation = onStartNewConversation,
                                onSelectConversation = onSelectConversation,
                                onTogglePinConversation = onTogglePinConversation,
                                onRequestRenameConversation = { renamingTarget = it },
                                onDeleteConversation = onDeleteConversation,
                                onCloseDrawer = { showSavedConversations = false }
                            )
                        }
                    }
                }
            }
        }

        val activeRenameTarget = renamingTarget
        if (activeRenameTarget != null) {
            ProvideSafeTextToolbar {
                ChatbotRenameConversationDialog(
                    initialTitle = activeRenameTarget.title,
                    onConfirm = { newTitle ->
                        onRenameConversation(activeRenameTarget.id, newTitle)
                        renamingTarget = null
                    },
                    onDismiss = { renamingTarget = null }
                )
            }
        }
    }
}

@Composable
private fun ChatbotReferenceTopHeader(
    showSavedConversations: Boolean,
    hasMessagesOrError: Boolean,
    isSending: Boolean,
    isAnyAudioActive: Boolean,
    hasSpeakableReply: Boolean,
    showMoreMenu: Boolean,
    onToggleSavedConversations: () -> Unit,
    onStartNewConversation: () -> Unit,
    onClearConversation: () -> Unit,
    onToggleHeaderAudio: () -> Unit,
    onToggleMoreMenu: () -> Unit,
    onDismissMoreMenu: () -> Unit,
    onDismissSheet: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .testTag("chatbot_header_bar"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. Sidebar / Saved conversations toggle (>>)
        IconButton(
            onClick = onToggleSavedConversations,
            modifier = Modifier
                .size(48.dp)
                .chatbotFocusRing(CircleShape)
                .testTag("btn_chatbot_conversations")
        ) {
            Icon(
                imageVector = if (showSavedConversations) {
                    Lucide.ChevronsLeft
                } else {
                    Lucide.ChevronsRight
                },
                contentDescription = stringResource(R.string.chatbot_conversations_desc),
                tint = if (showSavedConversations) ChatbotRefPalette.ElectricBlueText else ChatbotRefPalette.TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }

        // 2. New conversation square-pen button
        IconButton(
            onClick = onStartNewConversation,
            modifier = Modifier
                .size(48.dp)
                .chatbotFocusRing(CircleShape)
                .testTag("btn_chatbot_new_chat")
        ) {
            Icon(
                imageVector = Lucide.SquarePen,
                contentDescription = stringResource(R.string.chatbot_new_chat_desc),
                tint = ChatbotRefPalette.ElectricBlueText,
                modifier = Modifier.size(19.dp)
            )
        }

        // Clean minimalist center space (no English brand badge)
        Spacer(modifier = Modifier.weight(1f))

        // 3. Trash / Clear conversation
        IconButton(
            onClick = onClearConversation,
            enabled = hasMessagesOrError && !isSending,
            modifier = Modifier
                .size(48.dp)
                .chatbotFocusRing(CircleShape)
                .testTag("btn_chatbot_clear")
        ) {
            Icon(
                imageVector = Lucide.Trash2,
                contentDescription = stringResource(R.string.chatbot_delete_chat_desc),
                tint = if (hasMessagesOrError && !isSending) {
                    ChatbotRefPalette.DestructiveRed
                } else {
                    ChatbotRefPalette.IconDisabled
                },
                modifier = Modifier.size(19.dp)
            )
        }

        // 4. Header audio control (stops active female voice or speaks latest reply on demand)
        IconButton(
            onClick = onToggleHeaderAudio,
            enabled = isAnyAudioActive || hasSpeakableReply,
            modifier = Modifier
                .size(48.dp)
                .chatbotFocusRing(CircleShape)
                .testTag("btn_chatbot_audio_toggle")
        ) {
            Icon(
                imageVector = if (isAnyAudioActive) {
                    Lucide.Volume2
                } else {
                    Lucide.VolumeX
                },
                contentDescription = stringResource(R.string.chatbot_audio_toggle_desc),
                tint = when {
                    isAnyAudioActive -> ChatbotRefPalette.ElectricBlueText
                    hasSpeakableReply -> ChatbotRefPalette.TextSecondary
                    else -> ChatbotRefPalette.IconDisabled
                },
                modifier = Modifier.size(19.dp)
            )
        }

        // 5. More options kebab menu (exclusively Close assistant)
        Box {
            IconButton(
                onClick = onToggleMoreMenu,
                modifier = Modifier
                    .size(48.dp)
                    .chatbotFocusRing(CircleShape)
                    .testTag("btn_chatbot_more_menu")
            ) {
                Icon(
                    imageVector = Lucide.EllipsisVertical,
                    contentDescription = stringResource(R.string.chatbot_more_options_desc),
                    tint = ChatbotRefPalette.TextSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }

            DropdownMenu(
                expanded = showMoreMenu,
                onDismissRequest = onDismissMoreMenu,
                containerColor = ChatbotRefPalette.PanelSurface,
                border = BorderStroke(1.dp, ChatbotRefPalette.SubtleBorder)
            ) {
                DropdownMenuItem(
                    leadingIcon = {
                        Icon(
                            imageVector = Lucide.X,
                            contentDescription = null,
                            tint = ChatbotRefPalette.DestructiveRed,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    text = {
                        Text(
                            text = stringResource(R.string.chatbot_close_desc),
                            style = ChatbotRefTypography.SelectorLabel.copy(
                                color = ChatbotRefPalette.DestructiveRed
                            )
                        )
                    },
                    onClick = onDismissSheet,
                    modifier = Modifier.testTag("menu_item_chatbot_close")
                )
            }
        }
    }
}

@Composable
private fun ChatbotFloatingScrollPill(
    onScrollBottom: () -> Unit,
    onScrollTop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = ChatbotRefPalette.PillGlassBg,
        border = BorderStroke(1.dp, ChatbotRefPalette.SubtleBorder),
        shadowElevation = 6.dp,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(48.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .chatbotFocusRing(CircleShape)
                    .clickable { onScrollBottom() }
                    .testTag("btn_chatbot_scroll_bottom"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Lucide.ArrowDown,
                    contentDescription = stringResource(R.string.chatbot_scroll_bottom_desc),
                    tint = ChatbotRefPalette.TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(24.dp)
                    .background(ChatbotRefPalette.SubtleBorder)
            )

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .chatbotFocusRing(CircleShape)
                    .clickable { onScrollTop() }
                    .testTag("btn_chatbot_scroll_top"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Lucide.ArrowUp,
                    contentDescription = stringResource(R.string.chatbot_scroll_top_desc),
                    tint = ChatbotRefPalette.TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatbotReferenceComposer(
    text: String,
    pendingAttachmentsCount: Int,
    detectedLanguageName: String?,
    isReviewing: Boolean,
    isComposerExpanded: Boolean,
    isSending: Boolean,
    isDictating: Boolean,
    dictationStatus: DictationStatus,
    audioClipRecording: AudioClipRecordingState,
    reduceMotion: Boolean,
    onTextChange: (String) -> Unit,
    onToggleComposerExpand: () -> Unit,
    onToggleDictation: () -> Unit,
    onRequestReview: () -> Unit,
    onOpenCamera: () -> Unit,
    onOpenGallery: () -> Unit,
    onStartAudioRecording: () -> Unit,
    onSend: () -> Unit,
    onStopGeneration: () -> Unit
) {
    val canSend = (text.trim().isNotEmpty() || pendingAttachmentsCount > 0) &&
        !isSending &&
        !audioClipRecording.isRecording
    val showReviewChip = text.trim().length >= 3 &&
        dictationStatus != DictationStatus.LISTENING &&
        !audioClipRecording.isRecording
    var isPlusMenuExpanded by remember { mutableStateOf(false) }
    val fieldMinHeight by animateDpAsState(
        targetValue = if (isComposerExpanded) 172.dp else 52.dp,
        animationSpec = if (reduceMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "chatbot_composer_field_height"
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = ChatbotRefPalette.ComposerSurface,
        border = BorderStroke(
            width = 1.dp,
            color = ChatbotRefPalette.SubtleBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Top layer: clean multi-line expandable text field (no blue focus border) + expand toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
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
                            style = ChatbotRefTypography.AssistantBody.copy(
                                fontSize = 15.sp,
                                color = if (isDictating) {
                                    ChatbotRefPalette.ElectricBlueText
                                } else {
                                    ChatbotRefPalette.TextSecondary
                                }
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    textStyle = ChatbotRefTypography.AssistantBody.copy(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.1).sp,
                        fontSize = 15.sp,
                        lineHeight = 22.sp
                    ),
                    maxLines = if (isComposerExpanded) 12 else 5,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Send
                    ),
                    keyboardActions = KeyboardActions(
                        onSend = { if (canSend) onSend() }
                    ),
                    colors = TextFieldDefaults.colors(
                        focusedTextColor = ChatbotRefPalette.TextPrimary,
                        unfocusedTextColor = ChatbotRefPalette.TextPrimary,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        cursorColor = ChatbotRefPalette.TextPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = fieldMinHeight, max = 280.dp)
                        .testTag("chatbot_input_field")
                )

                // Circular diagonal-arrows button expands/collapses the text input field itself
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .chatbotFocusRing(CircleShape)
                        .clickable { onToggleComposerExpand() }
                        .testTag("btn_chatbot_expand_toggle"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(ChatbotRefPalette.CircleButtonSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isComposerExpanded) Lucide.Minimize2 else Lucide.Maximize2,
                            contentDescription = if (isComposerExpanded) {
                                stringResource(R.string.chatbot_composer_collapse_desc)
                            } else {
                                stringResource(R.string.chatbot_composer_expand_desc)
                            },
                            tint = ChatbotRefPalette.TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            // Bottom action row: + multimodal menu, detected lang chip, Revisar chip, voice dictation, and blue ↑ send/stop
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box {
                    ComposerCircleIconButton(
                        icon = Icons.Default.Add,
                        contentDescription = stringResource(R.string.chatbot_plus_menu_desc),
                        tint = if (!isSending && !audioClipRecording.isRecording && !isDictating) {
                            ChatbotRefPalette.TextPrimary
                        } else {
                            ChatbotRefPalette.IconDisabled
                        },
                        containerColor = ChatbotRefPalette.CircleButtonSurface,
                        enabled = !isSending && !audioClipRecording.isRecording && !isDictating,
                        tag = "btn_chatbot_plus_menu",
                        onClick = { isPlusMenuExpanded = true }
                    )

                    DropdownMenu(
                        expanded = isPlusMenuExpanded,
                        onDismissRequest = { isPlusMenuExpanded = false },
                        containerColor = ChatbotRefPalette.PanelSurface,
                        border = BorderStroke(1.dp, ChatbotRefPalette.SubtleBorder),
                        modifier = Modifier
                            .widthIn(min = 240.dp, max = 290.dp)
                            .testTag("chatbot_plus_menu")
                    ) {
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.PhotoCamera,
                                    contentDescription = null,
                                    tint = AppleBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            text = {
                                Column {
                                    Text(
                                        text = stringResource(R.string.chatbot_menu_camera_label),
                                        style = ChatbotRefTypography.SelectorLabel.copy(
                                            fontWeight = FontWeight.Medium
                                        )
                                    )
                                    Text(
                                        text = stringResource(R.string.chatbot_menu_camera_desc),
                                        style = ChatbotRefTypography.SecondaryMeta.copy(fontSize = 11.sp)
                                    )
                                }
                            },
                            onClick = {
                                isPlusMenuExpanded = false
                                onOpenCamera()
                            },
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .testTag("menu_item_chatbot_camera")
                        )
                        HorizontalDivider(color = ChatbotRefPalette.SubtleBorder)
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.PhotoLibrary,
                                    contentDescription = null,
                                    tint = Color(0xFF5AC8FA),
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            text = {
                                Column {
                                    Text(
                                        text = stringResource(R.string.chatbot_menu_gallery_label),
                                        style = ChatbotRefTypography.SelectorLabel.copy(
                                            fontWeight = FontWeight.Medium
                                        )
                                    )
                                    Text(
                                        text = stringResource(R.string.chatbot_menu_gallery_desc),
                                        style = ChatbotRefTypography.SecondaryMeta.copy(fontSize = 11.sp)
                                    )
                                }
                            },
                            onClick = {
                                isPlusMenuExpanded = false
                                onOpenGallery()
                            },
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .testTag("menu_item_chatbot_gallery")
                        )
                        HorizontalDivider(color = ChatbotRefPalette.SubtleBorder)
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.GraphicEq,
                                    contentDescription = null,
                                    tint = StatusGreen,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            text = {
                                Column {
                                    Text(
                                        text = stringResource(R.string.chatbot_menu_audio_label),
                                        style = ChatbotRefTypography.SelectorLabel.copy(
                                            fontWeight = FontWeight.Medium
                                        )
                                    )
                                    Text(
                                        text = stringResource(R.string.chatbot_menu_audio_desc),
                                        style = ChatbotRefTypography.SecondaryMeta.copy(fontSize = 11.sp)
                                    )
                                }
                            },
                            onClick = {
                                isPlusMenuExpanded = false
                                onStartAudioRecording()
                            },
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .testTag("menu_item_chatbot_audio")
                        )
                    }
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (!detectedLanguageName.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ChatbotRefPalette.PillSurface,
                            border = BorderStroke(1.dp, ChatbotRefPalette.SubtleBorder),
                            modifier = Modifier.testTag("chatbot_detected_language_chip")
                        ) {
                            Text(
                                text = "${stringResource(R.string.smart_input_lang_detected_prefix)} $detectedLanguageName",
                                style = ChatbotRefTypography.SecondaryMeta.copy(
                                    color = Color(0xFF5AC8FA),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = showReviewChip) {
                    SmartInputReviewChip(
                        enabled = !isSending,
                        isReviewing = isReviewing,
                        tag = "btn_chatbot_review",
                        onClick = onRequestReview
                    )
                }

                ComposerCircleIconButton(
                    icon = if (isDictating) Lucide.Square else Lucide.Mic,
                    contentDescription = if (isDictating) {
                        stringResource(R.string.chatbot_stop_dictate_desc)
                    } else {
                        stringResource(R.string.chatbot_dictate_desc)
                    },
                    tint = if (isDictating) Color.White else ChatbotRefPalette.TextPrimary,
                    containerColor = if (isDictating) {
                        ChatbotRefPalette.VibrantBlue
                    } else {
                        ChatbotRefPalette.CircleButtonSurface
                    },
                    enabled = !isSending && !audioClipRecording.isRecording,
                    tag = "btn_chatbot_mic",
                    onClick = onToggleDictation
                )

                if (isSending) {
                    ComposerCircleIconButton(
                        icon = Lucide.Square,
                        contentDescription = stringResource(R.string.chatbot_stop_gen_desc),
                        tint = Color.White,
                        containerColor = ChatbotRefPalette.VibrantBlue,
                        tag = "btn_chatbot_stop",
                        onClick = onStopGeneration
                    )
                } else {
                    ComposerCircleIconButton(
                        icon = Lucide.ArrowUp,
                        contentDescription = stringResource(R.string.chatbot_send_desc),
                        tint = if (canSend) Color.White else ChatbotRefPalette.IconDisabled,
                        containerColor = if (canSend) {
                            ChatbotRefPalette.VibrantBlue
                        } else {
                            ChatbotRefPalette.CircleButtonSurface
                        },
                        enabled = canSend,
                        tag = "btn_chatbot_send",
                        onClick = onSend
                    )
                }
            }
        }
    }
}

@Composable
private fun ComposerCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    containerColor: Color,
    tag: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .chatbotFocusRing(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

private val PORTUGUESE_DIACRITIC_REGEX = Regex("[ãõçáàâéêíóôú]")
private val PORTUGUESE_WORD_REGEX = Regex(
    """\b(você|para|significa|tradução|português|como|quando|porque|isso|essa|pode|dizer|falar|usar|exemplo|diferença|também|entre|muito|mais|não|olá|tudo|aqui|então|expressão|nativo)\b"""
)

internal fun inferChatbotSpeechLanguage(text: String, targetLanguageCode: String): String {
    if (targetLanguageCode.startsWith("pt", ignoreCase = true)) return targetLanguageCode
    val sample = text.lowercase()
    val hasPortugueseMarkers = PORTUGUESE_DIACRITIC_REGEX.containsMatchIn(sample) ||
        PORTUGUESE_WORD_REGEX.containsMatchIn(sample)
    return if (hasPortugueseMarkers) "pt-BR" else targetLanguageCode
}
