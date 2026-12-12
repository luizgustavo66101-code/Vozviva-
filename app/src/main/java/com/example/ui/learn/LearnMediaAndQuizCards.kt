package com.example.ui.learn

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.ExternalUrlValidator
import com.example.data.learn.LearnFeedItem
import com.example.data.learn.LearnHttpClient
import com.example.data.learn.LearnMediaType
import com.example.data.learn.LearnPhotoAttribution
import com.example.data.learn.LearnQuizData
import com.example.data.learn.LearnVideoMeta
import com.example.data.model.AvailableLanguages
import com.example.ui.components.AnaCircularAvatar
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Cascading launcher:
 * 1) Official YouTube app (when preferYouTubeApp = true)
 * 2) Chrome Custom Tabs tinted with the channel theme color
 * 3) Standard Android ACTION_VIEW browser fallback
 */
fun openLearnExternalUrl(
    context: Context,
    url: String,
    toolbarColor: Color,
    preferYouTubeApp: Boolean = false
) {
    val safeUrl = ExternalUrlValidator.parseSafeHttpsUrl(url) ?: return
    val uri = Uri.parse(safeUrl)

    if (preferYouTubeApp) {
        try {
            val ytIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage("com.google.android.youtube")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (ytIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(ytIntent)
                return
            }
        } catch (_: Throwable) {
            // Fall through to Custom Tabs
        }
    }

    try {
        val colorParams = CustomTabColorSchemeParams.Builder()
            .setToolbarColor(toolbarColor.toArgb())
            .build()
        val customTabsIntent = CustomTabsIntent.Builder()
            .setDefaultColorSchemeParams(colorParams)
            .setShowTitle(true)
            .build()
        customTabsIntent.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        customTabsIntent.launchUrl(context, uri)
        return
    } catch (_: Throwable) {
        // Fall through to default browser
    }

    try {
        val fallback = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(fallback)
    } catch (_: ActivityNotFoundException) {
        // No browser installed
    }
}

@Composable
fun LearnFeedMessageBubble(
    item: LearnFeedItem,
    showSenderHeader: Boolean,
    theme: LearnResolvedTheme,
    isSpeakingItem: Boolean,
    isLoadingAudio: Boolean,
    isRecoveringMedia: Boolean,
    activePhraseKey: String?,
    isSequencePlaying: Boolean,
    activeSequenceIndex: Int,
    onSpeakItem: () -> Unit,
    onSpeakPhrase: (phraseKey: String, text: String) -> Unit,
    onToggleSequence: () -> Unit,
    onToggleSave: () -> Unit,
    onAnswerQuiz: (Int) -> Unit,
    onRecoverMedia: () -> Unit,
    onOpenLightbox: (LearnLightboxTarget) -> Unit,
    onPracticeWithAna: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val payload = item.payload
    val targetFlag = AvailableLanguages.find(item.targetLanguage).flagEmoji
    val nativeFlag = AvailableLanguages.find(item.nativeLanguage).flagEmoji
    val timeLabel = remember(item.createdAt) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(item.createdAt))
    }

    val hasAiFile = payload.mediaType == LearnMediaType.AI_ILLUSTRATION &&
        !payload.aiIllustrationPath.isNullOrBlank() &&
        File(payload.aiIllustrationPath).exists()

    val isFullBleedImageOrVideo = item.isTelegramFullBleedMediaPost()

    val hasFramelessMedia = when (payload.mediaType) {
        LearnMediaType.VISUAL_BOARD -> payload.visualBoard != null
        LearnMediaType.AI_ILLUSTRATION -> hasAiFile || payload.visualBoard != null
        LearnMediaType.WIKIMEDIA_PHOTO -> payload.photo != null
        LearnMediaType.YOUTUBE_VIDEO -> payload.video != null
        LearnMediaType.NONE -> false
    }

    val topStartCorner = if (showSenderHeader) 6.dp else 16.dp
    val bubbleShape = RoundedCornerShape(
        topStart = topStartCorner,
        topEnd = 16.dp,
        bottomStart = 16.dp,
        bottomEnd = 16.dp
    )
    val mediaShape = RoundedCornerShape(
        topStart = topStartCorner,
        topEnd = 16.dp,
        bottomStart = 0.dp,
        bottomEnd = 0.dp
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("learn_feed_card_${item.id}"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (showSenderHeader) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.padding(start = if (isFullBleedImageOrVideo) 6.dp else 2.dp)
            ) {
                AnaCircularAvatar(size = 24.dp, contentDescription = "Professora Ana")
                Text(
                    text = "Professora Ana",
                    color = theme.accentSoft,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(
                    imageVector = Icons.Default.Verified,
                    contentDescription = "Canal verificado",
                    tint = theme.accentColor,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "• ${item.cefrLevel.cefrBadge}",
                    color = theme.textMuted,
                    fontSize = 11.sp
                )
            }
        }

        Surface(
            shape = bubbleShape,
            color = theme.bubbleBg,
            border = if (isFullBleedImageOrVideo) null else BorderStroke(1.dp, theme.bubbleBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // FRAMELESS EDGE-TO-EDGE MEDIA SECTION
                if (hasFramelessMedia) {
                    when (payload.mediaType) {
                        LearnMediaType.VISUAL_BOARD -> {
                            payload.visualBoard?.let { board ->
                                LearnVisualBoardRenderer(
                                    item = item,
                                    board = board,
                                    activePhraseKey = activePhraseKey,
                                    isSequencePlaying = isSequencePlaying,
                                    activeSequenceIndex = activeSequenceIndex,
                                    onSpeakPhrase = onSpeakPhrase,
                                    onToggleSequence = onToggleSequence,
                                    onOpenLightbox = {
                                        onOpenLightbox(LearnLightboxTarget.VisualBoard(item, board))
                                    }
                                )
                            }
                        }
                        LearnMediaType.AI_ILLUSTRATION -> {
                            val file = payload.aiIllustrationPath?.let { File(it) }?.takeIf { it.exists() }
                            if (file != null) {
                                LearnAiIllustrationFramelessCard(
                                    item = item,
                                    file = file,
                                    mediaShape = mediaShape,
                                    onOpenLightbox = {
                                        onOpenLightbox(
                                            LearnLightboxTarget.Image(
                                                title = payload.headline,
                                                model = file
                                            )
                                        )
                                    }
                                )
                            } else {
                                payload.visualBoard?.let { board ->
                                    LearnVisualBoardRenderer(
                                        item = item,
                                        board = board,
                                        activePhraseKey = activePhraseKey,
                                        isSequencePlaying = isSequencePlaying,
                                        activeSequenceIndex = activeSequenceIndex,
                                        onSpeakPhrase = onSpeakPhrase,
                                        onToggleSequence = onToggleSequence,
                                        onOpenLightbox = {
                                            onOpenLightbox(LearnLightboxTarget.VisualBoard(item, board))
                                        }
                                    )
                                }
                            }
                        }
                        LearnMediaType.WIKIMEDIA_PHOTO -> {
                            payload.photo?.let { photo ->
                                LearnWikimediaPhotoCard(
                                    itemId = item.id,
                                    headline = payload.headline,
                                    photo = photo,
                                    theme = theme,
                                    mediaShape = mediaShape,
                                    isRecovering = isRecoveringMedia,
                                    onRecover = onRecoverMedia,
                                    onOpenSource = { url ->
                                        openLearnExternalUrl(context, url, theme.chromeBg)
                                    },
                                    onOpenLightbox = {
                                        onOpenLightbox(
                                            LearnLightboxTarget.Image(
                                                title = payload.headline,
                                                model = photo.imageUrl,
                                                author = photo.author,
                                                license = photo.licenseShortName,
                                                sourceUrl = photo.sourceUrl
                                            )
                                        )
                                    }
                                )
                            }
                        }
                        LearnMediaType.YOUTUBE_VIDEO -> {
                            payload.video?.let { video ->
                                LearnYouTubeVideoCard(
                                    itemId = item.id,
                                    video = video,
                                    theme = theme,
                                    mediaShape = mediaShape,
                                    onOpenVideo = {
                                        openLearnExternalUrl(
                                            context = context,
                                            url = video.watchUrl,
                                            toolbarColor = theme.chromeBg,
                                            preferYouTubeApp = true
                                        )
                                    }
                                )
                            }
                        }
                        LearnMediaType.NONE -> Unit
                    }
                }

                // BODY CONTENT SECTION
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 13.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (payload.headline.isNotBlank()) {
                        Text(
                            text = payload.headline,
                            color = theme.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 20.sp
                        )
                    }

                    // Key Target Phrase + Phonetic + IPA + Translation
                    if (payload.targetPhrase.isNotBlank()) {
                        val mainKey = "learn_${item.id}_main"
                        val isMainActive = activePhraseKey == mainKey
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isMainActive) theme.accentColor.copy(alpha = 0.16f)
                                    else Color.Transparent
                                )
                                .clickable { onSpeakPhrase(mainKey, payload.targetPhrase) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "$targetFlag ${payload.targetPhrase}",
                                    color = theme.textPrimary,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = 21.sp
                                )
                                val phonetic = buildString {
                                    if (payload.phoneticForNative.isNotBlank()) {
                                        append("(")
                                        append(payload.phoneticForNative.trim())
                                        append(")")
                                    }
                                    if (payload.ipa.isNotBlank()) {
                                        if (isNotEmpty()) append("  ")
                                        append(payload.ipa.trim())
                                    }
                                }
                                if (phonetic.isNotBlank()) {
                                    Text(
                                        text = phonetic,
                                        color = theme.accentSoft,
                                        fontSize = 12.sp,
                                        fontStyle = FontStyle.Italic,
                                        lineHeight = 16.sp
                                    )
                                }
                                if (payload.nativeTranslation.isNotBlank()) {
                                    Text(
                                        text = "$nativeFlag ${payload.nativeTranslation}",
                                        color = theme.textSecondary,
                                        fontSize = 13.5.sp,
                                        lineHeight = 18.sp
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Ouvir frase principal",
                                tint = if (isMainActive) theme.accentColor else theme.textSecondary,
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .size(19.dp)
                            )
                        }
                    }

                    // Dashed divider before example / pronunciation tip / cultural note
                    val hasSecondaryNotes = payload.exampleTarget.isNotBlank() ||
                        payload.pronunciationTip.isNotBlank() ||
                        payload.culturalNote.isNotBlank()

                    if (hasSecondaryNotes) {
                        DashedHorizontalDivider(color = theme.bubbleBorder)
                    }

                    if (payload.exampleTarget.isNotBlank()) {
                        val exKey = "learn_${item.id}_ex"
                        val isExActive = activePhraseKey == exKey
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isExActive) theme.accentColor.copy(alpha = 0.14f)
                                    else theme.innerSurface.copy(alpha = 0.65f)
                                )
                                .clickable { onSpeakPhrase(exKey, payload.exampleTarget) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "$targetFlag ${payload.exampleTarget}",
                                    color = theme.textPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "Ouvir exemplo",
                                    tint = if (isExActive) theme.accentColor else theme.textMuted,
                                    modifier = Modifier
                                        .padding(start = 6.dp)
                                        .size(16.dp)
                                )
                            }
                            if (payload.examplePhonetic.isNotBlank()) {
                                Text(
                                    text = "(${payload.examplePhonetic})",
                                    color = theme.accentSoft,
                                    fontSize = 11.5.sp,
                                    fontStyle = FontStyle.Italic
                                )
                            }
                            if (payload.exampleTranslation.isNotBlank()) {
                                Text(
                                    text = "$nativeFlag ${payload.exampleTranslation}",
                                    color = theme.textSecondary,
                                    fontSize = 12.5.sp
                                )
                            }
                        }
                    }

                    if (payload.pronunciationTip.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.RecordVoiceOver,
                                contentDescription = null,
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(15.dp)
                            )
                            Text(
                                text = payload.pronunciationTip,
                                color = theme.textSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.5.sp
                            )
                        }
                    }

                    if (payload.culturalNote.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lightbulb,
                                contentDescription = null,
                                tint = theme.accentSoft,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(15.dp)
                            )
                            Text(
                                text = payload.culturalNote,
                                color = theme.textSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.5.sp
                            )
                        }
                    }

                    // Challenge Quiz (3 options + instant feedback)
                    payload.quiz?.let { quiz ->
                        LearnQuizCard(
                            itemId = item.id,
                            quiz = quiz,
                            theme = theme,
                            onSelectOption = onAnswerQuiz
                        )
                    }

                    // Timestamp + 3 Real Action Pills: Ouvir | Salvar | Praticar com a Ana
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            LearnActionPill(
                                label = when {
                                    isLoadingAudio -> "Carregando"
                                    isSpeakingItem -> "Parar"
                                    else -> "Ouvir"
                                },
                                icon = if (isSpeakingItem) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                active = isSpeakingItem,
                                theme = theme,
                                testTag = "learn_action_listen_${item.id}",
                                onClick = onSpeakItem
                            )

                            LearnActionPill(
                                label = if (item.isSaved) "Salvo" else "Salvar",
                                icon = if (item.isSaved) Icons.Default.Bookmark else Icons.Outlined.BookmarkBorder,
                                active = item.isSaved,
                                theme = theme,
                                testTag = "learn_action_save_${item.id}",
                                onClick = onToggleSave
                            )

                            LearnActionPill(
                                label = "Praticar",
                                icon = Icons.AutoMirrored.Outlined.Chat,
                                active = false,
                                theme = theme,
                                testTag = "learn_action_practice_${item.id}",
                                onClick = onPracticeWithAna
                            )
                        }

                        Text(
                            text = timeLabel,
                            color = theme.textMuted,
                            fontSize = 10.5.sp,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LearnActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    theme: LearnResolvedTheme,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (active) theme.accentColor.copy(alpha = 0.22f) else theme.innerSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (active) theme.accentColor else theme.bubbleBorder
        ),
        modifier = Modifier
            .heightIn(min = 36.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) theme.accentSoft else theme.textSecondary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                color = if (active) theme.accentSoft else theme.textPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DashedHorizontalDivider(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
    ) {
        drawLine(
            color = color,
            start = Offset(0f, 0f),
            end = Offset(size.width, 0f),
            strokeWidth = 1.2f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f)
        )
    }
}

fun LearnFeedItem.isTelegramFullBleedMediaPost(): Boolean = when (payload.mediaType) {
    LearnMediaType.WIKIMEDIA_PHOTO -> payload.photo != null
    LearnMediaType.YOUTUBE_VIDEO -> payload.video != null
    LearnMediaType.AI_ILLUSTRATION -> !payload.aiIllustrationPath.isNullOrBlank() && File(payload.aiIllustrationPath).exists()
    else -> false
}

@Composable
fun LearnWikimediaPhotoCard(
    itemId: Long,
    headline: String,
    photo: LearnPhotoAttribution,
    theme: LearnResolvedTheme,
    isRecovering: Boolean,
    onRecover: () -> Unit,
    onOpenSource: (String) -> Unit,
    onOpenLightbox: () -> Unit,
    mediaShape: Shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val imageData = photo.thumbUrl.ifBlank { photo.imageUrl }
    var intrinsicWidthPx by remember(imageData) { mutableFloatStateOf(0f) }
    var intrinsicHeightPx by remember(imageData) { mutableFloatStateOf(0f) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(mediaShape)
            .background(theme.innerSurface)
            .clickable(onClick = onOpenLightbox)
            .testTag("learn_photo_card_$itemId"),
        contentAlignment = Alignment.Center
    ) {
        val availableWidthPx = with(density) { maxWidth.toPx() }
        val dims = calculateTelegramMediaSize(
            availableWidthPx = availableWidthPx,
            intrinsicWidthPx = intrinsicWidthPx,
            intrinsicHeightPx = intrinsicHeightPx,
            density = density.density
        )
        val displayWidthDp = with(density) { dims.displayWidthPx.toDp() }
        val displayHeightDp = with(density) { dims.displayHeightPx.toDp() }

        val request = remember(imageData) {
            ImageRequest.Builder(context)
                .data(imageData)
                .addHeader("User-Agent", LearnHttpClient.USER_AGENT)
                .crossfade(true)
                .allowRgb565(true)
                .build()
        }

        SubcomposeAsyncImage(
            model = request,
            contentDescription = headline,
            contentScale = if (dims.requiresCrop) ContentScale.Crop else ContentScale.Fit,
            onSuccess = { success ->
                val d = success.result.drawable
                if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
                    intrinsicWidthPx = d.intrinsicWidth.toFloat()
                    intrinsicHeightPx = d.intrinsicHeight.toFloat()
                }
            },
            modifier = Modifier
                .width(displayWidthDp)
                .height(displayHeightDp),
            loading = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(theme.innerSurface),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = theme.accentColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(24.dp)
                    )
                }
            },
            error = {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Foto indisponível no momento",
                        color = theme.textSecondary,
                        fontSize = 12.5.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onRecover,
                        enabled = !isRecovering,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("learn_photo_recover_$itemId")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isRecovering) "Recuperando…" else "Recuperar foto",
                            fontSize = 12.sp
                        )
                    }
                }
            }
        )

        if (photo.sourceUrl.isNotBlank()) {
            TelegramExternalLinkCornerButton(
                onClick = { onOpenSource(photo.sourceUrl) },
                contentDescription = "Abrir fonte original da imagem",
                testTag = "learn_photo_external_$itemId",
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
            )
        }
    }
}

@Composable
fun LearnYouTubeVideoCard(
    itemId: Long,
    video: LearnVideoMeta,
    theme: LearnResolvedTheme,
    onOpenVideo: () -> Unit,
    mediaShape: Shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var intrinsicWidthPx by remember(video.thumbnailUrl) { mutableFloatStateOf(0f) }
    var intrinsicHeightPx by remember(video.thumbnailUrl) { mutableFloatStateOf(0f) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(mediaShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF131B2E), Color(0xFF0A101D))
                )
            )
            .clickable(onClick = onOpenVideo)
            .testTag("learn_video_card_$itemId"),
        contentAlignment = Alignment.Center
    ) {
        val availableWidthPx = with(density) { maxWidth.toPx() }
        val dims = calculateTelegramMediaSize(
            availableWidthPx = availableWidthPx,
            intrinsicWidthPx = intrinsicWidthPx,
            intrinsicHeightPx = intrinsicHeightPx,
            density = density.density
        )
        val displayWidthDp = with(density) { dims.displayWidthPx.toDp() }
        val displayHeightDp = with(density) { dims.displayHeightPx.toDp() }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(displayHeightDp),
            contentAlignment = Alignment.Center
        ) {
            if (video.thumbnailUrl.isNotBlank()) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(video.thumbnailUrl)
                        .crossfade(true)
                        .allowRgb565(true)
                        .build(),
                    contentDescription = video.title,
                    contentScale = if (dims.requiresCrop) ContentScale.Crop else ContentScale.Fit,
                    onSuccess = { success ->
                        val d = success.result.drawable
                        if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
                            intrinsicWidthPx = d.intrinsicWidth.toFloat()
                            intrinsicHeightPx = d.intrinsicHeight.toFloat()
                        }
                    },
                    modifier = Modifier
                        .width(displayWidthDp)
                        .height(displayHeightDp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.20f))
                )
            }

            // Telegram-style translucent circular play button
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Color(0x99000000))
                    .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Assistir vídeo de pronúncia",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }

            // Subtle top-right external link icon
            TelegramExternalLinkCornerButton(
                onClick = onOpenVideo,
                contentDescription = "Abrir vídeo no YouTube",
                testTag = "learn_video_external_$itemId",
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
            )

            // Discreet Telegram-style duration pill when duration is provided
            if (video.durationLabel.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x99000000))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = video.durationLabel,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun LearnQuizCard(
    itemId: Long,
    quiz: LearnQuizData,
    theme: LearnResolvedTheme,
    onSelectOption: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val answered = quiz.selectedIndex != null
    val optionLetters = listOf("A", "B", "C")

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = theme.innerSurface,
        border = BorderStroke(1.dp, theme.bubbleBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("learn_quiz_card_$itemId")
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "DESAFIO RÁPIDO",
                color = theme.accentSoft,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp
            )
            Text(
                text = quiz.question,
                color = theme.textPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 18.sp
            )

            quiz.options.take(3).forEachIndexed { idx, optionText ->
                val isSelected = quiz.selectedIndex == idx
                val isCorrect = idx == quiz.correctIndex
                val bgColor by animateColorAsState(
                    targetValue = when {
                        !answered -> theme.bubbleBg
                        isCorrect -> Color(0xFF16A34A).copy(alpha = 0.22f)
                        isSelected -> Color(0xFFDC2626).copy(alpha = 0.22f)
                        else -> theme.bubbleBg.copy(alpha = 0.65f)
                    },
                    animationSpec = spring(),
                    label = "quiz_opt_bg"
                )
                val borderColor = when {
                    !answered -> theme.bubbleBorder
                    isCorrect -> Color(0xFF22C55E)
                    isSelected -> Color(0xFFEF4444)
                    else -> theme.bubbleBorder
                }

                Surface(
                    onClick = { onSelectOption(idx) },
                    shape = RoundedCornerShape(10.dp),
                    color = bgColor,
                    border = BorderStroke(if (answered && (isCorrect || isSelected)) 1.5.dp else 1.dp, borderColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("learn_quiz_option_${itemId}_$idx")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(borderColor.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = optionLetters.getOrElse(idx) { "${idx + 1}" },
                                color = theme.textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = optionText,
                            color = theme.textPrimary,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f)
                        )
                        if (answered && isCorrect) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Resposta correta",
                                tint = Color(0xFF22C55E),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = answered && quiz.explanation.isNotBlank()) {
                val gotItRight = quiz.selectedIndex == quiz.correctIndex
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (gotItRight) Color(0xFF16A34A).copy(alpha = 0.14f) else theme.accentColor.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("learn_quiz_feedback_$itemId")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (gotItRight) "Mandou bem!" else "Boa tentativa — veja a nuance:",
                            color = if (gotItRight) Color(0xFF4ADE80) else theme.accentSoft,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = quiz.explanation,
                            color = theme.textPrimary,
                            fontSize = 12.sp,
                            lineHeight = 16.5.sp
                        )
                    }
                }
            }
        }
    }
}

/**
 * Fullscreen Lightbox supporting pinch-to-zoom, drag-pan, and double-tap reset
 * for both images (Wikimedia / AI illustrations) and zoomed visual boards.
 */
@Composable
fun LearnMediaLightbox(
    target: LearnLightboxTarget,
    theme: LearnResolvedTheme,
    activePhraseKey: String?,
    isSequencePlaying: Boolean,
    activeSequenceIndex: Int,
    onSpeakPhrase: (String, String) -> Unit,
    onToggleSequence: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var scale by remember(target) { mutableFloatStateOf(1f) }
    var offset by remember(target) { mutableStateOf(Offset.Zero) }

    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF505080F))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("learn_media_lightbox")
    ) {
        when (target) {
            is LearnLightboxTarget.Image -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.05f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.4f
                                    }
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = nextScale
                                offset = if (nextScale > 1f) {
                                    Offset(
                                        x = (offset.x + pan.x).coerceIn(-600f, 600f),
                                        y = (offset.y + pan.y).coerceIn(-600f, 600f)
                                    )
                                } else {
                                    Offset.Zero
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(target.model)
                            .addHeader("User-Agent", LearnHttpClient.USER_AGENT)
                            .crossfade(true)
                            .build(),
                        contentDescription = target.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y
                            )
                    )
                }

                // Bottom attribution bar
                if (target.author.isNotBlank() || target.license.isNotBlank() || target.sourceUrl.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Color(0xCC09101D))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = target.title,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = listOf(target.author, target.license).filter { it.isNotBlank() }.joinToString(" • "),
                                color = Color(0xFF94A3B8),
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (target.sourceUrl.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    openLearnExternalUrl(context, target.sourceUrl, theme.chromeBg)
                                }
                            ) {
                                Text("Abrir fonte", color = Color(0xFF60A5FA))
                            }
                        }
                    }
                }
            }

            is LearnLightboxTarget.VisualBoard -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 60.dp, bottom = 20.dp, start = 14.dp, end = 14.dp)
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center
                ) {
                    LearnVisualBoardRenderer(
                        item = target.item,
                        board = target.board,
                        activePhraseKey = activePhraseKey,
                        isSequencePlaying = isSequencePlaying,
                        activeSequenceIndex = activeSequenceIndex,
                        onSpeakPhrase = onSpeakPhrase,
                        onToggleSequence = onToggleSequence,
                        isExpandedInLightbox = true
                    )
                }
            }
        }

        // Top close button
        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .size(48.dp)
                .clip(CircleShape)
                .background(Color(0xAA0E1728))
                .testTag("learn_lightbox_close")
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Fechar visualização ampliada",
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
