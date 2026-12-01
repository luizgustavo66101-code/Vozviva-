package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AvailableLanguages
import com.example.data.model.VoiceEngine
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.StatusGreen

@Composable
fun VoiceLanguageBar(
    sourceLang: String,
    targetLang: String,
    voiceEngine: VoiceEngine,
    isModelDownloading: Boolean,
    onSwapLanguages: () -> Unit,
    onOpenSourcePicker: () -> Unit,
    onOpenTargetPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    var rotated by remember { mutableStateOf(false) }

    val rotationAngle by animateFloatAsState(
        targetValue = if (rotated) 180f else 0f,
        animationSpec = tween(300),
        label = "swap_rotation"
    )

    val sourceInfo = AvailableLanguages.find(sourceLang)
    val targetInfo = AvailableLanguages.find(targetLang)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Main language pill
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
            modifier = Modifier.testTag("voice_language_bar")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Source Language Selector Chip (Opens Dedicated Screen)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
                    modifier = Modifier
                        .testTag("voice_source_lang_btn")
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpenSourcePicker() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = sourceInfo.flagEmoji, fontSize = 18.sp)
                        Spacer(modifier = Modifier.width(7.dp))
                        Column {
                            Text(
                                text = sourceInfo.displayName,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 13.5.sp
                                )
                            )
                            Text(
                                text = sourceInfo.code.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White.copy(alpha = 0.5f),
                                    fontSize = 10.sp
                                )
                            )
                        }
                    }
                }

                // Swap Button (touch target >= 48dp)
                IconButton(
                    onClick = {
                        rotated = !rotated
                        onSwapLanguages()
                    },
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(48.dp)
                        .testTag("voice_swap_languages_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = "Inverter idiomas da voz",
                        tint = AppleBlue,
                        modifier = Modifier
                            .size(22.dp)
                            .rotate(rotationAngle)
                    )
                }

                // Target Language Selector Chip (Opens Dedicated Screen)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
                    modifier = Modifier
                        .testTag("voice_target_lang_btn")
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpenTargetPicker() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = targetInfo.flagEmoji, fontSize = 18.sp)
                        Spacer(modifier = Modifier.width(7.dp))
                        Column {
                            Text(
                                text = targetInfo.displayName,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 13.5.sp
                                )
                            )
                            Text(
                                text = targetInfo.code.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White.copy(alpha = 0.5f),
                                    fontSize = 10.sp
                                )
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Engine / Offline status badge
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isModelDownloading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(10.dp),
                    strokeWidth = 1.5.dp,
                    color = AppleBlue
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Baixando pacote ML Kit offline…",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = AppleBlue,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            } else if (voiceEngine == VoiceEngine.NATIVE_MLKIT) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(StatusGreen)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "Tradução local ativa",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = StatusGreen.copy(alpha = 0.9f),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Cloud,
                    contentDescription = null,
                    tint = AppleBlue,
                    modifier = Modifier.size(11.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "Gemini Live API (Nuvem)",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = AppleBlue,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }
    }
}
