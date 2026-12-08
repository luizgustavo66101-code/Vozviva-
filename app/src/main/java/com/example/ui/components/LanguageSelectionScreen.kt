package com.example.ui.components

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.mlkit.BilateralLanguageResolver
import com.example.data.model.AvailableLanguages
import com.example.data.model.LanguagePickerTarget
import com.example.data.model.SupportedLanguage
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.StatusGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguageSelectionScreen(
    target: LanguagePickerTarget,
    currentSelectedCode: String,
    downloadedModels: Set<String>,
    downloadingModels: Set<String>,
    onSelectLanguage: (String) -> Unit,
    onDownloadModel: (String) -> Unit,
    onDeleteModel: (String) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    BackHandler { onNavigateBack() }

    var searchQuery by remember { mutableStateOf("") }

    fun triggerHaptic(durationMs: Long = 30) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator?.vibrate(
                    VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                @Suppress("DEPRECATION")
                vibrator?.vibrate(durationMs)
            }
        } catch (_: Exception) {}
    }

    val screenTitle = when (target) {
        LanguagePickerTarget.VOICE_SOURCE -> "Idioma de Fala (Origem)"
        LanguagePickerTarget.VOICE_TARGET -> "Traduzir Fala Para (Destino)"
        LanguagePickerTarget.TEXT_SOURCE -> "Idioma do Texto (Origem)"
        LanguagePickerTarget.TEXT_TARGET -> "Traduzir Texto Para (Destino)"
        LanguagePickerTarget.DICTIONARY_SOURCE -> "Idioma do Dicionário (Origem)"
        LanguagePickerTarget.DICTIONARY_TARGET -> "Idioma do Dicionário (Destino)"
    }

    val screenSubtitle = when (target) {
        LanguagePickerTarget.VOICE_SOURCE, LanguagePickerTarget.VOICE_TARGET -> "Tradução simultânea em tempo real"
        LanguagePickerTarget.TEXT_SOURCE, LanguagePickerTarget.TEXT_TARGET -> "Tradução offline em tempo real"
        LanguagePickerTarget.DICTIONARY_SOURCE, LanguagePickerTarget.DICTIONARY_TARGET -> "Dicionário de frases offline"
    }

    val supportsAutoDetect = target == LanguagePickerTarget.TEXT_SOURCE
    val isSearching = searchQuery.isNotBlank()
    val filteredLanguages = remember(searchQuery) {
        if (isSearching) {
            AvailableLanguages.list.filter { it.matchesQuery(searchQuery) }
        } else {
            emptyList()
        }
    }
    val autoDetectMatchesSearch = remember(searchQuery, supportsAutoDetect) {
        if (!supportsAutoDetect || !isSearching) {
            false
        } else {
            val trimmed = searchQuery.trim().lowercase()
            AvailableLanguages.AutoDetectLanguage.matchesQuery(trimmed) ||
                trimmed.contains("globo") ||
                trimmed.contains("detect") ||
                trimmed.contains("auto")
        }
    }

    val allGroups = remember {
        AvailableLanguages.list.groupBy { it.baseCode }.map { (base, variants) ->
            LanguageGroup(
                baseCode = base,
                displayName = variants.first().displayName,
                variants = variants,
                isPopular = variants.any { it.isPopular }
            )
        }
    }
    val popularGroups = remember(allGroups) { allGroups.filter { it.isPopular } }
    val alphabeticalGroups = remember(allGroups) { allGroups.sortedBy { it.displayName } }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("language_selection_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF161C26),
                                Color(0xFF10141C)
                            )
                        )
                    )
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                // Top header row with Back button and Titles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            triggerHaptic(20)
                            onNavigateBack()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_back_language_selection")
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Voltar",
                            tint = Color.White
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = screenTitle,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 18.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = screenSubtitle,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 12.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Search Bar Field
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "Pesquisar idioma (ex: Espanhol, es, en)...",
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = 14.sp
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = AppleBlue,
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier
                                    .testTag("btn_clear_search")
                                    .size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Limpar busca",
                                    tint = Color.White.copy(alpha = 0.7f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        focusedBorderColor = AppleBlue,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.15f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_language_search")
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF10141C),
                            Color(0xFF090B0F),
                            Color(0xFF000000)
                        )
                    )
                )
                .padding(innerPadding)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing
                        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                        .exclude(WindowInsets.ime)
                )
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isSearching) {
                    val totalResults = filteredLanguages.size + if (autoDetectMatchesSearch) 1 else 0
                    item {
                        Text(
                            text = "$totalResults idiomas encontrados",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = Color.White.copy(alpha = 0.6f),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            ),
                            modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 6.dp)
                        )
                    }

                    if (totalResults == 0) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(text = "🔍", fontSize = 36.sp)
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "Nenhum idioma encontrado",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Tente buscar pelo nome nativo ou código de duas letras (ex: 'de', 'ja').",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = Color.White.copy(alpha = 0.6f)
                                        )
                                    )
                                }
                            }
                        }
                    } else {
                        if (autoDetectMatchesSearch) {
                            item(key = "auto_detect_search_item") {
                                AutoDetectLanguageItem(
                                    isSelected = BilateralLanguageResolver.isAutoDetect(currentSelectedCode),
                                    onSelect = {
                                        triggerHaptic(40)
                                        onSelectLanguage(AvailableLanguages.AUTO_DETECT_LANGUAGE_CODE)
                                    }
                                )
                            }
                        }
                        items(filteredLanguages, key = { it.code }) { lang ->
                            LanguageListItem(
                                language = lang,
                                isSelected = lang.code.equals(currentSelectedCode, ignoreCase = true),
                                isDownloaded = downloadedModels.contains(lang.code),
                                isDownloading = downloadingModels.contains(lang.code),
                                onSelect = {
                                    triggerHaptic(40)
                                    onSelectLanguage(lang.code)
                                },
                                onDownload = {
                                    triggerHaptic(25)
                                    onDownloadModel(lang.code)
                                },
                                onDelete = {
                                    triggerHaptic(30)
                                    onDeleteModel(lang.code)
                                }
                            )
                        }
                    }
                } else {
                    if (supportsAutoDetect) {
                        item(key = "auto_detect_source_item") {
                            AutoDetectLanguageItem(
                                isSelected = BilateralLanguageResolver.isAutoDetect(currentSelectedCode),
                                onSelect = {
                                    triggerHaptic(40)
                                    onSelectLanguage(AvailableLanguages.AUTO_DETECT_LANGUAGE_CODE)
                                },
                                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                            )
                        }
                    }

                    // Section 1: Popular Languages
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Star,
                                contentDescription = null,
                                tint = Color(0xFFFFD60A),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Idiomas Populares",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp
                                )
                            )
                        }
                    }

                    items(popularGroups, key = { "pop_grp_${it.baseCode}" }) { group ->
                        val isGroupDownloaded = downloadedModels.contains(group.baseCode) || group.variants.any { downloadedModels.contains(it.code) }
                        val isGroupDownloading = downloadingModels.contains(group.baseCode) || group.variants.any { downloadingModels.contains(it.code) }
                        if (group.variants.size > 1) {
                            LanguageGroupCard(
                                group = group,
                                currentSelectedCode = currentSelectedCode,
                                isDownloaded = isGroupDownloaded,
                                isDownloading = isGroupDownloading,
                                onSelectLanguage = onSelectLanguage,
                                onDownloadModel = onDownloadModel,
                                onDeleteModel = onDeleteModel,
                                triggerHaptic = ::triggerHaptic
                            )
                        } else {
                            val lang = group.variants.first()
                            LanguageListItem(
                                language = lang,
                                isSelected = lang.code.equals(currentSelectedCode, ignoreCase = true),
                                isDownloaded = isGroupDownloaded,
                                isDownloading = isGroupDownloading,
                                onSelect = {
                                    triggerHaptic(40)
                                    onSelectLanguage(lang.code)
                                },
                                onDownload = {
                                    triggerHaptic(25)
                                    onDownloadModel(lang.baseCode)
                                },
                                onDelete = {
                                    triggerHaptic(30)
                                    onDeleteModel(lang.baseCode)
                                }
                            )
                        }
                    }

                    // Section 2: All Languages (A-Z)
                    item {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Todos os Idiomas",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = Color.White.copy(alpha = 0.85f),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            ),
                            modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
                        )
                    }

                    items(alphabeticalGroups, key = { "all_grp_${it.baseCode}" }) { group ->
                        val isGroupDownloaded = downloadedModels.contains(group.baseCode) || group.variants.any { downloadedModels.contains(it.code) }
                        val isGroupDownloading = downloadingModels.contains(group.baseCode) || group.variants.any { downloadingModels.contains(it.code) }
                        if (group.variants.size > 1) {
                            LanguageGroupCard(
                                group = group,
                                currentSelectedCode = currentSelectedCode,
                                isDownloaded = isGroupDownloaded,
                                isDownloading = isGroupDownloading,
                                onSelectLanguage = onSelectLanguage,
                                onDownloadModel = onDownloadModel,
                                onDeleteModel = onDeleteModel,
                                triggerHaptic = ::triggerHaptic
                            )
                        } else {
                            val lang = group.variants.first()
                            LanguageListItem(
                                language = lang,
                                isSelected = lang.code.equals(currentSelectedCode, ignoreCase = true),
                                isDownloaded = isGroupDownloaded,
                                isDownloading = isGroupDownloading,
                                onSelect = {
                                    triggerHaptic(40)
                                    onSelectLanguage(lang.code)
                                },
                                onDownload = {
                                    triggerHaptic(25)
                                    onDownloadModel(lang.baseCode)
                                },
                                onDelete = {
                                    triggerHaptic(30)
                                    onDeleteModel(lang.baseCode)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

data class LanguageGroup(
    val baseCode: String,
    val displayName: String,
    val variants: List<SupportedLanguage>,
    val isPopular: Boolean = false
)

@Composable
private fun LanguageGroupCard(
    group: LanguageGroup,
    currentSelectedCode: String,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    onSelectLanguage: (String) -> Unit,
    onDownloadModel: (String) -> Unit,
    onDeleteModel: (String) -> Unit,
    triggerHaptic: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val containsSelected = remember(group.variants, currentSelectedCode) {
        group.variants.any { it.code.equals(currentSelectedCode, ignoreCase = true) }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (containsSelected) Color(0xFF1E2738) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = androidx.compose.foundation.BorderStroke(
            width = if (containsSelected) 1.5.dp else 1.dp,
            color = if (containsSelected) AppleBlue.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.08f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("lang_group_${group.baseCode}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            // Group Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = group.displayName,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 16.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = AppleBlue.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = "${group.variants.size} países",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = AppleBlue,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            ),
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                        )
                    }
                }

                // Download/offline status for group base model
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when {
                        isDownloading -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = AppleBlue
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Baixando…",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = AppleBlue,
                                    fontSize = 11.sp
                                )
                            )
                        }
                        isDownloaded -> {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = StatusGreen.copy(alpha = 0.16f),
                                border = androidx.compose.foundation.BorderStroke(1.dp, StatusGreen.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = "Offline",
                                        tint = StatusGreen,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "Offline",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = StatusGreen,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.5.sp
                                        )
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onDeleteModel(group.baseCode) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Remover pacote offline",
                                    tint = Color.White.copy(alpha = 0.45f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        else -> {
                            IconButton(
                                onClick = { onDownloadModel(group.baseCode) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CloudDownload,
                                    contentDescription = "Baixar offline",
                                    tint = AppleBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(
                color = Color.White.copy(alpha = 0.08f),
                thickness = 1.dp
            )
            Spacer(modifier = Modifier.height(8.dp))

            // Country variants list
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                group.variants.forEach { variant ->
                    val isVariantSelected = variant.code.equals(currentSelectedCode, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isVariantSelected) AppleBlue.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.04f),
                        border = androidx.compose.foundation.BorderStroke(
                            width = 1.dp,
                            color = if (isVariantSelected) AppleBlue else Color.White.copy(alpha = 0.06f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                triggerHaptic(35)
                                onSelectLanguage(variant.code)
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = variant.flagEmoji,
                                    fontSize = 20.sp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = variant.countryName ?: variant.displayName,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = Color.White,
                                            fontWeight = if (isVariantSelected) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 14.sp
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${variant.nativeName} • ${variant.code.uppercase()}",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = Color.White.copy(alpha = 0.5f),
                                            fontSize = 11.5.sp
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (isVariantSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(AppleBlue),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selecionado",
                                        tint = Color.White,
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
}

@Composable
private fun LanguageListItem(
    language: SupportedLanguage,
    isSelected: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) AppleBlue.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = androidx.compose.foundation.BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) AppleBlue else Color.White.copy(alpha = 0.1f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("lang_item_${language.code}")
            .clip(RoundedCornerShape(16.dp))
            .clickable { onSelect() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Flag Container
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Text(text = language.flagEmoji, fontSize = 22.sp)
            }

            Spacer(modifier = Modifier.width(14.dp))

            // Language Names and Code
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (language.countryName != null) "${language.displayName} (${language.countryName})" else language.displayName,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            color = Color.White,
                            fontSize = 15.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.White.copy(alpha = 0.1f)
                    ) {
                        Text(
                            text = language.code.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White.copy(alpha = 0.75f),
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp
                            ),
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = language.nativeName,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 12.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Offline Status / Download Action Area
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                when {
                    isDownloading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(end = 4.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = AppleBlue
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Baixando…",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = AppleBlue,
                                    fontSize = 11.sp
                                )
                            )
                        }
                    }
                    isDownloaded -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = StatusGreen.copy(alpha = 0.16f),
                                border = androidx.compose.foundation.BorderStroke(1.dp, StatusGreen.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = "Disponível offline",
                                        tint = StatusGreen,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Offline",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = StatusGreen,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        )
                                    )
                                }
                            }

                            // Touch-friendly Delete package button (touch target >= 48dp)
                            IconButton(
                                onClick = onDelete,
                                modifier = Modifier
                                    .testTag("btn_delete_${language.code}")
                                    .size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Remover pacote offline",
                                    tint = Color.White.copy(alpha = 0.45f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    else -> {
                        // Touch-friendly Download button (touch target >= 48dp)
                        IconButton(
                            onClick = onDownload,
                            modifier = Modifier
                                .testTag("btn_download_${language.code}")
                                .size(48.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.08f),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.CloudDownload,
                                        contentDescription = "Baixar pacote offline para ${language.displayName}",
                                        tint = AppleBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Checkmark if currently selected
                if (isSelected) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(AppleBlue),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selecionado",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoDetectLanguageItem(
    isSelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) AppleBlue.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = androidx.compose.foundation.BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) AppleBlue else Color.White.copy(alpha = 0.14f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("lang_item_auto")
            .clip(RoundedCornerShape(16.dp))
            .clickable { onSelect() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(AppleBlue.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Text(text = AvailableLanguages.AutoDetectLanguage.flagEmoji, fontSize = 22.sp)
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.language_auto_detect_title),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            color = Color.White,
                            fontSize = 15.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = AppleBlue.copy(alpha = 0.20f)
                    ) {
                        Text(
                            text = "AUTO",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = AppleBlue,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp
                            ),
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = stringResource(R.string.language_auto_detect_desc),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 12.sp
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isSelected) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(AppleBlue),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selecionado",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
