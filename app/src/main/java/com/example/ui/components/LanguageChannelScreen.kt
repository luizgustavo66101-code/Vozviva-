package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.ChannelPhraseEntry
import com.example.data.local.ChannelPostItem
import com.example.data.local.ChannelPostType
import com.example.data.local.ChannelUiState
import com.example.data.model.AvailableLanguages
import com.example.data.model.SupportedLanguage
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val QuickReactionEmojis = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")
private val ExtendedReactionEmojis = listOf(
    "👍", "❤️", "😂", "😮", "😢", "🙏",
    "🔥", "👏", "🎯", "🤯", "💡", "✨",
    "🥳", "🤩", "🙌", "💪", "🇧🇷", "⭐"
)

private sealed interface ChannelFeedRow {
    data class DateHeader(val key: String, val label: String) : ChannelFeedRow
    data class PostBubble(val post: ChannelPostItem) : ChannelFeedRow
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguageChannelScreen(
    state: ChannelUiState,
    onSelectChannelLanguage: (String) -> Unit,
    onRequestNewPost: () -> Unit,
    onSelectPost: (Long?) -> Unit,
    onToggleReaction: (Long, String) -> Unit,
    onOpenReactionSheet: (Long?) -> Unit,
    onToggleStar: (Long) -> Unit,
    onSavePostToDictionary: (ChannelPostItem) -> Unit,
    onSpeakPhrase: (phraseKey: String, text: String, languageCode: String) -> Unit,
    onToggleSpeakPost: (ChannelPostItem) -> Unit,
    onToggleSpeakSequence: (ChannelPostItem) -> Unit,
    onOpenFullscreenCard: (Long?) -> Unit,
    onPracticeWithAna: (ChannelPostItem) -> Unit,
    onOpenAnaChat: () -> Unit,
    onToggleFilterStarred: () -> Unit,
    onDismissError: () -> Unit,
    onDismissNotice: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showLanguagePickerSheet by remember { mutableStateOf(false) }
    var showExtendedEmojiPickerForPostId by remember { mutableStateOf<Long?>(null) }

    val channelLang = remember(state.activeChannelLanguage) {
        AvailableLanguages.find(state.activeChannelLanguage)
    }
    val channelTitle = remember(channelLang) {
        "${channelLang.displayName.uppercase(Locale.forLanguageTag("pt-BR"))} 24H POR DIA"
    }

    val displayedPosts = remember(state.posts, state.showOnlyStarred) {
        if (state.showOnlyStarred) state.posts.filter { it.isStarred } else state.posts
    }

    val feedRows = remember(displayedPosts) {
        buildGroupedFeedRows(displayedPosts)
    }

    val selectedPost = remember(state.selectedPostId, state.posts) {
        state.selectedPostId?.let { id -> state.posts.firstOrNull { it.id == id } }
    }
    val fullscreenCardPost = remember(state.fullscreenCardPostId, state.posts) {
        state.fullscreenCardPostId?.let { id -> state.posts.firstOrNull { it.id == id } }
    }
    val reactionSheetPost = remember(state.reactionSheetPostId, state.posts) {
        state.reactionSheetPostId?.let { id -> state.posts.firstOrNull { it.id == id } }
    }

    val openSafeExternalUrl: (String) -> Unit = { url ->
        val safeUrl = com.example.data.ExternalUrlValidator.parseSafeHttpsUrl(url)
        if (safeUrl == null) {
            Toast.makeText(
                context,
                "Link externo inválido ou inseguro.",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (_: Throwable) {
                Toast.makeText(
                    context,
                    "Não foi possível abrir o vídeo neste dispositivo.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    // Auto-scroll when a new post is added
    var lastPostCount by remember(state.activeChannelLanguage) { mutableIntStateOf(0) }
    LaunchedEffect(feedRows.size, state.activeChannelLanguage) {
        if (feedRows.isNotEmpty()) {
            if (lastPostCount == 0) {
                listState.scrollToItem(0)
            } else if (displayedPosts.size > lastPostCount) {
                listState.animateScrollToItem(feedRows.lastIndex)
            }
        }
        lastPostCount = displayedPosts.size
    }

    LaunchedEffect(state.noticeMessage) {
        val msg = state.noticeMessage
        if (!msg.isNullOrBlank()) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            onDismissNotice()
        }
    }

    val showScrollToBottomFab by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            feedRows.isNotEmpty() && lastVisible < feedRows.lastIndex - 1
        }
    }

    BackHandler(enabled = true) {
        when {
            fullscreenCardPost != null -> onOpenFullscreenCard(null)
            showExtendedEmojiPickerForPostId != null -> showExtendedEmojiPickerForPostId = null
            showLanguagePickerSheet -> showLanguagePickerSheet = false
            reactionSheetPost != null -> onOpenReactionSheet(null)
            selectedPost != null -> onSelectPost(null)
            else -> onNavigateBack()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0A1221),
                        ChannelPalette.CanvasBg,
                        Color(0xFF080E1A)
                    )
                )
            )
            .testTag("language_channel_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            // Top Bar (normal or contextual long-press selection bar)
            if (selectedPost != null) {
                ChannelSelectionTopBar(
                    post = selectedPost,
                    onClearSelection = { onSelectPost(null) },
                    onToggleStar = { onToggleStar(selectedPost.id) },
                    onSaveToDictionary = { onSavePostToDictionary(selectedPost) },
                    onSpeak = { onToggleSpeakPost(selectedPost) },
                    onCopy = {
                        copyTextToClipboard(context, selectedPost.buildCopyableText())
                        Toast.makeText(context, "Aviso copiado", Toast.LENGTH_SHORT).show()
                        onSelectPost(null)
                    }
                )
            } else {
                ChannelDefaultTopBar(
                    title = channelTitle,
                    subtitle = if (state.showOnlyStarred) {
                        stringResource(R.string.channel_subtitle_starred_tap)
                    } else {
                        stringResource(R.string.channel_subtitle_notices_tap)
                    },
                    flagEmoji = channelLang.flagEmoji,
                    showOnlyStarred = state.showOnlyStarred,
                    showOverflowMenu = showOverflowMenu,
                    isGenerating = state.isGenerating,
                    onBack = onNavigateBack,
                    onOpenLanguageSwitcher = { showLanguagePickerSheet = true },
                    onToggleFilterStarred = onToggleFilterStarred,
                    onToggleOverflowMenu = { showOverflowMenu = it },
                    onRequestNewPost = {
                        showOverflowMenu = false
                        onRequestNewPost()
                    }
                )
            }

            // Floating quick emoji reaction bar when a post is long-pressed
            AnimatedVisibility(
                visible = selectedPost != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                selectedPost?.let { post ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = ChannelPalette.ChromeBg,
                            shadowElevation = 8.dp,
                            border = BorderStroke(1.dp, ChannelPalette.BorderSubtle),
                            modifier = Modifier.testTag("channel_quick_reaction_bar")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                QuickReactionEmojis.forEach { emoji ->
                                    val isChosen = post.userReactionEmoji == emoji
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isChosen) ChannelPalette.AccentBlue.copy(alpha = 0.25f)
                                                else Color.Transparent
                                            )
                                            .clickable { onToggleReaction(post.id, emoji) }
                                            .testTag("channel_react_emoji_$emoji"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(text = emoji, fontSize = 21.sp)
                                    }
                                }
                                IconButton(
                                    onClick = { showExtendedEmojiPickerForPostId = post.id },
                                    modifier = Modifier
                                        .size(38.dp)
                                        .testTag("channel_react_more_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Mais reações",
                                        tint = ChannelPalette.TextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Main Feed Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (feedRows.isEmpty() && !state.isGenerating && !state.isDailySyncRunning) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AnaCircularAvatar(size = 64.dp)
                        Text(
                            text = if (state.showOnlyStarred) {
                                stringResource(R.string.channel_empty_starred)
                            } else {
                                stringResource(R.string.channel_empty_default)
                            },
                            color = ChannelPalette.TextSecondary,
                            fontSize = 14.sp
                        )
                        if (state.showOnlyStarred) {
                            TextButton(onClick = onToggleFilterStarred) {
                                Text(
                                    text = stringResource(R.string.channel_show_all_action),
                                    color = ChannelPalette.AccentSky
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("channel_feed_list"),
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = 10.dp,
                            bottom = 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = feedRows,
                            key = { row ->
                                when (row) {
                                    is ChannelFeedRow.DateHeader -> "date_${row.key}"
                                    is ChannelFeedRow.PostBubble -> "post_${row.post.id}"
                                }
                            }
                        ) { row ->
                            when (row) {
                                is ChannelFeedRow.DateHeader -> {
                                    ChannelDatePill(label = row.label)
                                }
                                is ChannelFeedRow.PostBubble -> {
                                    val post = row.post
                                    ChannelPostBubbleCard(
                                        post = post,
                                        isSelected = state.selectedPostId == post.id,
                                        isSpeakingPost = state.speakingPostId == post.id,
                                        isLoadingAudio = state.loadingAudioPostId == post.id,
                                        activePhraseKey = state.activePhraseKey,
                                        isSequencePlaying = state.activeSequencePostId == post.id,
                                        activeSequenceIndex = if (state.activeSequencePostId == post.id) state.activeSequenceIndex else -1,
                                        onLongPress = { onSelectPost(post.id) },
                                        onTap = {
                                            if (state.selectedPostId != null) {
                                                onSelectPost(null)
                                            }
                                        },
                                        onTapReactionPill = { onOpenReactionSheet(post.id) },
                                        onSpeakPhrase = { key, text ->
                                            onSpeakPhrase(key, text, post.channelLanguage)
                                        },
                                        onToggleSpeakPost = { onToggleSpeakPost(post) },
                                        onToggleSpeakSequence = { onToggleSpeakSequence(post) },
                                        onSavePost = {
                                            if (!post.isStarred) onToggleStar(post.id)
                                            onSavePostToDictionary(post)
                                        },
                                        onPracticeWithAna = { onPracticeWithAna(post) },
                                        onOpenFullscreenCard = { onOpenFullscreenCard(post.id) },
                                        onOpenVideo = openSafeExternalUrl
                                    )
                                }
                            }
                        }

                        if (state.isGenerating || state.isDailySyncRunning) {
                            item(key = "channel_generating_indicator") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = ChannelPalette.BubbleBg,
                                        border = BorderStroke(1.dp, ChannelPalette.BorderSubtle)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = ChannelPalette.AccentSky
                                            )
                                            Text(
                                                text = stringResource(R.string.channel_generating_pill),
                                                color = ChannelPalette.TextSecondary,
                                                fontSize = 13.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Inline audio fallback pill (exact visual from Video 1 & 2)
                androidx.compose.animation.AnimatedVisibility(
                    visible = !state.audioFallbackNotice.isNullOrBlank(),
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xEE182338),
                        border = BorderStroke(1.dp, ChannelPalette.BorderSubtle),
                        shadowElevation = 6.dp,
                        modifier = Modifier.testTag("channel_audio_fallback_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(ChannelPalette.AccentBlue),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = state.audioFallbackNotice.orEmpty(),
                                color = ChannelPalette.TextPrimary,
                                fontSize = 12.5.sp,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }

                // Scroll-to-bottom FAB
                androidx.compose.animation.AnimatedVisibility(
                    visible = showScrollToBottomFab,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 12.dp, bottom = 12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ChannelPalette.ChromeBg,
                        shadowElevation = 6.dp,
                        border = BorderStroke(0.8.dp, ChannelPalette.BorderSubtle),
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable {
                                scope.launch {
                                    if (feedRows.isNotEmpty()) {
                                        listState.animateScrollToItem(feedRows.lastIndex)
                                    }
                                }
                            }
                            .testTag("channel_scroll_bottom_fab")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Ir para o final",
                                tint = ChannelPalette.TextSecondary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }

            // Inline error banner
            if (!state.errorMessage.isNullOrBlank()) {
                Surface(
                    color = Color(0xFF331620),
                    border = BorderStroke(0.8.dp, Color(0xFF7F1D1D)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("channel_error_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = state.errorMessage,
                            color = Color(0xFFFCA5A5),
                            fontSize = 12.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                onDismissError()
                                onRequestNewPost()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Tentar", color = ChannelPalette.AccentSky, fontSize = 12.5.sp)
                        }
                        IconButton(
                            onClick = onDismissError,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Fechar erro",
                                tint = Color(0xFFFCA5A5),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Fixed read-only footer matching the 3 videos
            Surface(
                color = ChannelPalette.ChromeBg,
                border = BorderStroke(0.8.dp, ChannelPalette.BorderSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("channel_readonly_footer")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.channel_readonly_footer_notice),
                        color = ChannelPalette.TextMuted,
                        fontSize = 11.5.sp
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Transparent,
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onOpenAnaChat)
                            .testTag("channel_chat_with_ana_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = ChannelPalette.AccentSky,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.channel_chat_with_ana_cta),
                                color = ChannelPalette.AccentSky,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Fullscreen Natural vs Literal lightbox overlay (Video 1 0:27 & Video 2 0:00)
        fullscreenCardPost?.let { post ->
            NaturalVsLiteralFullscreenOverlay(
                post = post,
                activePhraseKey = state.activePhraseKey,
                isSequencePlaying = state.activeSequencePostId == post.id,
                activeSequenceIndex = if (state.activeSequencePostId == post.id) state.activeSequenceIndex else -1,
                onSpeakPhrase = { key, text -> onSpeakPhrase(key, text, post.channelLanguage) },
                onToggleSequence = { onToggleSpeakSequence(post) },
                onClose = { onOpenFullscreenCard(null) }
            )
        }
    }

    // Reaction summary bottom sheet
    if (reactionSheetPost != null) {
        ModalBottomSheet(
            onDismissRequest = { onOpenReactionSheet(null) },
            containerColor = ChannelPalette.ChromeBg,
            contentColor = ChannelPalette.TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .padding(bottom = 24.dp)
                    .testTag("channel_reaction_summary_sheet"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Sua reação",
                    color = ChannelPalette.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                val currentEmoji = reactionSheetPost.userReactionEmoji
                if (!currentEmoji.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onToggleReaction(reactionSheetPost.id, currentEmoji)
                                onOpenReactionSheet(null)
                            }
                            .padding(vertical = 8.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Você",
                                color = ChannelPalette.TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Toque para remover",
                                color = ChannelPalette.TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Text(text = currentEmoji, fontSize = 24.sp)
                    }
                }
                HorizontalDivider(color = ChannelPalette.BorderSubtle)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    QuickReactionEmojis.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(
                                    if (currentEmoji == emoji) ChannelPalette.AccentBlue.copy(alpha = 0.25f)
                                    else Color.Transparent
                                )
                                .clickable {
                                    onToggleReaction(reactionSheetPost.id, emoji)
                                    onOpenReactionSheet(null)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = emoji, fontSize = 24.sp)
                        }
                    }
                }
            }
        }
    }

    // Extended emoji picker sheet
    val emojiTargetId = showExtendedEmojiPickerForPostId
    if (emojiTargetId != null) {
        ModalBottomSheet(
            onDismissRequest = { showExtendedEmojiPickerForPostId = null },
            containerColor = ChannelPalette.ChromeBg,
            contentColor = ChannelPalette.TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Reagir ao aviso",
                    color = ChannelPalette.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                ExtendedReactionEmojis.chunked(6).forEach { rowEmojis ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        rowEmojis.forEach { emoji ->
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        onToggleReaction(emojiTargetId, emoji)
                                        showExtendedEmojiPickerForPostId = null
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = emoji, fontSize = 26.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    // In-channel quick language switcher sheet
    if (showLanguagePickerSheet) {
        ChannelLanguageSwitcherSheet(
            activeLanguageCode = state.activeChannelLanguage,
            onSelectLanguage = { code ->
                showLanguagePickerSheet = false
                onSelectChannelLanguage(code)
            },
            onDismiss = { showLanguagePickerSheet = false }
        )
    }
}

@Composable
private fun ChannelDefaultTopBar(
    title: String,
    subtitle: String,
    flagEmoji: String,
    showOnlyStarred: Boolean,
    showOverflowMenu: Boolean,
    isGenerating: Boolean,
    onBack: () -> Unit,
    onOpenLanguageSwitcher: () -> Unit,
    onToggleFilterStarred: () -> Unit,
    onToggleOverflowMenu: (Boolean) -> Unit,
    onRequestNewPost: () -> Unit
) {
    Surface(
        color = ChannelPalette.ChromeBg,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("channel_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Voltar",
                        tint = ChannelPalette.TextPrimary
                    )
                }

                // Tappable channel identity area (opens language switcher as hinted in subtitle!)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenLanguageSwitcher)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnaCircularAvatar(size = 38.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            color = ChannelPalette.TextPrimary,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("channel_header_title")
                        )
                        Text(
                            text = subtitle,
                            color = ChannelPalette.TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Active language flag button (quick switcher)
                IconButton(
                    onClick = onOpenLanguageSwitcher,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("channel_switch_language_button")
                ) {
                    Text(text = flagEmoji, fontSize = 20.sp)
                }

                // Favorites quick toggle
                IconButton(
                    onClick = onToggleFilterStarred,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("channel_filter_starred_button")
                ) {
                    Icon(
                        imageVector = if (showOnlyStarred) Icons.Default.Star else Icons.Outlined.StarOutline,
                        contentDescription = "Filtrar favoritadas",
                        tint = if (showOnlyStarred) ChannelPalette.TipAmber else ChannelPalette.TextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Box {
                    IconButton(
                        onClick = { onToggleOverflowMenu(true) },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("channel_more_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Mais opções do canal",
                            tint = ChannelPalette.TextPrimary
                        )
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { onToggleOverflowMenu(false) },
                        containerColor = ChannelPalette.BubbleBg
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.channel_menu_generate_now),
                                    color = ChannelPalette.TextPrimary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = ChannelPalette.AccentSky
                                )
                            },
                            enabled = !isGenerating,
                            onClick = onRequestNewPost
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.channel_menu_change_language),
                                    color = ChannelPalette.TextPrimary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Language,
                                    contentDescription = null,
                                    tint = ChannelPalette.TextSecondary
                                )
                            },
                            onClick = {
                                onToggleOverflowMenu(false)
                                onOpenLanguageSwitcher()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.channel_menu_only_starred),
                                    color = ChannelPalette.TextPrimary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (showOnlyStarred) Icons.Default.Star else Icons.Outlined.StarOutline,
                                    contentDescription = null,
                                    tint = if (showOnlyStarred) ChannelPalette.TipAmber else ChannelPalette.TextSecondary
                                )
                            },
                            onClick = {
                                onToggleOverflowMenu(false)
                                onToggleFilterStarred()
                            }
                        )
                    }
                }
            }
            HorizontalDivider(color = ChannelPalette.BorderSubtle, thickness = 0.8.dp)
        }
    }
}

@Composable
private fun ChannelSelectionTopBar(
    post: ChannelPostItem,
    onClearSelection: () -> Unit,
    onToggleStar: () -> Unit,
    onSaveToDictionary: () -> Unit,
    onSpeak: () -> Unit,
    onCopy: () -> Unit
) {
    Surface(
        color = ChannelPalette.BubbleSelectedBg,
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("channel_selection_top_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClearSelection,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Cancelar seleção",
                    tint = Color.White
                )
            }
            Text(
                text = "1",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onToggleStar,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("channel_action_star")
            ) {
                Icon(
                    imageVector = if (post.isStarred) Icons.Default.Star else Icons.Outlined.StarOutline,
                    contentDescription = "Favoritar aviso",
                    tint = if (post.isStarred) ChannelPalette.TipAmber else Color.White
                )
            }
            IconButton(
                onClick = onSaveToDictionary,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("channel_action_save_dict")
            ) {
                Icon(
                    imageVector = Icons.Outlined.BookmarkBorder,
                    contentDescription = "Salvar no Dicionário",
                    tint = Color.White
                )
            }
            IconButton(
                onClick = onSpeak,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("channel_action_speak")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Ouvir aviso",
                    tint = Color.White
                )
            }
            IconButton(
                onClick = onCopy,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("channel_action_copy")
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "Copiar aviso",
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
private fun ChannelDatePill(label: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color(0xFF152238),
            border = BorderStroke(0.7.dp, ChannelPalette.BorderSubtle)
        ) {
            Text(
                text = label,
                color = ChannelPalette.TextSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChannelPostBubbleCard(
    post: ChannelPostItem,
    isSelected: Boolean,
    isSpeakingPost: Boolean,
    isLoadingAudio: Boolean,
    activePhraseKey: String?,
    isSequencePlaying: Boolean,
    activeSequenceIndex: Int,
    onLongPress: () -> Unit,
    onTap: () -> Unit,
    onTapReactionPill: () -> Unit,
    onSpeakPhrase: (phraseKey: String, text: String) -> Unit,
    onToggleSpeakPost: () -> Unit,
    onToggleSpeakSequence: () -> Unit,
    onSavePost: () -> Unit,
    onPracticeWithAna: () -> Unit,
    onOpenFullscreenCard: () -> Unit,
    onOpenVideo: (String) -> Unit
) {
    val flag = remember(post.channelLanguage) {
        AvailableLanguages.find(post.channelLanguage).flagEmoji
    }
    val timeLabel = remember(post.createdAt) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(post.createdAt))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (isSelected) ChannelPalette.AccentBlue.copy(alpha = 0.14f) else Color.Transparent)
            .combinedClickable(
                onClick = onTap,
                onLongClick = onLongPress
            )
            .padding(vertical = 2.dp)
            .testTag("channel_post_bubble_${post.id}")
    ) {
        // Author header above bubble matching the videos: [Avatar] ~ Professora Ana • A1–A2
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnaCircularAvatar(size = 24.dp)
            Text(
                text = "~ Professora Ana",
                color = ChannelPalette.AccentSky,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (post.payload.levelLabel.isNotBlank()) {
                Text(
                    text = "• ${post.payload.levelLabel}",
                    color = ChannelPalette.TextMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            if (post.isStarred) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = "Favoritado",
                    tint = ChannelPalette.TipAmber,
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(
                topStart = 6.dp,
                topEnd = 18.dp,
                bottomStart = 18.dp,
                bottomEnd = 18.dp
            ),
            color = if (isSelected) ChannelPalette.BubbleSelectedBg else ChannelPalette.BubbleBg,
            border = BorderStroke(
                width = if (isSelected) 1.2.dp else 0.9.dp,
                color = if (isSelected) ChannelPalette.AccentSky else ChannelPalette.BorderSubtle
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1) Embedded visual card (when applicable)
                when (post.postType) {
                    ChannelPostType.DIALOGUE_SCENE -> {
                        DialogueSceneCard(
                            post = post,
                            timeLabel = timeLabel,
                            activePhraseKey = activePhraseKey,
                            isSequencePlaying = isSequencePlaying,
                            activeSequenceIndex = activeSequenceIndex,
                            onSpeakPhrase = onSpeakPhrase,
                            onToggleSequence = onToggleSpeakSequence,
                            onLongPress = onLongPress
                        )
                    }
                    ChannelPostType.NATURAL_VS_LITERAL -> {
                        NaturalVsLiteralCard(
                            post = post,
                            timeLabel = timeLabel,
                            activePhraseKey = activePhraseKey,
                            isSequencePlaying = isSequencePlaying,
                            activeSequenceIndex = activeSequenceIndex,
                            onSpeakPhrase = onSpeakPhrase,
                            onToggleSequence = onToggleSpeakSequence,
                            onOpenFullscreen = onOpenFullscreenCard
                        )
                    }
                    ChannelPostType.EXPRESSION_LIST -> {
                        ExpressionListDarkCard(
                            post = post,
                            activePhraseKey = activePhraseKey,
                            onSpeakPhrase = onSpeakPhrase
                        )
                    }
                    ChannelPostType.VIDEO_PRONUNCIATION -> {
                        post.payload.videoInfo?.let { info ->
                            VideoPronunciationCard(
                                post = post,
                                videoInfo = info,
                                timeLabel = timeLabel,
                                onOpenVideo = onOpenVideo
                            )
                        }
                    }
                    ChannelPostType.QUICK_TIP -> {
                        // Direct text study card below
                    }
                }

                // 2) Structured Study Section below the visual card (tappable phrases!)
                StudyDetailsBlock(
                    post = post,
                    flagEmoji = flag,
                    activePhraseKey = activePhraseKey,
                    onSpeakPhrase = onSpeakPhrase
                )

                // 3) Reaction pill (if reacted) + Bottom Action Bar (Ouvir • Salvar • Praticar)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!post.userReactionEmoji.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = ChannelPalette.InnerCardBg,
                            border = BorderStroke(0.8.dp, ChannelPalette.BorderSubtle),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onTapReactionPill)
                                .testTag("channel_reaction_pill_${post.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(text = post.userReactionEmoji, fontSize = 14.sp)
                                Text(
                                    text = "1",
                                    color = ChannelPalette.TextSecondary,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = ChannelPalette.BorderSubtle.copy(alpha = 0.7f), thickness = 0.7.dp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BubbleFooterActionButton(
                                icon = if (isSpeakingPost) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                label = if (isSpeakingPost) "Parar" else if (isLoadingAudio) "Áudio…" else "Ouvir",
                                tint = if (isSpeakingPost) ChannelPalette.AccentSky else ChannelPalette.TextSecondary,
                                onClick = onToggleSpeakPost,
                                modifier = Modifier.testTag("channel_post_speak_${post.id}")
                            )
                            BubbleFooterActionButton(
                                icon = if (post.isStarred) Icons.Default.Bookmark else Icons.Outlined.BookmarkBorder,
                                label = if (post.isStarred) "Salvo" else "Salvar",
                                tint = if (post.isStarred) ChannelPalette.TipAmber else ChannelPalette.TextSecondary,
                                onClick = onSavePost,
                                modifier = Modifier.testTag("channel_post_save_${post.id}")
                            )
                            BubbleFooterActionButton(
                                icon = Icons.Outlined.AutoAwesome,
                                label = "Praticar",
                                tint = ChannelPalette.AccentSky,
                                onClick = onPracticeWithAna,
                                modifier = Modifier.testTag("channel_post_practice_${post.id}")
                            )
                        }

                        Text(
                            text = timeLabel,
                            color = ChannelPalette.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudyDetailsBlock(
    post: ChannelPostItem,
    flagEmoji: String,
    activePhraseKey: String?,
    onSpeakPhrase: (phraseKey: String, text: String) -> Unit
) {
    val sectionTitle = post.payload.sectionTitle.ifBlank { post.title.uppercase(Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        if (sectionTitle.isNotBlank()) {
            Text(
                text = sectionTitle,
                color = ChannelPalette.TextPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.5.sp
            )
        }

        // For EXPRESSION_LIST, show full list + "Pronúncia (Português)" like Video 3 (0:14)
        if (post.postType == ChannelPostType.EXPRESSION_LIST && post.payload.entries.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                post.payload.entries.forEachIndexed { idx, entry ->
                    val key = "post_${post.id}_listdetail_$idx"
                    val isActive = activePhraseKey == key
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isActive) ChannelPalette.AccentBlue.copy(alpha = 0.2f) else Color.Transparent)
                            .clickable { onSpeakPhrase(key, entry.targetPhrase) }
                            .padding(vertical = 2.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${entry.targetPhrase}: ",
                            color = ChannelPalette.TextPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = entry.portugueseMeaning,
                            color = ChannelPalette.TextSecondary,
                            fontSize = 13.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            val withPhonetics = post.payload.entries.filter { it.phoneticGuide.isNotBlank() }
            if (withPhonetics.isNotEmpty()) {
                Column(
                    modifier = Modifier.padding(top = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Pronúncia (Português)",
                        color = ChannelPalette.AccentSky,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    withPhonetics.forEachIndexed { idx, entry ->
                        val key = "post_${post.id}_phon_$idx"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onSpeakPhrase(key, entry.targetPhrase) }
                                .padding(vertical = 2.dp, horizontal = 2.dp)
                        ) {
                            Text(
                                text = "${entry.targetPhrase}: ",
                                color = ChannelPalette.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "(${entry.phoneticGuide})",
                                color = ChannelPalette.TextSecondary,
                                fontSize = 13.sp,
                                fontStyle = FontStyle.Italic
                            )
                        }
                    }
                }
            }
        }

        // Main focus phrase block (tappable to speak immediately!)
        post.payload.focusPhrase?.let { focus ->
            TappablePhraseStudyCard(
                entry = focus,
                flagEmoji = flagEmoji,
                isPrimary = true,
                isActive = activePhraseKey == "post_${post.id}_focus",
                onClick = { onSpeakPhrase("post_${post.id}_focus", focus.targetPhrase) },
                modifier = Modifier.testTag("channel_focus_phrase_${post.id}")
            )
        }

        // Secondary contextual example phrase (tappable to speak immediately!)
        post.payload.examplePhrase?.let { example ->
            TappablePhraseStudyCard(
                entry = example,
                flagEmoji = flagEmoji,
                isPrimary = false,
                isActive = activePhraseKey == "post_${post.id}_example",
                onClick = { onSpeakPhrase("post_${post.id}_example", example.targetPhrase) },
                modifier = Modifier.testTag("channel_example_phrase_${post.id}")
            )
        }

        // Pronunciation / cultural tip with lightbulb icon (Video 1 & 2)
        if (post.payload.pronunciationTip.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lightbulb,
                    contentDescription = null,
                    tint = ChannelPalette.TipAmber,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(16.dp)
                )
                Text(
                    text = post.payload.pronunciationTip,
                    color = ChannelPalette.TextSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 17.5.sp
                )
            }
        }
    }
}

@Composable
private fun TappablePhraseStudyCard(
    entry: ChannelPhraseEntry,
    flagEmoji: String,
    isPrimary: Boolean,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    isActive -> ChannelPalette.AccentBlue.copy(alpha = 0.22f)
                    isPrimary -> Color(0xFF0E1A2E)
                    else -> Color.Transparent
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "$flagEmoji ${entry.targetPhrase}",
                color = ChannelPalette.TextPrimary,
                fontSize = if (isPrimary) 15.sp else 13.5.sp,
                fontWeight = if (isPrimary) FontWeight.Bold else FontWeight.SemiBold,
                lineHeight = 20.sp,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = "Ouvir frase",
                tint = if (isActive) Color.White else ChannelPalette.AccentSky.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp)
            )
        }
        if (entry.phoneticGuide.isNotBlank()) {
            Text(
                text = "(${entry.phoneticGuide})",
                color = ChannelPalette.AccentSky.copy(alpha = 0.85f),
                fontSize = 12.5.sp,
                fontStyle = FontStyle.Italic
            )
        }
        if (entry.portugueseMeaning.isNotBlank()) {
            Text(
                text = "🇧🇷 ${entry.portugueseMeaning}",
                color = if (isPrimary) Color(0xFFE2E8F0) else ChannelPalette.TextSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun BubbleFooterActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            color = tint,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChannelLanguageSwitcherSheet(
    activeLanguageCode: String,
    onSelectLanguage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val activeBase = remember(activeLanguageCode) {
        AvailableLanguages.find(activeLanguageCode).baseCode
    }
    val channelLanguages = remember(searchQuery) {
        val all = AvailableLanguages.list
            .filterNot { it.baseCode.equals("pt", ignoreCase = true) }
            .distinctBy { it.baseCode }
        val q = searchQuery.trim()
        if (q.isBlank()) all
        else all.filter {
            it.displayName.contains(q, ignoreCase = true) ||
                it.nativeName.contains(q, ignoreCase = true) ||
                it.code.contains(q, ignoreCase = true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ChannelPalette.ChromeBg,
        contentColor = ChannelPalette.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
                .testTag("channel_language_switcher_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.channel_switch_language_title),
                color = ChannelPalette.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.channel_switch_language_desc),
                color = ChannelPalette.TextSecondary,
                fontSize = 12.5.sp
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                placeholder = {
                    Text(
                        text = "Buscar idioma (ex.: Inglês, Espanhol, Japonês…)",
                        color = ChannelPalette.TextMuted,
                        fontSize = 13.sp
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = ChannelPalette.TextSecondary
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = ChannelPalette.TextPrimary,
                    unfocusedTextColor = ChannelPalette.TextPrimary,
                    focusedBorderColor = ChannelPalette.AccentSky,
                    unfocusedBorderColor = ChannelPalette.BorderSubtle,
                    focusedContainerColor = ChannelPalette.BubbleBg,
                    unfocusedContainerColor = ChannelPalette.BubbleBg
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("channel_language_search_input")
            )

            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(channelLanguages, key = { it.code }) { lang ->
                    val isCurrent = lang.baseCode.equals(activeBase, ignoreCase = true)
                    ChannelLanguageRow(
                        language = lang,
                        isSelected = isCurrent,
                        onClick = { onSelectLanguage(lang.code) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChannelLanguageRow(
    language: SupportedLanguage,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) ChannelPalette.AccentBlue.copy(alpha = 0.22f) else ChannelPalette.BubbleBg,
        border = BorderStroke(
            width = if (isSelected) 1.dp else 0.6.dp,
            color = if (isSelected) ChannelPalette.AccentSky else ChannelPalette.BorderSubtle
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("channel_lang_option_${language.baseCode}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = language.flagEmoji, fontSize = 22.sp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${language.displayName.uppercase(Locale.forLanguageTag("pt-BR"))} 24H POR DIA",
                    color = ChannelPalette.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = language.nativeName,
                    color = ChannelPalette.TextSecondary,
                    fontSize = 12.sp
                )
            }
            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selecionado",
                    tint = ChannelPalette.AccentSky
                )
            }
        }
    }
}

private fun buildGroupedFeedRows(posts: List<ChannelPostItem>): List<ChannelFeedRow> {
    val rows = mutableListOf<ChannelFeedRow>()
    var lastBucketKey: String? = null
    val keyFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    posts.forEach { post ->
        val dayKey = keyFormatter.format(Date(post.createdAt))
        val period = formatPeriodOfDay(post.createdAt)
        val bucketKey = "${dayKey}_$period"
        if (bucketKey != lastBucketKey) {
            rows.add(
                ChannelFeedRow.DateHeader(
                    key = bucketKey,
                    label = "${formatPtBrDayLabel(post.createdAt)} • $period"
                )
            )
            lastBucketKey = bucketKey
        }
        rows.add(ChannelFeedRow.PostBubble(post))
    }
    return rows
}

private fun formatPeriodOfDay(timestampMs: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = timestampMs }
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..11 -> "Manhã"
        in 12..17 -> "Tarde"
        else -> "Noite"
    }
}

private fun formatPtBrDayLabel(timestampMs: Long): String {
    val targetCal = Calendar.getInstance().apply { timeInMillis = timestampMs }
    val nowCal = Calendar.getInstance()
    val sameYear = targetCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR)
    val dayDiff = nowCal.get(Calendar.DAY_OF_YEAR) - targetCal.get(Calendar.DAY_OF_YEAR)
    if (sameYear && dayDiff == 0) return "Hoje"
    if (sameYear && dayDiff == 1) return "Ontem"
    if (sameYear && dayDiff in 2..6) {
        val weekday = SimpleDateFormat("EEEE", Locale.forLanguageTag("pt-BR")).format(Date(timestampMs))
        return weekday.replaceFirstChar { it.uppercase(Locale.forLanguageTag("pt-BR")) }
    }
    return SimpleDateFormat("dd 'de' MMM", Locale.forLanguageTag("pt-BR")).format(Date(timestampMs))
}

private fun copyTextToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("VozViva Aprender", text))
}
