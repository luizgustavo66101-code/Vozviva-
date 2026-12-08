package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.dictionary.DictionaryPhraseItem
import com.example.data.dictionary.dictionaryPairSignature
import com.example.data.dictionary.normalizeForSearch
import com.example.data.local.TranslationHistoryRepository
import com.example.data.model.AvailableLanguages
import com.example.data.model.TranslationItem
import com.example.ui.PronunciationStatus
import com.example.ui.theme.AppleBlue
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

enum class HistoryFilter {
    ALL,
    SAVED,
    DICTIONARY
}

internal val HistoryCardScrollableKey = SemanticsPropertyKey<Boolean>("HistoryCardScrollable")
private val HISTORY_CARD_TEXT_MAX_HEIGHT = 210.dp

private fun TranslationItem.matchesSearch(normalizedQuery: String): Boolean {
    if (normalizedQuery.isBlank()) return true
    return originalText.normalizeForSearch().contains(normalizedQuery) ||
        translatedText.normalizeForSearch().contains(normalizedQuery) ||
        (pronunciation?.normalizeForSearch()?.contains(normalizedQuery) == true)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryBottomSheet(
    history: List<TranslationItem>,
    pronunciationStates: Map<Long, PronunciationStatus> = emptyMap(),
    onDismiss: () -> Unit,
    onClearHistory: () -> Unit,
    onDeleteItem: (Long) -> Unit = {},
    onToggleSave: (Long, Boolean) -> Unit = { _, _ -> },
    onSpeakItem: (String, String) -> Unit = { _, _ -> },
    onRetryPronunciation: (TranslationItem) -> Unit = {},
    onRetryAllPronunciations: () -> Unit = {},
    dictionaryPhrases: List<DictionaryPhraseItem> = emptyList(),
    dictionaryPhraseSignatures: Set<String> = emptySet(),
    activeSourceLanguage: String = "pt-BR",
    activeTargetLanguage: String = "en-US",
    isDictionaryTranslating: Boolean = false,
    dictionaryNotice: String? = null,
    onToggleSaveDictionaryPhrase: (DictionaryPhraseItem) -> Unit = {},
    onAddToDictionary: (TranslationItem) -> Unit = {},
    onDeleteCustomDictionaryPhrase: (Long) -> Unit = {},
    onOpenDictionarySourcePicker: () -> Unit = {},
    onOpenDictionaryTargetPicker: () -> Unit = {},
    onSwapDictionaryLanguages: () -> Unit = {},
    onOpenDictionaryTab: () -> Unit = {},
    modifier: Modifier = Modifier,
    currentTimeProvider: () -> Long = { System.currentTimeMillis() },
    useGlass: Boolean = false,
    initialFilter: HistoryFilter = HistoryFilter.ALL
) {
    val context = LocalContext.current
    val tokens = remember(useGlass) { HistoryVisualTokens.forStyle(useGlass) }
    val timeFormat = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
    var showConfirmClearDialog by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val currentOnOpenDictionaryTab by rememberUpdatedState(onOpenDictionaryTab)
    val filterTabs = HistoryFilter.entries
    var selectedFilter by remember(initialFilter) { mutableStateOf(initialFilter) }
    val pagerState = rememberPagerState(
        initialPage = selectedFilter.ordinal,
        pageCount = { filterTabs.size }
    )
    LaunchedEffect(initialFilter) {
        if (pagerState.currentPage != initialFilter.ordinal) {
            pagerState.scrollToPage(initialFilter.ordinal)
        }
        if (initialFilter == HistoryFilter.DICTIONARY) {
            currentOnOpenDictionaryTab()
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page ->
                val filter = filterTabs[page]
                if (selectedFilter != filter) {
                    selectedFilter = filter
                }
                if (filter == HistoryFilter.DICTIONARY) {
                    currentOnOpenDictionaryTab()
                }
            }
    }

    var searchQuery by remember { mutableStateOf("") }
    var isDictionaryCategoryScrolling by remember { mutableStateOf(false) }
    val allListState = rememberLazyListState()
    val savedListState = rememberLazyListState()

    val currentTimeMs = remember(history, selectedFilter) { currentTimeProvider() }
    val normalizedSearch = remember(searchQuery) { searchQuery.normalizeForSearch() }
    val activeTemporaryHistory = remember(history, currentTimeMs) {
        history.filter { TranslationHistoryRepository.isWithinTemporaryWindow(it.timestamp, currentTimeMs) }
    }
    val savedHistory = remember(history) { history.filter { it.isSaved } }
    val savedCount = savedHistory.size
    val activeTabBaseList = when (selectedFilter) {
        HistoryFilter.ALL -> activeTemporaryHistory
        HistoryFilter.SAVED -> savedHistory
        HistoryFilter.DICTIONARY -> emptyList()
    }
    val filteredAllHistory = remember(activeTemporaryHistory, normalizedSearch) {
        if (normalizedSearch.isBlank()) {
            activeTemporaryHistory
        } else {
            activeTemporaryHistory.filter { it.matchesSearch(normalizedSearch) }
        }
    }
    val filteredSavedHistory = remember(savedHistory, normalizedSearch) {
        if (normalizedSearch.isBlank()) {
            savedHistory
        } else {
            savedHistory.filter { it.matchesSearch(normalizedSearch) }
        }
    }
    val allBaseItemKeys = remember(activeTemporaryHistory) {
        activeTemporaryHistory.map { it.databaseId.takeIf { id -> id > 0 } ?: it.id }
    }
    val savedBaseItemKeys = remember(savedHistory) {
        savedHistory.map { it.databaseId.takeIf { id -> id > 0 } ?: it.id }
    }
    val allEntranceTracker = rememberHistoryEntranceTracker(
        scopeKey = HistoryFilter.ALL,
        baseKeys = allBaseItemKeys
    )
    val savedEntranceTracker = rememberHistoryEntranceTracker(
        scopeKey = HistoryFilter.SAVED,
        baseKeys = savedBaseItemKeys
    )

    if (showConfirmClearDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmClearDialog = false },
            title = {
                Text(text = "Limpar Histórico Local", fontWeight = FontWeight.Bold)
            },
            text = {
                Text("Tem certeza de que deseja apagar todas as traduções salvas no banco de dados local?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmClearDialog = false
                        onClearHistory()
                        Toast.makeText(context, "Histórico limpo com sucesso", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Apagar Tudo", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClearDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    CompositionLocalProvider(LocalHistoryVisualTokens provides tokens) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = tokens.sheetContainerColor,
            scrimColor = tokens.sheetScrimColor ?: BottomSheetDefaults.ScrimColor,
            dragHandle = {
                if (tokens.sheetDragHandleColor != null) {
                    BottomSheetDefaults.DragHandle(color = tokens.sheetDragHandleColor)
                } else {
                    BottomSheetDefaults.DragHandle()
                }
            },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            modifier = modifier
                .semantics { this[HistoryGlassActiveKey] = tokens.isGlass }
                .testTag("history_bottom_sheet")
        ) {
            ProvideSafeTextToolbar {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .let { base ->
                        val overlay = tokens.sheetOverlayBrush
                        if (overlay != null) base.background(overlay) else base
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 32.dp)
                ) {
                    // Compact Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("history_header"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = tokens.headerBadgeBackground,
                                border = tokens.headerBadgeBorder,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.History,
                                        contentDescription = null,
                                        tint = tokens.accentBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.history_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = Color.White
                                ),
                                maxLines = 1
                            )
                        }

                        if (activeTabBaseList.isNotEmpty() && selectedFilter != HistoryFilter.DICTIONARY) {
                            IconButton(
                                onClick = { showConfirmClearDialog = true },
                                colors = IconButtonDefaults.iconButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("history_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = stringResource(R.string.history_clear),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                HistoryFilterChip(
                    label = "Todas (${activeTemporaryHistory.size})",
                    selected = selectedFilter == HistoryFilter.ALL,
                    showStar = false,
                    showBook = false,
                    testTag = "history_filter_all",
                    onClick = {
                        selectedFilter = HistoryFilter.ALL
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(HistoryFilter.ALL.ordinal)
                        }
                    }
                )
                HistoryFilterChip(
                    label = "Salvas ($savedCount)",
                    selected = selectedFilter == HistoryFilter.SAVED,
                    showStar = true,
                    showBook = false,
                    testTag = "history_filter_saved",
                    onClick = {
                        selectedFilter = HistoryFilter.SAVED
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(HistoryFilter.SAVED.ordinal)
                        }
                    }
                )
                HistoryFilterChip(
                    label = if (dictionaryPhrases.isNotEmpty()) {
                        "Dicionário (${dictionaryPhrases.size})"
                    } else {
                        "Dicionário"
                    },
                    selected = selectedFilter == HistoryFilter.DICTIONARY,
                    showStar = false,
                    showBook = true,
                    testTag = "history_filter_dictionary",
                    onClick = {
                        selectedFilter = HistoryFilter.DICTIONARY
                        onOpenDictionaryTab()
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(HistoryFilter.DICTIONARY.ordinal)
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Global real-time search bar visible across Todas, Salvas, and Dicionário
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = "Buscar frase, tradução ou pronúncia…",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color.White.copy(alpha = 0.48f),
                            fontSize = 13.sp
                        )
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Pesquisar",
                        tint = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("history_search_clear")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Limpar busca",
                                tint = Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = Color.White,
                    fontSize = 13.5.sp
                ),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.searchFocusedBorderColor,
                    unfocusedBorderColor = tokens.searchUnfocusedBorderColor,
                    focusedContainerColor = tokens.searchContainerColor,
                    unfocusedContainerColor = tokens.searchContainerColor,
                    cursorColor = tokens.accentBlue
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("history_search_input")
            )

            if (activeTabBaseList.isNotEmpty() && selectedFilter != HistoryFilter.DICTIONARY) {
                val activeTabIds = activeTabBaseList.map { it.databaseId }.toSet()
                val relevantStates = pronunciationStates.filterKeys { it in activeTabIds }
                val loadingCount = relevantStates.values.count { it is PronunciationStatus.Loading }
                val errorCount = relevantStates.values.count { it is PronunciationStatus.Error }
                val offlineFallbackCount = relevantStates.values.count { it is PronunciationStatus.OfflineFallback }
                if (loadingCount > 0 || errorCount > 0 || offlineFallbackCount > 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    val isErrorBanner = errorCount > 0 && loadingCount == 0
                    val bannerAccent = if (isErrorBanner) Color(0xFFFF9F0A) else tokens.accentBlue
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = bannerAccent.copy(alpha = tokens.bannerBackgroundAlpha),
                        border = BorderStroke(
                            1.dp,
                            bannerAccent.copy(
                                alpha = if (isErrorBanner) tokens.bannerBorderAlphaError else tokens.bannerBorderAlphaInfo
                            )
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                when {
                                    loadingCount > 0 -> {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(13.dp),
                                            strokeWidth = 1.6.dp,
                                            color = tokens.accentBlue
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "IA gerando pronúncia detalhada ($loadingCount pendente${if (loadingCount > 1) "s" else ""})…",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = tokens.accentBlue,
                                                fontSize = 11.5.sp
                                            )
                                        )
                                    }
                                    errorCount > 0 -> {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = null,
                                            tint = Color(0xFFFF9F0A),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "$errorCount tradução(ões) sem pronúncia",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = Color(0xFFFF9F0A),
                                                fontSize = 11.5.sp
                                            )
                                        )
                                    }
                                    else -> {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = null,
                                            tint = tokens.accentBlue,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "$offlineFallbackCount pronúncia(s) gerada(s) offline",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = tokens.accentBlue,
                                                fontSize = 11.5.sp
                                            )
                                        )
                                    }
                                }
                            }
                            if (loadingCount == 0 && (errorCount > 0 || offlineFallbackCount > 0)) {
                                TextButton(
                                    onClick = onRetryAllPronunciations,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("history_retry_all_pronunciations")
                                ) {
                                    Text(
                                        text = if (errorCount > 0) "Gerar pendentes" else "Refinar com IA",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = bannerAccent,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !(selectedFilter == HistoryFilter.DICTIONARY && isDictionaryCategoryScrolling),
                beyondViewportPageCount = 0,
                pageSpacing = 12.dp,
                verticalAlignment = Alignment.Top,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("history_tab_pager")
            ) { page ->
                when (filterTabs[page]) {
                    HistoryFilter.DICTIONARY -> {
                        DictionaryTabContent(
                            phrases = dictionaryPhrases,
                            searchQuery = searchQuery,
                            activeSourceLanguage = activeSourceLanguage,
                            activeTargetLanguage = activeTargetLanguage,
                            isTranslatingOffline = isDictionaryTranslating,
                            notice = dictionaryNotice,
                            onClearSearch = { searchQuery = "" },
                            onSpeakItem = onSpeakItem,
                            onToggleSavePhrase = onToggleSaveDictionaryPhrase,
                            onDeleteCustomPhrase = onDeleteCustomDictionaryPhrase,
                            onOpenSourcePicker = onOpenDictionarySourcePicker,
                            onOpenTargetPicker = onOpenDictionaryTargetPicker,
                            onSwapLanguages = onSwapDictionaryLanguages,
                            onCategoryHorizontalInteractionChanged = { active ->
                                isDictionaryCategoryScrolling = active
                            }
                        )
                    }
                    HistoryFilter.ALL -> {
                        HistoryTranslationListPage(
                            filteredHistory = filteredAllHistory,
                            isTabBaseEmpty = activeTemporaryHistory.isEmpty(),
                            isSavedTab = false,
                            searchQuery = searchQuery,
                            normalizedSearch = normalizedSearch,
                            listState = allListState,
                            entranceTracker = allEntranceTracker,
                            timeFormat = timeFormat,
                            pronunciationStates = pronunciationStates,
                            dictionaryPhraseSignatures = dictionaryPhraseSignatures,
                            onClearSearch = { searchQuery = "" },
                            onToggleSave = onToggleSave,
                            onAddToDictionary = onAddToDictionary,
                            onSpeakItem = onSpeakItem,
                            onDeleteItem = onDeleteItem,
                            onRetryPronunciation = onRetryPronunciation
                        )
                    }
                    HistoryFilter.SAVED -> {
                        HistoryTranslationListPage(
                            filteredHistory = filteredSavedHistory,
                            isTabBaseEmpty = savedHistory.isEmpty(),
                            isSavedTab = true,
                            searchQuery = searchQuery,
                            normalizedSearch = normalizedSearch,
                            listState = savedListState,
                            entranceTracker = savedEntranceTracker,
                            timeFormat = timeFormat,
                            pronunciationStates = pronunciationStates,
                            dictionaryPhraseSignatures = dictionaryPhraseSignatures,
                            onClearSearch = { searchQuery = "" },
                            onToggleSave = onToggleSave,
                            onAddToDictionary = onAddToDictionary,
                            onSpeakItem = onSpeakItem,
                            onDeleteItem = onDeleteItem,
                            onRetryPronunciation = onRetryPronunciation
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
private fun HistoryTranslationListPage(
    filteredHistory: List<TranslationItem>,
    isTabBaseEmpty: Boolean,
    isSavedTab: Boolean,
    searchQuery: String,
    normalizedSearch: String,
    listState: LazyListState,
    entranceTracker: HistoryEntranceTracker,
    timeFormat: SimpleDateFormat,
    pronunciationStates: Map<Long, PronunciationStatus>,
    dictionaryPhraseSignatures: Set<String>,
    onClearSearch: () -> Unit,
    onToggleSave: (Long, Boolean) -> Unit,
    onAddToDictionary: (TranslationItem) -> Unit,
    onSpeakItem: (String, String) -> Unit,
    onDeleteItem: (Long) -> Unit,
    onRetryPronunciation: (TranslationItem) -> Unit
) {
    when {
        filteredHistory.isEmpty() && normalizedSearch.isNotBlank() -> {
            DictionaryEmptySearchState(
                searchQuery = searchQuery,
                onClearSearch = onClearSearch
            )
        }
        !isSavedTab && isTabBaseEmpty -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .testTag("history_temporary_empty_state"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.history_empty),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = Color.White.copy(alpha = 0.7f),
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.history_temporary_empty_desc),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = 12.sp
                        ),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        filteredHistory.isEmpty() -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .testTag("history_saved_empty_state"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.StarOutline,
                        contentDescription = null,
                        tint = Color(0xFFFFD60A).copy(alpha = 0.55f),
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Nenhum chunk favoritado ainda",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = Color.White.copy(alpha = 0.8f),
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Toque na estrela ★ em qualquer tradução ou no Dicionário para montar sua lista fixa.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color.White.copy(alpha = 0.5f),
                            fontSize = 12.sp
                        ),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        else -> {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalFadingEdge(listState)
                    .testTag("history_lazy_list")
            ) {
                items(
                    items = filteredHistory,
                    key = { it.databaseId.takeIf { id -> id > 0 } ?: it.id }
                ) { item ->
                    val itemKey: Any = item.databaseId.takeIf { id -> id > 0 } ?: item.id
                    val isInDict = dictionaryPhraseSignatures.contains(
                        dictionaryPairSignature(item.originalText, item.translatedText)
                    )
                    AnimatedHistoryEntry(
                        itemKey = itemKey,
                        shouldAnimateEntrance = entranceTracker.shouldAnimateEntrance(itemKey),
                        onEntranceStarted = { entranceTracker.consumeEntrance(itemKey) },
                        modifier = Modifier
                            .testTag("history_animated_entry_$itemKey")
                            .animateItem(
                                fadeInSpec = tween(
                                    durationMillis = 220,
                                    easing = FastOutSlowInEasing
                                ),
                                placementSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                ),
                                fadeOutSpec = tween(
                                    durationMillis = 180,
                                    easing = FastOutSlowInEasing
                                )
                            )
                    ) {
                        ChunkHistoryCard(
                            item = item,
                            formattedTime = timeFormat.format(Date(item.timestamp)),
                            pronunciationStatus = pronunciationStates[item.databaseId],
                            isInDictionary = isInDict,
                            onToggleSave = onToggleSave,
                            onAddToDictionary = onAddToDictionary,
                            onSpeakItem = onSpeakItem,
                            onDeleteItem = onDeleteItem,
                            onRetryPronunciation = onRetryPronunciation
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryFilterChip(
    label: String,
    selected: Boolean,
    showStar: Boolean,
    showBook: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val tokens = LocalHistoryVisualTokens.current
    val activeColor = if (showStar) tokens.accentGold else tokens.accentBlue
    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag(testTag)
            .clip(RoundedCornerShape(14.dp))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (selected) activeColor.copy(alpha = tokens.chipSelectedAlpha) else tokens.chipUnselectedColor,
            border = BorderStroke(
                width = 1.dp,
                color = if (selected) activeColor.copy(alpha = tokens.chipSelectedBorderAlpha) else tokens.chipUnselectedBorderColor
            )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                if (showStar) {
                    Icon(
                        imageVector = if (selected) Icons.Default.Star else Icons.Outlined.StarOutline,
                        contentDescription = null,
                        tint = if (selected) tokens.accentGold else Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                } else if (showBook) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null,
                        tint = if (selected) tokens.accentBlue else Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 12.5.sp,
                        color = if (selected) activeColor else Color.White.copy(alpha = 0.72f)
                    )
                )
            }
        }
    }
}

@Composable
private fun ChunkHistoryCard(
    item: TranslationItem,
    formattedTime: String,
    pronunciationStatus: PronunciationStatus?,
    isInDictionary: Boolean,
    onToggleSave: (Long, Boolean) -> Unit,
    onAddToDictionary: (TranslationItem) -> Unit,
    onSpeakItem: (String, String) -> Unit,
    onDeleteItem: (Long) -> Unit,
    onRetryPronunciation: (TranslationItem) -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalHistoryVisualTokens.current
    val isKnownSource = !item.sourceLanguage.equals("auto", ignoreCase = true)
    val sourceInfo = if (isKnownSource) AvailableLanguages.find(item.sourceLanguage) else null
    val targetInfo = AvailableLanguages.find(item.targetLanguage)

    val pairLabel = if (sourceInfo != null) {
        "${sourceInfo.flagEmoji} ${sourceInfo.baseCode.uppercase()} → ${targetInfo.flagEmoji} ${targetInfo.baseCode.uppercase()}"
    } else {
        item.detectedLanguage
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (item.isSaved) tokens.cardContainerSaved else tokens.cardContainerDefault
        ),
        border = if (item.isSaved) tokens.cardBorderSaved else tokens.cardBorderDefault,
        elevation = CardDefaults.cardElevation(defaultElevation = tokens.cardShadowElevation),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_item_card_${item.databaseId}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .let { base ->
                    val sheen = tokens.cardSheenBrush
                    if (sheen != null) base.background(sheen) else base
                }
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                // Top balanced metadata + grouped action capsule
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history_card_top_bar_${item.databaseId}"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = tokens.pairPillBackground,
                            border = tokens.pairPillBorder
                        ) {
                            Text(
                                text = pairLabel,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = tokens.accentBlue,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = formattedTime,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White.copy(alpha = 0.48f),
                                fontSize = 10.5.sp
                            ),
                            modifier = Modifier.padding(start = 2.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.actionCapsuleColor,
                        border = tokens.actionCapsuleBorder
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (item.databaseId > 0) {
                                        onToggleSave(item.databaseId, !item.isSaved)
                                        Toast.makeText(
                                            context,
                                            if (!item.isSaved) "Tradução favoritada e salva!" else "Item desmarcado das frases salvas",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("history_save_${item.databaseId}")
                            ) {
                                Icon(
                                    imageVector = if (item.isSaved) Icons.Default.Star else Icons.Outlined.StarOutline,
                                    contentDescription = if (item.isSaved) "Remover dos salvos" else "Salvar tradução",
                                    tint = if (item.isSaved) tokens.accentGold else Color.White.copy(alpha = 0.55f),
                                    modifier = Modifier.size(17.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    if (isInDictionary) {
                                        Toast.makeText(
                                            context,
                                            "Esta frase já está salva no Dicionário.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } else {
                                        onAddToDictionary(item)
                                        Toast.makeText(
                                            context,
                                            "Frase adicionada ao Dicionário!",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("history_add_dict_${item.databaseId}")
                            ) {
                                Icon(
                                    imageVector = if (isInDictionary) Icons.Default.Check else Icons.Default.Add,
                                    contentDescription = if (isInDictionary) "Já adicionada ao Dicionário" else "Adicionar ao Dicionário",
                                    tint = if (isInDictionary) tokens.accentBlue else Color.White.copy(alpha = 0.68f),
                                    modifier = Modifier.size(17.dp)
                                )
                            }

                        Box(
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .width(1.dp)
                                .height(16.dp)
                                .background(Color.White.copy(alpha = 0.1f))
                        )

                        IconButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("Tradução", item.translatedText)
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, "Copiado para a área de transferência!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("history_copy_${item.databaseId}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copiar tradução",
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        if (item.databaseId > 0) {
                            IconButton(
                                onClick = {
                                    onDeleteItem(item.databaseId)
                                    Toast.makeText(context, "Item removido do histórico", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("history_delete_${item.databaseId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Excluir item",
                                    tint = Color.White.copy(alpha = 0.5f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Main study chunk body: Target translation + Original + Full Pronunciation on left (scrollable on long text); Prominent Speaker CTA on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val contentScrollState = rememberScrollState()
                val isContentScrollable by remember(contentScrollState) {
                    derivedStateOf { contentScrollState.maxValue > 0 }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                        .heightIn(max = HISTORY_CARD_TEXT_MAX_HEIGHT)
                        .semantics { this[HistoryCardScrollableKey] = isContentScrollable }
                        .testTag("history_card_scroll_${item.databaseId}")
                        .drawWithContent {
                            drawContent()
                            if (contentScrollState.maxValue > 0 && size.height > 0f) {
                                val viewportHeight = size.height
                                val totalContentHeight = viewportHeight + contentScrollState.maxValue
                                val thumbHeight = (viewportHeight * (viewportHeight / totalContentHeight))
                                    .coerceIn(20.dp.toPx(), viewportHeight * 0.85f)
                                val availableTrack = (viewportHeight - thumbHeight).coerceAtLeast(1f)
                                val fraction = (contentScrollState.value.toFloat() / contentScrollState.maxValue.toFloat())
                                    .coerceIn(0f, 1f)
                                val thumbTop = availableTrack * fraction
                                val thumbWidth = 2.5.dp.toPx()
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.28f),
                                    topLeft = Offset(size.width - thumbWidth, thumbTop),
                                    size = Size(thumbWidth, thumbHeight),
                                    cornerRadius = CornerRadius(thumbWidth / 2f, thumbWidth / 2f)
                                )
                            }
                        }
                        .verticalFadingEdge(contentScrollState, edgeHeight = 14.dp)
                        .verticalScroll(contentScrollState)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = if (isContentScrollable) 8.dp else 0.dp)
                    ) {
                    // 1. Target phrase (bold highlight at top, full text)
                    Text(
                        text = item.translatedText,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            lineHeight = 22.sp,
                            color = Color.White
                        )
                    )

                    // 2. Original phrase below with flag
                    if (item.originalText.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        val originalDisplay = if (sourceInfo != null) {
                            "${sourceInfo.flagEmoji} ${item.originalText}"
                        } else {
                            item.originalText
                        }
                        Text(
                            text = originalDisplay,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = Color.White.copy(alpha = 0.68f),
                                fontSize = 13.5.sp,
                                lineHeight = 19.sp
                            )
                        )
                    }

                    // 3. Full phonetic pronunciation below in small italic
                    Spacer(modifier = Modifier.height(6.dp))
                    when {
                        !item.pronunciation.isNullOrBlank() -> {
                            Column {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    modifier = Modifier.testTag("history_pronunciation_text_${item.databaseId}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.RecordVoiceOver,
                                        contentDescription = "Pronúncia simplificada",
                                        tint = tokens.accentBlue,
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = item.pronunciation,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontStyle = FontStyle.Italic,
                                            fontSize = 12.5.sp,
                                            lineHeight = 18.sp,
                                            color = Color.White.copy(alpha = 0.72f)
                                        )
                                    )
                                }

                                if (pronunciationStatus is PronunciationStatus.Loading) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.testTag("history_pronunciation_loading_${item.databaseId}")
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(11.dp),
                                            strokeWidth = 1.5.dp,
                                            color = tokens.accentBlue
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Refinando com IA…",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontStyle = FontStyle.Italic,
                                                fontSize = 11.sp,
                                                color = tokens.accentBlue.copy(alpha = 0.85f)
                                            )
                                        )
                                    }
                                } else if (pronunciationStatus is PronunciationStatus.OfflineFallback) {
                                    Box(
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(role = Role.Button) {
                                                onRetryPronunciation(item)
                                            }
                                            .testTag("history_refine_ai_${item.databaseId}"),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = tokens.accentBlue.copy(alpha = 0.12f),
                                            border = BorderStroke(0.5.dp, tokens.accentBlue.copy(alpha = 0.3f))
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Refresh,
                                                    contentDescription = "Refinar pronúncia com IA",
                                                    tint = tokens.accentBlue,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    text = pronunciationStatus.message,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 11.sp,
                                                        color = tokens.accentBlue
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        pronunciationStatus is PronunciationStatus.Loading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.testTag("history_pronunciation_loading_${item.databaseId}")
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 1.5.dp,
                                    color = tokens.accentBlue
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Gerando pronúncia com IA…",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontStyle = FontStyle.Italic,
                                        fontSize = 12.sp,
                                        color = Color.White.copy(alpha = 0.55f)
                                    )
                                )
                            }
                        }
                        pronunciationStatus is PronunciationStatus.Error -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button) {
                                        onRetryPronunciation(item)
                                    }
                                    .padding(vertical = 2.dp)
                                    .testTag("history_retry_pronunciation_${item.databaseId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Tentar gerar pronúncia novamente",
                                    tint = Color(0xFFFF9F0A),
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "${pronunciationStatus.message} Toque para tentar novamente",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 11.5.sp,
                                        color = Color(0xFFFF9F0A)
                                    )
                                )
                            }
                        }
                        item.databaseId > 0 -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.RecordVoiceOver,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.35f),
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "Preparando pronúncia…",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontStyle = FontStyle.Italic,
                                        fontSize = 12.sp,
                                        color = Color.White.copy(alpha = 0.45f)
                                    )
                                )
                            }
                        }
                    }
                    }
                }

                // Prominent circular speaker CTA (matches reference study card)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) {
                            onSpeakItem(item.translatedText, item.targetLanguage)
                        }
                        .testTag("history_speak_${item.databaseId}"),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = tokens.speakerCircleColor,
                        border = tokens.speakerCircleBorder,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Ouvir tradução",
                                tint = tokens.accentBlue,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }
        }
        }
    }
}
