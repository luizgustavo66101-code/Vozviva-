package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.data.dictionary.PhrasebookCatalog
import com.example.data.input.DictationStatus
import com.example.data.mlkit.BilateralLanguageResolver
import com.example.data.model.AvailableLanguages
import com.example.data.model.ChatInputOrigin
import com.example.data.model.SupportedLanguage
import com.example.data.model.TextTranslationState
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.StatusGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val DefaultSuggestedPhraseIds = listOf("p006", "p017", "p016", "p008", "p019")

private fun resolveSuggestedPhrasesForLanguage(baseLanguageCode: String): List<String> {
    val base = baseLanguageCode.lowercase().substringBefore('-')
    if (base == "pt") {
        return listOf(
            "Olá, tudo bem?",
            "Muito obrigado!",
            "Por favor, quanto custa?",
            "Onde fica o banheiro?",
            "Com licença.",
            "Eu preciso de ajuda."
        )
    }
    val entryMap = PhrasebookCatalog.allEntries.associateBy { it.id }
    val greeting = entryMap["p001"]?.translations?.get(base)
    val howAreYou = entryMap["p004"]?.translations?.get(base)
    val combinedGreeting = listOfNotNull(greeting, howAreYou)
        .joinToString(" ")
        .takeIf { it.isNotBlank() }

    val catalogPhrases = DefaultSuggestedPhraseIds.mapNotNull { id ->
        entryMap[id]?.translations?.get(base)
    }

    val resolved = buildList {
        if (combinedGreeting != null) add(combinedGreeting)
        addAll(catalogPhrases)
    }
    return resolved.ifEmpty {
        listOf(
            "Hello, how are you?",
            "Thank you very much!",
            "How much does this cost?",
            "Where is the bathroom?",
            "Excuse me.",
            "I need help."
        )
    }
}

@Composable
fun TextTranslationView(
    state: TextTranslationState,
    latencyMs: Long? = null,
    isSpeakingTts: Boolean = false,
    isSaved: Boolean = false,
    onSourceTextChanged: (String, ChatInputOrigin) -> Unit,
    onSubmitText: () -> Unit = {},
    onSwapLanguages: () -> Unit,
    onSelectSourceLanguage: (String) -> Unit,
    onSelectTargetLanguage: (String) -> Unit,
    onOpenSourcePicker: () -> Unit,
    onOpenTargetPicker: () -> Unit,
    onClearText: () -> Unit,
    onSaveToHistory: () -> Unit,
    onSpeakTranslation: () -> Unit = {},
    onStopSpeaking: () -> Unit = {},
    onToggleChatDictation: () -> Unit = {},
    onOpenHistory: () -> Unit,
    onOpenDictionary: () -> Unit = onOpenHistory,
    onOpenSettings: () -> Unit = {},
    onComposerExpandedChanged: (Boolean) -> Unit = {},
    isNaturalizeTranslationEnabled: Boolean = true,
    isNetworkOnline: Boolean = true,
    onToggleNaturalizeTranslation: () -> Unit = {},
    onManualNaturalizeTranslation: () -> Unit = {},
    onExpandFullScreen: (() -> Unit)? = null,
    onOpenCamera: () -> Unit = {},
    onOpenGallery: () -> Unit = {},
    onPauseResumeDictation: () -> Unit = {},
    onFinishDictation: () -> Unit = {},
    onRequestTextReview: () -> Unit = {},
    onApplyReviewText: (String) -> Unit = {},
    onDismissReview: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val textToolbar = LocalTextToolbar.current
    val coroutineScope = rememberCoroutineScope()

    DisposableEffect(textToolbar) {
        onDispose { textToolbar.hide() }
    }

    var showSourceLangPicker by remember { mutableStateOf(false) }
    var showTargetLangPicker by remember { mutableStateOf(false) }
    var isCopiedRecently by remember { mutableStateOf(false) }
    var isSavedRecently by remember { mutableStateOf(false) }
    var swapRotation by remember { mutableFloatStateOf(0f) }
    var isComposerExpanded by remember { mutableStateOf(false) }
    var isPlusMenuExpanded by remember { mutableStateOf(false) }
    var compactLineCount by remember { mutableIntStateOf(1) }
    var showManualNaturalizeFeedback by remember { mutableStateOf(false) }
    val composerFocusRequester = remember { FocusRequester() }

    LaunchedEffect(state.manualNaturalizeEventId, state.isManualNaturalizeConfirmed) {
        if (state.manualNaturalizeEventId > 0L && state.isManualNaturalizeConfirmed) {
            showManualNaturalizeFeedback = true
            delay(2600L)
            showManualNaturalizeFeedback = false
        } else {
            showManualNaturalizeFeedback = false
        }
    }

    LaunchedEffect(isComposerExpanded) {
        onComposerExpandedChanged(isComposerExpanded)
    }

    LaunchedEffect(state.isProcessingImage) {
        if (state.isProcessingImage) {
            isComposerExpanded = false
        }
    }

    BackHandler(enabled = isComposerExpanded) {
        textToolbar.hide()
        isComposerExpanded = false
    }

    var textFieldValue by remember {
        mutableStateOf(
            TextFieldValue(
                text = state.sourceText,
                selection = TextRange(state.sourceText.length)
            )
        )
    }
    LaunchedEffect(state.sourceText) {
        if (textFieldValue.text != state.sourceText) {
            textFieldValue = TextFieldValue(
                text = state.sourceText,
                selection = TextRange(state.sourceText.length)
            )
        }
    }

    val isAutoDetectActive = BilateralLanguageResolver.isAutoDetect(state.sourceLanguage)
    val sourceLang = AvailableLanguages.find(state.sourceLanguage)
    val detectedLangInfo = state.detectedSourceLanguage?.let { AvailableLanguages.find(it) }
    val targetLang = AvailableLanguages.find(state.targetLanguage)
    val suggestedBaseCode = when {
        isAutoDetectActive && detectedLangInfo != null -> detectedLangInfo.baseCode
        isAutoDetectActive -> BilateralLanguageResolver.resolveInitialPair().anchorLanguage.substringBefore('-')
        else -> sourceLang.baseCode
    }
    val suggestedPhrases = remember(suggestedBaseCode) {
        resolveSuggestedPhrasesForLanguage(suggestedBaseCode)
    }
    val suggestedRowState = rememberLazyListState()
    val outputScrollState = rememberScrollState()

    Column(
        modifier = modifier
            .testTag("text_translation_view")
            .fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(
            visible = !isComposerExpanded,
            enter = fadeIn(tween(180)) + expandVertically(tween(220, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(220, easing = FastOutSlowInEasing)),
            modifier = if (!isComposerExpanded) {
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
            } else {
                Modifier.fillMaxWidth()
            }
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
        // 1. Subtle Apple Translate-style language pill in top-left outside the card: [🇺🇸 EN ⌄ ⇄ 🇪🇸 ES ⌄]
        val sourceInteraction = remember { MutableInteractionSource() }
        val targetInteraction = remember { MutableInteractionSource() }
        val swapInteraction = remember { MutableInteractionSource() }
        val animatedSwapRotation by animateFloatAsState(
            targetValue = swapRotation,
            animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
            label = "swap_rotation"
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.testTag("chat_compact_language_pills")
            ) {
                    // Visual small subtle pill (~30dp height) behind 48dp accessible touch targets
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                        modifier = Modifier
                            .matchParentSize()
                            .padding(vertical = 9.dp)
                    ) {}

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        ChatCompactLanguageSegment(
                            language = sourceLang,
                            roleDescription = "Idioma de origem",
                            contentColor = Color.White.copy(alpha = 0.90f),
                            interactionSource = sourceInteraction,
                            testTag = "btn_source_lang",
                            overrideShortLabel = if (isAutoDetectActive) {
                                detectedLangInfo?.baseCode?.uppercase()?.let { "🌐 $it" } ?: "🌐 AUTO"
                            } else {
                                null
                            },
                            overrideContentDescription = if (isAutoDetectActive) {
                                if (detectedLangInfo != null) {
                                    "Idioma de origem: Detecção automática (${detectedLangInfo.displayName})"
                                } else {
                                    "Idioma de origem: Detecção automática"
                                }
                            } else {
                                null
                            },
                            onClick = onOpenSourcePicker
                        )

                        Box(
                            modifier = Modifier
                                .testTag("btn_swap_languages")
                                .defaultMinSize(minWidth = 40.dp, minHeight = 48.dp)
                                .semantics { contentDescription = "Inverter idiomas" }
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
                                    tint = AppleBlue.copy(alpha = 0.85f),
                                    modifier = Modifier
                                        .size(15.dp)
                                        .rotate(animatedSwapRotation)
                                )
                            }
                        }

                        ChatCompactLanguageSegment(
                            language = targetLang,
                            roleDescription = "Idioma de destino",
                            contentColor = Color.White.copy(alpha = 0.90f),
                            interactionSource = targetInteraction,
                            testTag = "btn_target_lang",
                            onClick = onOpenTargetPicker
                        )
                }
            }

            if (state.isDownloadingModel) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .testTag("chat_model_downloading_badge")
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(11.dp),
                        strokeWidth = 1.8.dp,
                        color = AppleBlue
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Baixando…",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = AppleBlue,
                            fontSize = 11.sp
                        )
                    )
                }
            }
        }

        // 3. Large Primary Translation Output Card (maximizes viewport area for short and long translations)
        var autoFollowOutput by remember { mutableStateOf(true) }
        var isDraggingOutput by remember { mutableStateOf(false) }

        LaunchedEffect(outputScrollState.interactionSource) {
            outputScrollState.interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is DragInteraction.Start -> isDraggingOutput = true
                    is DragInteraction.Stop,
                    is DragInteraction.Cancel -> isDraggingOutput = false
                }
            }
        }

        LaunchedEffect(outputScrollState) {
            snapshotFlow { Triple(isDraggingOutput, outputScrollState.value, outputScrollState.maxValue) }
                .collect { (dragging, value, maxVal) ->
                    if (dragging || outputScrollState.isScrollInProgress) {
                        autoFollowOutput = (maxVal - value) <= 24
                    }
                }
        }

        LaunchedEffect(state.translatedText, outputScrollState.maxValue, autoFollowOutput, isDraggingOutput) {
            if (state.translatedText.isBlank()) {
                autoFollowOutput = true
                if (outputScrollState.value != 0) {
                    outputScrollState.scrollTo(0)
                }
            } else if (autoFollowOutput && !isDraggingOutput && outputScrollState.maxValue > outputScrollState.value) {
                outputScrollState.animateScrollTo(
                    value = outputScrollState.maxValue,
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)
                )
            }
        }

        val cardBorderColor by animateColorAsState(
            targetValue = if (showManualNaturalizeFeedback) {
                Color(0xFF5AC8FA).copy(alpha = 0.85f)
            } else {
                AppleBlue.copy(alpha = 0.22f)
            },
            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
            label = "chat_card_naturalize_border"
        )
        val cardContainerColor by animateColorAsState(
            targetValue = if (showManualNaturalizeFeedback) {
                Color(0xFF0A172C)
            } else {
                Color(0xFF060E1C)
            },
            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
            label = "chat_card_naturalize_bg"
        )

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = cardContainerColor,
            border = BorderStroke(1.dp, cardBorderColor),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(bottom = 8.dp)
                .testTag("chat_translation_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                val isBusy = state.isTranslating || state.isNaturalizing || state.isProcessingImage
                val hasHeaderContent = isBusy || latencyMs != null || state.translatedText.isNotBlank()

                if (hasHeaderContent) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(11.dp),
                                    strokeWidth = 1.6.dp,
                                    color = AppleBlue
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TranslationLatencyBadge(
                                latencyMs = latencyMs,
                                isTranslating = isBusy,
                                modifier = Modifier.padding(end = 2.dp)
                            )

                            if (state.translatedText.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        if (isSpeakingTts) onStopSpeaking() else onSpeakTranslation()
                                    },
                                    modifier = Modifier
                                        .testTag("btn_speak_chat_translation")
                                        .size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSpeakingTts) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = if (isSpeakingTts) "Parar leitura" else "Ouvir tradução",
                                        tint = if (isSpeakingTts) AppleBlue else Color.White.copy(alpha = 0.78f),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        onSaveToHistory()
                                        isSavedRecently = true
                                        coroutineScope.launch {
                                            delay(1500)
                                            isSavedRecently = false
                                        }
                                    },
                                    modifier = Modifier
                                        .testTag("btn_save_translation")
                                        .size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            isSavedRecently -> Icons.Filled.Check
                                            isSaved -> Icons.Filled.Star
                                            else -> Icons.Outlined.StarOutline
                                        },
                                        contentDescription = "Salvar no histórico",
                                        tint = when {
                                            isSavedRecently -> StatusGreen
                                            isSaved -> Color(0xFFFFD60A)
                                            else -> Color.White.copy(alpha = 0.78f)
                                        },
                                        modifier = Modifier.size(19.dp)
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        val clip = ClipData.newPlainText("Tradução", state.translatedText)
                                        clipboard?.setPrimaryClip(clip)
                                        isCopiedRecently = true
                                        coroutineScope.launch {
                                            delay(1500)
                                            isCopiedRecently = false
                                        }
                                    },
                                    modifier = Modifier
                                        .testTag("btn_copy_translation")
                                        .size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isCopiedRecently) Icons.Filled.Check else Icons.Default.ContentCopy,
                                        contentDescription = "Copiar tradução",
                                        tint = if (isCopiedRecently) StatusGreen else Color.White.copy(alpha = 0.78f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                if (onExpandFullScreen != null) {
                                    IconButton(
                                        onClick = {
                                            textToolbar.hide()
                                            focusManager.clearFocus(force = true)
                                            keyboardController?.hide()
                                            onExpandFullScreen()
                                        },
                                        modifier = Modifier
                                            .testTag("btn_expand_chat_translation")
                                            .size(38.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.OpenInFull,
                                            contentDescription = stringResource(R.string.fullscreen_display_open_desc),
                                            tint = Color.White.copy(alpha = 0.78f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(
                        color = Color.White.copy(alpha = 0.08f),
                        modifier = Modifier.padding(top = 6.dp, bottom = 8.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .drawWithContent {
                            drawContent()
                            if (outputScrollState.maxValue > 0 && size.height > 0f) {
                                val viewportHeight = size.height
                                val totalContentHeight = viewportHeight + outputScrollState.maxValue
                                val thumbHeight = (viewportHeight * (viewportHeight / totalContentHeight))
                                    .coerceIn(24.dp.toPx(), viewportHeight * 0.85f)
                                val availableTrack = (viewportHeight - thumbHeight).coerceAtLeast(1f)
                                val fraction = (outputScrollState.value.toFloat() / outputScrollState.maxValue.toFloat())
                                    .coerceIn(0f, 1f)
                                val thumbTop = availableTrack * fraction
                                val thumbWidth = 3.dp.toPx()
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.28f),
                                    topLeft = Offset(size.width - thumbWidth, thumbTop),
                                    size = Size(thumbWidth, thumbHeight),
                                    cornerRadius = CornerRadius(thumbWidth / 2f, thumbWidth / 2f)
                                )
                            }
                        }
                        .verticalScroll(outputScrollState)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = if (outputScrollState.maxValue > 0) 8.dp else 0.dp)
                    ) {
                        AnimatedVisibility(
                            visible = state.isAwaitingLongTextConfirmation,
                            enter = fadeIn(tween(150)) + expandVertically(),
                            exit = fadeOut(tween(120)) + shrinkVertically()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = AppleBlue.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, AppleBlue.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = if (state.translatedText.isNotBlank()) 12.dp else 0.dp)
                                    .testTag("chat_long_text_review_notice")
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                                    Text(
                                        text = stringResource(R.string.chat_long_text_review_title, state.sourceText.length),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            color = AppleBlue,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = stringResource(R.string.chat_long_text_review_desc),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = Color.White.copy(alpha = 0.85f),
                                            fontSize = 12.5.sp,
                                            lineHeight = 18.sp
                                        )
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = state.isProcessingImage && !state.imageProcessingStatus.isNullOrBlank(),
                            enter = fadeIn(tween(150)) + expandVertically(),
                            exit = fadeOut(tween(150)) + shrinkVertically()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp)
                                    .testTag("chat_image_processing_banner")
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.PhotoCamera,
                                        contentDescription = null,
                                        tint = AppleBlue,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = state.imageProcessingStatus.orEmpty(),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = AppleBlue,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp
                                        )
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    color = AppleBlue,
                                    trackColor = Color.White.copy(alpha = 0.12f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(2.dp)
                                        .clip(CircleShape)
                                )
                            }
                        }

                        if (state.translatedText.isBlank()) {
                            if (!state.isAwaitingLongTextConfirmation) {
                                val isImageFailureEmpty = !state.isProcessingImage &&
                                    !state.isTranslating &&
                                    state.lastInputOrigin == ChatInputOrigin.IMAGE_OCR &&
                                    !state.errorMessage.isNullOrBlank()
                                Text(
                                    text = when {
                                        state.isProcessingImage -> state.imageProcessingStatus
                                            ?: stringResource(R.string.chat_image_reading)
                                        state.isTranslating -> "Traduzindo localmente..."
                                        isImageFailureEmpty -> stringResource(R.string.chat_image_empty_result_title)
                                        else -> "A tradução em tempo real aparecerá aqui..."
                                    },
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        color = Color.White.copy(alpha = if (isImageFailureEmpty) 0.78f else 0.52f),
                                        fontSize = 15.5.sp,
                                        fontStyle = if (isImageFailureEmpty) FontStyle.Normal else FontStyle.Italic,
                                        lineHeight = 22.sp
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = if (isImageFailureEmpty) {
                                        stringResource(R.string.chat_image_empty_result_hint)
                                    } else {
                                        "Digite na barra abaixo ou toque no microfone para ditar."
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = Color.White.copy(alpha = if (isImageFailureEmpty) 0.56f else 0.36f),
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            val (outputFontSize, outputLineHeight) = when {
                                state.translatedText.length > 280 -> 15.sp to 21.sp
                                state.translatedText.length > 120 -> 16.5.sp to 23.sp
                                else -> 19.sp to 26.sp
                            }
                            if (state.sourceText.isBlank() && state.lastOriginalText.isNotBlank()) {
                                Text(
                                    text = state.lastOriginalText,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = Color.White.copy(alpha = 0.50f),
                                        fontSize = 12.5.sp,
                                        lineHeight = 17.sp
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 6.dp)
                                        .testTag("chat_submitted_original_text")
                                )
                            }

                            AnimatedContent(
                                targetState = state.manualNaturalizeEventId,
                                transitionSpec = {
                                    (fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                                        slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 6 })
                                        .togetherWith(
                                            fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                                                slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { -it / 8 }
                                        )
                                },
                                label = "manual_naturalize_text_transition"
                            ) { _ ->
                                Text(
                                    text = state.translatedText,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = outputFontSize,
                                        lineHeight = outputLineHeight
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("translated_text_output")
                                )
                            }

                            AnimatedVisibility(
                                visible = showManualNaturalizeFeedback && !isCopiedRecently && !isSavedRecently,
                                enter = fadeIn(tween(220)) + expandVertically(tween(220)),
                                exit = fadeOut(tween(280)) + shrinkVertically(tween(220))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .padding(top = 10.dp)
                                        .testTag("chat_manual_naturalize_confirmation")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = Color(0xFF5AC8FA),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.chat_manual_naturalize_confirmed),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = Color(0xFF5AC8FA),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                }
                            }

                            if (isCopiedRecently) {
                                Text(
                                    text = "✓ Copiado para a área de transferência",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = StatusGreen,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    modifier = Modifier.padding(top = 10.dp)
                                )
                            } else if (isSavedRecently) {
                                Text(
                                    text = "✓ Salvo no Histórico",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = StatusGreen,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    modifier = Modifier.padding(top = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
            }
        }

        // 4. Error Notice if any
        if (state.errorMessage != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Text(
                    text = state.errorMessage,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        // 5 & 6. Suggested Phrases Header + Horizontal Chips (collapses while typing/dictating so the card expands)
        AnimatedVisibility(
            visible = state.sourceText.isBlank() && state.dictationStatus == DictationStatus.IDLE,
            enter = fadeIn(tween(180)) + expandVertically(),
            exit = fadeOut(tween(150)) + shrinkVertically()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button, onClick = onOpenDictionary)
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .testTag("chat_suggested_phrases_link")
                    ) {
                        Text(
                            text = "Frases Sugeridas",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Abrir Dicionário de frases",
                            tint = AppleBlue,
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button, onClick = onOpenHistory)
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                            .testTag("text_mode_btn_history")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = null,
                            tint = AppleBlue,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Histórico",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = AppleBlue,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp
                            )
                        )
                    }
                }

                LazyRow(
                    state = suggestedRowState,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .testTag("chat_suggested_phrases_row")
                ) {
                    itemsIndexed(suggestedPhrases) { index, phrase ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFF101622),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable {
                                    textToolbar.hide()
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                    onSourceTextChanged(phrase, ChatInputOrigin.TYPED)
                                }
                                .testTag("chat_suggested_chip_$index")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                Text(
                                    text = phrase,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = Color.White.copy(alpha = 0.9f),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Single shared BasicTextField instance moved cleanly between compact and expanded states
        val currentState by rememberUpdatedState(state)
        val currentSourceLang by rememberUpdatedState(sourceLang)
        val currentIsAutoDetect by rememberUpdatedState(isAutoDetectActive)
        val sharedTextField = remember {
            movableContentOf<Boolean> { expandedMode ->
                val latestState = currentState
                val latestSourceLang = currentSourceLang
                val latestIsAutoDetect = currentIsAutoDetect
                BasicTextField(
                    value = textFieldValue,
                    onValueChange = { newValue ->
                        val textChanged = newValue.text != textFieldValue.text
                        textFieldValue = newValue
                        if (textChanged && newValue.text != latestState.sourceText) {
                            onSourceTextChanged(newValue.text, ChatInputOrigin.TYPED)
                        }
                    },
                    onTextLayout = { layoutResult ->
                        if (!expandedMode) {
                            compactLineCount = layoutResult.lineCount
                        }
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.1).sp,
                        color = Color.White,
                        fontSize = if (expandedMode) 16.sp else 15.sp,
                        lineHeight = if (expandedMode) 23.sp else 20.sp
                    ),
                    cursorBrush = SolidColor(AppleBlue),
                    keyboardOptions = KeyboardOptions(
                        imeAction = if (expandedMode) ImeAction.Default else ImeAction.Send
                    ),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            textToolbar.hide()
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            if (latestState.sourceText.isNotBlank()) {
                                isComposerExpanded = false
                                onSubmitText()
                            }
                        }
                    ),
                    maxLines = if (expandedMode) Int.MAX_VALUE else 5,
                    modifier = Modifier
                        .then(
                            if (expandedMode) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
                        )
                        .focusRequester(composerFocusRequester)
                        .testTag("input_source_text"),
                    decorationBox = { innerTextField ->
                        if (textFieldValue.text.isEmpty()) {
                            Text(
                                text = when {
                                    latestState.isDictating && latestIsAutoDetect -> "Ouvindo automaticamente…"
                                    latestState.isDictating -> "Ouvindo em ${latestSourceLang.displayName}…"
                                    latestIsAutoDetect -> "Digite em qualquer idioma..."
                                    else -> "Digite em ${latestSourceLang.displayName}..."
                                },
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    color = if (latestState.isDictating) {
                                        StatusGreen.copy(alpha = 0.85f)
                                    } else {
                                        Color.White.copy(alpha = 0.42f)
                                    },
                                    fontSize = if (expandedMode) 16.sp else 15.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        innerTextField()
                    }
                )
            }
        }

        // 7. Bottom Chat Composer Bar / Expanded Editor (Single source state & shared buttons)
        val hasTextToSend = state.sourceText.isNotBlank()
        val showExpandButton = state.sourceText.isNotBlank() && compactLineCount >= 3

        val plusMenuButton: @Composable () -> Unit = {
            Box {
                IconButton(
                    onClick = {
                        textToolbar.hide()
                        isPlusMenuExpanded = true
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_composer_plus_menu")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.chat_composer_plus_desc),
                        tint = Color.White.copy(alpha = 0.84f),
                        modifier = Modifier.size(22.dp)
                    )
                }

                DropdownMenu(
                    expanded = isPlusMenuExpanded,
                    onDismissRequest = { isPlusMenuExpanded = false },
                    containerColor = Color(0xFF141923),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier
                        .widthIn(min = 256.dp, max = 310.dp)
                        .testTag("chat_composer_plus_menu")
                ) {
                    DropdownMenuItem(
                        text = {
                            Column(modifier = Modifier.padding(vertical = 2.dp)) {
                                Text(
                                    text = stringResource(R.string.chat_menu_camera_label),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                                Spacer(modifier = Modifier.height(1.dp))
                                Text(
                                    text = stringResource(R.string.chat_menu_camera_desc),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = Color.White.copy(alpha = 0.62f),
                                        fontSize = 11.sp
                                    )
                                )
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.PhotoCamera,
                                contentDescription = null,
                                tint = AppleBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        onClick = {
                            isPlusMenuExpanded = false
                            isComposerExpanded = false
                            textToolbar.hide()
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            onOpenCamera()
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("menu_item_camera")
                    )

                    HorizontalDivider(
                        color = Color.White.copy(alpha = 0.08f),
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )

                    DropdownMenuItem(
                        text = {
                            Column(modifier = Modifier.padding(vertical = 2.dp)) {
                                Text(
                                    text = stringResource(R.string.chat_menu_gallery_label),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                                Spacer(modifier = Modifier.height(1.dp))
                                Text(
                                    text = stringResource(R.string.chat_menu_gallery_desc),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = Color.White.copy(alpha = 0.62f),
                                        fontSize = 11.sp
                                    )
                                )
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.PhotoLibrary,
                                contentDescription = null,
                                tint = Color(0xFF5AC8FA),
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        onClick = {
                            isPlusMenuExpanded = false
                            isComposerExpanded = false
                            textToolbar.hide()
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            onOpenGallery()
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("menu_item_gallery")
                    )

                    HorizontalDivider(
                        color = Color.White.copy(alpha = 0.08f),
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )

                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.chat_menu_paste_label),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.ContentPaste,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        onClick = {
                            isPlusMenuExpanded = false
                            textToolbar.hide()
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val pastedText = clipboard?.primaryClip?.getItemAt(0)?.text?.toString()
                            if (!pastedText.isNullOrBlank()) {
                                onSourceTextChanged(pastedText, ChatInputOrigin.PASTED)
                            } else {
                                Toast.makeText(context, "Área de transferência vazia", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("menu_item_paste")
                    )

                    HorizontalDivider(
                        color = Color.White.copy(alpha = 0.08f),
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )

                    DropdownMenuItem(
                        text = {
                            Column(modifier = Modifier.padding(vertical = 2.dp)) {
                                Text(
                                    text = stringResource(R.string.chat_menu_naturalize_label),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = when {
                                        !isNetworkOnline ->
                                            stringResource(R.string.chat_menu_naturalize_offline_desc)
                                        isNaturalizeTranslationEnabled ->
                                            stringResource(R.string.chat_menu_naturalize_online_desc)
                                        else ->
                                            stringResource(R.string.chat_menu_naturalize_manual_desc)
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = when {
                                            !isNetworkOnline -> Color(0xFFFF9F0A)
                                            !isNaturalizeTranslationEnabled -> Color(0xFF5AC8FA)
                                            else -> Color.White.copy(alpha = 0.65f)
                                        },
                                        fontSize = 11.5.sp,
                                        lineHeight = 15.sp
                                    )
                                )
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = when {
                                    isNetworkOnline && isNaturalizeTranslationEnabled -> AppleBlue
                                    isNetworkOnline -> Color(0xFF5AC8FA)
                                    else -> Color.White.copy(alpha = 0.6f)
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        trailingIcon = {
                            Switch(
                                checked = isNaturalizeTranslationEnabled,
                                onCheckedChange = { onToggleNaturalizeTranslation() },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = AppleBlue,
                                    uncheckedThumbColor = Color.White.copy(alpha = 0.7f),
                                    uncheckedTrackColor = Color.White.copy(alpha = 0.16f)
                                ),
                                modifier = Modifier.testTag("menu_item_naturalize_switch")
                            )
                        },
                        onClick = {
                            if (isNaturalizeTranslationEnabled) {
                                onToggleNaturalizeTranslation()
                            } else {
                                isPlusMenuExpanded = false
                                onManualNaturalizeTranslation()
                            }
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 56.dp)
                            .testTag("menu_item_naturalize")
                    )
                }
            }
        }

        val clearButton: @Composable () -> Unit = {
            AnimatedVisibility(
                visible = state.sourceText.isNotEmpty(),
                enter = fadeIn(tween(150)) + expandHorizontally(
                    animationSpec = tween(180, easing = FastOutSlowInEasing),
                    expandFrom = Alignment.End
                ),
                exit = fadeOut(tween(120)) + shrinkHorizontally(
                    animationSpec = tween(160, easing = FastOutSlowInEasing),
                    shrinkTowards = Alignment.End
                )
            ) {
                IconButton(
                    onClick = {
                        textToolbar.hide()
                        onClearText()
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("btn_clear_text")
                ) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = "Limpar texto",
                        tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        val micBgColor by animateColorAsState(
            targetValue = if (state.isDictating) StatusGreen else Color.Transparent,
            animationSpec = tween(200),
            label = "chat_mic_bg"
        )
        val micIconTint by animateColorAsState(
            targetValue = if (state.isDictating) Color.White else Color.White.copy(alpha = 0.82f),
            animationSpec = tween(200),
            label = "chat_mic_tint"
        )
        val dictatingScale = if (state.isDictating) {
            val pulse = rememberInfiniteTransition(label = "chat_mic_pulse")
            val animatedScale by pulse.animateFloat(
                initialValue = 1f,
                targetValue = 1.09f,
                animationSpec = infiniteRepeatable(
                    animation = tween(550, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "mic_scale"
            )
            animatedScale
        } else {
            1f
        }

        val micButton: @Composable () -> Unit = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .testTag("chat_mic_dictation_button")
                    .clip(CircleShape)
                    .clickable(role = Role.Button) {
                        textToolbar.hide()
                        focusManager.clearFocus(force = true)
                        keyboardController?.hide()
                        onToggleChatDictation()
                    },
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = micBgColor,
                    modifier = Modifier
                        .size(42.dp)
                        .scale(dictatingScale)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (state.isDictating) Icons.Default.Stop else Icons.Outlined.Mic,
                            contentDescription = if (state.isDictating) "Parar ditado" else "Ditar texto",
                            tint = micIconTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        val sendButton: @Composable () -> Unit = {
            AnimatedVisibility(
                visible = hasTextToSend,
                enter = fadeIn(tween(180)) + expandHorizontally(
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    expandFrom = Alignment.End
                ) + scaleIn(
                    initialScale = 0.72f,
                    animationSpec = tween(220, easing = FastOutSlowInEasing)
                ),
                exit = fadeOut(tween(150)) + shrinkHorizontally(
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    shrinkTowards = Alignment.End
                ) + scaleOut(
                    targetScale = 0.72f,
                    animationSpec = tween(150)
                )
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("chat_send_button")
                            .clip(CircleShape)
                            .clickable(role = Role.Button) {
                                textToolbar.hide()
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                                isComposerExpanded = false
                                onSubmitText()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = AppleBlue,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.ArrowUpward,
                                    contentDescription = if (state.isAwaitingLongTextConfirmation) {
                                        "Confirmar e traduzir texto longo"
                                    } else {
                                        "Enviar texto"
                                    },
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        val showReviewChip = state.sourceText.trim().length >= 3 &&
            state.dictationStatus != DictationStatus.LISTENING

        if (!isComposerExpanded) {
            SmartInputDictationBanner(
                status = state.dictationStatus,
                tagPrefix = "chat",
                onPauseOrResume = onPauseResumeDictation,
                onFinish = onFinishDictation
            )
            SmartInputReviewCard(
                reviewState = state.reviewState,
                tagPrefix = "chat",
                onApplyCorrected = onApplyReviewText,
                onApplyReformulated = onApplyReviewText,
                onDismiss = onDismissReview
            )
        }

        Surface(
            shape = RoundedCornerShape(if (isComposerExpanded) 22.dp else 28.dp),
            color = Color(0xFF0E1624),
            border = BorderStroke(
                width = 1.dp,
                color = when {
                    state.isDictating -> StatusGreen.copy(alpha = 0.6f)
                    state.dictationStatus == DictationStatus.PAUSED -> Color(0xFF5AC8FA).copy(alpha = 0.65f)
                    state.isAwaitingLongTextConfirmation -> AppleBlue.copy(alpha = 0.65f)
                    isComposerExpanded -> AppleBlue.copy(alpha = 0.42f)
                    else -> Color.White.copy(alpha = 0.14f)
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isComposerExpanded) Modifier.weight(1f) else Modifier)
                .padding(top = if (isComposerExpanded) 4.dp else 0.dp, bottom = 12.dp)
                .testTag("chat_composer_bar")
        ) {
            if (!isComposerExpanded) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                    plusMenuButton()

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        sharedTextField(false)
                    }

                    clearButton()

                    // Manual expand button (diagonal double arrows) next to microphone when text reaches 3+ lines
                    AnimatedVisibility(
                        visible = showExpandButton,
                        enter = fadeIn(tween(150)) + expandHorizontally(
                            animationSpec = tween(180, easing = FastOutSlowInEasing),
                            expandFrom = Alignment.End
                        ),
                        exit = fadeOut(tween(120)) + shrinkHorizontally(
                            animationSpec = tween(160, easing = FastOutSlowInEasing),
                            shrinkTowards = Alignment.End
                        )
                    ) {
                        IconButton(
                            onClick = {
                                textToolbar.hide()
                                isComposerExpanded = true
                                coroutineScope.launch {
                                    delay(50)
                                    composerFocusRequester.requestFocus()
                                    keyboardController?.show()
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("btn_expand_composer")
                        ) {
                            Icon(
                                imageVector = Icons.Default.OpenInFull,
                                contentDescription = stringResource(R.string.chat_composer_expand_desc),
                                tint = Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                        micButton()
                        sendButton()
                    }
                    AnimatedVisibility(
                        visible = showReviewChip,
                        enter = fadeIn(tween(150)) + expandVertically(),
                        exit = fadeOut(tween(120)) + shrinkVertically()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 10.dp, bottom = 6.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SmartInputReviewChip(
                                enabled = !state.isTranslating,
                                isReviewing = state.reviewState.isReviewing,
                                tag = "btn_chat_review",
                                onClick = {
                                    textToolbar.hide()
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                    onRequestTextReview()
                                }
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("chat_expanded_composer")
                ) {
                    // Expanded header with character counter & collapse control
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = stringResource(R.string.chat_composer_expanded_title),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp
                                    )
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color.White.copy(alpha = 0.08f)
                                ) {
                                    Text(
                                        text = "${state.sourceText.length} caracteres",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = if (state.isAwaitingLongTextConfirmation) AppleBlue else Color.White.copy(alpha = 0.72f),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            if (state.isAwaitingLongTextConfirmation) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.chat_long_text_review_desc),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = AppleBlue,
                                        fontSize = 11.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                textToolbar.hide()
                                isComposerExpanded = false
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("btn_collapse_composer")
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloseFullscreen,
                                contentDescription = stringResource(R.string.chat_composer_collapse_desc),
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    // Expanded scrollable writing area
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        sharedTextField(true)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp)
                    ) {
                        SmartInputDictationBanner(
                            status = state.dictationStatus,
                            tagPrefix = "chat_expanded",
                            onPauseOrResume = onPauseResumeDictation,
                            onFinish = onFinishDictation
                        )
                        SmartInputReviewCard(
                            reviewState = state.reviewState,
                            tagPrefix = "chat_expanded",
                            onApplyCorrected = onApplyReviewText,
                            onApplyReformulated = onApplyReviewText,
                            onDismiss = onDismissReview
                        )
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    // Expanded footer toolbar kept visible above the virtual keyboard
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        plusMenuButton()
                        clearButton()
                        if (showReviewChip) {
                            SmartInputReviewChip(
                                enabled = !state.isTranslating,
                                isReviewing = state.reviewState.isReviewing,
                                tag = "btn_chat_expanded_review",
                                onClick = {
                                    textToolbar.hide()
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                    onRequestTextReview()
                                }
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        micButton()
                        sendButton()
                    }
                }
            }
        }
    }

    // Modal Sheet / Dialog for selecting Source Language
    if (showSourceLangPicker) {
        LanguagePickerDialog(
            title = "Idioma de Origem",
            currentLanguageCode = state.sourceLanguage,
            onSelectLanguage = { code ->
                onSelectSourceLanguage(code)
                showSourceLangPicker = false
            },
            onDismiss = { showSourceLangPicker = false }
        )
    }

    // Modal Sheet / Dialog for selecting Target Language
    if (showTargetLangPicker) {
        LanguagePickerDialog(
            title = "Idioma de Destino",
            currentLanguageCode = state.targetLanguage,
            onSelectLanguage = { code ->
                onSelectTargetLanguage(code)
                showTargetLangPicker = false
            },
            onDismiss = { showTargetLangPicker = false }
        )
    }
}

@Composable
fun LanguagePickerDialog(
    title: String,
    currentLanguageCode: String,
    onSelectLanguage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AvailableLanguages.list.forEach { lang ->
                    val isSelected = lang.code == currentLanguageCode
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) AppleBlue.copy(alpha = 0.25f) else Color.Transparent,
                        border = if (isSelected) BorderStroke(1.dp, AppleBlue) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectLanguage(lang.code) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(text = lang.flagEmoji, fontSize = 20.sp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = lang.displayName,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = Color.White,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = 15.sp
                                    )
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = AppleBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Fechar", color = AppleBlue)
            }
        },
        containerColor = Color(0xFF1B202A),
        shape = RoundedCornerShape(24.dp)
    )
}

@Composable
private fun ChatCompactLanguageSegment(
    language: SupportedLanguage,
    roleDescription: String,
    contentColor: Color,
    interactionSource: MutableInteractionSource,
    testTag: String,
    onClick: () -> Unit,
    overrideShortLabel: String? = null,
    overrideContentDescription: String? = null,
    modifier: Modifier = Modifier
) {
    val shortCode = language.baseCode.ifBlank { language.code.substringBefore('-') }.uppercase()
    val displayLabel = overrideShortLabel ?: "${language.flagEmoji} $shortCode"
    val semanticDescription = overrideContentDescription
        ?: "$roleDescription: ${language.displayName} (${language.code.uppercase()})"

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .testTag(testTag)
            .semantics {
                contentDescription = semanticDescription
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
                text = displayLabel,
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

