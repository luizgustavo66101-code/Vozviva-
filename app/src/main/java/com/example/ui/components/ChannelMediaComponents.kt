package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.ChannelPhraseEntry
import com.example.data.local.ChannelPostItem
import com.example.data.local.ChannelVideoInfo
import com.example.data.model.AvailableLanguages

object ChannelPalette {
    val CanvasBg = Color(0xFF09101D)
    val ChromeBg = Color(0xFF0E1728)
    val BubbleBg = Color(0xFF131F33)
    val BubbleSelectedBg = Color(0xFF1B2E4E)
    val InnerCardBg = Color(0xFF0C1524)
    val PartnerBubbleBg = Color(0xFF16243B)
    val UserBubbleBg = Color(0xFF113448)
    val BorderSubtle = Color(0xFF1E2F4B)
    val BorderActive = Color(0xFF3B82F6)
    val AccentBlue = Color(0xFF2563EB)
    val AccentSky = Color(0xFF60A5FA)
    val AccentGreen = Color(0xFF22C55E)
    val AvoidRed = Color(0xFFDC2626)
    val TipAmber = Color(0xFFF59E0B)
    val YouTubeRed = Color(0xFFE53935)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
    val WhiteCardTextPrimary = Color(0xFF0F172A)
    val WhiteCardTextSecondary = Color(0xFF475569)
    val WhiteCardDivider = Color(0xFFE2E8F0)
}

@Composable
fun AnaCircularAvatar(
    size: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = "Professora Ana"
) {
    Image(
        painter = painterResource(id = R.drawable.img_ana_avatar_1797024404747),
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .border(1.dp, ChannelPalette.AccentSky.copy(alpha = 0.55f), CircleShape)
    )
}

@Composable
fun DialogueSceneCard(
    post: ChannelPostItem,
    timeLabel: String,
    activePhraseKey: String?,
    isSequencePlaying: Boolean,
    activeSequenceIndex: Int,
    onSpeakPhrase: (phraseKey: String, text: String) -> Unit,
    onToggleSequence: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val flag = AvailableLanguages.find(post.channelLanguage).flagEmoji
    val badge = post.payload.badgeLabel.ifBlank { "DIÁLOGO EM CENA" }
    val heading = post.payload.cardTitle.ifBlank { post.title }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ChannelPalette.InnerCardBg,
        border = BorderStroke(1.dp, ChannelPalette.BorderSubtle),
        modifier = modifier
            .fillMaxWidth()
            .testTag("channel_dialogue_card_${post.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = ChannelPalette.AccentBlue.copy(alpha = 0.20f)
            ) {
                Text(
                    text = badge,
                    color = ChannelPalette.AccentSky,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }

            Text(
                text = heading,
                color = ChannelPalette.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 21.sp
            )

            post.payload.entries.forEachIndexed { index, entry ->
                val phraseKey = "post_${post.id}_entry_$index"
                val isHighlighted = activePhraseKey == phraseKey ||
                    (isSequencePlaying && activeSequenceIndex == index)
                DialogueLineBubble(
                    entry = entry,
                    flagEmoji = flag,
                    isActive = isHighlighted,
                    onClick = { onSpeakPhrase(phraseKey, entry.targetPhrase) },
                    onLongPress = onLongPress,
                    modifier = Modifier.testTag("channel_phrase_tap_${post.id}_$index")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SequencePlayButton(
                    isPlaying = isSequencePlaying,
                    darkSurface = true,
                    onClick = onToggleSequence,
                    modifier = Modifier.testTag("channel_sequence_btn_${post.id}")
                )
                Text(
                    text = timeLabel,
                    color = ChannelPalette.TextMuted,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DialogueLineBubble(
    entry: ChannelPhraseEntry,
    flagEmoji: String,
    isActive: Boolean,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isUser = entry.isUserSpeaker
    val bgColor = when {
        isActive -> ChannelPalette.AccentBlue.copy(alpha = 0.24f)
        isUser -> ChannelPalette.UserBubbleBg
        else -> ChannelPalette.PartnerBubbleBg
    }
    val borderColor = when {
        isActive -> ChannelPalette.AccentSky
        isUser -> Color(0xFF1F536E)
        else -> Color(0xFF24395A)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = if (isUser) 14.dp else 4.dp,
                topEnd = if (isUser) 4.dp else 14.dp,
                bottomStart = 14.dp,
                bottomEnd = 14.dp
            ),
            color = bgColor,
            border = BorderStroke(if (isActive) 1.2.dp else 0.8.dp, borderColor),
            modifier = modifier
                .fillMaxWidth(0.92f)
                .clip(
                    RoundedCornerShape(
                        topStart = if (isUser) 14.dp else 4.dp,
                        topEnd = if (isUser) 4.dp else 14.dp,
                        bottomStart = 14.dp,
                        bottomEnd = 14.dp
                    )
                )
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongPress
                )
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$flagEmoji ${entry.speakerLabel.ifBlank { if (isUser) "Você" else "Colega" }}",
                        color = if (isUser) Color(0xFF7DD3FC) else ChannelPalette.AccentSky,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Ouvir frase",
                        tint = if (isActive) Color.White else ChannelPalette.AccentSky,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = entry.targetPhrase,
                    color = ChannelPalette.TextPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 19.sp
                )
                if (entry.phoneticGuide.isNotBlank()) {
                    Text(
                        text = "(${entry.phoneticGuide})",
                        color = ChannelPalette.TextSecondary,
                        fontSize = 12.sp,
                        fontStyle = FontStyle.Italic,
                        lineHeight = 16.sp
                    )
                }
                if (entry.portugueseMeaning.isNotBlank()) {
                    Text(
                        text = "🇧🇷 ${entry.portugueseMeaning}",
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        }
    }
}

@Composable
fun NaturalVsLiteralCard(
    post: ChannelPostItem,
    timeLabel: String,
    activePhraseKey: String?,
    isSequencePlaying: Boolean,
    activeSequenceIndex: Int,
    onSpeakPhrase: (phraseKey: String, text: String) -> Unit,
    onToggleSequence: () -> Unit,
    onOpenFullscreen: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val flag = AvailableLanguages.find(post.channelLanguage).flagEmoji
    val badge = post.payload.badgeLabel.ifBlank { "NATURAL × LITERAL" }
    val heading = post.payload.cardTitle.ifBlank { post.title }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(
                if (onOpenFullscreen != null) {
                    Modifier.clickable(onClick = onOpenFullscreen)
                } else {
                    Modifier
                }
            )
            .testTag(if (onOpenFullscreen != null) "channel_natural_card_${post.id}" else "channel_natural_card_fullscreen_${post.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (onOpenFullscreen != null) {
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenFullscreen)
                                .testTag("channel_natural_expand_${post.id}")
                        } else {
                            Modifier
                        }
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = badge,
                        color = ChannelPalette.AccentBlue,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = heading,
                        color = ChannelPalette.WhiteCardTextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 22.sp
                    )
                }
                if (onOpenFullscreen != null) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF1F5F9)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.OpenInFull,
                            contentDescription = "Expandir quadro em tela cheia",
                            tint = ChannelPalette.AccentBlue,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            post.payload.entries.forEachIndexed { index, entry ->
                val phraseKey = "post_${post.id}_nat_$index"
                val isActive = activePhraseKey == phraseKey ||
                    (isSequencePlaying && activeSequenceIndex == index)
                if (index > 0) {
                    HorizontalDivider(color = ChannelPalette.WhiteCardDivider, thickness = 0.8.dp)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isActive) Color(0xFFEFF6FF) else Color.Transparent
                        )
                        .clickable { onSpeakPhrase(phraseKey, entry.targetPhrase) }
                        .padding(vertical = 5.dp, horizontal = 4.dp)
                        .testTag(
                            if (onOpenFullscreen != null) "channel_natural_item_${post.id}_$index"
                            else "channel_natural_fullscreen_item_${post.id}_$index"
                        ),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (entry.literalAvoid.isNotBlank()) {
                        val avoidNote = if (entry.literalAvoidNote.isNotBlank()) " (${entry.literalAvoidNote})" else ""
                        Text(
                            text = "✕ Evite (literal): ${entry.literalAvoid}$avoidNote",
                            color = ChannelPalette.AvoidRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 16.sp
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(ChannelPalette.AccentGreen.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = Color(0xFF15803D),
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        Text(
                            text = "$flag ${entry.targetPhrase}",
                            color = ChannelPalette.WhiteCardTextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                            lineHeight = 19.sp
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Ouvir pronúncia",
                            tint = ChannelPalette.AccentBlue,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (entry.phoneticGuide.isNotBlank()) {
                        Text(
                            text = "Natural • (${entry.phoneticGuide})",
                            color = ChannelPalette.WhiteCardTextSecondary,
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(start = 24.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SequencePlayButton(
                    isPlaying = isSequencePlaying,
                    darkSurface = false,
                    onClick = onToggleSequence,
                    modifier = Modifier.testTag(
                        if (onOpenFullscreen != null) "channel_sequence_btn_${post.id}" else "channel_sequence_fullscreen_btn_${post.id}"
                    )
                )
                if (timeLabel.isNotBlank()) {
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

@Composable
fun NaturalVsLiteralFullscreenOverlay(
    post: ChannelPostItem,
    activePhraseKey: String?,
    isSequencePlaying: Boolean,
    activeSequenceIndex: Int,
    onSpeakPhrase: (phraseKey: String, text: String) -> Unit,
    onToggleSequence: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF5060B14))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("channel_natural_fullscreen_overlay")
    ) {
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .size(48.dp)
                .testTag("channel_fullscreen_close_btn")
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Fechar quadro",
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 64.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            NaturalVsLiteralCard(
                post = post,
                timeLabel = "",
                activePhraseKey = activePhraseKey,
                isSequencePlaying = isSequencePlaying,
                activeSequenceIndex = activeSequenceIndex,
                onSpeakPhrase = onSpeakPhrase,
                onToggleSequence = onToggleSequence,
                onOpenFullscreen = null
            )

            Text(
                text = "Toque em qualquer item do quadro para ouvir a pronúncia.",
                color = ChannelPalette.TextSecondary,
                fontSize = 12.5.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun ExpressionListDarkCard(
    post: ChannelPostItem,
    activePhraseKey: String?,
    onSpeakPhrase: (phraseKey: String, text: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val heading = post.payload.cardTitle.ifBlank { post.title }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ChannelPalette.InnerCardBg,
        border = BorderStroke(1.dp, ChannelPalette.BorderSubtle),
        modifier = modifier
            .fillMaxWidth()
            .testTag("channel_expression_card_${post.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = heading,
                color = ChannelPalette.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )

            post.payload.entries.forEachIndexed { index, entry ->
                val phraseKey = "post_${post.id}_expr_$index"
                val isActive = activePhraseKey == phraseKey
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isActive) ChannelPalette.AccentBlue.copy(alpha = 0.22f)
                            else Color(0xFF101C30)
                        )
                        .border(
                            width = if (isActive) 1.dp else 0.6.dp,
                            color = if (isActive) ChannelPalette.AccentSky else ChannelPalette.BorderSubtle,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { onSpeakPhrase(phraseKey, entry.targetPhrase) }
                        .padding(horizontal = 11.dp, vertical = 9.dp)
                        .testTag("channel_expression_row_${post.id}_$index"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${entry.targetPhrase}: ${entry.portugueseMeaning}",
                            color = ChannelPalette.TextPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 18.sp
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Ouvir expressão",
                        tint = ChannelPalette.AccentSky,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun VideoPronunciationCard(
    post: ChannelPostItem,
    videoInfo: ChannelVideoInfo,
    timeLabel: String,
    onOpenVideo: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ChannelPalette.InnerCardBg,
        border = BorderStroke(1.dp, ChannelPalette.BorderSubtle),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onOpenVideo(videoInfo.buildSafeYouTubeUrl()) }
            .testTag("channel_video_card_${post.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 16:9 rich thumbnail preview with YouTube-style play overlay
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF1F1612),
                                Color(0xFF0A0D14),
                                Color(0xFF131F36)
                            )
                        )
                    )
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.60f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = post.payload.badgeLabel.ifBlank { "VÍDEO • PRONÚNCIA" },
                        color = Color(0xFFFCA5A5),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (videoInfo.focusWord.isNotBlank()) {
                        Text(
                            text = videoInfo.focusWord,
                            color = Color.White,
                            fontSize = 36.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.5).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (videoInfo.ipaLabel.isNotBlank()) {
                        Text(
                            text = videoInfo.ipaLabel,
                            color = Color(0xFFE2E8F0).copy(alpha = 0.85f),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // Centered YouTube-inspired red play circle
                Surface(
                    shape = CircleShape,
                    color = ChannelPalette.YouTubeRed.copy(alpha = 0.92f),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(54.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Abrir vídeo de pronúncia no YouTube",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                // Duration chip
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                ) {
                    Text(
                        text = videoInfo.durationLabel.ifBlank { "08:00" },
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = videoInfo.title,
                        color = ChannelPalette.TextPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        tint = ChannelPalette.AccentSky,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = videoInfo.channelName,
                    color = ChannelPalette.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Vídeo de uma fonte externa confiável • Toque para abrir",
                        color = ChannelPalette.TextMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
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

@Composable
private fun SequencePlayButton(
    isPlaying: Boolean,
    darkSurface: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = when {
        isPlaying -> ChannelPalette.AccentBlue
        darkSurface -> Color(0xFF1A2842)
        else -> Color(0xFF0F172A)
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (isPlaying) "Parar" else "Ouvir sequência",
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
