package com.example.ui.learn

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.learn.LearnLevel
import com.example.data.model.AvailableLanguages
import com.example.ui.components.AnaCircularAvatar
import java.util.Locale

private enum class ChannelLanguageRole {
    NATIVE,
    TARGET
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LearnChannelInfoScreen(
    state: LearnUiState,
    theme: LearnResolvedTheme,
    onNavigateBack: () -> Unit,
    onRefreshEdition: () -> Unit,
    onOpenSavedPosts: () -> Unit,
    onSwapLanguages: () -> Unit,
    onSelectNativeLanguage: (String) -> Unit,
    onSelectTargetLanguage: (String) -> Unit,
    onSelectLevel: (LearnLevel) -> Unit,
    onOpenAnaChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val nativeLangInfo = remember(state.nativeLanguage) { AvailableLanguages.find(state.nativeLanguage) }
    val targetLangInfo = remember(state.targetLanguage) { AvailableLanguages.find(state.targetLanguage) }
    val channelTitle = remember(targetLangInfo.displayName) {
        "${targetLangInfo.displayName.uppercase(Locale.getDefault())} • ANA"
    }
    val remainingGenerations = (state.dailyGenerationsLimit - state.dailyGenerationsUsed).coerceAtLeast(0)

    var activeLanguageRoleSheet by remember { mutableStateOf<ChannelLanguageRole?>(null) }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(theme.canvasBg, theme.canvasBgEnd)
                )
            )
            .testTag("learn_channel_info_screen"),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(theme.chromeBg)
            ) {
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
                            .testTag("learn_info_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Voltar ao canal",
                            tint = theme.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Dados do canal",
                        color = theme.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                HorizontalDivider(color = theme.bubbleBorder.copy(alpha = 0.7f), thickness = 0.8.dp)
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
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 20.dp)
                    .testTag("learn_info_scroll_container"),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Identity Hero: Ana Avatar with target language flag badge + Channel Name + Subtitle
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .testTag("learn_info_avatar"),
                        contentAlignment = Alignment.Center
                    ) {
                        AnaCircularAvatar(
                            size = 78.dp,
                            contentDescription = "Foto do canal $channelTitle"
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(theme.chromeBg)
                                .border(1.5.dp, theme.bubbleBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = targetLangInfo.flagEmoji,
                                fontSize = 15.sp
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Text(
                            text = channelTitle,
                            color = theme.textPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("learn_info_title")
                        )
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = "Canal oficial verificado",
                            tint = theme.accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Text(
                        text = "Canal diário • Voz Viva Aprender",
                        color = theme.textSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }

                // 4 Quick Action Cards (Atualizar, Salvos, Inverter, Chat Ana)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChannelQuickActionTile(
                        icon = Icons.Default.Refresh,
                        label = "Atualizar",
                        isActive = state.isManualRefreshing || state.isSyncingEdition,
                        theme = theme,
                        testTag = "learn_info_action_refresh",
                        onClick = onRefreshEdition,
                        modifier = Modifier.weight(1f)
                    )
                    ChannelQuickActionTile(
                        icon = if (state.showOnlySaved) Icons.Default.Star else Icons.Outlined.StarOutline,
                        label = "Salvos (${state.savedCount})",
                        isActive = state.showOnlySaved,
                        theme = theme,
                        testTag = "learn_info_action_saved",
                        onClick = onOpenSavedPosts,
                        modifier = Modifier.weight(1f)
                    )
                    ChannelQuickActionTile(
                        icon = Icons.Default.SwapHoriz,
                        label = "Inverter",
                        isActive = false,
                        theme = theme,
                        testTag = "learn_info_action_swap",
                        onClick = onSwapLanguages,
                        modifier = Modifier.weight(1f)
                    )
                    ChannelQuickActionTile(
                        icon = Icons.AutoMirrored.Outlined.Chat,
                        label = "Chat Ana",
                        isActive = false,
                        theme = theme,
                        testTag = "learn_info_action_chat",
                        onClick = onOpenAnaChat,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Channel Description Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = theme.bubbleBg,
                    border = BorderStroke(1.dp, theme.bubbleBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("learn_info_description_card")
                ) {
                    Text(
                        text = "Publicações diárias geradas pela Ana com listas de vocabulário, expressões reais, fotos educativas e pronúncia simplificada para quem fala ${nativeLangInfo.displayName}.",
                        color = theme.textPrimary,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                    )
                }

                // Idiomas do canal
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Idiomas do canal",
                        color = theme.accentSoft,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = theme.bubbleBg,
                        border = BorderStroke(1.dp, theme.bubbleBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("learn_info_languages_card")
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            ChannelLanguageRow(
                                roleLabel = "Eu falo",
                                flagEmoji = nativeLangInfo.flagEmoji,
                                languageName = nativeLangInfo.displayName,
                                nativeName = nativeLangInfo.nativeName,
                                theme = theme,
                                testTag = "learn_info_native_lang_row",
                                onClick = { activeLanguageRoleSheet = ChannelLanguageRole.NATIVE }
                            )
                            HorizontalDivider(
                                color = theme.bubbleBorder.copy(alpha = 0.65f),
                                thickness = 0.8.dp,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            ChannelLanguageRow(
                                roleLabel = "Quero aprender",
                                flagEmoji = targetLangInfo.flagEmoji,
                                languageName = targetLangInfo.displayName,
                                nativeName = targetLangInfo.nativeName,
                                theme = theme,
                                testTag = "learn_info_target_lang_row",
                                onClick = { activeLanguageRoleSheet = ChannelLanguageRole.TARGET }
                            )
                        }
                    }
                }

                // Nível das aulas
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Nível das aulas",
                        color = theme.accentSoft,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = theme.bubbleBg,
                        border = BorderStroke(1.dp, theme.bubbleBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("learn_info_levels_card")
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            LearnLevel.entries.forEachIndexed { index, level ->
                                val selected = state.cefrLevel == level
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .clickable { onSelectLevel(level) }
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                        .testTag("learn_info_level_${level.name.lowercase()}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = level.labelPt,
                                            color = if (selected) theme.textPrimary else theme.textPrimary.copy(alpha = 0.9f),
                                            fontSize = 14.5.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                        )
                                        Text(
                                            text = "Nível ${level.cefrBadge}",
                                            color = theme.textSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Nível selecionado",
                                            tint = theme.accentColor,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                if (index < LearnLevel.entries.lastIndex) {
                                    HorizontalDivider(
                                        color = theme.bubbleBorder.copy(alpha = 0.65f),
                                        thickness = 0.8.dp,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Status e cache
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Status e cache",
                        color = theme.accentSoft,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = theme.bubbleBg,
                        border = BorderStroke(1.dp, theme.bubbleBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("learn_info_status_card")
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            ChannelStatusRow(
                                icon = Icons.Outlined.AutoAwesome,
                                title = "Gerações de IA disponíveis hoje",
                                subtitle = "$remainingGenerations de ${state.dailyGenerationsLimit} restantes • posts já carregados não consomem cota",
                                theme = theme
                            )
                            HorizontalDivider(
                                color = theme.bubbleBorder.copy(alpha = 0.65f),
                                thickness = 0.8.dp,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            ChannelStatusRow(
                                icon = Icons.Outlined.History,
                                title = "Mensagens temporárias",
                                subtitle = "Posts não salvos expiram após 7 dias (${state.feedItems.size} no canal, ${state.savedCount} salvos)",
                                theme = theme
                            )
                        }
                    }
                }

                // Tutora do canal
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Tutora do canal",
                        color = theme.accentSoft,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Surface(
                        onClick = onOpenAnaChat,
                        shape = RoundedCornerShape(16.dp),
                        color = theme.bubbleBg,
                        border = BorderStroke(1.dp, theme.bubbleBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("learn_info_tutor_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 68.dp)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AnaCircularAvatar(size = 44.dp, contentDescription = "Professora Ana")
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Professora Ana",
                                    color = theme.textPrimary,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Admin oficial • toque para praticar agora",
                                    color = theme.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Abrir conversa com a Ana",
                                tint = theme.textSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    // Role-specific Language Picker Bottom Sheet
    activeLanguageRoleSheet?.let { role ->
        val title = if (role == ChannelLanguageRole.NATIVE) {
            "Idioma que você fala"
        } else {
            "Idioma que você quer aprender"
        }
        val languageCodes = if (role == ChannelLanguageRole.NATIVE) {
            LEARN_NATIVE_LANGUAGES
        } else {
            LEARN_TARGET_LANGUAGES
        }
        val currentCode = if (role == ChannelLanguageRole.NATIVE) {
            state.nativeLanguage
        } else {
            state.targetLanguage
        }

        ModalBottomSheet(
            onDismissRequest = { activeLanguageRoleSheet = null },
            containerColor = theme.chromeBg,
            contentColor = theme.textPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = title,
                    color = theme.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(languageCodes) { _, code ->
                        val info = AvailableLanguages.find(code)
                        val selected = code == currentCode
                        Surface(
                            onClick = {
                                activeLanguageRoleSheet = null
                                if (role == ChannelLanguageRole.NATIVE) {
                                    onSelectNativeLanguage(code)
                                } else {
                                    onSelectTargetLanguage(code)
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) theme.accentColor.copy(alpha = 0.18f) else theme.innerSurface,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) theme.accentColor else theme.bubbleBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("learn_info_picker_${role.name.lowercase()}_$code")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(text = info.flagEmoji, fontSize = 20.sp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = info.displayName,
                                        color = theme.textPrimary,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = info.nativeName,
                                        color = theme.textSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Idioma selecionado",
                                        tint = theme.accentColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun ChannelQuickActionTile(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    theme: LearnResolvedTheme,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isActive) theme.accentColor.copy(alpha = 0.18f) else theme.bubbleBg,
        border = BorderStroke(
            width = 1.dp,
            color = if (isActive) theme.accentColor else theme.bubbleBorder
        ),
        modifier = modifier
            .heightIn(min = 68.dp)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isActive) theme.accentColor else theme.accentSoft,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                color = if (isActive) theme.accentSoft else theme.textPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ChannelLanguageRow(
    roleLabel: String,
    flagEmoji: String,
    languageName: String,
    nativeName: String,
    theme: LearnResolvedTheme,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = roleLabel,
                color = theme.textSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(text = flagEmoji, fontSize = 18.sp)
                Column {
                    Text(
                        text = languageName,
                        color = theme.textPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = nativeName,
                        color = theme.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Alterar $roleLabel",
            tint = theme.textSecondary
        )
    }
}

@Composable
private fun ChannelStatusRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    theme: LearnResolvedTheme
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = theme.accentSoft,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(20.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                color = theme.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                color = theme.textSecondary,
                fontSize = 12.sp,
                lineHeight = 16.5.sp
            )
        }
    }
}
