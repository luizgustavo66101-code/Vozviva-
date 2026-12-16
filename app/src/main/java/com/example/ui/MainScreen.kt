package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.audio.AudioBufferLifecycleObserver
import com.example.data.model.LanguagePickerTarget
import com.example.data.model.TranslationMode
import com.example.data.model.TranslationStatus
import com.example.ui.components.*
import com.example.ui.learn.LearnBottomSheet
import com.example.ui.theme.AppleBlue
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private enum class FullScreenSource {
    VOICE,
    TEXT
}

private enum class VisualCaptureTarget {
    CHAT_TRANSLATOR,
    AI_CHATBOT
}

@Composable
fun MainScreen(
    viewModel: TranslationViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val textToolbar = LocalTextToolbar.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    DisposableEffect(lifecycleOwner, viewModel, context, coroutineScope) {
        val observer = AudioBufferLifecycleObserver(
            bufferStateFlow = viewModel.audioBufferState,
            scope = coroutineScope,
            onAppBackgrounded = { viewModel.onAppBackgrounded() },
            isChangingConfigurations = { (context as? Activity)?.isChangingConfigurations == true }
        )
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            observer.stopMonitoring()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var showHistorySheet by remember { mutableStateOf(false) }
    var historyInitialFilter by remember { mutableStateOf(HistoryFilter.ALL) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showAiChatbotSheet by remember { mutableStateOf(false) }
    var showChannelScreen by remember { mutableStateOf(false) }
    var activeCameraTarget by remember { mutableStateOf<VisualCaptureTarget?>(null) }
    var pendingGalleryTarget by remember { mutableStateOf(VisualCaptureTarget.CHAT_TRANSLATOR) }
    var activeFullScreenSource by remember { mutableStateOf<FullScreenSource?>(null) }
    var isOrbTouchActive by remember { mutableStateOf(false) }
    var isChatComposerExpanded by remember { mutableStateOf(false) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val micPermissionState = rememberMicPermissionState(
        onPermissionGranted = {
            viewModel.checkMicPermission()
        },
        onPermissionDenied = { isPermanentlyDenied ->
            viewModel.onMicPermissionResult(isGranted = false, shouldShowRationale = !isPermanentlyDenied)
        }
    )

    val cameraPermissionState = rememberCameraPermissionState()
    val handlePickedImageUri: (android.net.Uri) -> Unit = { uri ->
        activeCameraTarget = null
        when (pendingGalleryTarget) {
            VisualCaptureTarget.CHAT_TRANSLATOR -> viewModel.translateImageFromUri(uri)
            VisualCaptureTarget.AI_CHATBOT -> viewModel.attachChatbotImageFromUri(uri)
        }
    }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            handlePickedImageUri(uri)
        }
    }
    val getContentFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            handlePickedImageUri(uri)
        }
    }
    val launchGalleryPicker: (VisualCaptureTarget) -> Unit = { target ->
        pendingGalleryTarget = target
        try {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        } catch (_: Throwable) {
            try {
                getContentFallbackLauncher.launch("image/*")
            } catch (_: Throwable) {
                Toast.makeText(
                    context,
                    context.getString(R.string.chat_image_gallery_unavailable),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    // Dedicated Full-Screen Language Selection when active
    val activePicker = uiState.activeLanguagePickerTarget
    if (activePicker != null) {
        val currentSelectedCode = when (activePicker) {
            LanguagePickerTarget.VOICE_SOURCE -> uiState.voiceSourceLanguage
            LanguagePickerTarget.VOICE_TARGET -> uiState.voiceTargetLanguage
            LanguagePickerTarget.TEXT_SOURCE -> uiState.textTranslation.sourceLanguage
            LanguagePickerTarget.TEXT_TARGET -> uiState.textTranslation.targetLanguage
            LanguagePickerTarget.DICTIONARY_SOURCE -> if (uiState.mode == TranslationMode.TEXT) {
                uiState.textTranslation.sourceLanguage
            } else {
                uiState.voiceSourceLanguage
            }
            LanguagePickerTarget.DICTIONARY_TARGET -> if (uiState.mode == TranslationMode.TEXT) {
                uiState.textTranslation.targetLanguage
            } else {
                uiState.voiceTargetLanguage
            }
        }

        LanguageSelectionScreen(
            target = activePicker,
            currentSelectedCode = currentSelectedCode,
            downloadedModels = uiState.downloadedModels,
            downloadingModels = uiState.downloadingModels,
            onSelectLanguage = { code ->
                viewModel.selectLanguageFromPicker(code)
            },
            onDownloadModel = { code ->
                viewModel.downloadModelPackage(code)
            },
            onDeleteModel = { code ->
                viewModel.deleteModelPackage(code)
            },
            onNavigateBack = {
                viewModel.closeLanguagePicker()
            },
            modifier = modifier
        )
        return
    }

    if (showChannelScreen) {
        LearnBottomSheet(
            state = uiState.learn,
            onNavigateBack = {
                viewModel.onLearnDismissed()
                showChannelScreen = false
            },
            onRefreshEdition = { viewModel.refreshLearnEdition() },
            onSelectLanguageAndLevel = { nativeLang, targetLang, level ->
                viewModel.selectLearnLanguageAndLevel(nativeLang, targetLang, level)
            },
            onToggleSearch = { viewModel.toggleLearnSearch() },
            onUpdateSearchQuery = { query -> viewModel.updateLearnSearchQuery(query) },
            onToggleSavedFilter = { viewModel.toggleLearnSavedFilter() },
            onClearConversation = { keepSaved -> viewModel.clearLearnConversation(keepSaved) },
            onSpeakItem = { item -> viewModel.toggleSpeakLearnItem(item) },
            onSpeakPhrase = { phraseKey, text, lang ->
                viewModel.speakLearnPhrase(phraseKey, text, lang)
            },
            onToggleSequence = { item -> viewModel.toggleSpeakLearnSequence(item) },
            onToggleSave = { itemId -> viewModel.toggleSaveLearnItem(itemId) },
            onAnswerQuiz = { itemId, selectedIdx -> viewModel.answerLearnQuiz(itemId, selectedIdx) },
            onRecoverMedia = { item -> viewModel.recoverLearnItemMedia(item) },
            onOpenLightbox = { target -> viewModel.openLearnLightbox(target) },
            onPracticeWithAna = { item ->
                viewModel.onLearnDismissed()
                showChannelScreen = false
                viewModel.startPracticeWithAnaFromLearn(item)
                showAiChatbotSheet = true
            },
            onOpenAnaChat = {
                viewModel.onLearnDismissed()
                showChannelScreen = false
                showAiChatbotSheet = true
            },
            onDismissError = { viewModel.dismissLearnError() },
            onDismissNotice = { viewModel.dismissLearnNotice() },
            modifier = modifier
        )
        return
    }

    var lastVoiceMode by remember {
        mutableStateOf(
            if (uiState.mode != TranslationMode.TEXT) uiState.mode else TranslationMode.CONTINUOUS
        )
    }
    LaunchedEffect(uiState.mode) {
        if (uiState.mode != TranslationMode.TEXT) {
            lastVoiceMode = uiState.mode
        }
    }

    val targetPageForMode = if (uiState.mode == TranslationMode.TEXT) 1 else 0
    val mainPagerState = rememberPagerState(
        initialPage = targetPageForMode,
        pageCount = { 2 }
    )

    BackHandler(enabled = drawerState.isOpen) {
        coroutineScope.launch { drawerState.close() }
    }

    val isDrawerBlurActive = drawerState.isOpen || drawerState.targetValue == DrawerValue.Open
    val drawerBackdropBlur by animateDpAsState(
        targetValue = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && isDrawerBlurActive) 18.dp else 0.dp,
        animationSpec = tween(durationMillis = 200),
        label = "main_drawer_backdrop_blur"
    )

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = isDrawerBlurActive,
        scrimColor = Color(0x7A000000),
        drawerContent = {
            HamburgerDrawerSheet(
                isVoiceModeActive = uiState.mode != TranslationMode.TEXT,
                isChatModeActive = uiState.mode == TranslationMode.TEXT,
                onOpenAiChatbot = {
                    coroutineScope.launch {
                        drawerState.close()
                        showAiChatbotSheet = true
                    }
                },
                onSelectVoiceMode = {
                    coroutineScope.launch {
                        drawerState.close()
                        textToolbar.hide()
                        focusManager.clearFocus(force = true)
                        keyboardController?.hide()
                        if (uiState.mode == TranslationMode.TEXT) {
                            viewModel.setMode(lastVoiceMode)
                        }
                        mainPagerState.animateScrollToPage(0)
                    }
                },
                onSelectChatMode = {
                    coroutineScope.launch {
                        drawerState.close()
                        if (uiState.mode != TranslationMode.TEXT) {
                            viewModel.setMode(TranslationMode.TEXT)
                        }
                        mainPagerState.animateScrollToPage(1)
                    }
                },
                onOpenHistory = {
                    coroutineScope.launch {
                        drawerState.close()
                        historyInitialFilter = HistoryFilter.ALL
                        showHistorySheet = true
                    }
                },
                onOpenSettings = {
                    coroutineScope.launch {
                        drawerState.close()
                        showSettingsSheet = true
                    }
                },
                onCloseDrawer = {
                    coroutineScope.launch { drawerState.close() }
                },
                onOpenChannels = {
                    coroutineScope.launch {
                        drawerState.close()
                        textToolbar.hide()
                        focusManager.clearFocus(force = true)
                        keyboardController?.hide()
                        viewModel.openLearnChannel()
                        showChannelScreen = true
                    }
                },
                accountSync = uiState.accountSync,
                onAccountClick = {
                    coroutineScope.launch {
                        drawerState.close()
                        if (uiState.accountSync.isSignedIn) {
                            showSettingsSheet = true
                        } else {
                            viewModel.signInWithGoogle(context)
                        }
                    }
                }
            )
        }
    ) {
        Scaffold(
            modifier = modifier
                .testTag("main_screen")
                .fillMaxSize()
                .then(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && drawerBackdropBlur > 0.dp) {
                        Modifier.blur(drawerBackdropBlur, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                    } else {
                        Modifier
                    }
                ),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime)
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Subtle Apple Dark gradient background
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF141923),
                                    Color(0xFF0A0C10),
                                    Color(0xFF000000)
                                )
                            )
                        )
                )

                val currentModeState by rememberUpdatedState(uiState.mode)
                val currentLastVoiceMode by rememberUpdatedState(lastVoiceMode)

                LaunchedEffect(targetPageForMode) {
                    if (mainPagerState.currentPage != targetPageForMode) {
                        mainPagerState.animateScrollToPage(targetPageForMode)
                    }
                }

            LaunchedEffect(mainPagerState) {
                snapshotFlow { mainPagerState.settledPage }
                    .distinctUntilChanged()
                    .collect { settledPage ->
                        val expectedPage = if (currentModeState == TranslationMode.TEXT) 1 else 0
                        if (settledPage != expectedPage) {
                            if (settledPage == 1) {
                                viewModel.setMode(TranslationMode.TEXT)
                            } else {
                                textToolbar.hide()
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                                viewModel.setMode(currentLastVoiceMode)
                            }
                        }
                    }
            }

            val isVoiceCapturing = uiState.status == TranslationStatus.LISTENING ||
                uiState.status == TranslationStatus.CONNECTING ||
                uiState.isContinuousLocked ||
                uiState.textTranslation.isDictating ||
                uiState.aiChatbot.isDictating ||
                isOrbTouchActive

            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Fixed Header Section (stays visible during horizontal swipe)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.height(16.dp))

                    // Top Header: Hamburger menu (left) + Centered brand title + Settings icon (right)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        IconButton(
                            onClick = {
                                textToolbar.hide()
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                                coroutineScope.launch { drawerState.open() }
                            },
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .size(48.dp)
                                .testTag("top_hamburger_button")
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .border(
                                    width = 1.dp,
                                    color = Color.White.copy(alpha = 0.22f),
                                    shape = CircleShape
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = stringResource(R.string.menu_hamburger_desc),
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 56.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 21.sp,
                                    letterSpacing = (-0.5).sp,
                                    color = Color.White
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF38B6FF))
                            )
                        }

                        IconButton(
                            onClick = { showSettingsSheet = true },
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(48.dp)
                                .testTag("top_settings_button")
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .border(
                                    width = 1.dp,
                                    color = Color.White.copy(alpha = 0.22f),
                                    shape = CircleShape
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = "Configurações",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Primary Mode Selector: Voz (Gemini Live) vs Chat (ML Kit On-Device)
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                        modifier = Modifier
                            .testTag("primary_mode_switcher")
                            .padding(bottom = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val isVoiceActive = mainPagerState.currentPage == 0
                            // Voice Mode Tab
                            Box(
                                modifier = Modifier
                                    .testTag("tab_mode_voice")
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (isVoiceActive) AppleBlue else Color.Transparent)
                                    .clickable {
                                        textToolbar.hide()
                                        focusManager.clearFocus(force = true)
                                        keyboardController?.hide()
                                        if (uiState.mode == TranslationMode.TEXT) {
                                            viewModel.setMode(lastVoiceMode)
                                        }
                                        coroutineScope.launch {
                                            mainPagerState.animateScrollToPage(0)
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Mic,
                                        contentDescription = null,
                                        tint = if (isVoiceActive) Color.White else Color.White.copy(alpha = 0.6f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Voz",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isVoiceActive) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 13.sp,
                                            color = if (isVoiceActive) Color.White else Color.White.copy(alpha = 0.65f)
                                        )
                                    )
                                }
                            }

                            // Chat Mode Tab
                            val isChatActive = mainPagerState.currentPage == 1
                            Box(
                                modifier = Modifier
                                    .testTag("tab_mode_text")
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (isChatActive) AppleBlue else Color.Transparent)
                                    .clickable {
                                        if (uiState.mode != TranslationMode.TEXT) {
                                            viewModel.setMode(TranslationMode.TEXT)
                                        }
                                        coroutineScope.launch {
                                            mainPagerState.animateScrollToPage(1)
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.ChatBubbleOutline,
                                        contentDescription = null,
                                        tint = if (isChatActive) Color.White else Color.White.copy(alpha = 0.6f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Chat",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isChatActive) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 13.sp,
                                            color = if (isChatActive) Color.White else Color.White.copy(alpha = 0.65f)
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // Horizontal Swipeable Content between Voz (0) and Chat (1)
                HorizontalPager(
                    state = mainPagerState,
                    userScrollEnabled = !isVoiceCapturing && !(isChatComposerExpanded && mainPagerState.currentPage == 1),
                    beyondViewportPageCount = 1,
                    pageSpacing = 16.dp,
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("main_mode_pager")
                ) { page ->
                    if (page == 0) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 20.dp)
                                .verticalScroll(rememberScrollState())
                                .testTag("main_page_voice"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                // Apple Dynamic Island Status Capsule
                                DynamicIslandPill(
                                    status = uiState.status,
                                    amplitude = uiState.amplitude
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                // Earphone Warning Banner with high-contrast light blue icon & 48dp close touch area
                                EarphoneWarningBanner(
                                    visible = uiState.showEarphoneWarning && uiState.voiceEngine == com.example.data.model.VoiceEngine.GEMINI_LIVE,
                                    onDismiss = { viewModel.dismissEarphoneWarning() }
                                )

                                // Error Notice banner (if network error or permission denied)
                                AnimatedVisibility(
                                    visible = uiState.errorMessage != null,
                                    enter = fadeIn() + expandVertically(),
                                    exit = fadeOut() + shrinkVertically()
                                ) {
                                    uiState.errorMessage?.let { errorText ->
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 12.dp)
                                        ) {
                                            Text(
                                                text = errorText,
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                                    fontWeight = FontWeight.Medium
                                                ),
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Middle: Unified Floating Caption Card with integrated language selection & swap
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                FloatingCaptionCard(
                                    originalText = uiState.originalText,
                                    translatedText = uiState.translatedText,
                                    status = uiState.status,
                                    sourceLang = uiState.voiceSourceLanguage,
                                    targetLang = uiState.voiceTargetLanguage,
                                    latencyMs = uiState.currentLatencyMs,
                                    isSpeakingTts = uiState.isTtsSpeaking,
                                    isSaved = uiState.history.any { it.isSaved && it.translatedText == uiState.translatedText && it.originalText == uiState.originalText },
                                    isModelDownloading = uiState.isVoiceModelDownloading,
                                    onSwapLanguages = { viewModel.swapVoiceLanguages() },
                                    onOpenSourcePicker = { viewModel.openLanguagePicker(LanguagePickerTarget.VOICE_SOURCE) },
                                    onOpenTargetPicker = { viewModel.openLanguagePicker(LanguagePickerTarget.VOICE_TARGET) },
                                    onSpeakTranslation = { viewModel.speakTranslatedVoiceText() },
                                    onStopSpeaking = { viewModel.stopTtsSpeaking() },
                                    onSaveTranslation = { viewModel.saveCurrentVoiceTranslation() },
                                    onOpenHistory = { showHistorySheet = true },
                                    onExpandFullScreen = {
                                        activeFullScreenSource = FullScreenSource.VOICE
                                    },
                                    onUserScrollInteractionChanged = { interacting -> viewModel.setCardUserInteracting(interacting) }
                                )
                            }

                            // Bottom: Segmented Mode Selector & Action Row (History | Mic Orb | Settings)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                // Discreet permission prompt card if dialog was dismissed and permission is not granted (positioned ABOVE the CentralOrbButton without overlapping)
                                AnimatedVisibility(
                                    visible = !micPermissionState.hasPermission && !micPermissionState.showDialog && uiState.mode != TranslationMode.TEXT,
                                    enter = fadeIn() + expandVertically(),
                                    exit = fadeOut() + shrinkVertically(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 14.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shadowElevation = 4.dp,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Mic,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = stringResource(R.string.permission_mic_desc),
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        fontSize = 12.sp
                                                    )
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Button(
                                                onClick = {
                                                    micPermissionState.retryRequest()
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                            ) {
                                                Text(text = "Permitir", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }

                                CentralOrbButton(
                                    status = uiState.status,
                                    mode = uiState.mode,
                                    amplitude = uiState.amplitude,
                                    isContinuousLocked = uiState.isContinuousLocked,
                                    quickTapHintVisible = uiState.quickTapHintVisible,
                                    hasMicPermission = micPermissionState.hasPermission,
                                    onRequestMicPermission = {
                                        micPermissionState.runWithPermission {
                                            viewModel.checkMicPermission()
                                        }
                                    },
                                    onToggleContinuous = {
                                        micPermissionState.runWithPermission {
                                            viewModel.toggleContinuous()
                                        }
                                    },
                                    onStartPushToTalk = {
                                        viewModel.startPushToTalk()
                                    },
                                    onStopPushToTalk = {
                                        viewModel.stopPushToTalk()
                                    },
                                    onLockContinuous = {
                                        viewModel.lockContinuous()
                                    },
                                    onStopContinuous = {
                                        viewModel.stopContinuous()
                                    },
                                    onQuickTap = {
                                        viewModel.showQuickTapHint()
                                    },
                                    onSelectMode = { newMode ->
                                        viewModel.setMode(newMode)
                                    },
                                    onOpenHistory = {
                                        historyInitialFilter = HistoryFilter.ALL
                                        showHistorySheet = true
                                    },
                                    onOpenSettings = {
                                        showSettingsSheet = true
                                    },
                                    onOrbTouchActiveChanged = { active ->
                                        isOrbTouchActive = active
                                    }
                                )
                            }
                        }
                    } else {
                        // Dedicated Chat Translation View (ML Kit On-Device, Messenger Composer Layout)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp)
                                .consumeWindowInsets(innerPadding)
                                .imePadding()
                                .testTag("main_page_chat")
                        ) {
                            val effectiveChatOriginal = uiState.textTranslation.sourceText
                                .ifBlank { uiState.textTranslation.lastOriginalText }
                            val isChatSaved = uiState.textTranslation.translatedText.isNotBlank() &&
                                uiState.history.any {
                                    it.isSaved &&
                                        it.translatedText == uiState.textTranslation.translatedText &&
                                        it.originalText == effectiveChatOriginal
                                }
                            TextTranslationView(
                                state = uiState.textTranslation,
                                latencyMs = uiState.currentLatencyMs,
                                isSpeakingTts = uiState.isTtsSpeaking,
                                isSaved = isChatSaved,
                                onSourceTextChanged = { newText, origin -> viewModel.onSourceTextChanged(newText, origin) },
                                onSubmitText = { viewModel.submitChatTextTranslation() },
                                onSwapLanguages = { viewModel.swapTextLanguages() },
                                onSelectSourceLanguage = { viewModel.selectSourceLanguage(it) },
                                onSelectTargetLanguage = { viewModel.selectTargetLanguage(it) },
                                onOpenSourcePicker = {
                                    textToolbar.hide()
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                    viewModel.openLanguagePicker(LanguagePickerTarget.TEXT_SOURCE)
                                },
                                onOpenTargetPicker = {
                                    textToolbar.hide()
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                    viewModel.openLanguagePicker(LanguagePickerTarget.TEXT_TARGET)
                                },
                                onClearText = { viewModel.clearTextTranslation() },
                                onSaveToHistory = { viewModel.saveCurrentTextTranslationToHistory() },
                                onSpeakTranslation = {
                                    val translated = uiState.textTranslation.translatedText
                                    if (translated.isNotBlank()) {
                                        viewModel.speakTranslatedText(translated, uiState.textTranslation.targetLanguage)
                                    }
                                },
                                onStopSpeaking = { viewModel.stopTtsSpeaking() },
                                onToggleChatDictation = {
                                    micPermissionState.runWithPermission {
                                        viewModel.toggleChatDictation()
                                    }
                                },
                                onOpenHistory = {
                                    textToolbar.hide()
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                    historyInitialFilter = HistoryFilter.ALL
                                    showHistorySheet = true
                                },
                                onOpenDictionary = {
                                    textToolbar.hide()
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                    historyInitialFilter = HistoryFilter.DICTIONARY
                                    showHistorySheet = true
                                },
                                onOpenSettings = {
                                    textToolbar.hide()
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                    showSettingsSheet = true
                                },
                                onComposerExpandedChanged = { expanded ->
                                    isChatComposerExpanded = expanded
                                },
                                isNaturalizeTranslationEnabled = uiState.isNaturalizeTranslationEnabled,
                                isNetworkOnline = uiState.isNetworkOnline,
                                onToggleNaturalizeTranslation = {
                                    viewModel.toggleNaturalizeTranslationEnabled()
                                },
                                onManualNaturalizeTranslation = {
                                    viewModel.naturalizeCurrentChatTranslationManually()
                                },
                                onExpandFullScreen = {
                                    if (uiState.textTranslation.translatedText.isNotBlank()) {
                                        activeFullScreenSource = FullScreenSource.TEXT
                                    }
                                },
                                onOpenCamera = {
                                    pendingGalleryTarget = VisualCaptureTarget.CHAT_TRANSLATOR
                                    cameraPermissionState.runWithPermission {
                                        activeCameraTarget = VisualCaptureTarget.CHAT_TRANSLATOR
                                    }
                                },
                                onOpenGallery = {
                                    launchGalleryPicker(VisualCaptureTarget.CHAT_TRANSLATOR)
                                },
                                onPauseResumeDictation = {
                                    viewModel.togglePauseResumeChatDictation()
                                },
                                onFinishDictation = {
                                    viewModel.finishChatDictation()
                                },
                                onRequestTextReview = {
                                    viewModel.requestChatTextReview()
                                },
                                onApplyReviewText = { reviewed ->
                                    viewModel.applyChatReviewText(reviewed)
                                },
                                onDismissReview = {
                                    viewModel.dismissChatReview()
                                }
                            )
                        }
                    }
                }
            }

            // Dynamic Microphone & Camera Permission Hosts
            DynamicMicPermissionHost(permissionState = micPermissionState)
            DynamicCameraPermissionHost(
                permissionState = cameraPermissionState,
                onOpenGalleryFallback = { launchGalleryPicker(pendingGalleryTarget) }
            )

            AnimatedVisibility(
                visible = activeFullScreenSource != null,
                enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.96f, animationSpec = tween(220)),
                exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.96f, animationSpec = tween(160))
            ) {
                activeFullScreenSource?.let { source ->
                    val isVoiceSource = source == FullScreenSource.VOICE
                    val liveOriginal = if (isVoiceSource) {
                        uiState.originalText
                    } else {
                        uiState.textTranslation.sourceText.ifBlank { uiState.textTranslation.lastOriginalText }
                    }
                    val liveTranslated = if (isVoiceSource) {
                        uiState.translatedText
                    } else {
                        uiState.textTranslation.translatedText
                    }
                    val liveTargetLanguage = if (isVoiceSource) {
                        uiState.voiceTargetLanguage
                    } else {
                        uiState.textTranslation.targetLanguage
                    }
                    val isMicLive = isVoiceSource && (
                        uiState.isContinuousLocked ||
                            uiState.status == TranslationStatus.LISTENING ||
                            uiState.status == TranslationStatus.TRANSLATING
                        )
                    FullScreenCaptionOverlay(
                        data = FullScreenDisplayData(
                            originalText = liveOriginal,
                            translatedText = liveTranslated,
                            targetLanguageCode = liveTargetLanguage
                        ),
                        isVoiceLiveSupported = isVoiceSource,
                        isMicListening = isMicLive,
                        isSpeakingTts = uiState.isTtsSpeaking,
                        onToggleLiveMic = if (isVoiceSource) {
                            {
                                micPermissionState.runWithPermission {
                                    viewModel.toggleContinuous()
                                }
                            }
                        } else {
                            null
                        },
                        onSpeakTranslation = {
                            if (liveTranslated.isNotBlank()) {
                                viewModel.speakTranslatedText(liveTranslated, liveTargetLanguage)
                            }
                        },
                        onStopSpeaking = {
                            viewModel.stopTtsSpeaking()
                        },
                        onDismiss = {
                            activeFullScreenSource = null
                        }
                    )
                }
            }
        }
        }
    }

    // Fallback notice Toast
    LaunchedEffect(uiState.fallbackNotice) {
        uiState.fallbackNotice?.let { notice ->
            Toast.makeText(context, notice, Toast.LENGTH_LONG).show()
            viewModel.clearFallbackNotice()
        }
    }

    val drawerAuthError = if (!showSettingsSheet && !uiState.accountSync.isSignedIn) {
        uiState.accountSync.authErrorMessage?.takeIf { it.isNotBlank() }
    } else {
        null
    }
    if (drawerAuthError != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissAccountSyncError() },
            title = { Text(text = stringResource(R.string.account_auth_error_dialog_title)) },
            text = { Text(text = drawerAuthError) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.dismissAccountSyncError()
                        viewModel.signInWithGoogle(context)
                    },
                    modifier = Modifier.testTag("main_account_auth_retry_button")
                ) {
                    Text(text = stringResource(R.string.account_auth_retry_cta))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.dismissAccountSyncError() },
                    modifier = Modifier.testTag("main_account_auth_dismiss_button")
                ) {
                    Text(text = stringResource(R.string.account_auth_close_cta))
                }
            },
            modifier = Modifier.testTag("main_account_auth_error_dialog")
        )
    }

    // Bottom Sheets
    LaunchedEffect(showHistorySheet) {
        if (showHistorySheet) {
            viewModel.pruneExpiredHistory()
            viewModel.ensureHistoryPronunciations()
        }
    }

    if (showHistorySheet) {
        val (activeSourceLang, activeTargetLang) = if (uiState.mode == TranslationMode.TEXT) {
            uiState.textTranslation.sourceLanguage to uiState.textTranslation.targetLanguage
        } else {
            uiState.voiceSourceLanguage to uiState.voiceTargetLanguage
        }
        HistoryBottomSheet(
            history = uiState.history,
            pronunciationStates = uiState.pronunciationStates,
            onDismiss = { showHistorySheet = false },
            onClearHistory = { viewModel.clearHistory() },
            onDeleteItem = { dbId -> viewModel.deleteHistoryItem(dbId) },
            onToggleSave = { dbId, isSaved -> viewModel.toggleSaveTranslation(dbId, isSaved) },
            onSpeakItem = { text, lang -> viewModel.speakTranslatedText(text, lang) },
            onRetryPronunciation = { item -> viewModel.retryPronunciation(item) },
            onRetryAllPronunciations = { viewModel.retryAllFailedPronunciations() },
            dictionaryPhrases = uiState.dictionaryPhrases,
            dictionaryPhraseSignatures = uiState.dictionaryPhraseSignatures,
            activeSourceLanguage = activeSourceLang,
            activeTargetLanguage = activeTargetLang,
            isDictionaryTranslating = uiState.isDictionaryTranslating,
            dictionaryNotice = uiState.dictionaryNotice,
            onToggleSaveDictionaryPhrase = { phrase -> viewModel.toggleSaveDictionaryPhrase(phrase) },
            onAddToDictionary = { item -> viewModel.addHistoryItemToDictionary(item) },
            onDeleteCustomDictionaryPhrase = { customId -> viewModel.deleteCustomDictionaryPhrase(customId) },
            onOpenDictionarySourcePicker = {
                historyInitialFilter = HistoryFilter.DICTIONARY
                viewModel.openLanguagePicker(LanguagePickerTarget.DICTIONARY_SOURCE)
            },
            onOpenDictionaryTargetPicker = {
                historyInitialFilter = HistoryFilter.DICTIONARY
                viewModel.openLanguagePicker(LanguagePickerTarget.DICTIONARY_TARGET)
            },
            onSwapDictionaryLanguages = { viewModel.swapDictionaryLanguages() },
            onOpenDictionaryTab = { viewModel.ensureDictionaryLoaded() },
            useGlass = uiState.isHistoryGlassEnabled,
            initialFilter = historyInitialFilter
        )
    }

    if (showSettingsSheet) {
        SimpleSettingsBottomSheet(
            viewModel = viewModel,
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showAiChatbotSheet) {
        val (activeSourceLang, activeTargetLang) = if (uiState.mode == TranslationMode.TEXT) {
            uiState.textTranslation.sourceLanguage to uiState.textTranslation.targetLanguage
        } else {
            uiState.voiceSourceLanguage to uiState.voiceTargetLanguage
        }
        AiChatbotBottomSheet(
            state = uiState.aiChatbot,
            sourceLanguageCode = activeSourceLang,
            targetLanguageCode = activeTargetLang,
            onDraftChange = { draft -> viewModel.updateChatbotDraft(draft) },
            onSendMessage = { prompt -> viewModel.sendChatbotMessage(prompt) },
            onStopGeneration = { viewModel.stopChatbotGeneration() },
            onRegenerateMessage = { messageId -> viewModel.regenerateChatbotResponse(messageId) },
            onRetryLastMessage = { viewModel.retryLastChatbotMessage() },
            onToggleDictation = {
                if (uiState.aiChatbot.isDictating) {
                    viewModel.stopChatbotDictation()
                } else {
                    micPermissionState.runWithPermission {
                        viewModel.toggleChatbotDictation()
                    }
                }
            },
            onToggleSpeakMessage = { messageId, text, lang ->
                viewModel.toggleSpeakChatbotMessage(messageId, text, lang)
            },
            onStartNewConversation = { viewModel.startNewChatbotConversation() },
            onSelectConversation = { convId -> viewModel.selectChatbotConversation(convId) },
            onTogglePinConversation = { convId -> viewModel.togglePinChatbotConversation(convId) },
            onRenameConversation = { convId, newTitle -> viewModel.renameChatbotConversation(convId, newTitle) },
            onDeleteConversation = { convId -> viewModel.deleteChatbotConversation(convId) },
            onClearConversation = { viewModel.clearChatbotConversation() },
            onSetExpanded = { expanded -> viewModel.setChatbotExpanded(expanded) },
            onDismissError = { viewModel.dismissChatbotError() },
            onDismissAudioNotice = { viewModel.dismissChatbotAudioNoticeOrError() },
            onDismiss = {
                viewModel.onChatbotDismissed()
                showAiChatbotSheet = false
            },
            onTogglePauseResumeDictation = {
                viewModel.togglePauseResumeChatbotDictation()
            },
            onFinishDictation = {
                viewModel.finishChatbotDictation()
            },
            onRequestReview = {
                viewModel.requestChatbotTextReview()
            },
            onApplyReview = { reviewed ->
                viewModel.applyChatbotReviewText(reviewed)
            },
            onDismissReview = {
                viewModel.dismissChatbotReview()
            },
            onOpenCamera = {
                pendingGalleryTarget = VisualCaptureTarget.AI_CHATBOT
                cameraPermissionState.runWithPermission {
                    activeCameraTarget = VisualCaptureTarget.AI_CHATBOT
                }
            },
            onOpenGallery = {
                launchGalleryPicker(VisualCaptureTarget.AI_CHATBOT)
            },
            onStartAudioRecording = {
                micPermissionState.runWithPermission {
                    viewModel.startChatbotAudioClipRecording()
                }
            },
            onCancelAudioRecording = {
                viewModel.cancelChatbotAudioClipRecording()
            },
            onAttachAudioRecording = {
                viewModel.finishAndAttachChatbotAudioClip()
            },
            onTogglePlayAttachment = { attachment ->
                viewModel.togglePlayChatbotAttachment(attachment)
            },
            onRemoveAttachment = { attachmentId ->
                viewModel.removeChatbotAttachment(attachmentId)
            }
        )
    }

    val currentCameraTarget = activeCameraTarget
    if (currentCameraTarget != null) {
        LensCameraOverlay(
            sourceLanguageCode = uiState.textTranslation.sourceLanguage,
            targetLanguageCode = uiState.textTranslation.targetLanguage,
            onImageCaptured = { bitmap ->
                activeCameraTarget = null
                when (currentCameraTarget) {
                    VisualCaptureTarget.CHAT_TRANSLATOR -> viewModel.translateCapturedBitmap(bitmap)
                    VisualCaptureTarget.AI_CHATBOT -> viewModel.attachChatbotCapturedBitmap(bitmap)
                }
            },
            onOpenGallery = {
                launchGalleryPicker(currentCameraTarget)
            },
            onDismiss = {
                activeCameraTarget = null
            },
            modifier = Modifier.zIndex(30f)
        )
    }
}
