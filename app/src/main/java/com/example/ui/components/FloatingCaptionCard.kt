package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AvailableLanguages
import com.example.data.model.SupportedLanguage
import com.example.data.model.TranslationStatus

@Composable
fun FloatingCaptionCard(
    originalText: String,
    translatedText: String,
    status: TranslationStatus,
    sourceLang: String = "pt-BR",
    targetLang: String = "en-US",
    latencyMs: Long? = null,
    isSpeakingTts: Boolean = false,
    isSaved: Boolean = false,
    isModelDownloading: Boolean = false,
    onSwapLanguages: () -> Unit = {},
    onOpenSourcePicker: () -> Unit = {},
    onOpenTargetPicker: () -> Unit = {},
    onSpeakTranslation: () -> Unit = {},
    onStopSpeaking: () -> Unit = {},
    onSaveTranslation: () -> Unit = {},
    onOpenHistory: () -> Unit,
    onExpandFullScreen: (() -> Unit)? = null,
    onUserScrollInteractionChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val sourceInfo = AvailableLanguages.find(sourceLang)
    val targetInfo = AvailableLanguages.find(targetLang)

    var rotated by remember { mutableStateOf(false) }
    val rotationAngle by animateFloatAsState(
        targetValue = if (rotated) 180f else 0f,
        animationSpec = tween(300),
        label = "card_swap_rotation"
    )

    val isActivelySpeaking = status == TranslationStatus.LISTENING
    val isVoiceActive = status == TranslationStatus.CONNECTING ||
        status == TranslationStatus.LISTENING ||
        status == TranslationStatus.TRANSLATING ||
        status == TranslationStatus.SPEAKING ||
        isSpeakingTts
    val hasTextContent = originalText.isNotBlank() || translatedText.isNotBlank()
    val isExpanded = isVoiceActive || hasTextContent

    // Asymmetric capped bounds: compact at rest, expanding smoothly with priority on translation
    val originalMinHeight = if (isExpanded) 48.dp else 26.dp
    val originalMaxHeight = if (isExpanded) 76.dp else 46.dp
    val translatedMinHeight = if (isExpanded) 84.dp else 26.dp
    val translatedMaxHeight = if (isExpanded) 132.dp else 46.dp

    var isOriginalScrolling by remember { mutableStateOf(false) }
    var isTranslatedScrolling by remember { mutableStateOf(false) }
    val isAnyScrolling = isOriginalScrolling || isTranslatedScrolling
    LaunchedEffect(isAnyScrolling) {
        onUserScrollInteractionChanged(isAnyScrolling)
    }
    DisposableEffect(Unit) {
        onDispose { onUserScrollInteractionChanged(false) }
    }

    val sourceInteraction = remember { MutableInteractionSource() }
    val targetInteraction = remember { MutableInteractionSource() }

    Card(
        modifier = modifier
            .testTag("floating_caption_card")
            .fillMaxWidth()
            .shadow(
                elevation = 12.dp,
                shape = RoundedCornerShape(28.dp),
                spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
            )
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f),
                shape = RoundedCornerShape(28.dp)
            ),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp)
        ) {
            // Original spoken speech section (language pill fades out while actively speaking)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .height(48.dp)
                        .padding(end = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = !isActivelySpeaking,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(140))
                    ) {
                        CompactLanguagePill(
                            language = sourceInfo,
                            roleDescription = "Idioma original",
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            interactionSource = sourceInteraction,
                            testTag = "voice_source_lang_btn",
                            onClick = onOpenSourcePicker
                        )
                    }
                }

                TranslationLatencyBadge(
                    latencyMs = latencyMs,
                    isTranslating = status == TranslationStatus.TRANSLATING
                )
            }

            LiveScrollableCaptionBox(
                text = originalText,
                minHeight = originalMinHeight,
                maxHeight = originalMaxHeight,
                isPlaceholder = originalText.isBlank(),
                scrollBoxTestTag = "original_scroll_container",
                jumpToBottomButtonTag = "original_jump_to_live_btn",
                onScrollInteractionChanged = { isOriginalScrolling = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 6.dp)
            ) {
                if (originalText.isNotBlank()) {
                    Text(
                        text = originalText,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            lineHeight = 21.sp
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        text = stringResource(R.string.caption_placeholder),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                            lineHeight = 20.sp
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Center Horizontal Divider with Bidirectional Swap Button (fades out while actively speaking)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f),
                    modifier = Modifier.fillMaxWidth()
                )

                androidx.compose.animation.AnimatedVisibility(
                    visible = !isActivelySpeaking,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(140))
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("voice_swap_languages_button")
                            .clip(CircleShape)
                            .clickable(role = Role.Button) {
                                rotated = !rotated
                                onSwapLanguages()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                            ),
                            tonalElevation = 2.dp,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.SwapHoriz,
                                    contentDescription = "Inverter idiomas da voz",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .rotate(rotationAngle)
                                )
                            }
                        }
                    }
                }
            }

            // Translated Section (language pill and action icons fade out while actively speaking)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .height(48.dp)
                        .padding(end = 6.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = !isActivelySpeaking,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(140))
                    ) {
                        CompactLanguagePill(
                            language = targetInfo,
                            roleDescription = "Idioma da tradução",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            interactionSource = targetInteraction,
                            testTag = "voice_target_lang_btn",
                            onClick = onOpenTargetPicker
                        )
                    }
                }

                val hasTranslation = translatedText.isNotBlank()
                Box(
                    modifier = Modifier.height(38.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = !isActivelySpeaking,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(140))
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // TTS Speaker button
                            IconButton(
                                onClick = {
                                    if (isSpeakingTts) {
                                        onStopSpeaking()
                                    } else {
                                        onSpeakTranslation()
                                    }
                                },
                                enabled = hasTranslation,
                                modifier = Modifier
                                    .size(38.dp)
                                    .testTag("speak_translation_button")
                            ) {
                                Icon(
                                    imageVector = if (isSpeakingTts) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = if (isSpeakingTts) "Parar leitura" else "Ouvir tradução",
                                    tint = when {
                                        !hasTranslation -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
                                        isSpeakingTts -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            // Copy action button
                            IconButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val clip = ClipData.newPlainText("Tradução", translatedText)
                                    clipboard.setPrimaryClip(clip)
                                    Toast.makeText(context, "Tradução copiada!", Toast.LENGTH_SHORT).show()
                                },
                                enabled = hasTranslation,
                                modifier = Modifier
                                    .size(38.dp)
                                    .testTag("copy_translation_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copiar tradução",
                                    tint = MaterialTheme.colorScheme.onSurface.copy(
                                        alpha = if (hasTranslation) 0.65f else 0.28f
                                    ),
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            // Save translation button
                            IconButton(
                                onClick = {
                                    onSaveTranslation()
                                    Toast.makeText(
                                        context,
                                        if (isSaved) "Tradução salva!" else "Salvo no histórico permanente!",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                enabled = hasTranslation,
                                modifier = Modifier
                                    .size(38.dp)
                                    .testTag("btn_save_voice_translation")
                            ) {
                                Icon(
                                    imageVector = if (isSaved) Icons.Default.Star else Icons.Outlined.StarOutline,
                                    contentDescription = if (isSaved) "Tradução salva" else "Salvar tradução",
                                    tint = when {
                                        !hasTranslation -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
                                        isSaved -> Color(0xFFFFD60A)
                                        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            if (onExpandFullScreen != null) {
                                IconButton(
                                    onClick = onExpandFullScreen,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .testTag("expand_voice_translation_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.OpenInFull,
                                        contentDescription = stringResource(R.string.fullscreen_display_open_desc),
                                        tint = MaterialTheme.colorScheme.onSurface.copy(
                                            alpha = if (hasTranslation) 0.72f else 0.55f
                                        ),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            LiveScrollableCaptionBox(
                text = translatedText,
                minHeight = translatedMinHeight,
                maxHeight = translatedMaxHeight,
                isPlaceholder = translatedText.isBlank(),
                scrollBoxTestTag = "translated_scroll_container",
                jumpToBottomButtonTag = "translated_jump_to_live_btn",
                onScrollInteractionChanged = { isTranslatedScrolling = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 4.dp)
            ) {
                when {
                    translatedText.isNotBlank() -> {
                        Text(
                            text = translatedText,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 27.sp
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    originalText.isNotBlank() -> {
                        Text(
                            text = "Aguardando tradução simultânea…",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                lineHeight = 24.sp
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    else -> {
                        Text(
                            text = "A tradução aparecerá aqui",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                                lineHeight = 22.sp
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Footer: optional offline model download indicator (left) + History link (right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(top = 2.dp),
                horizontalArrangement = if (isModelDownloading) Arrangement.SpaceBetween else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isModelDownloading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.5.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Baixando idioma…",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                }

                Box(
                    modifier = Modifier.height(48.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = !isActivelySpeaking,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(140))
                    ) {
                        TextButton(
                            onClick = onOpenHistory,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Ver Histórico",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactLanguagePill(
    language: SupportedLanguage,
    roleDescription: String,
    containerColor: Color,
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
        contentAlignment = Alignment.CenterStart
    ) {
        Surface(
            shape = CircleShape,
            color = containerColor,
            modifier = Modifier
                .clip(CircleShape)
                .indication(interactionSource, ripple())
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
            ) {
                Text(
                    text = "${language.flagEmoji} $shortCode",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp,
                        color = contentColor
                    )
                )
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = contentColor.copy(alpha = 0.78f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun LiveScrollableCaptionBox(
    text: String,
    minHeight: Dp,
    maxHeight: Dp,
    isPlaceholder: Boolean,
    scrollBoxTestTag: String,
    jumpToBottomButtonTag: String,
    onScrollInteractionChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val nearBottomThresholdPx = remember(density) { with(density) { 18.dp.roundToPx() } }

    var autoFollowEnabled by remember { mutableStateOf(true) }
    var isProgrammaticScrolling by remember { mutableStateOf(false) }
    var userDragging by remember { mutableStateOf(false) }
    var userScrollSessionActive by remember { mutableStateOf(false) }
    var lastObservedScrollValue by remember { mutableIntStateOf(0) }

    LaunchedEffect(scrollState.interactionSource) {
        scrollState.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> {
                    userDragging = true
                    userScrollSessionActive = true
                    isProgrammaticScrolling = false
                }
                is DragInteraction.Stop,
                is DragInteraction.Cancel -> {
                    userDragging = false
                }
            }
        }
    }

    val isUserScrolling = userDragging || (userScrollSessionActive && scrollState.isScrollInProgress)

    LaunchedEffect(isUserScrolling) {
        onScrollInteractionChanged(isUserScrolling)
    }
    DisposableEffect(Unit) {
        onDispose { onScrollInteractionChanged(false) }
    }

    // Pause auto-scroll ONLY when the user manually drags/flings (or scrolls upward via pointer/wheel),
    // never when a programmatic word-follow scroll cancels/restarts mid-stream.
    LaunchedEffect(scrollState) {
        snapshotFlow {
            Triple(
                Triple(userDragging, userScrollSessionActive, scrollState.isScrollInProgress),
                scrollState.value,
                scrollState.maxValue
            )
        }.collect { (flags, value, maxVal) ->
            val (dragging, sessionActive, scrolling) = flags
            val scrolledUpExternally = scrolling && !isProgrammaticScrolling && value < lastObservedScrollValue - 2
            if (scrolledUpExternally) {
                userScrollSessionActive = true
            }
            val userActive = dragging || (sessionActive && scrolling) || scrolledUpExternally
            if (userActive) {
                val distanceFromBottom = (maxVal - value).coerceAtLeast(0)
                autoFollowEnabled = distanceFromBottom <= nearBottomThresholdPx
            } else if (!dragging && !scrolling) {
                userScrollSessionActive = false
            }
            lastObservedScrollValue = value
        }
    }

    // Smooth auto-scroll to newest words while autoFollowEnabled is active
    LaunchedEffect(text, scrollState.maxValue, autoFollowEnabled, isPlaceholder, userDragging) {
        if (isPlaceholder || text.isBlank()) {
            autoFollowEnabled = true
            userScrollSessionActive = false
            if (scrollState.value != 0) {
                scrollState.scrollTo(0)
            }
        } else if (autoFollowEnabled && !userDragging && scrollState.maxValue > scrollState.value) {
            isProgrammaticScrolling = true
            try {
                scrollState.animateScrollTo(
                    value = scrollState.maxValue,
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)
                )
            } finally {
                isProgrammaticScrolling = false
            }
        }
    }

    var measuredContentHeightPx by remember { mutableIntStateOf(0) }
    val measuredContentHeightDp = with(density) { measuredContentHeightPx.toDp() }
    val targetBoxHeight = if (measuredContentHeightPx > 0) {
        measuredContentHeightDp.coerceIn(minHeight, maxHeight)
    } else {
        minHeight
    }
    val animatedBoxHeight by animateDpAsState(
        targetValue = targetBoxHeight,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "${scrollBoxTestTag}_height"
    )

    val showTopFade by remember { derivedStateOf { scrollState.value > 4 } }
    val showJumpToLive by remember {
        derivedStateOf {
            !isPlaceholder &&
                text.isNotBlank() &&
                !autoFollowEnabled &&
                (scrollState.maxValue - scrollState.value) > nearBottomThresholdPx
        }
    }

    Box(
        modifier = modifier
            .height(animatedBoxHeight)
            .testTag(scrollBoxTestTag)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    if (showTopFade) {
                        val fadeHeightPx = 16.dp.toPx().coerceAtMost(size.height * 0.35f)
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black),
                                startY = 0f,
                                endY = fadeHeightPx
                            ),
                            size = Size(size.width, fadeHeightPx),
                            blendMode = BlendMode.DstIn
                        )
                    }
                }
                .verticalScroll(scrollState)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { size ->
                        measuredContentHeightPx = size.height
                    }
            ) {
                content()
            }
        }

        val jumpInteraction = remember { MutableInteractionSource() }
        AnimatedVisibility(
            visible = showJumpToLive,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.85f),
            exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.85f),
            modifier = Modifier.align(Alignment.BottomEnd)
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag(jumpToBottomButtonTag)
                    .clickable(
                        interactionSource = jumpInteraction,
                        indication = null,
                        role = Role.Button
                    ) {
                        autoFollowEnabled = true
                    },
                contentAlignment = Alignment.BottomEnd
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .indication(jumpInteraction, ripple())
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Voltar ao fim da tradução ao vivo",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
