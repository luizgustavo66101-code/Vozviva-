package com.example.ui.learn

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.learn.LearnEditionSlot
import com.example.data.learn.LearnFeedItem
import com.example.data.learn.LearnLevel
import com.example.data.model.AvailableLanguages
import com.example.ui.components.AnaCircularAvatar
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal val LEARN_NATIVE_LANGUAGES = listOf("pt-BR", "en-US", "es-ES", "fr-FR", "de-DE", "it-IT")
internal val LEARN_TARGET_LANGUAGES = listOf("en-US", "es-ES", "de-DE", "fr-FR", "it-IT", "pt-BR", "ja-JP", "ko-KR")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LearnBottomSheet(
    state: LearnUiState,
    onNavigateBack: () -> Unit,
    onRefreshEdition: () -> Unit,
    onSelectLanguageAndLevel: (nativeLang: String, targetLang: String, level: LearnLevel) -> Unit,
    onToggleSearch: () -> Unit,
    onUpdateSearchQuery: (String) -> Unit,
    onToggleSavedFilter: () -> Unit,
    onClearConversation: (keepSaved: Boolean) -> Unit,
    onSpeakItem: (LearnFeedItem) -> Unit,
    onSpeakPhrase: (phraseKey: String, text: String, languageCode: String) -> Unit,
    onToggleSequence: (LearnFeedItem) -> Unit,
    onToggleSave: (Long) -> Unit,
    onAnswerQuiz: (itemId: Long, selectedIndex: Int) -> Unit,
    onRecoverMedia: (LearnFeedItem) -> Unit,
    onOpenLightbox: (LearnLightboxTarget?) -> Unit,
    onPracticeWithAna: (LearnFeedItem) -> Unit,
    onOpenAnaChat: () -> Unit,
    onDismissError: () -> Unit,
    onDismissNotice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = remember(state.themeConfig) { LearnThemeCatalog.resolve(state.themeConfig) }
    val targetLangInfo = remember(state.targetLanguage) { AvailableLanguages.find(state.targetLanguage) }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    var showChannelInfo by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showLanguageLevelSheet by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var keepSavedOnClear by remember { mutableStateOf(true) }

    // Filter feed items cleanly by saved toggle and inline search query
    val visibleItems = remember(state.feedItems, state.showOnlySaved, state.searchQuery) {
        val base = if (state.showOnlySaved) state.feedItems.filter { it.isSaved } else state.feedItems
        val q = state.searchQuery.trim()
        if (q.isBlank()) {
            base
        } else {
            base.filter { item -> matchesLearnSearch(item, q) }
        }
    }

    // Auto-scroll only on initial pair/filter load or when new items arrive, preserving scroll position across Dados do canal
    val feedContextKey = "${state.nativeLanguage}->${state.targetLanguage}|${state.showOnlySaved}"
    var lastHandledContextKey by remember { mutableStateOf<String?>(null) }
    var previousCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(visibleItems.size, feedContextKey, showChannelInfo) {
        if (!showChannelInfo && visibleItems.isNotEmpty()) {
            val contextChanged = lastHandledContextKey != feedContextKey
            val itemsGrew = previousCount in 1 until visibleItems.size
            if (contextChanged || itemsGrew) {
                listState.scrollToItem(visibleItems.lastIndex)
            }
            lastHandledContextKey = feedContextKey
            previousCount = visibleItems.size
        } else if (visibleItems.isEmpty() && lastHandledContextKey != feedContextKey) {
            lastHandledContextKey = feedContextKey
            previousCount = 0
        }
    }

    val showScrollToBottomFab by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 2 && lastVisible < total - 2
        }
    }

    BackHandler {
        when {
            state.lightboxTarget != null -> onOpenLightbox(null)
            showChannelInfo -> showChannelInfo = false
            state.isSearchActive -> onToggleSearch()
            else -> onNavigateBack()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("learn_bottom_sheet")
    ) {
        // Wallpaper Layer
        LearnChannelWallpaperBackground(
            config = state.themeConfig,
            theme = theme
        )

        if (showChannelInfo) {
            LearnChannelInfoScreen(
                state = state,
                theme = theme,
                onNavigateBack = { showChannelInfo = false },
                onRefreshEdition = {
                    showChannelInfo = false
                    onRefreshEdition()
                },
                onOpenSavedPosts = {
                    if (!state.showOnlySaved) {
                        onToggleSavedFilter()
                    }
                    showChannelInfo = false
                },
                onSwapLanguages = {
                    onSelectLanguageAndLevel(state.targetLanguage, state.nativeLanguage, state.cefrLevel)
                },
                onSelectNativeLanguage = { newNative ->
                    val nextTarget = if (newNative == state.targetLanguage) {
                        state.nativeLanguage
                    } else {
                        state.targetLanguage
                    }
                    onSelectLanguageAndLevel(newNative, nextTarget, state.cefrLevel)
                },
                onSelectTargetLanguage = { newTarget ->
                    val nextNative = if (newTarget == state.nativeLanguage) {
                        state.targetLanguage
                    } else {
                        state.nativeLanguage
                    }
                    onSelectLanguageAndLevel(nextNative, newTarget, state.cefrLevel)
                },
                onSelectLevel = { newLevel ->
                    onSelectLanguageAndLevel(state.nativeLanguage, state.targetLanguage, newLevel)
                },
                onOpenAnaChat = {
                    showChannelInfo = false
                    onOpenAnaChat()
                }
            )
        } else {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(theme.chromeBg)
                ) {
                    // Main Channel Top Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .heightIn(min = 60.dp)
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("learn_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Voltar",
                                tint = theme.textPrimary
                            )
                        }

                        // Tappable Channel Avatar (opens Dados do canal)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { showChannelInfo = true }
                                .testTag("learn_header_avatar"),
                            contentAlignment = Alignment.Center
                        ) {
                            AnaCircularAvatar(size = 38.dp, contentDescription = "Abrir dados do canal")
                        }

                        // Tappable Channel Title & Subtitle (opens Dados do canal)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showChannelInfo = true }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("learn_header_title_area"),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${targetLangInfo.displayName.uppercase(Locale.getDefault())} • ANA",
                                    color = theme.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Icon(
                                    imageVector = Icons.Default.Verified,
                                    contentDescription = "Canal oficial da Ana",
                                    tint = theme.accentColor,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                text = if (state.showOnlySaved) {
                                    "Salvas (${state.savedCount}) • ${state.cefrLevel.cefrBadge}"
                                } else {
                                    "Nível ${state.cefrLevel.cefrBadge} • toque para dados do canal"
                                },
                                color = theme.textSecondary,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Overflow Menu (⋮)
                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("learn_overflow_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "Mais opções do canal",
                                    tint = theme.textPrimary
                                )
                            }

                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Pesquisar na conversa") },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onToggleSearch()
                                    },
                                    modifier = Modifier.testTag("learn_menu_search")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (state.showOnlySaved) "Mostrar todas as mensagens"
                                            else "Mensagens salvas (${state.savedCount})"
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            if (state.showOnlySaved) Icons.Default.Bookmark else Icons.Outlined.BookmarkBorder,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        onToggleSavedFilter()
                                    },
                                    modifier = Modifier.testTag("learn_menu_saved")
                                )
                                DropdownMenuItem(
                                    text = { Text("Idioma e nível CEFR") },
                                    leadingIcon = { Icon(Icons.Default.Translate, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        showLanguageLevelSheet = true
                                    },
                                    modifier = Modifier.testTag("learn_menu_language")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "Atualizar agora (${state.dailyGenerationsUsed}/${state.dailyGenerationsLimit})"
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onRefreshEdition()
                                    },
                                    modifier = Modifier.testTag("learn_menu_refresh")
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Limpar conversa") },
                                    leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        keepSavedOnClear = true
                                        showClearDialog = true
                                    },
                                    modifier = Modifier.testTag("learn_menu_clear")
                                )
                            }
                        }
                    }

                    // Inline Search Bar
                    AnimatedVisibility(
                        visible = state.isSearchActive,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = state.searchQuery,
                                onValueChange = onUpdateSearchQuery,
                                placeholder = {
                                    Text(
                                        text = "Buscar expressões, frases ou temas…",
                                        color = theme.textMuted,
                                        fontSize = 13.5.sp
                                    )
                                },
                                singleLine = true,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = null,
                                        tint = theme.textSecondary
                                    )
                                },
                                trailingIcon = {
                                    if (state.searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { onUpdateSearchQuery("") }) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Limpar busca",
                                                tint = theme.textSecondary
                                            )
                                        }
                                    }
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = theme.textPrimary,
                                    unfocusedTextColor = theme.textPrimary,
                                    focusedBorderColor = theme.accentColor,
                                    unfocusedBorderColor = theme.bubbleBorder,
                                    focusedContainerColor = theme.innerSurface,
                                    unfocusedContainerColor = theme.innerSurface
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("learn_search_input")
                            )
                            IconButton(
                                onClick = onToggleSearch,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("learn_search_close")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Fechar pesquisa",
                                    tint = theme.textSecondary
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = theme.bubbleBorder.copy(alpha = 0.7f), thickness = 0.8.dp)
                }
            },
            bottomBar = {
                // Fixed read-only channel footer with direct CTA to Ana's chat
                Surface(
                    color = theme.chromeBg,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(
                            text = "Apenas a Ana publica edições neste canal.",
                            color = theme.textMuted,
                            fontSize = 11.sp
                        )
                        Button(
                            onClick = onOpenAnaChat,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = theme.accentColor,
                                contentColor = theme.onAccent
                            ),
                            modifier = Modifier
                                .widthIn(max = 520.dp)
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("learn_footer_chat_cta")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Chat,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Conversar com a Ana",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxSize()
                ) {
                    // Status / Sync / Error / Notice Banners
                    AnimatedVisibility(visible = state.isSyncingEdition || state.isManualRefreshing) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = theme.pillBg,
                            border = BorderStroke(1.dp, theme.accentColor.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(top = 8.dp)
                                .testTag("learn_syncing_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = theme.accentColor,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Ana está preparando uma nova edição…",
                                    color = theme.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = state.errorMessage != null) {
                        state.errorMessage?.let { err ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF7F1D1D).copy(alpha = 0.92f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = err,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = onDismissError,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Fechar aviso",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = state.noticeMessage != null || state.audioFallbackNotice != null) {
                        val text = state.noticeMessage ?: state.audioFallbackNotice.orEmpty()
                        if (text.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = theme.pillBg,
                                border = BorderStroke(1.dp, theme.bubbleBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = text,
                                        color = theme.textPrimary,
                                        fontSize = 12.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (state.noticeMessage != null) {
                                        IconButton(
                                            onClick = onDismissNotice,
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Fechar notificação",
                                                tint = theme.textSecondary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Active filter chips (Saved or Search result count)
                    if (state.showOnlySaved || state.searchQuery.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (state.showOnlySaved) {
                                FilterChip(
                                    selected = true,
                                    onClick = onToggleSavedFilter,
                                    label = { Text("Somente salvas (${visibleItems.size})", fontSize = 11.5.sp) },
                                    trailingIcon = {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Remover filtro",
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                )
                            }
                            if (state.searchQuery.isNotBlank()) {
                                Text(
                                    text = "${visibleItems.size} resultado(s)",
                                    color = theme.textSecondary,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                    }

                    // Feed List or Empty State
                    if (visibleItems.isEmpty()) {
                        LearnEmptyState(
                            showOnlySaved = state.showOnlySaved,
                            hasSearchQuery = state.searchQuery.isNotBlank(),
                            isSyncing = state.isSyncingEdition || state.isManualRefreshing,
                            theme = theme,
                            onShowAll = {
                                if (state.showOnlySaved) onToggleSavedFilter()
                                if (state.searchQuery.isNotBlank()) onUpdateSearchQuery("")
                            },
                            onRefresh = onRefreshEdition,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(
                                top = 10.dp,
                                bottom = 20.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .testTag("learn_feed_list")
                        ) {
                            itemsIndexed(
                                items = visibleItems,
                                key = { _, item -> item.id }
                            ) { index, item ->
                                val prev = visibleItems.getOrNull(index - 1)
                                val showSlotPill = prev == null || prev.editionSlotKey != item.editionSlotKey
                                val showSenderHeader = showSlotPill || prev?.cefrLevel != item.cefrLevel
                                val horizontalInset = if (item.isTelegramFullBleedMediaPost()) 6.dp else 12.dp

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = horizontalInset),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (showSlotPill) {
                                        LearnEditionSlotPill(
                                            dayKey = item.editionDayKey,
                                            slot = item.editionSlot,
                                            theme = theme
                                        )
                                    }

                                    LearnFeedMessageBubble(
                                        item = item,
                                        showSenderHeader = showSenderHeader,
                                        theme = theme,
                                        isSpeakingItem = state.speakingItemId == item.id,
                                        isLoadingAudio = state.loadingAudioItemId == item.id,
                                        isRecoveringMedia = item.id in state.recoveringItemIds,
                                        activePhraseKey = state.activePhraseKey,
                                        isSequencePlaying = state.activeSequenceItemId == item.id,
                                        activeSequenceIndex = if (state.activeSequenceItemId == item.id) {
                                            state.activeSequenceIndex
                                        } else {
                                            -1
                                        },
                                        onSpeakItem = { onSpeakItem(item) },
                                        onSpeakPhrase = { phraseKey, text ->
                                            onSpeakPhrase(phraseKey, text, item.targetLanguage)
                                        },
                                        onToggleSequence = { onToggleSequence(item) },
                                        onToggleSave = { onToggleSave(item.id) },
                                        onAnswerQuiz = { selectedIdx -> onAnswerQuiz(item.id, selectedIdx) },
                                        onRecoverMedia = { onRecoverMedia(item) },
                                        onOpenLightbox = { target -> onOpenLightbox(target) },
                                        onPracticeWithAna = { onPracticeWithAna(item) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Floating Scroll-to-Bottom Button
                AnimatedVisibility(
                    visible = showScrollToBottomFab,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                ) {
                    SmallFloatingActionButton(
                        onClick = {
                            if (visibleItems.isNotEmpty()) {
                                coroutineScope.launch {
                                    listState.animateScrollToItem(visibleItems.lastIndex)
                                }
                            }
                        },
                        containerColor = theme.chromeBg,
                        contentColor = theme.textPrimary,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("learn_scroll_bottom_fab")
                    ) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Ir para o final do canal"
                        )
                    }
                }
            }
        }
        }

        // Fullscreen Media & Visual Board Lightbox
        state.lightboxTarget?.let { target ->
            val boardItem = (target as? LearnLightboxTarget.VisualBoard)?.item
            LearnMediaLightbox(
                target = target,
                theme = theme,
                activePhraseKey = state.activePhraseKey,
                isSequencePlaying = boardItem != null && state.activeSequenceItemId == boardItem.id,
                activeSequenceIndex = if (boardItem != null && state.activeSequenceItemId == boardItem.id) {
                    state.activeSequenceIndex
                } else {
                    -1
                },
                onSpeakPhrase = { key, text ->
                    onSpeakPhrase(key, text, boardItem?.targetLanguage ?: state.targetLanguage)
                },
                onToggleSequence = {
                    boardItem?.let { onToggleSequence(it) }
                },
                onDismiss = { onOpenLightbox(null) }
            )
        }
    }

    // Independent Channel Language & CEFR Level Sheet
    if (showLanguageLevelSheet) {
        LearnLanguageLevelSheet(
            currentNative = state.nativeLanguage,
            currentTarget = state.targetLanguage,
            currentLevel = state.cefrLevel,
            theme = theme,
            onApply = { native, target, level ->
                showLanguageLevelSheet = false
                onSelectLanguageAndLevel(native, target, level)
            },
            onDismiss = { showLanguageLevelSheet = false }
        )
    }

    // Clear Conversation Confirmation Dialog (with Keep Saved checkbox)
    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Limpar conversa do canal?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Remove as edições anteriores deste par de idiomas do dispositivo.",
                        fontSize = 13.5.sp
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { keepSavedOnClear = !keepSavedOnClear }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = keepSavedOnClear,
                            onCheckedChange = { keepSavedOnClear = it },
                            modifier = Modifier.testTag("learn_clear_keep_saved_checkbox")
                        )
                        Text(
                            text = "Manter mensagens salvas (${state.savedCount})",
                            fontSize = 13.5.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDialog = false
                        onClearConversation(keepSavedOnClear)
                    },
                    modifier = Modifier.testTag("learn_clear_confirm_button")
                ) {
                    Text("Limpar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun LearnEditionSlotPill(
    dayKey: String,
    slot: LearnEditionSlot,
    theme: LearnResolvedTheme
) {
    val label = remember(dayKey, slot) { formatEditionPillLabel(dayKey, slot) }
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = theme.pillBg,
            border = BorderStroke(0.8.dp, theme.bubbleBorder),
            modifier = Modifier.testTag("learn_slot_pill_${dayKey}_${slot.id}")
        ) {
            Text(
                text = label,
                color = theme.textSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun LearnEmptyState(
    showOnlySaved: Boolean,
    hasSearchQuery: Boolean,
    isSyncing: Boolean,
    theme: LearnResolvedTheme,
    onShowAll: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AnaCircularAvatar(size = 56.dp, contentDescription = null)
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = when {
                hasSearchQuery -> "Nenhuma expressão encontrada nessa busca."
                showOnlySaved -> "Você ainda não salvou nenhuma mensagem neste canal."
                isSyncing -> "A Ana está preparando a edição do canal…"
                else -> "Nenhuma edição disponível ainda."
            },
            color = theme.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = when {
                hasSearchQuery -> "Tente buscar outra palavra, tradução ou tema."
                showOnlySaved -> "Toque em Salvar em qualquer card para guardá-lo permanentemente."
                else -> "Toque em Atualizar para receber a primeira edição agora."
            },
            color = theme.textSecondary,
            fontSize = 13.sp
        )
        Spacer(modifier = Modifier.height(14.dp))
        if (hasSearchQuery || showOnlySaved) {
            OutlinedButton(onClick = onShowAll) {
                Text("Mostrar tudo")
            }
        } else if (!isSyncing) {
            Button(onClick = onRefresh) {
                Text("Atualizar agora")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LearnLanguageLevelSheet(
    currentNative: String,
    currentTarget: String,
    currentLevel: LearnLevel,
    theme: LearnResolvedTheme,
    onApply: (nativeLang: String, targetLang: String, level: LearnLevel) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedNative by remember { mutableStateOf(currentNative) }
    var selectedTarget by remember { mutableStateOf(currentTarget) }
    var selectedLevel by remember { mutableStateOf(currentLevel) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = theme.chromeBg,
        contentColor = theme.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Idioma e nível do Canal Aprender",
                color = theme.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Independente do tradutor principal — adapta fonética, traduções e dificuldade.",
                color = theme.textSecondary,
                fontSize = 12.5.sp
            )

            // Target language chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Idioma que você quer aprender",
                    color = theme.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LEARN_TARGET_LANGUAGES.forEach { code ->
                        val info = AvailableLanguages.find(code)
                        val selected = selectedTarget == code
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedTarget = code
                                if (selectedNative == code) {
                                    selectedNative = if (code == "pt-BR") "en-US" else "pt-BR"
                                }
                            },
                            label = { Text("${info.flagEmoji} ${info.displayName}", fontSize = 12.5.sp) },
                            leadingIcon = if (selected) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            modifier = Modifier.testTag("learn_target_chip_$code")
                        )
                    }
                }
            }

            // Native language chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Seu idioma base (explicações e fonética)",
                    color = theme.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LEARN_NATIVE_LANGUAGES.forEach { code ->
                        val info = AvailableLanguages.find(code)
                        val selected = selectedNative == code
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedNative = code
                                if (selectedTarget == code) {
                                    selectedTarget = if (code == "en-US") "pt-BR" else "en-US"
                                }
                            },
                            label = { Text("${info.flagEmoji} ${info.displayName}", fontSize = 12.5.sp) },
                            leadingIcon = if (selected) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null
                        )
                    }
                }
            }

            // CEFR Level cards
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Nível CEFR",
                    color = theme.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LearnLevel.entries.forEach { level ->
                        val selected = selectedLevel == level
                        Surface(
                            onClick = { selectedLevel = level },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) theme.accentColor.copy(alpha = 0.22f) else theme.innerSurface,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) theme.accentColor else theme.bubbleBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .testTag("learn_level_option_${level.name.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = level.cefrBadge,
                                    color = if (selected) theme.accentSoft else theme.textPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = level.labelPt,
                                    color = theme.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = { onApply(selectedNative, selectedTarget, selectedLevel) },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = theme.accentColor,
                    contentColor = theme.onAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("learn_lang_level_apply")
            ) {
                Text("Aplicar configurações", fontWeight = FontWeight.SemiBold)
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

internal fun matchesLearnSearch(item: LearnFeedItem, query: String): Boolean {
    val needle = query.trim().lowercase(Locale.getDefault())
    if (needle.isBlank()) return true
    val p = item.payload
    if (p.headline.lowercase(Locale.getDefault()).contains(needle)) return true
    if (p.targetPhrase.lowercase(Locale.getDefault()).contains(needle)) return true
    if (p.nativeTranslation.lowercase(Locale.getDefault()).contains(needle)) return true
    if (p.exampleTarget.lowercase(Locale.getDefault()).contains(needle)) return true
    if (p.exampleTranslation.lowercase(Locale.getDefault()).contains(needle)) return true
    if (p.culturalNote.lowercase(Locale.getDefault()).contains(needle)) return true
    p.visualBoard?.let { b ->
        if (b.boardTitle.lowercase(Locale.getDefault()).contains(needle)) return true
        if (b.rows.any {
                it.term.lowercase(Locale.getDefault()).contains(needle) ||
                    it.meaning.lowercase(Locale.getDefault()).contains(needle)
            }
        ) return true
        if (b.dialogueLines.any {
                it.targetText.lowercase(Locale.getDefault()).contains(needle) ||
                    it.nativeTranslation.lowercase(Locale.getDefault()).contains(needle)
            }
        ) return true
        if (b.contrastPairs.any {
                it.naturalText.lowercase(Locale.getDefault()).contains(needle) ||
                    it.avoidLiteral.lowercase(Locale.getDefault()).contains(needle)
            }
        ) return true
    }
    p.quiz?.let { q ->
        if (q.question.lowercase(Locale.getDefault()).contains(needle)) return true
    }
    return false
}

internal fun formatEditionPillLabel(
    dayKey: String,
    slot: LearnEditionSlot,
    nowMs: Long = System.currentTimeMillis()
): String {
    val todayKey = LearnEditionSlot.formatDayKey(nowMs)
    val yesterdayCal = Calendar.getInstance().apply {
        timeInMillis = nowMs
        add(Calendar.DAY_OF_YEAR, -1)
    }
    val yesterdayKey = LearnEditionSlot.formatDayKey(yesterdayCal.timeInMillis)
    val dayLabel = when (dayKey) {
        todayKey -> "Hoje"
        yesterdayKey -> "Ontem"
        else -> {
            runCatching {
                val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dayKey)
                if (parsed != null) SimpleDateFormat("dd/MM", Locale.getDefault()).format(parsed) else dayKey
            }.getOrDefault(dayKey)
        }
    }
    return "$dayLabel • ${slot.labelPt}"
}
