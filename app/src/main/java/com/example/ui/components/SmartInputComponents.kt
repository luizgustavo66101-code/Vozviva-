package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.input.AudioClipRecordingState
import com.example.data.input.DictationStatus
import com.example.data.input.SmartInputAttachment
import com.example.data.input.SmartInputReviewUiState
import com.example.data.input.SmartInputTextProcessor
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.StatusGreen

private val SmartCyan = Color(0xFF5AC8FA)
private val SmartCardBg = Color(0xFF131C2B)
private val SmartCardElevatedBg = Color(0xFF1A2538)
private val SmartBorder = Color(0xFF303B4D)

@Composable
internal fun SmartInputDictationBanner(
    status: DictationStatus,
    tagPrefix: String,
    onPauseOrResume: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = status != DictationStatus.IDLE,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        val isListening = status == DictationStatus.LISTENING
        val accentColor = if (isListening) StatusGreen else SmartCyan
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SmartCardBg,
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp)
                .testTag("${tagPrefix}_dictation_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Text(
                    text = if (isListening) {
                        stringResource(R.string.smart_input_dictation_listening)
                    } else {
                        stringResource(R.string.smart_input_dictation_paused)
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = ChatbotRefPalette.TextPrimary,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = SmartCardElevatedBg,
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(role = Role.Button, onClick = onPauseOrResume)
                        .testTag("${tagPrefix}_dictation_pause_resume")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isListening) {
                                stringResource(R.string.smart_input_dictation_pause)
                            } else {
                                stringResource(R.string.smart_input_dictation_resume)
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = accentColor,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp
                            )
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = AppleBlue,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(role = Role.Button, onClick = onFinish)
                        .testTag("${tagPrefix}_dictation_done")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.smart_input_dictation_done),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SmartInputReviewChip(
    enabled: Boolean,
    isReviewing: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentDesc = stringResource(R.string.smart_input_review_chip_desc)
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SmartCardElevatedBg,
        border = BorderStroke(1.dp, SmartCyan.copy(alpha = 0.42f)),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled && !isReviewing, role = Role.Button, onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (isReviewing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(13.dp),
                    strokeWidth = 1.8.dp,
                    color = SmartCyan
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.AutoFixHigh,
                    contentDescription = contentDesc,
                    tint = SmartCyan,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = stringResource(R.string.smart_input_review_chip),
                style = MaterialTheme.typography.labelSmall.copy(
                    color = ChatbotRefPalette.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp
                )
            )
        }
    }
}

@Composable
internal fun SmartInputReviewCard(
    reviewState: SmartInputReviewUiState,
    tagPrefix: String,
    onApplyCorrected: (String) -> Unit,
    onApplyReformulated: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = reviewState.isReviewing || reviewState.result != null || reviewState.errorMessage != null
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SmartCardBg,
            border = BorderStroke(1.dp, SmartCyan.copy(alpha = 0.40f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .testTag("${tagPrefix}_review_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoFixHigh,
                            contentDescription = null,
                            tint = SmartCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (reviewState.isReviewing) {
                                stringResource(R.string.smart_input_review_loading)
                            } else {
                                stringResource(R.string.smart_input_review_title)
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = ChatbotRefPalette.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onDismiss)
                            .testTag("${tagPrefix}_review_close"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.smart_input_review_close_desc),
                            tint = ChatbotRefPalette.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                when {
                    reviewState.isReviewing -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = SmartCyan
                            )
                            Text(
                                text = stringResource(R.string.smart_input_review_loading),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = ChatbotRefPalette.TextSecondary,
                                    fontSize = 12.sp
                                )
                            )
                        }
                    }

                    reviewState.errorMessage != null -> {
                        Text(
                            text = reviewState.errorMessage,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = ChatbotRefPalette.ErrorAccent,
                                fontSize = 12.sp
                            )
                        )
                    }

                    reviewState.result != null -> {
                        val res = reviewState.result
                        if (res.badges.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(res.badges) { badge ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = SmartCardElevatedBg,
                                        border = BorderStroke(1.dp, SmartBorder)
                                    ) {
                                        Text(
                                            text = badge,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = SmartCyan,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (!res.hasChanges) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = StatusGreen,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = stringResource(R.string.smart_input_review_no_changes),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = StatusGreen,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                            }
                        } else {
                            if (res.changeSummary.isNotBlank()) {
                                Text(
                                    text = res.changeSummary,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = ChatbotRefPalette.TextSecondary,
                                        fontSize = 11.5.sp
                                    )
                                )
                            }

                            val hasCorrectedDiff = res.correctedText.trim() != res.originalText.trim()
                            if (hasCorrectedDiff) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = SmartCardElevatedBg,
                                    border = BorderStroke(1.dp, AppleBlue.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.smart_input_review_corrected_label),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = ChatbotRefPalette.ElectricBlueText,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 10.5.sp
                                            )
                                        )
                                        Text(
                                            text = res.correctedText,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = ChatbotRefPalette.TextPrimary,
                                                fontSize = 13.sp,
                                                lineHeight = 18.sp
                                            ),
                                            maxLines = 5,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            val reformulated = res.reformulatedText?.takeIf { it.isNotBlank() }
                            if (reformulated != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = SmartCardElevatedBg,
                                    border = BorderStroke(1.dp, SmartCyan.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.smart_input_review_reformulated_label),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = SmartCyan,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 10.5.sp
                                            )
                                        )
                                        Text(
                                            text = reformulated,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = ChatbotRefPalette.TextPrimary,
                                                fontSize = 13.sp,
                                                lineHeight = 18.sp
                                            ),
                                            maxLines = 4,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (hasCorrectedDiff) {
                                    item {
                                        OutlinedButton(
                                            onClick = { onApplyCorrected(res.correctedText) },
                                            shape = RoundedCornerShape(18.dp),
                                            border = BorderStroke(1.dp, AppleBlue),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = AppleBlue,
                                                contentColor = Color.White
                                            ),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("${tagPrefix}_review_apply_correction")
                                        ) {
                                            Text(
                                                text = stringResource(R.string.smart_input_review_apply),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                                if (reformulated != null) {
                                    item {
                                        OutlinedButton(
                                            onClick = { onApplyReformulated(reformulated) },
                                            shape = RoundedCornerShape(18.dp),
                                            border = BorderStroke(1.dp, SmartCyan.copy(alpha = 0.65f)),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = SmartCardElevatedBg,
                                                contentColor = SmartCyan
                                            ),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("${tagPrefix}_review_apply_reformulation")
                                        ) {
                                            Text(
                                                text = stringResource(R.string.smart_input_review_use_reformulation),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                                item {
                                    TextButton(
                                        onClick = onDismiss,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("${tagPrefix}_review_keep_original")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.smart_input_review_keep_original),
                                            color = ChatbotRefPalette.TextSecondary,
                                            fontSize = 12.sp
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
}

@Composable
internal fun SmartInputAttachmentStrip(
    attachments: List<SmartInputAttachment>,
    playingAttachmentId: String?,
    onTogglePlayAudio: (SmartInputAttachment.AudioAttachment) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (attachments.isEmpty()) return
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .testTag("chatbot_attachment_strip"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(attachments, key = { it.id }) { attachment ->
            when (attachment) {
                is SmartInputAttachment.ImageAttachment -> {
                    val bitmapImage = remember(attachment.id, attachment.bitmap) {
                        attachment.bitmap.asImageBitmap()
                    }
                    Box(
                        modifier = Modifier
                            .size(width = 76.dp, height = 64.dp)
                            .testTag("chatbot_attachment_image_${attachment.id}")
                    ) {
                        Image(
                            bitmap = bitmapImage,
                            contentDescription = attachment.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, SmartBorder, RoundedCornerShape(12.dp))
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .minimumInteractiveComponentSize()
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(0xCC090B10))
                                .border(1.dp, SmartBorder, CircleShape)
                                .clickable(role = Role.Button) {
                                    onRemoveAttachment(attachment.id)
                                }
                                .testTag("btn_remove_attachment_${attachment.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(
                                    R.string.chatbot_attachment_remove_desc,
                                    attachment.displayName
                                ),
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }

                is SmartInputAttachment.AudioAttachment -> {
                    val isPlaying = playingAttachmentId == attachment.id
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SmartCardElevatedBg,
                        border = BorderStroke(
                            1.dp,
                            if (isPlaying) AppleBlue else SmartBorder
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .widthIn(max = 220.dp)
                            .testTag("chatbot_attachment_audio_${attachment.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 6.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(if (isPlaying) AppleBlue else SmartCardBg)
                                    .clickable(role = Role.Button) {
                                        onTogglePlayAudio(attachment)
                                    }
                                    .testTag("btn_play_attachment_${attachment.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) {
                                        stringResource(R.string.chatbot_attachment_stop_desc)
                                    } else {
                                        stringResource(R.string.chatbot_attachment_play_desc)
                                    },
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = attachment.displayName,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = ChatbotRefPalette.TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.5.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = SmartInputTextProcessor.formatDurationMmSs(attachment.durationMs),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = SmartCyan,
                                        fontSize = 10.5.sp
                                    )
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button) {
                                        onRemoveAttachment(attachment.id)
                                    }
                                    .testTag("btn_remove_attachment_${attachment.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(
                                        R.string.chatbot_attachment_remove_desc,
                                        attachment.displayName
                                    ),
                                    tint = ChatbotRefPalette.TextSecondary,
                                    modifier = Modifier.size(15.dp)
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
internal fun SmartInputAudioClipBar(
    recordingState: AudioClipRecordingState,
    onCancel: () -> Unit,
    onFinishAttach: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = recordingState.isRecording,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SmartCardBg,
            border = BorderStroke(1.dp, AppleBlue.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp)
                .testTag("chatbot_audio_clip_bar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = null,
                    tint = AppleBlue,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(
                        R.string.chatbot_audio_clip_recording,
                        SmartInputTextProcessor.formatDurationMmSs(recordingState.durationMs)
                    ),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = ChatbotRefPalette.TextPrimary,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                TextButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_chatbot_audio_cancel")
                ) {
                    Text(
                        text = stringResource(R.string.chatbot_audio_clip_cancel),
                        color = ChatbotRefPalette.TextSecondary,
                        fontSize = 12.sp
                    )
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = AppleBlue,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(role = Role.Button, onClick = onFinishAttach)
                        .testTag("btn_chatbot_audio_attach")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.chatbot_audio_clip_attach),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        )
                    }
                }
            }
        }
    }
}
