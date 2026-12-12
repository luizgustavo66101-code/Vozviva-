package com.example.ui.learn

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.graphics.BitmapFactory
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.learn.LearnContrastPair
import com.example.data.learn.LearnDialogueLine
import com.example.data.learn.LearnFeedItem
import com.example.data.learn.LearnVisualBoardData
import com.example.data.learn.LearnVisualFormat
import com.example.data.learn.LearnVocabRow
import com.example.data.learn.SpatialPose
import com.example.data.model.AvailableLanguages
import java.io.File

/**
 * Extracts ordered spoken target-language phrases from a LearnFeedItem so
 * "Ouvir sequência" highlights visual board items 1-to-1 with their rendered order.
 */
fun extractLearnSequencePhrases(item: LearnFeedItem): List<String> {
    val board = item.payload.visualBoard
    if (board != null) {
        val boardPhrases = when (board.format) {
            LearnVisualFormat.DIALOGUE_SCENE -> board.dialogueLines.map { it.targetText }
            LearnVisualFormat.NATURAL_CONTRAST -> board.contrastPairs.map { it.naturalText }
            LearnVisualFormat.COMPARISON_TABLE -> {
                if (board.contrastPairs.isNotEmpty()) board.contrastPairs.map { it.naturalText }
                else board.rows.map { it.term }
            }
            else -> {
                if (board.rows.isNotEmpty()) board.rows.map { it.term }
                else if (board.contrastPairs.isNotEmpty()) board.contrastPairs.map { it.naturalText }
                else board.dialogueLines.map { it.targetText }
            }
        }.map { it.trim() }.filter { it.isNotBlank() }
        if (boardPhrases.isNotEmpty()) return boardPhrases
    }
    return buildList {
        if (item.payload.targetPhrase.isNotBlank()) add(item.payload.targetPhrase.trim())
        if (item.payload.exampleTarget.isNotBlank() &&
            !item.payload.exampleTarget.equals(item.payload.targetPhrase, ignoreCase = true)
        ) {
            add(item.payload.exampleTarget.trim())
        }
    }
}

@Composable
fun LearnVisualBoardRenderer(
    item: LearnFeedItem,
    board: LearnVisualBoardData,
    activePhraseKey: String?,
    isSequencePlaying: Boolean,
    activeSequenceIndex: Int,
    onSpeakPhrase: (phraseKey: String, text: String) -> Unit,
    onToggleSequence: () -> Unit,
    onOpenLightbox: (() -> Unit)? = null,
    isExpandedInLightbox: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = LearnThemeCatalog.resolveBoardPalette(board.palette)
    val targetFlag = AvailableLanguages.find(item.targetLanguage).flagEmoji
    val nativeFlag = AvailableLanguages.find(item.nativeLanguage).flagEmoji

    // AI_ILLUSTRATION renders frameless 16:9 image directly if file exists, falling back cleanly to INFOGRAPHIC
    if (board.format == LearnVisualFormat.AI_ILLUSTRATION) {
        val file = item.payload.aiIllustrationPath?.let { File(it) }?.takeIf { it.exists() }
        if (file != null) {
            LearnAiIllustrationFramelessCard(
                item = item,
                file = file,
                badgeLabel = board.badgeLabel.ifBlank { "CENA ILUSTRADA" },
                onOpenLightbox = onOpenLightbox,
                modifier = modifier
            )
            return
        }
    }

    val containerShape = if (isExpandedInLightbox) {
        RoundedCornerShape(18.dp)
    } else {
        RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
    }

    Surface(
        shape = containerShape,
        color = palette.containerBg,
        border = if (isExpandedInLightbox) BorderStroke(1.dp, palette.containerBorder) else null,
        modifier = modifier
            .fillMaxWidth()
            .testTag("learn_visual_board_${board.format.name.lowercase()}_${item.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Board Header: Badge + Title + optional Expand icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (board.badgeLabel.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = palette.badgeBg
                        ) {
                            Text(
                                text = board.badgeLabel.uppercase(),
                                color = palette.badgeText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.7.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (board.boardTitle.isNotBlank()) {
                        Text(
                            text = board.boardTitle,
                            color = palette.titleText,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 20.sp
                        )
                    }
                    if (board.boardSubtitle.isNotBlank()) {
                        Text(
                            text = board.boardSubtitle,
                            color = palette.secondaryText,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                }

                if (onOpenLightbox != null && !isExpandedInLightbox) {
                    IconButton(
                        onClick = onOpenLightbox,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("learn_board_expand_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.OpenInFull,
                            contentDescription = "Ampliar quadro didático",
                            tint = palette.secondaryText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Format-specific editorial body (all 11 native formats)
            when (board.format) {
                LearnVisualFormat.DIALOGUE_SCENE -> {
                    DialogueSceneBoardBody(
                        itemId = item.id,
                        lines = board.dialogueLines,
                        targetFlag = targetFlag,
                        nativeFlag = nativeFlag,
                        palette = palette,
                        activePhraseKey = activePhraseKey,
                        isSequencePlaying = isSequencePlaying,
                        activeSequenceIndex = activeSequenceIndex,
                        onSpeakPhrase = onSpeakPhrase
                    )
                }
                LearnVisualFormat.NATURAL_CONTRAST -> {
                    NaturalContrastBoardBody(
                        itemId = item.id,
                        pairs = board.contrastPairs,
                        fallbackRows = board.rows,
                        targetFlag = targetFlag,
                        palette = palette,
                        activePhraseKey = activePhraseKey,
                        isSequencePlaying = isSequencePlaying,
                        activeSequenceIndex = activeSequenceIndex,
                        onSpeakPhrase = onSpeakPhrase
                    )
                }
                LearnVisualFormat.PREPOSITION_DIAGRAM -> {
                    PrepositionDiagramBoardBody(
                        itemId = item.id,
                        rows = board.rows,
                        palette = palette,
                        activePhraseKey = activePhraseKey,
                        isSequencePlaying = isSequencePlaying,
                        activeSequenceIndex = activeSequenceIndex,
                        onSpeakPhrase = onSpeakPhrase
                    )
                }
                LearnVisualFormat.MIND_MAP -> {
                    MindMapBoardBody(
                        itemId = item.id,
                        centralConcept = board.centralConcept.ifBlank { item.payload.targetPhrase.ifBlank { board.boardTitle } },
                        rows = board.rows,
                        palette = palette,
                        activePhraseKey = activePhraseKey,
                        isSequencePlaying = isSequencePlaying,
                        activeSequenceIndex = activeSequenceIndex,
                        onSpeakPhrase = onSpeakPhrase
                    )
                }
                LearnVisualFormat.COMPARISON_TABLE -> {
                    ComparisonTableBoardBody(
                        itemId = item.id,
                        pairs = board.contrastPairs,
                        rows = board.rows,
                        targetFlag = targetFlag,
                        nativeFlag = nativeFlag,
                        palette = palette,
                        activePhraseKey = activePhraseKey,
                        isSequencePlaying = isSequencePlaying,
                        activeSequenceIndex = activeSequenceIndex,
                        onSpeakPhrase = onSpeakPhrase
                    )
                }
                LearnVisualFormat.ILLUSTRATED_VOCAB -> {
                    IllustratedVocabBoardBody(
                        itemId = item.id,
                        rows = board.rows,
                        targetFlag = targetFlag,
                        palette = palette,
                        activePhraseKey = activePhraseKey,
                        isSequencePlaying = isSequencePlaying,
                        activeSequenceIndex = activeSequenceIndex,
                        onSpeakPhrase = onSpeakPhrase
                    )
                }
                LearnVisualFormat.EXPRESSION_WAYS -> {
                    ExpressionWaysBoardBody(
                        itemId = item.id,
                        rows = board.rows,
                        targetFlag = targetFlag,
                        palette = palette,
                        activePhraseKey = activePhraseKey,
                        isSequencePlaying = isSequencePlaying,
                        activeSequenceIndex = activeSequenceIndex,
                        onSpeakPhrase = onSpeakPhrase
                    )
                }
                LearnVisualFormat.THEMATIC_SCHEME -> {
                    ThematicSchemeBoardBody(
                        itemId = item.id,
                        rows = board.rows,
                        palette = palette,
                        activePhraseKey = activePhraseKey,
                        isSequencePlaying = isSequencePlaying,
                        activeSequenceIndex = activeSequenceIndex,
                        onSpeakPhrase = onSpeakPhrase
                    )
                }
                LearnVisualFormat.GRAMMAR_BOARD -> {
                    GrammarBoardBody(
                        itemId = item.id,
                        formula = board.centralConcept.ifBlank { item.payload.targetPhrase },
                        rows = board.rows,
                        palette = palette,
                        activePhraseKey = activePhraseKey,
                        isSequencePlaying = isSequencePlaying,
                        activeSequenceIndex = activeSequenceIndex,
                        onSpeakPhrase = onSpeakPhrase
                    )
                }
                LearnVisualFormat.INFOGRAPHIC,
                LearnVisualFormat.AI_ILLUSTRATION -> {
                    InfographicBoardBody(
                        itemId = item.id,
                        heroText = board.centralConcept.ifBlank { item.payload.targetPhrase },
                        rows = board.rows,
                        targetFlag = targetFlag,
                        palette = palette,
                        activePhraseKey = activePhraseKey,
                        isSequencePlaying = isSequencePlaying,
                        activeSequenceIndex = activeSequenceIndex,
                        onSpeakPhrase = onSpeakPhrase
                    )
                }
            }

            // Bottom sequence playback bar
            if (extractLearnSequencePhrases(item).size >= 2) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSequencePlaying) palette.accent else palette.itemBg,
                        border = BorderStroke(
                            1.dp,
                            if (isSequencePlaying) palette.accent else palette.containerBorder
                        ),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onToggleSequence)
                            .testTag("learn_board_sequence_btn_${item.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (isSequencePlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = if (isSequencePlaying) Color.White else palette.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isSequencePlaying) "Parar sequência" else "Ouvir sequência",
                                color = if (isSequencePlaying) Color.White else palette.titleText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Text(
                        text = "Toque em um item para ouvir",
                        color = palette.secondaryText,
                        fontSize = 10.5.sp
                    )
                }
            }
        }
    }
}

@Composable
fun LearnAiIllustrationFramelessCard(
    item: LearnFeedItem,
    file: File,
    badgeLabel: String = "",
    onOpenLightbox: (() -> Unit)?,
    mediaShape: Shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val initialBounds = remember(file.absolutePath) {
        runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            if (opts.outWidth > 0 && opts.outHeight > 0) {
                opts.outWidth.toFloat() to opts.outHeight.toFloat()
            } else {
                0f to 0f
            }
        }.getOrDefault(0f to 0f)
    }
    var intrinsicWidthPx by remember(file.absolutePath) { mutableFloatStateOf(initialBounds.first) }
    var intrinsicHeightPx by remember(file.absolutePath) { mutableFloatStateOf(initialBounds.second) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(mediaShape)
            .background(Color(0xFF0C1524))
            .then(
                if (onOpenLightbox != null) {
                    Modifier.clickable(onClick = onOpenLightbox)
                } else {
                    Modifier
                }
            )
            .testTag("learn_ai_illustration_${item.id}"),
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

        SubcomposeAsyncImage(
            model = ImageRequest.Builder(context)
                .data(file)
                .crossfade(true)
                .allowRgb565(true)
                .build(),
            contentDescription = item.payload.headline,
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
                        .background(Color(0xFF101D33)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = Color(0xFF60A5FA),
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        )
    }
}

// 1. DIALOGUE_SCENE
@Composable
private fun DialogueSceneBoardBody(
    itemId: Long,
    lines: List<LearnDialogueLine>,
    targetFlag: String,
    nativeFlag: String,
    palette: EditorialBoardColors,
    activePhraseKey: String?,
    isSequencePlaying: Boolean,
    activeSequenceIndex: Int,
    onSpeakPhrase: (String, String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        lines.forEachIndexed { idx, line ->
            val phraseKey = "learn_${itemId}_dlg_$idx"
            val isHighlighted = activePhraseKey == phraseKey || (isSequencePlaying && activeSequenceIndex == idx)
            val bubbleBg by animateColorAsState(
                targetValue = when {
                    isHighlighted -> palette.itemHighlightBg
                    line.isUser -> palette.accent.copy(alpha = if (palette.isLight) 0.14f else 0.22f)
                    else -> palette.itemBg
                },
                animationSpec = spring(),
                label = "dlg_bg"
            )
            val borderColor = if (isHighlighted) palette.accent else palette.containerBorder

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (line.isUser) Arrangement.End else Arrangement.Start
            ) {
                Surface(
                    shape = RoundedCornerShape(
                        topStart = if (line.isUser) 14.dp else 4.dp,
                        topEnd = if (line.isUser) 4.dp else 14.dp,
                        bottomStart = 14.dp,
                        bottomEnd = 14.dp
                    ),
                    color = bubbleBg,
                    border = BorderStroke(if (isHighlighted) 1.5.dp else 1.dp, borderColor),
                    modifier = Modifier
                        .fillMaxWidth(0.90f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSpeakPhrase(phraseKey, line.targetText) }
                        .testTag("learn_dialogue_line_${itemId}_$idx")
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
                                text = "$targetFlag ${line.speaker.ifBlank { if (line.isUser) "Você" else "Interlocutor" }}",
                                color = palette.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Ouvir fala",
                                tint = if (isHighlighted) palette.accent else palette.secondaryText,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = line.targetText,
                            color = palette.titleText,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 19.sp
                        )
                        val phoneticCombined = buildPhoneticLine(line.phoneticForNative, line.ipa)
                        if (phoneticCombined.isNotBlank()) {
                            Text(
                                text = phoneticCombined,
                                color = palette.accent,
                                fontSize = 11.5.sp,
                                fontStyle = FontStyle.Italic
                            )
                        }
                        if (line.nativeTranslation.isNotBlank()) {
                            Text(
                                text = "$nativeFlag ${line.nativeTranslation}",
                                color = palette.secondaryText,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

// 2. NATURAL_CONTRAST
@Composable
private fun NaturalContrastBoardBody(
    itemId: Long,
    pairs: List<LearnContrastPair>,
    fallbackRows: List<LearnVocabRow>,
    targetFlag: String,
    palette: EditorialBoardColors,
    activePhraseKey: String?,
    isSequencePlaying: Boolean,
    activeSequenceIndex: Int,
    onSpeakPhrase: (String, String) -> Unit
) {
    val effectivePairs = if (pairs.isNotEmpty()) {
        pairs
    } else {
        fallbackRows.map {
            LearnContrastPair(
                avoidLiteral = it.meaning,
                avoidNote = "Literal",
                naturalText = it.term,
                phoneticForNative = it.phoneticForNative,
                ipa = it.ipa
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        effectivePairs.forEachIndexed { idx, pair ->
            val phraseKey = "learn_${itemId}_cnt_$idx"
            val isHighlighted = activePhraseKey == phraseKey || (isSequencePlaying && activeSequenceIndex == idx)
            val rowBg by animateColorAsState(
                targetValue = if (isHighlighted) palette.itemHighlightBg else palette.itemBg,
                animationSpec = spring(),
                label = "cnt_bg"
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = rowBg,
                border = BorderStroke(
                    if (isHighlighted) 1.5.dp else 1.dp,
                    if (isHighlighted) palette.accent else palette.containerBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSpeakPhrase(phraseKey, pair.naturalText) }
                    .testTag("learn_contrast_pair_${itemId}_$idx")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    // Avoid literal row
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            tint = Color(0xFFDC2626),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = buildString {
                                append("Evite: ")
                                append(pair.avoidLiteral)
                                if (pair.avoidNote.isNotBlank()) append(" (${pair.avoidNote})")
                            },
                            color = if (palette.isLight) Color(0xFFB91C1C) else Color(0xFFFCA5A5),
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }

                    // Natural native row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = Color(0xFF16A34A),
                                modifier = Modifier.size(15.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "$targetFlag ${pair.naturalText}",
                                    color = palette.titleText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                val phonetic = buildPhoneticLine(pair.phoneticForNative, pair.ipa)
                                if (phonetic.isNotBlank()) {
                                    Text(
                                        text = phonetic,
                                        color = palette.secondaryText,
                                        fontSize = 11.5.sp,
                                        fontStyle = FontStyle.Italic
                                    )
                                }
                                if (pair.nativeMeaning.isNotBlank()) {
                                    Text(
                                        text = pair.nativeMeaning,
                                        color = palette.secondaryText,
                                        fontSize = 11.5.sp
                                    )
                                }
                            }
                        }

                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Ouvir forma natural",
                            tint = if (isHighlighted) palette.accent else palette.secondaryText,
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .size(17.dp)
                        )
                    }
                }
            }
        }
    }
}

// 3. PREPOSITION_DIAGRAM (using LearnSpatialCanvas 12 poses)
@Composable
private fun PrepositionDiagramBoardBody(
    itemId: Long,
    rows: List<LearnVocabRow>,
    palette: EditorialBoardColors,
    activePhraseKey: String?,
    isSequencePlaying: Boolean,
    activeSequenceIndex: Int,
    onSpeakPhrase: (String, String) -> Unit
) {
    val chunked = rows.chunked(2)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        chunked.forEachIndexed { rowIdx, pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEachIndexed { colIdx, itemRow ->
                    val globalIdx = rowIdx * 2 + colIdx
                    val phraseKey = "learn_${itemId}_prep_$globalIdx"
                    val isHighlighted = activePhraseKey == phraseKey ||
                        (isSequencePlaying && activeSequenceIndex == globalIdx)
                    val pose = itemRow.spatialPose ?: SpatialPose.entries[globalIdx % SpatialPose.entries.size]

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isHighlighted) palette.itemHighlightBg else palette.itemBg,
                        border = BorderStroke(
                            if (isHighlighted) 1.5.dp else 1.dp,
                            if (isHighlighted) palette.accent else palette.containerBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSpeakPhrase(phraseKey, itemRow.term) }
                            .testTag("learn_spatial_tile_${itemId}_$globalIdx")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            LearnSpatialCanvas(
                                pose = pose,
                                palette = palette,
                                isHighlighted = isHighlighted,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(66.dp)
                            )
                            Text(
                                text = itemRow.term,
                                color = palette.titleText,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            val phonetic = buildPhoneticLine(itemRow.phoneticForNative, itemRow.ipa)
                            if (phonetic.isNotBlank()) {
                                Text(
                                    text = phonetic,
                                    color = palette.accent,
                                    fontSize = 10.5.sp,
                                    fontStyle = FontStyle.Italic,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (itemRow.meaning.isNotBlank()) {
                                Text(
                                    text = itemRow.meaning,
                                    color = palette.secondaryText,
                                    fontSize = 11.5.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

// 4. MIND_MAP
@Composable
private fun MindMapBoardBody(
    itemId: Long,
    centralConcept: String,
    rows: List<LearnVocabRow>,
    palette: EditorialBoardColors,
    activePhraseKey: String?,
    isSequencePlaying: Boolean,
    activeSequenceIndex: Int,
    onSpeakPhrase: (String, String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Central Concept Hub
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = palette.accent,
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .clickable { onSpeakPhrase("learn_${itemId}_hub", centralConcept) }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = centralConcept,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Ouvir conceito central",
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        // Radiating connector lines
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp)
        ) {
            val midX = size.width / 2f
            val stroke = 2f
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))
            drawLine(palette.accent.copy(alpha = 0.7f), Offset(midX, 0f), Offset(midX, size.height), stroke, StrokeCap.Round)
            drawLine(palette.accent.copy(alpha = 0.5f), Offset(midX, 2f), Offset(size.width * 0.22f, size.height), stroke, StrokeCap.Round, pathEffect = dash)
            drawLine(palette.accent.copy(alpha = 0.5f), Offset(midX, 2f), Offset(size.width * 0.78f, size.height), stroke, StrokeCap.Round, pathEffect = dash)
        }

        // Branch nodes in 2-column grid
        rows.chunked(2).forEachIndexed { rowIdx, pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEachIndexed { colIdx, node ->
                    val globalIdx = rowIdx * 2 + colIdx
                    val phraseKey = "learn_${itemId}_mm_$globalIdx"
                    val isHighlighted = activePhraseKey == phraseKey ||
                        (isSequencePlaying && activeSequenceIndex == globalIdx)
                    InteractiveBoardRowTile(
                        row = node,
                        palette = palette,
                        isHighlighted = isHighlighted,
                        onClick = { onSpeakPhrase(phraseKey, node.term) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("learn_mindmap_node_${itemId}_$globalIdx")
                    )
                }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

// 5. COMPARISON_TABLE
@Composable
private fun ComparisonTableBoardBody(
    itemId: Long,
    pairs: List<LearnContrastPair>,
    rows: List<LearnVocabRow>,
    targetFlag: String,
    nativeFlag: String,
    palette: EditorialBoardColors,
    activePhraseKey: String?,
    isSequencePlaying: Boolean,
    activeSequenceIndex: Int,
    onSpeakPhrase: (String, String) -> Unit
) {
    val entries = if (pairs.isNotEmpty()) {
        pairs.map { Triple(it.naturalText, it.avoidLiteral, buildPhoneticLine(it.phoneticForNative, it.ipa)) }
    } else {
        rows.map { Triple(it.term, it.meaning, buildPhoneticLine(it.phoneticForNative, it.ipa)) }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = palette.itemBg,
        border = BorderStroke(1.dp, palette.containerBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Table header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.badgeBg)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "$targetFlag Forma natural",
                    color = palette.badgeText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1.1f)
                )
                Text(
                    text = "$nativeFlag Equivalência",
                    color = palette.badgeText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(0.9f)
                )
            }

            entries.forEachIndexed { idx, (left, right, phonetic) ->
                val phraseKey = "learn_${itemId}_tbl_$idx"
                val isHighlighted = activePhraseKey == phraseKey ||
                    (isSequencePlaying && activeSequenceIndex == idx)
                if (idx > 0) {
                    HorizontalDivider(color = palette.divider, thickness = 0.8.dp)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isHighlighted) palette.itemHighlightBg else Color.Transparent)
                        .clickable { onSpeakPhrase(phraseKey, left) }
                        .padding(horizontal = 10.dp, vertical = 9.dp)
                        .testTag("learn_table_row_${itemId}_$idx"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1.1f)) {
                        Text(
                            text = left,
                            color = palette.titleText,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (phonetic.isNotBlank()) {
                            Text(
                                text = phonetic,
                                color = palette.accent,
                                fontSize = 10.5.sp,
                                fontStyle = FontStyle.Italic
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = right,
                        color = palette.secondaryText,
                        fontSize = 12.5.sp,
                        modifier = Modifier.weight(0.8f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Ouvir expressão",
                        tint = if (isHighlighted) palette.accent else palette.secondaryText,
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .size(16.dp)
                    )
                }
            }
        }
    }
}

// 6. ILLUSTRATED_VOCAB
@Composable
private fun IllustratedVocabBoardBody(
    itemId: Long,
    rows: List<LearnVocabRow>,
    targetFlag: String,
    palette: EditorialBoardColors,
    activePhraseKey: String?,
    isSequencePlaying: Boolean,
    activeSequenceIndex: Int,
    onSpeakPhrase: (String, String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.chunked(2).forEachIndexed { rowIdx, pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEachIndexed { colIdx, vocab ->
                    val globalIdx = rowIdx * 2 + colIdx
                    val phraseKey = "learn_${itemId}_voc_$globalIdx"
                    val isHighlighted = activePhraseKey == phraseKey ||
                        (isSequencePlaying && activeSequenceIndex == globalIdx)
                    InteractiveBoardRowTile(
                        row = vocab,
                        palette = palette,
                        isHighlighted = isHighlighted,
                        prefixEmoji = targetFlag,
                        onClick = { onSpeakPhrase(phraseKey, vocab.term) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("learn_vocab_tile_${itemId}_$globalIdx")
                    )
                }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

// 7. EXPRESSION_WAYS
@Composable
private fun ExpressionWaysBoardBody(
    itemId: Long,
    rows: List<LearnVocabRow>,
    targetFlag: String,
    palette: EditorialBoardColors,
    activePhraseKey: String?,
    isSequencePlaying: Boolean,
    activeSequenceIndex: Int,
    onSpeakPhrase: (String, String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        rows.forEachIndexed { idx, row ->
            val phraseKey = "learn_${itemId}_way_$idx"
            val isHighlighted = activePhraseKey == phraseKey ||
                (isSequencePlaying && activeSequenceIndex == idx)

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isHighlighted) palette.itemHighlightBg else palette.itemBg,
                border = BorderStroke(
                    if (isHighlighted) 1.5.dp else 1.dp,
                    if (isHighlighted) palette.accent else palette.containerBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSpeakPhrase(phraseKey, row.term) }
                    .testTag("learn_way_row_${itemId}_$idx")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(palette.badgeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${idx + 1}",
                            color = palette.badgeText,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "$targetFlag ${row.term}",
                                color = palette.titleText,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (row.categoryTag.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = palette.badgeBg
                                ) {
                                    Text(
                                        text = row.categoryTag,
                                        color = palette.badgeText,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        val phonetic = buildPhoneticLine(row.phoneticForNative, row.ipa)
                        if (phonetic.isNotBlank()) {
                            Text(
                                text = phonetic,
                                color = palette.accent,
                                fontSize = 11.sp,
                                fontStyle = FontStyle.Italic
                            )
                        }
                        if (row.meaning.isNotBlank()) {
                            Text(
                                text = row.meaning,
                                color = palette.secondaryText,
                                fontSize = 12.sp
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Ouvir opção ${idx + 1}",
                        tint = if (isHighlighted) palette.accent else palette.secondaryText,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

// 8. THEMATIC_SCHEME
@Composable
private fun ThematicSchemeBoardBody(
    itemId: Long,
    rows: List<LearnVocabRow>,
    palette: EditorialBoardColors,
    activePhraseKey: String?,
    isSequencePlaying: Boolean,
    activeSequenceIndex: Int,
    onSpeakPhrase: (String, String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        rows.forEachIndexed { idx, row ->
            val phraseKey = "learn_${itemId}_thm_$idx"
            val isHighlighted = activePhraseKey == phraseKey ||
                (isSequencePlaying && activeSequenceIndex == idx)

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isHighlighted) palette.itemHighlightBg else palette.itemBg,
                border = BorderStroke(
                    if (isHighlighted) 1.5.dp else 1.dp,
                    if (isHighlighted) palette.accent else palette.containerBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSpeakPhrase(phraseKey, row.term) }
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(54.dp)
                            .background(palette.accent)
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (row.categoryTag.isNotBlank()) {
                            Text(
                                text = row.categoryTag.uppercase(),
                                color = palette.accent,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp
                            )
                        }
                        Text(
                            text = row.term,
                            color = palette.titleText,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val phonetic = buildPhoneticLine(row.phoneticForNative, row.ipa)
                        if (phonetic.isNotBlank()) {
                            Text(
                                text = phonetic,
                                color = palette.secondaryText,
                                fontSize = 11.sp,
                                fontStyle = FontStyle.Italic
                            )
                        }
                        if (row.meaning.isNotBlank()) {
                            Text(
                                text = row.meaning,
                                color = palette.secondaryText,
                                fontSize = 12.sp
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Ouvir frase",
                        tint = if (isHighlighted) palette.accent else palette.secondaryText,
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .size(16.dp)
                    )
                }
            }
        }
    }
}

// 9. GRAMMAR_BOARD
@Composable
private fun GrammarBoardBody(
    itemId: Long,
    formula: String,
    rows: List<LearnVocabRow>,
    palette: EditorialBoardColors,
    activePhraseKey: String?,
    isSequencePlaying: Boolean,
    activeSequenceIndex: Int,
    onSpeakPhrase: (String, String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (formula.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = palette.badgeBg,
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = formula,
                    color = palette.titleText,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
        ExpressionWaysBoardBody(
            itemId = itemId,
            rows = rows,
            targetFlag = "",
            palette = palette,
            activePhraseKey = activePhraseKey,
            isSequencePlaying = isSequencePlaying,
            activeSequenceIndex = activeSequenceIndex,
            onSpeakPhrase = onSpeakPhrase
        )
    }
}

// 10. INFOGRAPHIC
@Composable
private fun InfographicBoardBody(
    itemId: Long,
    heroText: String,
    rows: List<LearnVocabRow>,
    targetFlag: String,
    palette: EditorialBoardColors,
    activePhraseKey: String?,
    isSequencePlaying: Boolean,
    activeSequenceIndex: Int,
    onSpeakPhrase: (String, String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (heroText.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.accent.copy(alpha = if (palette.isLight) 0.12f else 0.18f),
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSpeakPhrase("learn_${itemId}_hero", heroText) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$targetFlag $heroText".trim(),
                        color = palette.titleText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Ouvir destaque",
                        tint = palette.accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        ExpressionWaysBoardBody(
            itemId = itemId,
            rows = rows,
            targetFlag = targetFlag,
            palette = palette,
            activePhraseKey = activePhraseKey,
            isSequencePlaying = isSequencePlaying,
            activeSequenceIndex = activeSequenceIndex,
            onSpeakPhrase = onSpeakPhrase
        )
    }
}

@Composable
private fun InteractiveBoardRowTile(
    row: LearnVocabRow,
    palette: EditorialBoardColors,
    isHighlighted: Boolean,
    onClick: () -> Unit,
    prefixEmoji: String = "",
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isHighlighted) palette.itemHighlightBg else palette.itemBg,
        border = BorderStroke(
            if (isHighlighted) 1.5.dp else 1.dp,
            if (isHighlighted) palette.accent else palette.containerBorder
        ),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (row.categoryTag.isNotBlank()) {
                    Text(
                        text = row.categoryTag.uppercase(),
                        color = palette.accent,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Ouvir termo",
                    tint = if (isHighlighted) palette.accent else palette.secondaryText,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = if (prefixEmoji.isNotBlank()) "$prefixEmoji ${row.term}" else row.term,
                color = palette.titleText,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 17.sp
            )
            val phonetic = buildPhoneticLine(row.phoneticForNative, row.ipa)
            if (phonetic.isNotBlank()) {
                Text(
                    text = phonetic,
                    color = palette.accent,
                    fontSize = 10.5.sp,
                    fontStyle = FontStyle.Italic,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (row.meaning.isNotBlank()) {
                Text(
                    text = row.meaning,
                    color = palette.secondaryText,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp
                )
            }
        }
    }
}

private fun buildPhoneticLine(phoneticForNative: String, ipa: String): String = buildString {
    if (phoneticForNative.isNotBlank()) append(phoneticForNative.trim())
    if (ipa.isNotBlank()) {
        if (isNotEmpty()) append(" • ")
        append(ipa.trim())
    }
}
