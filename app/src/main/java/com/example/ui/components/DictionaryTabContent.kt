package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.dictionary.DictionaryCategoryFilter
import com.example.data.dictionary.DictionaryPhraseItem
import com.example.data.dictionary.PhraseCategory
import com.example.data.dictionary.normalizeForSearch
import com.example.data.model.AvailableLanguages
import com.example.data.model.SupportedLanguage
import com.example.ui.theme.AppleBlue

@Composable
fun DictionaryTabContent(
    phrases: List<DictionaryPhraseItem>,
    searchQuery: String,
    activeSourceLanguage: String,
    activeTargetLanguage: String,
    isTranslatingOffline: Boolean,
    notice: String?,
    onClearSearch: () -> Unit,
    onSpeakItem: (String, String) -> Unit,
    onToggleSavePhrase: (DictionaryPhraseItem) -> Unit,
    onDeleteCustomPhrase: (Long) -> Unit = {},
    onOpenSourcePicker: () -> Unit = {},
    onOpenTargetPicker: () -> Unit = {},
    onSwapLanguages: () -> Unit = {},
    onCategoryHorizontalInteractionChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf<DictionaryCategoryFilter>(DictionaryCategoryFilter.All) }
    val dictionaryListState = rememberLazyListState()
    val categoryRowState = rememberLazyListState()
    var isCategoryDragging by remember { mutableStateOf(false) }
    LaunchedEffect(categoryRowState.interactionSource) {
        categoryRowState.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> isCategoryDragging = true
                is DragInteraction.Stop,
                is DragInteraction.Cancel -> isCategoryDragging = false
            }
        }
    }
    val currentOnCategoryInteractionChanged by rememberUpdatedState(onCategoryHorizontalInteractionChanged)
    val isCategoryScrollActive = isCategoryDragging || categoryRowState.isScrollInProgress
    LaunchedEffect(isCategoryScrollActive) {
        currentOnCategoryInteractionChanged(isCategoryScrollActive)
    }
    DisposableEffect(Unit) {
        onDispose { currentOnCategoryInteractionChanged(false) }
    }
    val categoryNestedScrollBlocker = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                return if (source == NestedScrollSource.UserInput && available.x != 0f) {
                    Offset(x = available.x, y = 0f)
                } else {
                    Offset.Zero
                }
            }

            override suspend fun onPostFling(
                consumed: Velocity,
                available: Velocity
            ): Velocity {
                return Velocity(x = available.x, y = 0f)
            }
        }
    }
    val tokens = LocalHistoryVisualTokens.current
    val normalizedQuery = remember(searchQuery) { searchQuery.normalizeForSearch() }

    val sourceInfo = remember(activeSourceLanguage) { AvailableLanguages.find(activeSourceLanguage) }
    val targetInfo = remember(activeTargetLanguage) { AvailableLanguages.find(activeTargetLanguage) }
    val userAddedCount = remember(phrases) { phrases.count { it.isUserAdded } }

    LaunchedEffect(userAddedCount) {
        if (userAddedCount == 0 && selectedCategory == DictionaryCategoryFilter.UserAdded) {
            selectedCategory = DictionaryCategoryFilter.All
        }
    }

    LaunchedEffect(selectedCategory) {
        dictionaryListState.scrollToItem(0)
    }

    val filteredPhrases = remember(phrases, selectedCategory, normalizedQuery) {
        phrases.filter { phrase ->
            val matchesCategory = when (val catFilter = selectedCategory) {
                DictionaryCategoryFilter.All -> true
                DictionaryCategoryFilter.Top20 -> phrase.isTop20
                DictionaryCategoryFilter.UserAdded -> phrase.isUserAdded
                is DictionaryCategoryFilter.ByCategory -> !phrase.isUserAdded && phrase.category == catFilter.category
            }
            matchesCategory && phrase.matchesQuery(normalizedQuery)
        }
    }
    val basePhraseKeys = remember(phrases) { phrases.map { it.id } }
    val entranceTracker = rememberHistoryEntranceTracker(
        scopeKey = "dictionary",
        baseKeys = basePhraseKeys
    )

    Column(modifier = modifier.fillMaxWidth()) {
        // Interactive subtle compact pair pill [🇧🇷 PT ⌄ ⇄ 🇺🇸 EN ⌄] + count
        var swapRotation by remember { mutableFloatStateOf(0f) }
        val animatedSwapRotation by animateFloatAsState(
            targetValue = swapRotation,
            animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
            label = "dict_swap_rotation"
        )
        val sourceInteraction = remember { MutableInteractionSource() }
        val targetInteraction = remember { MutableInteractionSource() }
        val swapInteraction = remember { MutableInteractionSource() }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.testTag("dictionary_language_pair_pill")
            ) {
                Surface(
                    shape = CircleShape,
                    color = tokens.pairPillBackground,
                    border = tokens.pairPillBorder ?: BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier
                        .matchParentSize()
                        .padding(vertical = 9.dp)
                ) {}

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    DictionaryCompactLanguageSegment(
                        language = sourceInfo,
                        roleDescription = "Idioma de origem do dicionário",
                        contentColor = Color.White.copy(alpha = 0.92f),
                        interactionSource = sourceInteraction,
                        testTag = "dictionary_source_lang_btn",
                        onClick = onOpenSourcePicker
                    )

                    Box(
                        modifier = Modifier
                            .testTag("dictionary_swap_languages_btn")
                            .defaultMinSize(minWidth = 40.dp, minHeight = 48.dp)
                            .semantics { contentDescription = "Inverter idiomas do dicionário" }
                            .clickable(
                                interactionSource = swapInteraction,
                                indication = null,
                                role = Role.Button
                            ) {
                                swapRotation += 180f
                                onSwapLanguages()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .indication(swapInteraction, ripple()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.SwapHoriz,
                                contentDescription = null,
                                tint = tokens.accentBlue,
                                modifier = Modifier
                                    .size(15.dp)
                                    .rotate(animatedSwapRotation)
                            )
                        }
                    }

                    DictionaryCompactLanguageSegment(
                        language = targetInfo,
                        roleDescription = "Idioma de destino do dicionário",
                        contentColor = Color.White.copy(alpha = 0.92f),
                        interactionSource = targetInteraction,
                        testTag = "dictionary_target_lang_btn",
                        onClick = onOpenTargetPicker
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = "${filteredPhrases.size} de ${phrases.size} frases • Top 20",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = Color.White.copy(alpha = 0.58f),
                    fontSize = 11.sp
                ),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Horizontal category filter chips (absorbs horizontal drag/fling so it never leaks to parent tab pager)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .nestedScroll(categoryNestedScrollBlocker)
        ) {
            LazyRow(
                state = categoryRowState,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dictionary_category_row")
            ) {
            item {
                DictionaryCategoryChip(
                    label = "Todas (${phrases.size})",
                    selected = selectedCategory == DictionaryCategoryFilter.All,
                    highlightGold = false,
                    testTag = "dictionary_cat_all",
                    onClick = { selectedCategory = DictionaryCategoryFilter.All }
                )
            }
            item {
                DictionaryCategoryChip(
                    label = "⭐ Top 20",
                    selected = selectedCategory == DictionaryCategoryFilter.Top20,
                    highlightGold = true,
                    testTag = "dictionary_cat_top20",
                    onClick = { selectedCategory = DictionaryCategoryFilter.Top20 }
                )
            }
            if (userAddedCount > 0) {
                item {
                    DictionaryCategoryChip(
                        label = "📌 Adicionadas ($userAddedCount)",
                        selected = selectedCategory == DictionaryCategoryFilter.UserAdded,
                        highlightGold = false,
                        testTag = "dictionary_cat_user_added",
                        onClick = { selectedCategory = DictionaryCategoryFilter.UserAdded }
                    )
                }
            }
            items(PhraseCategory.entries) { category ->
                DictionaryCategoryChip(
                    label = "${category.emoji} ${category.label}",
                    selected = selectedCategory == DictionaryCategoryFilter.ByCategory(category),
                    highlightGold = false,
                    testTag = "dictionary_cat_${category.name.lowercase()}",
                    onClick = { selectedCategory = DictionaryCategoryFilter.ByCategory(category) }
                )
            }
        }
        }

        if (isTranslatingOffline || !notice.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            val isNotice = !isTranslatingOffline && !notice.isNullOrBlank()
            val accent = if (isNotice) Color(0xFFFF9F0A) else tokens.accentBlue
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accent.copy(alpha = tokens.bannerBackgroundAlpha),
                border = BorderStroke(
                    1.dp,
                    accent.copy(alpha = if (isNotice) tokens.bannerBorderAlphaError else tokens.bannerBorderAlphaInfo)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    if (isTranslatingOffline) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 1.6.dp,
                            color = tokens.accentBlue
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Preparando frases offline para ${targetInfo.displayName}…",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tokens.accentBlue,
                                fontSize = 11.5.sp
                            )
                        )
                    } else if (!notice.isNullOrBlank()) {
                        Text(
                            text = notice,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color(0xFFFF9F0A),
                                fontSize = 11.5.sp
                            )
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (filteredPhrases.isEmpty()) {
            DictionaryEmptySearchState(
                searchQuery = searchQuery,
                onClearSearch = onClearSearch
            )
        } else {
            LazyColumn(
                state = dictionaryListState,
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalFadingEdge(dictionaryListState)
                    .testTag("dictionary_lazy_list")
            ) {
                items(
                    items = filteredPhrases,
                    key = { it.id }
                ) { phrase ->
                    AnimatedHistoryEntry(
                        itemKey = phrase.id,
                        shouldAnimateEntrance = entranceTracker.shouldAnimateEntrance(phrase.id),
                        onEntranceStarted = { entranceTracker.consumeEntrance(phrase.id) },
                        modifier = Modifier
                            .testTag("dictionary_animated_entry_${phrase.id}")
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
                        DictionaryPhraseCard(
                            phrase = phrase,
                            onSpeakItem = onSpeakItem,
                            onToggleSavePhrase = onToggleSavePhrase,
                            onDeleteCustomPhrase = onDeleteCustomPhrase
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DictionaryCategoryChip(
    label: String,
    selected: Boolean,
    highlightGold: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val tokens = LocalHistoryVisualTokens.current
    val activeColor = if (highlightGold) tokens.accentGold else tokens.accentBlue
    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag(testTag)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (selected) activeColor.copy(alpha = tokens.dictChipSelectedAlpha) else tokens.dictChipUnselectedColor,
            border = BorderStroke(
                width = 1.dp,
                color = if (selected) activeColor.copy(alpha = tokens.dictChipSelectedBorderAlpha) else tokens.chipUnselectedBorderColor
            )
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 12.sp,
                    color = if (selected) activeColor else Color.White.copy(alpha = 0.78f)
                ),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
    }
}

@Composable
private fun DictionaryPhraseCard(
    phrase: DictionaryPhraseItem,
    onSpeakItem: (String, String) -> Unit,
    onToggleSavePhrase: (DictionaryPhraseItem) -> Unit,
    onDeleteCustomPhrase: (Long) -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalHistoryVisualTokens.current
    val isKnownSource = !phrase.sourceLanguage.equals("auto", ignoreCase = true)
    val cardSourceInfo = remember(phrase.sourceLanguage) {
        if (isKnownSource) AvailableLanguages.find(phrase.sourceLanguage) else null
    }
    val cardTargetInfo = remember(phrase.targetLanguage) {
        AvailableLanguages.find(phrase.targetLanguage)
    }
    val sourceFlagPrefix = cardSourceInfo?.flagEmoji?.let { "$it " } ?: ""

    val cardBorder = when {
        phrase.isSaved -> if (tokens.isGlass) {
            tokens.cardBorderSaved
        } else {
            BorderStroke(1.dp, Color(0xFFFFD60A).copy(alpha = 0.4f))
        }
        phrase.isUserAdded -> tokens.cardBorderUserAdded
        phrase.isTop20 -> tokens.cardBorderTop20
        else -> tokens.cardBorderDefault
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (phrase.isSaved) tokens.cardContainerSaved else tokens.cardContainerDefault
        ),
        border = cardBorder,
        elevation = CardDefaults.cardElevation(defaultElevation = tokens.cardShadowElevation),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dictionary_card_${phrase.id}")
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    if (phrase.isUserAdded) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF30D158).copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "📌 Adicionada",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = Color(0xFF30D158),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = tokens.pairPillBackground,
                            border = tokens.pairPillBorder
                        ) {
                            Text(
                                text = "${cardSourceInfo?.flagEmoji ?: "🌐"} → ${cardTargetInfo.flagEmoji}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = tokens.accentBlue,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    } else {
                        if (phrase.isTop20) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = tokens.accentGold.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "⭐ Top #${phrase.rank}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = tokens.accentGold,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = tokens.pairPillBackground,
                            border = tokens.pairPillBorder
                        ) {
                            Text(
                                text = "${phrase.category.emoji} ${phrase.category.label}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = tokens.accentBlue,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            onToggleSavePhrase(phrase)
                            Toast.makeText(
                                context,
                                if (!phrase.isSaved) "Frase salva na aba Salvas!" else "Frase removida de Salvas",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("dictionary_save_${phrase.id}")
                    ) {
                        Icon(
                            imageVector = if (phrase.isSaved) Icons.Default.Star else Icons.Outlined.StarOutline,
                            contentDescription = if (phrase.isSaved) "Remover de Salvas" else "Salvar frase em Salvas",
                            tint = if (phrase.isSaved) tokens.accentGold else Color.White.copy(alpha = 0.58f),
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("Tradução", phrase.translatedText)
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(context, "Copiado para a área de transferência!", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("dictionary_copy_${phrase.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copiar tradução",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    if (phrase.isUserAdded && phrase.customDatabaseId > 0L) {
                        IconButton(
                            onClick = {
                                onDeleteCustomPhrase(phrase.customDatabaseId)
                                Toast.makeText(context, "Frase removida do Dicionário", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("dictionary_delete_${phrase.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Excluir do Dicionário",
                                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Text(
                        text = phrase.translatedText,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            lineHeight = 22.sp,
                            color = Color.White
                        )
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "${sourceFlagPrefix}${phrase.originalText}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color.White.copy(alpha = 0.68f),
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp
                        )
                    )

                    if (phrase.pronunciation.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.testTag("dictionary_pronunciation_${phrase.id}")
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
                                text = phrase.pronunciation,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontStyle = FontStyle.Italic,
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            )
                        }
                    } else if (phrase.isTranslatingOffline) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Traduzindo offline…",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontStyle = FontStyle.Italic,
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.45f)
                            )
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) {
                            onSpeakItem(phrase.translatedText, phrase.targetLanguage)
                        }
                        .testTag("dictionary_speak_${phrase.id}"),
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
                                contentDescription = "Ouvir frase",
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

@Composable
fun DictionaryEmptySearchState(
    searchQuery: String,
    onClearSearch: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(190.dp)
            .testTag("history_search_empty_state"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            Icon(
                imageVector = Icons.Default.SearchOff,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.4f),
                modifier = Modifier.size(38.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (searchQuery.isNotBlank()) {
                    "Nenhuma frase encontrada para \"$searchQuery\""
                } else {
                    "Nenhuma frase nesta categoria"
                },
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = Color.White.copy(alpha = 0.8f),
                    fontWeight = FontWeight.SemiBold
                ),
                textAlign = TextAlign.Center
            )
            if (searchQuery.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = onClearSearch,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("history_search_empty_clear")
                ) {
                    Text(
                        text = "Limpar busca",
                        color = AppleBlue,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun DictionaryCompactLanguageSegment(
    language: SupportedLanguage,
    roleDescription: String,
    contentColor: Color,
    interactionSource: MutableInteractionSource,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shortCode = language.baseCode.ifBlank { language.code.substringBefore('-') }.uppercase()

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .testTag(testTag)
            .semantics {
                contentDescription = "$roleDescription: ${language.displayName} (${language.code.uppercase()})"
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(CircleShape)
                .indication(interactionSource, ripple())
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = "${language.flagEmoji} $shortCode",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.3.sp,
                    color = contentColor
                )
            )
            Spacer(modifier = Modifier.width(1.dp))
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = contentColor.copy(alpha = 0.68f),
                modifier = Modifier.size(13.dp)
            )
        }
    }
}
