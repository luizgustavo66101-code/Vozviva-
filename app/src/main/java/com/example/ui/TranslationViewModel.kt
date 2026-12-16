package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.*
import com.example.data.ApiKeyManager
import com.example.data.api.GeminiLiveListener
import com.example.data.api.GeminiLiveWebSocketClient
import com.example.data.ai.AiChatbotRequest
import com.example.data.ai.AiChatbotService
import com.example.data.ai.AudioInlineAttachment
import com.example.data.ai.ChannelContentGenerator
import com.example.data.ai.ChannelContentRequest
import com.example.data.ai.ChannelGeneratedPost
import com.example.data.ai.ChatbotAttachmentKind
import com.example.data.ai.ChatbotAttachmentSummary
import com.example.data.ai.ChatbotMessage
import com.example.data.ai.ChatbotNeuralTtsService
import com.example.data.ai.ChatbotRole
import com.example.data.ai.ChatbotSynthesizedAudio
import com.example.data.ai.FirebaseAiChatbotService
import com.example.data.ai.FirebaseChannelContentGenerator
import com.example.data.ai.FirebaseChatbotNeuralTtsService
import com.example.data.ai.FirebaseMultimodalImageTranslator
import com.example.data.ai.FirebasePronunciationGenerator
import com.example.data.ai.FirebaseSmartInputReviewService
import com.example.data.ai.FirebaseTranslationNaturalizer
import com.example.data.ai.ImageTranslationRequest
import com.example.data.ai.ImageTranslationResult
import com.example.data.ai.MultimodalImageTranslator
import com.example.data.ai.NaturalizationContextTurn
import com.example.data.ai.NaturalizationOutcome
import com.example.data.ai.NaturalizationRequest
import com.example.data.ai.OfflinePhoneticPronunciationEngine
import com.example.data.ai.PronunciationGenerator
import com.example.data.ai.PronunciationRequest
import com.example.data.ai.SmartInputReviewRequest
import com.example.data.ai.SmartInputReviewService
import com.example.data.ai.TranslationNaturalizer
import com.example.data.input.AudioClipRecordingState
import com.example.data.input.DictationStatus
import com.example.data.input.SmartInputAttachment
import com.example.data.input.SmartInputReviewResult
import com.example.data.input.SmartInputReviewUiState
import com.example.data.input.SmartInputTextProcessor
import com.example.data.cloud.AccountSyncUiState
import com.example.data.cloud.CloudSyncCoordinator
import com.example.data.cloud.FirestoreSyncRepository
import com.example.data.cloud.GoogleAuthManager
import com.example.data.cloud.UserPreferencesDoc
import com.example.data.dictionary.DictionaryPhraseItem
import com.example.data.dictionary.PhrasebookRepository
import com.example.data.dictionary.dictionaryPairSignature
import com.example.data.learn.*
import com.example.data.local.AppDatabase
import com.example.data.local.ChannelPostItem
import com.example.data.local.ChannelPostType
import com.example.data.local.ChannelRepository
import com.example.data.local.ChannelUiState
import com.example.ui.learn.LearnLightboxTarget
import com.example.ui.learn.LearnUiState
import com.example.ui.learn.extractLearnSequencePhrases
import com.example.data.local.ChatbotConversationSummary
import com.example.data.local.ChatbotHistoryRepository
import com.example.data.local.CustomDictionaryRepository
import com.example.data.local.ExportableConversation
import com.example.data.local.HistoryAppearancePreferences
import com.example.data.local.LanguagePreferences
import com.example.data.local.LongTextConfirmationPreferences
import com.example.data.local.TranslationHistoryRepository
import com.example.data.local.TranslationNaturalizationPreferences
import com.example.data.local.UserDataExportBuilder
import com.example.data.local.VoicePreferences
import com.example.data.mlkit.BilateralLanguageResolver
import com.example.data.mlkit.LanguageDetectionManager
import com.example.data.mlkit.MlKitTextRecognizerManager
import com.example.data.mlkit.MlKitTranslationManager
import com.example.data.model.*
import com.example.data.vision.ImagePreparationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

sealed interface PronunciationStatus {
    data object Loading : PronunciationStatus
    data class OfflineFallback(val message: String) : PronunciationStatus
    data class Error(val message: String) : PronunciationStatus
}

data class AiChatbotUiState(
    val activeConversationId: Long? = null,
    val conversations: List<ChatbotConversationSummary> = emptyList(),
    val messages: List<ChatbotMessage> = emptyList(),
    val draftText: String = "",
    val isSending: Boolean = false,
    val isDictating: Boolean = false,
    val dictationStatus: DictationStatus = DictationStatus.IDLE,
    val isExpanded: Boolean = false,
    val synthesizingMessageId: String? = null,
    val playingMessageId: String? = null,
    val isUsingLocalVoiceFallback: Boolean = false,
    val ttsNoticeMessage: String? = null,
    val ttsErrorMessage: String? = null,
    val errorMessage: String? = null,
    val lastFailedPrompt: String? = null,
    val pendingAttachments: List<SmartInputAttachment> = emptyList(),
    val audioClipRecording: AudioClipRecordingState = AudioClipRecordingState(),
    val playingAttachmentId: String? = null,
    val reviewState: SmartInputReviewUiState = SmartInputReviewUiState(),
    val detectedInputLanguageCode: String? = null,
    val detectedInputLanguageName: String? = null
)

data class TranslationUiState(
    val status: TranslationStatus = TranslationStatus.IDLE,
    val mode: TranslationMode = TranslationMode.CONTINUOUS,
    val isContinuousLocked: Boolean = false,
    val quickTapHintVisible: Boolean = false,
    val voiceEngine: VoiceEngine = VoiceEngine.NATIVE_MLKIT,
    val voiceSourceLanguage: String = "pt-BR",
    val voiceTargetLanguage: String = "en-US",
    val lastDetectedForeignVoiceLanguage: String = BilateralLanguageResolver.DEFAULT_FOREIGN_LANGUAGE,
    val preferredPortugueseVoiceLanguage: String = BilateralLanguageResolver.DEFAULT_PORTUGUESE_LANGUAGE,
    val lastDetectedForeignTextLanguage: String = BilateralLanguageResolver.DEFAULT_FOREIGN_LANGUAGE,
    val preferredPortugueseTextLanguage: String = BilateralLanguageResolver.DEFAULT_PORTUGUESE_LANGUAGE,
    val amplitude: Float = 0f,
    val decibels: Int = 0,
    val originalText: String = "",
    val translatedText: String = "",
    val currentLatencyMs: Long? = null,
    val history: List<TranslationItem> = emptyList(),
    val showEarphoneWarning: Boolean = true,
    val errorMessage: String? = null,
    val hasMicPermission: Boolean = false,
    val showPermissionErrorDialog: Boolean = false,
    val isPermissionPermanentlyDenied: Boolean = false,
    val isMicSilentDetected: Boolean = false,
    val hasValidApiKey: Boolean = false,
    val currentApiKeyMasked: String = "",
    val isDemoModeActive: Boolean = false,
    val isVoiceModelDownloading: Boolean = false,
    val isVoiceModelReady: Boolean = false,
    val isTtsSpeaking: Boolean = false,
    val autoSpeakVoiceTranslation: Boolean = false,
    val textTranslation: TextTranslationState = TextTranslationState(),
    val activeLanguagePickerTarget: LanguagePickerTarget? = null,
    val downloadedModels: Set<String> = emptySet(),
    val downloadingModels: Set<String> = emptySet(),
    val ttsEngine: TtsEngine = TtsEngine.NATURAL_NEURAL,
    val voiceGender: VoiceGender = VoiceGender.FEMALE,
    val sherpaModels: List<SherpaVoiceModel> = emptyList(),
    val selectedSherpaModelId: String = "vits-piper-pt_BR-leticia",
    val fallbackNotice: String? = null,
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 1.0f,
    val pronunciationStates: Map<Long, PronunciationStatus> = emptyMap(),
    val dictionaryPhrases: List<DictionaryPhraseItem> = emptyList(),
    val dictionaryPhraseSignatures: Set<String> = emptySet(),
    val isDictionaryTranslating: Boolean = false,
    val dictionaryNotice: String? = null,
    val isHistoryGlassEnabled: Boolean = false,
    val isConfirmLongTextEnabled: Boolean = false,
    val longTextCharLimit: Int = LongTextConfirmationPreferences.DEFAULT_CHAR_LIMIT,
    val isNaturalizeTranslationEnabled: Boolean = TranslationNaturalizationPreferences.DEFAULT_ENABLED,
    val isNetworkOnline: Boolean = true,
    val audioBufferHealthLevel: AudioBufferHealthLevel = AudioBufferHealthLevel.HEALTHY,
    val audioBufferHealthScore: Int = 100,
    val activeSampleRateHz: Int = LiveAudioRecorder.SAMPLE_RATE,
    val aiChatbot: AiChatbotUiState = AiChatbotUiState(),
    val accountSync: AccountSyncUiState = AccountSyncUiState(),
    val channel: ChannelUiState = ChannelUiState(),
    val learn: LearnUiState = LearnUiState()
)

class TranslationViewModel(application: Application) : AndroidViewModel(application), GeminiLiveListener {

    companion object {
        private const val TAG = "TranslationViewModel"
        const val AUTO_COLLAPSE_IDLE_MS = 8000L
        const val DEFAULT_LONG_TEXT_CHAR_LIMIT = LongTextConfirmationPreferences.DEFAULT_CHAR_LIMIT
        const val CHAT_DEBOUNCE_MS = 300L
        const val CHAT_NATURALIZE_EXTRA_PAUSE_MS = 700L
        private const val CHANNEL_POST_AUDIO_PREFIX = "channel_post_"
        private const val CHANNEL_PHRASE_AUDIO_PREFIX = "channel_phrase_"
        private const val CHANNEL_SEQ_AUDIO_PREFIX = "channel_seq_"
        private const val LEARN_ITEM_AUDIO_PREFIX = "learn_item_"
        private const val LEARN_PHRASE_AUDIO_PREFIX = "learn_phrase_"
        private const val LEARN_SEQ_AUDIO_PREFIX = "learn_seq_"
    }

    val apiKeyManager = ApiKeyManager(application)
    val historyAppearancePreferences = HistoryAppearancePreferences(application)
    val languagePreferences = LanguagePreferences(application)
    val longTextConfirmationPreferences = LongTextConfirmationPreferences(application)
    val translationNaturalizationPreferences = TranslationNaturalizationPreferences(application)
    val voicePreferences = VoicePreferences(application)
    private val recorder = LiveAudioRecorder()
    private val player = LiveAudioTrackPlayer()
    private val liveClient = GeminiLiveWebSocketClient()
    private val mlKitManager = MlKitTranslationManager()
    private val mlKitTextRecognizerManager = MlKitTextRecognizerManager()
    private val languageDetectionManager = LanguageDetectionManager()
    internal val speechRecognizerManager = SpeechRecognizerManager(application)

    internal var isNetworkAvailable: () -> Boolean = {
        checkDeviceNetworkConnectivity(getApplication())
    }
    internal var chatbotNeuralTtsOverride: (suspend (String) -> Result<ChatbotSynthesizedAudio>)? = null
    private val chatbotNeuralTtsDelegate: ChatbotNeuralTtsService = FirebaseChatbotNeuralTtsService()
    private val unifiedNeuralTtsService = object : ChatbotNeuralTtsService {
        override suspend fun synthesizeFemaleSpeech(spokenText: String): Result<ChatbotSynthesizedAudio> {
            return chatbotNeuralTtsOverride?.invoke(spokenText)
                ?: chatbotNeuralTtsDelegate.synthesizeFemaleSpeech(spokenText)
        }

        override suspend fun synthesizeSpeech(
            spokenText: String,
            voiceName: String
        ): Result<ChatbotSynthesizedAudio> {
            if (voiceName == FirebaseChatbotNeuralTtsService.FEMALE_VOICE_NAME) {
                chatbotNeuralTtsOverride?.let { override ->
                    return override(spokenText)
                }
            }
            return chatbotNeuralTtsDelegate.synthesizeSpeech(spokenText, voiceName)
        }
    }

    val ttsManager = TextToSpeechManager(application, isNetworkAvailable = { isNetworkAvailable() })

    val database = AppDatabase.getInstance(application)
    val historyRepository = TranslationHistoryRepository(database.translationDao())
    val customDictionaryRepository = CustomDictionaryRepository(database.customDictionaryDao())
    val chatbotHistoryRepository = ChatbotHistoryRepository(database.chatbotDao())
    val channelRepository = ChannelRepository(database.channelDao())
    val learnPreferences = LearnPreferences(application)
    val learnFeedRepository = LearnFeedRepository(database.learnFeedDao())
    internal var learnEditionGeneratorOverride: LearnEditionGenerator? = null
    private val learnIllustrationGenerator = FirebaseLearnIllustrationGenerator(application)
    private val learnPhotoClient = WikimediaCommonsClient()
    private val learnVideoClient = YouTubePronunciationClient()
    private val learnEditionGeneratorDelegate: LearnEditionGenerator = FirebaseLearnEditionGenerator()
    val learnEditionOrchestrator: LearnEditionOrchestrator = LearnEditionOrchestrator(
        repository = learnFeedRepository,
        preferences = learnPreferences,
        editionGenerator = object : LearnEditionGenerator {
            override suspend fun generateEdition(request: LearnEditionGenerationRequest): LearnGeneratedEdition {
                return (learnEditionGeneratorOverride ?: learnEditionGeneratorDelegate).generateEdition(request)
            }
        },
        illustrationGenerator = learnIllustrationGenerator,
        photoClient = learnPhotoClient,
        videoClient = learnVideoClient,
        isNetworkAvailable = { isNetworkAvailable() }
    )
    val phrasebookRepository = PhrasebookRepository(mlKitManager)
    val sherpaModelManager = SherpaModelManager(application, viewModelScope)
    private val neuralAudioCache = com.example.audio.NeuralAudioCache()
    private val audioFocusHelper = AudioFocusAndNoisyHelper(application) {
        onAudioInterrupted()
    }
    val audioCoordinator: AudioSynthesisCoordinator = AudioSynthesisCoordinator(
        context = application,
        systemTts = ttsManager,
        sherpaModelManager = sherpaModelManager,
        neuralTtsService = unifiedNeuralTtsService,
        isNetworkAvailable = { isNetworkAvailable() },
        onBeforeStartNeuralAudio = {
            player.stop()
            audioFocusHelper.requestPlaybackFocus()
        },
        onNeuralAudioFinished = {
            if (!player.isSpeaking.value && !ttsManager.isSpeaking.value) {
                audioFocusHelper.abandonPlaybackFocus()
            }
        },
        audioCache = neuralAudioCache
    )
    internal var pronunciationGenerator: PronunciationGenerator = FirebasePronunciationGenerator()
    internal var translationNaturalizer: TranslationNaturalizer = FirebaseTranslationNaturalizer()
    internal var multimodalImageTranslator: MultimodalImageTranslator = FirebaseMultimodalImageTranslator()
    internal var aiChatbotService: AiChatbotService = FirebaseAiChatbotService()
    internal var smartInputReviewService: SmartInputReviewService = FirebaseSmartInputReviewService()
    internal var channelContentGenerator: ChannelContentGenerator = FirebaseChannelContentGenerator()
    internal var channelContentGeneratorOverride: (suspend (ChannelContentRequest) -> ChannelGeneratedPost)? = null
    internal var aiChatbotStreamOverride: ((AiChatbotRequest) -> Flow<String>)? = null
    internal var smartInputReviewOverride: (suspend (SmartInputReviewRequest) -> Result<SmartInputReviewResult>)? = null
    internal var textTranslatorOverride: (suspend (String, String, String) -> Result<String>)? = null
    internal var languageDetectorOverride: (suspend (String, String?) -> String?)? = null
    internal var translationNaturalizerOverride: (suspend (original: String, literal: String, sourceLang: String, targetLang: String) -> Result<String>)? = null
    internal var naturalizationRequestOverride: (suspend (NaturalizationRequest) -> Result<String>)? = null
    internal var naturalizationDetailedOverride: (suspend (NaturalizationRequest) -> Result<NaturalizationOutcome>)? = null
    internal var imageOcrOverride: (suspend (Bitmap) -> Result<String>)? = null
    internal var multimodalImageTranslatorOverride: (suspend (ImageTranslationRequest) -> Result<ImageTranslationResult>)? = null
    internal var imageUriDecoderOverride: (suspend (Uri) -> Bitmap?)? = null
    private val shortAudioClipRecorder = ShortAudioClipRecorder(application)
    private val shortAudioClipPlayer = ShortAudioClipPlayer()
    internal val chatbotVoicePlayer: ChatbotVoicePlayer = ChatbotVoicePlayer(
        context = application,
        neuralTtsService = unifiedNeuralTtsService,
        isNetworkAvailable = { isNetworkAvailable() },
        onBeforeStartAudio = {
            audioCoordinator.stop()
            player.stop()
        },
        audioCache = neuralAudioCache
    )

    private val googleAuthManager = GoogleAuthManager(application)
    private val firestoreSyncRepository = FirestoreSyncRepository(application)
    internal val cloudSyncCoordinator = CloudSyncCoordinator(
        context = application,
        scope = viewModelScope,
        authManager = googleAuthManager,
        firestoreRepo = firestoreSyncRepository,
        historyRepository = historyRepository,
        customDictionaryRepository = customDictionaryRepository,
        chatbotHistoryRepository = chatbotHistoryRepository,
        readLocalPreferences = { buildUserPreferencesDocFromState() },
        applyRemotePreferences = { remote -> applyCloudPreferences(remote) },
        onConversationUpdatedFromCloud = { convId -> reloadActiveChatbotConversationIfMatching(convId) },
        isNetworkAvailable = { isNetworkAvailable() }
    )

    private var textTranslationJob: Job? = null
    private var naturalizationJob: Job? = null
    private var imageTranslationJob: Job? = null
    private var aiChatbotJob: Job? = null
    private var channelPostsJob: Job? = null
    private var channelDailySyncJob: Job? = null
    private var channelGenerateJob: Job? = null
    private var channelDrillJob: Job? = null
    private var learnFeedJob: Job? = null
    private var learnSyncJob: Job? = null
    private var learnSequenceJob: Job? = null
    private var chatReviewJob: Job? = null
    private var chatbotReviewJob: Job? = null
    private var chatbotLangDetectJob: Job? = null
    private var chatDictationBaseDraft: String = ""
    private var chatbotDictationBaseDraft: String = ""
    private var chatbotActiveStreamAssistantId: String? = null
    private var liveVoiceTranslationJob: Job? = null
    private var finalVoiceTranslationJob: Job? = null
    private var autoCollapseJob: Job? = null
    private var isCardUserInteracting: Boolean = false
    internal var autoCollapseDelayMs: Long = AUTO_COLLAPSE_IDLE_MS
    private val pronunciationSemaphore = Semaphore(2)
    private val inFlightPronunciationIds = mutableSetOf<Long>()
    private val autoAttemptedPronunciationIds = mutableSetOf<Long>()
    private val pronunciationJobs = mutableMapOf<Long, Job>()
    private var batchSyncJob: Job? = null
    private var dictionaryTranslationJob: Job? = null
    private var customDictionaryPhrases: List<DictionaryPhraseItem> = emptyList()
    private var pendingHistoryGlassValue: Boolean? = null
    private var pendingConfirmLongTextValue: Boolean? = null
    private var pendingConfirmLongTextLimit: Int? = null
    private var pendingNaturalizeValue: Boolean? = null
    private var pendingTtsEngineValue: TtsEngine? = null
    private var pendingVoiceGenderValue: VoiceGender? = null
    private var pendingSpeechRateValue: Float? = null
    private var pendingSpeechPitchValue: Float? = null
    private var pendingAutoSpeakValue: Boolean? = null
    internal var longTextConfirmationLimit: Int = DEFAULT_LONG_TEXT_CHAR_LIMIT
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var lastLiteralSignature: String? = null
    private var lastLiteralTranslation: String? = null
    private var lastNaturalizedSignature: String? = null
    private var manualTextLanguageLockedForText: String? = null
    private var hasManualVoiceLanguageOverride: Boolean = false
    private var hasManualTextLanguageOverride: Boolean = false
    @Volatile
    private var latestVoiceRecognizerLanguageTag: String? = null

    private val initialLanguagePair = BilateralLanguageResolver.resolveInitialPair()

    private val _uiState = MutableStateFlow(
        TranslationUiState(
            voiceSourceLanguage = initialLanguagePair.sourceLanguage,
            voiceTargetLanguage = initialLanguagePair.targetLanguage,
            lastDetectedForeignVoiceLanguage = initialLanguagePair.partnerLanguage,
            preferredPortugueseVoiceLanguage = initialLanguagePair.anchorLanguage,
            lastDetectedForeignTextLanguage = initialLanguagePair.partnerLanguage,
            preferredPortugueseTextLanguage = initialLanguagePair.anchorLanguage,
            textTranslation = TextTranslationState(
                sourceLanguage = AvailableLanguages.AUTO_DETECT_LANGUAGE_CODE,
                targetLanguage = initialLanguagePair.targetLanguage
            ),
            hasValidApiKey = apiKeyManager.hasValidApiKey(),
            currentApiKeyMasked = apiKeyManager.getMaskedKey(),
            isDemoModeActive = !apiKeyManager.hasValidApiKey(),
            isHistoryGlassEnabled = false,
            isConfirmLongTextEnabled = false,
            longTextCharLimit = DEFAULT_LONG_TEXT_CHAR_LIMIT,
            isNaturalizeTranslationEnabled = TranslationNaturalizationPreferences.DEFAULT_ENABLED,
            isNetworkOnline = isNetworkAvailable()
        )
    )
    val uiState: StateFlow<TranslationUiState> = _uiState.asStateFlow()

    val audioBufferState: StateFlow<AudioBufferMonitorState> = combine(
        _uiState,
        recorder.bufferSnapshot,
        speechRecognizerManager.bufferSnapshot
    ) { ui, recorderSnap, speechSnap ->
        val pausedByTts = ui.isTtsSpeaking && !recorderSnap.isRecording && !speechSnap.isListening
        val uiExpectsMicActive = !pausedByTts && (
            ui.status == TranslationStatus.LISTENING ||
                ui.isContinuousLocked ||
                ui.textTranslation.isDictating ||
                ui.aiChatbot.isDictating
            )
        val isMicActive = recorderSnap.isRecording || speechSnap.isListening || uiExpectsMicActive

        when {
            recorderSnap.isRecording || (uiExpectsMicActive && ui.voiceEngine == VoiceEngine.GEMINI_LIVE) -> {
                AudioBufferMonitorState(
                    isMicActive = isMicActive,
                    engine = "GEMINI_LIVE",
                    bufferCount = recorderSnap.bufferCount,
                    lastBufferBytes = recorderSnap.lastReadBytes,
                    lastRmsAmplitude = recorderSnap.lastRmsAmplitude,
                    lastBufferTimestampMs = recorderSnap.lastBufferTimestampMs,
                    lastActivitySource = recorderSnap.lastActivitySource,
                    bufferedChunks = recorderSnap.bufferedChunks,
                    discardedChunks = recorderSnap.discardedChunks,
                    isBottleneckActive = recorderSnap.isBottleneckActive,
                    healthLevel = recorderSnap.healthLevel,
                    healthScore = recorderSnap.healthScore,
                    activeSampleRateHz = recorderSnap.activeSampleRateHz
                )
            }
            speechSnap.isListening || uiExpectsMicActive -> {
                AudioBufferMonitorState(
                    isMicActive = isMicActive,
                    engine = when {
                        ui.aiChatbot.isDictating -> "CHATBOT_DICTATION"
                        ui.mode == TranslationMode.TEXT -> "TEXT_DICTATION"
                        else -> "NATIVE_MLKIT"
                    },
                    bufferCount = speechSnap.bufferCount,
                    lastBufferBytes = speechSnap.lastBufferBytes,
                    lastRmsAmplitude = speechSnap.lastRmsAmplitude,
                    lastBufferTimestampMs = speechSnap.lastActivityTimestampMs,
                    lastActivitySource = speechSnap.lastActivitySource
                )
            }
            else -> AudioBufferMonitorState()
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AudioBufferMonitorState()
    )

    private var accumulatedTranslatedText = StringBuilder()
    private var accumulatedGeminiInputText = StringBuilder()
    private var geminiInputDetectJob: Job? = null
    private var pendingGeminiForeignSync: String? = null
    private var demoSpeechFrames = 0
    private var demoTurnJob: Job? = null
    private var geminiTurnStartTimeMs: Long = 0L
    private var isGeminiAwaitingFirstChunk: Boolean = false
    private var pausedSpeechForTts: Boolean = false
    private var resumeSpeechAfterTtsJob: Job? = null

    init {
        liveClient.apiKeyProvider = { apiKeyManager.getApiKey() }
        liveClient.listener = this
        syncGeminiLiveBilateralLanguages(reconnectIfNeeded = false)

        refreshApiKeyStatus()
        refreshDownloadedModels()
        cloudSyncCoordinator.start()
        viewModelScope.launch {
            cloudSyncCoordinator.accountState.collect { accountState ->
                _uiState.update { it.copy(accountSync = accountState) }
            }
        }
        viewModelScope.launch {
            shortAudioClipRecorder.recordingState.collect { recState ->
                _uiState.update { state ->
                    state.copy(aiChatbot = state.aiChatbot.copy(audioClipRecording = recState))
                }
            }
        }
        viewModelScope.launch {
            shortAudioClipPlayer.playingAttachmentId.collect { playingId ->
                _uiState.update { state ->
                    state.copy(aiChatbot = state.aiChatbot.copy(playingAttachmentId = playingId))
                }
            }
        }
        shortAudioClipRecorder.onAutoStoppedMaxDuration = { clip ->
            if (clip != null) {
                addChatbotAttachment(clip)
            }
        }

        viewModelScope.launch {
            try {
                historyAppearancePreferences.isHistoryGlassEnabled
                    .distinctUntilChanged()
                    .collect { persisted ->
                        val pending = pendingHistoryGlassValue
                        if (pending == null || persisted == pending) {
                            pendingHistoryGlassValue = null
                            _uiState.update { it.copy(isHistoryGlassEnabled = persisted) }
                        }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to collect history glass preference", t)
            }
        }

        viewModelScope.launch {
            try {
                longTextConfirmationPreferences.isConfirmLongTextEnabled
                    .distinctUntilChanged()
                    .collect { persisted ->
                        val pending = pendingConfirmLongTextValue
                        if (pending == null || persisted == pending) {
                            pendingConfirmLongTextValue = null
                            val changed = _uiState.value.isConfirmLongTextEnabled != persisted
                            _uiState.update { it.copy(isConfirmLongTextEnabled = persisted) }
                            if (changed) {
                                reevaluateCurrentTextForLongTextSetting(persisted)
                            }
                        }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to collect long text confirmation preference", t)
            }
        }

        viewModelScope.launch {
            try {
                longTextConfirmationPreferences.confirmLongTextLimit
                    .distinctUntilChanged()
                    .collect { persistedLimit ->
                        val pending = pendingConfirmLongTextLimit
                        if (pending == null || persistedLimit == pending) {
                            pendingConfirmLongTextLimit = null
                            val changed = _uiState.value.longTextCharLimit != persistedLimit ||
                                longTextConfirmationLimit != persistedLimit
                            longTextConfirmationLimit = persistedLimit
                            _uiState.update { it.copy(longTextCharLimit = persistedLimit) }
                            if (changed) {
                                reevaluateCurrentTextForLongTextSetting(_uiState.value.isConfirmLongTextEnabled)
                            }
                        }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to collect long text limit preference", t)
            }
        }

        viewModelScope.launch {
            try {
                translationNaturalizationPreferences.isNaturalizeTranslationEnabled
                    .distinctUntilChanged()
                    .collect { persisted ->
                        val pending = pendingNaturalizeValue
                        if (pending == null || persisted == pending) {
                            pendingNaturalizeValue = null
                            _uiState.update { it.copy(isNaturalizeTranslationEnabled = persisted) }
                        }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to collect naturalization preference", t)
            }
        }

        viewModelScope.launch {
            try {
                voicePreferences.voiceSettings
                    .distinctUntilChanged()
                    .collect { persisted ->
                        val resolvedEngine = pendingTtsEngineValue?.let { pending ->
                            if (persisted.ttsEngine == pending) {
                                pendingTtsEngineValue = null
                                persisted.ttsEngine
                            } else pending
                        } ?: persisted.ttsEngine

                        val resolvedGender = pendingVoiceGenderValue?.let { pending ->
                            if (persisted.voiceGender == pending) {
                                pendingVoiceGenderValue = null
                                persisted.voiceGender
                            } else pending
                        } ?: persisted.voiceGender

                        val resolvedRate = pendingSpeechRateValue?.let { pending ->
                            if (kotlin.math.abs(persisted.speechRate - pending) < 0.01f) {
                                pendingSpeechRateValue = null
                                persisted.speechRate
                            } else pending
                        } ?: persisted.speechRate

                        val resolvedPitch = pendingSpeechPitchValue?.let { pending ->
                            if (kotlin.math.abs(persisted.speechPitch - pending) < 0.01f) {
                                pendingSpeechPitchValue = null
                                persisted.speechPitch
                            } else pending
                        } ?: persisted.speechPitch

                        val resolvedAutoSpeak = pendingAutoSpeakValue?.let { pending ->
                            if (persisted.autoSpeakVoiceTranslation == pending) {
                                pendingAutoSpeakValue = null
                                persisted.autoSpeakVoiceTranslation
                            } else pending
                        } ?: persisted.autoSpeakVoiceTranslation

                        audioCoordinator.setTtsEngine(resolvedEngine)
                        audioCoordinator.setVoiceGender(resolvedGender)
                        audioCoordinator.setSpeechRate(resolvedRate)
                        audioCoordinator.setSpeechPitch(resolvedPitch)

                        _uiState.update {
                            it.copy(
                                ttsEngine = resolvedEngine,
                                voiceGender = resolvedGender,
                                speechRate = resolvedRate,
                                speechPitch = resolvedPitch,
                                autoSpeakVoiceTranslation = resolvedAutoSpeak
                            )
                        }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to collect voice synthesis preferences", t)
            }
        }

        registerNetworkConnectivityMonitor()

        // Setup SpeechRecognizerManager callbacks
        setupSpeechRecognizerCallbacks()

        // Setup combined TTS state collection and pause continuous SpeechRecognizer while TTS speaks
        viewModelScope.launch {
            audioCoordinator.isSpeaking.collect { isSpeaking ->
                _uiState.update { it.copy(isTtsSpeaking = isSpeaking) }
                if (isSpeaking) {
                    autoCollapseJob?.cancel()
                    resumeSpeechAfterTtsJob?.cancel()
                    val current = _uiState.value
                    if (current.voiceEngine == VoiceEngine.NATIVE_MLKIT &&
                        current.isContinuousLocked &&
                        current.mode == TranslationMode.CONTINUOUS &&
                        (speechRecognizerManager.isSessionActive() || pausedSpeechForTts)
                    ) {
                        pausedSpeechForTts = true
                        speechRecognizerManager.pauseForTts()
                    }
                } else {
                    if (pausedSpeechForTts) {
                        pausedSpeechForTts = false
                        resumeSpeechAfterTtsJob?.cancel()
                        resumeSpeechAfterTtsJob = viewModelScope.launch {
                            delay(220)
                            val latest = _uiState.value
                            if (latest.isContinuousLocked &&
                                latest.voiceEngine == VoiceEngine.NATIVE_MLKIT &&
                                latest.mode == TranslationMode.CONTINUOUS &&
                                !audioCoordinator.isSpeaking.value &&
                                checkMicPermission()
                            ) {
                                _uiState.update { it.copy(status = TranslationStatus.LISTENING) }
                                speechRecognizerManager.startListening(
                                    languageCode = latest.voiceSourceLanguage,
                                    continuous = true,
                                    autoDetectLanguage = true,
                                    allowedLanguageTags = activeVoiceAllowedLanguages()
                                )
                            }
                        }
                    }
                    scheduleAutoCollapseIfEligible()
                }
            }
        }

        // Collect Room persistent history and proactively prepare AI pronunciations for all stored entries
        viewModelScope.launch {
            historyRepository.recentTranslations.collect { historyList ->
                _uiState.update { it.copy(history = historyList) }
                refreshDictionarySnapshot(triggerOfflineTranslation = false)
                if (historyList.any { it.databaseId > 0 && it.pronunciation.isNullOrBlank() && !autoAttemptedPronunciationIds.contains(it.databaseId) }) {
                    ensureDatabasePronunciations(forceRetry = false)
                }
            }
        }
        // Collect permanent user-added dictionary phrases (independent from history cleanup)
        viewModelScope.launch {
            customDictionaryRepository.customPhrases.collect { customList ->
                customDictionaryPhrases = customList
                val signatures = customList.map {
                    dictionaryPairSignature(it.originalText, it.translatedText)
                }.toSet()
                _uiState.update { it.copy(dictionaryPhraseSignatures = signatures) }
                refreshDictionarySnapshot(triggerOfflineTranslation = false)
            }
        }
        pruneExpiredHistory()
        ensureDatabasePronunciations(forceRetry = false)
        try {
            refreshDictionarySnapshot(triggerOfflineTranslation = false)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed initial dictionary snapshot build", t)
        }

        // Collect persisted AI Chatbot conversations and restore the latest conversation seamlessly
        viewModelScope.launch {
            chatbotHistoryRepository.observeConversations().collect { convs ->
                _uiState.update { state ->
                    state.copy(aiChatbot = state.aiChatbot.copy(conversations = convs))
                }
            }
        }
        viewModelScope.launch {
            try {
                val latestId = chatbotHistoryRepository.getLatestConversationId()
                if (latestId != null) {
                    val loadedMessages = chatbotHistoryRepository.loadMessages(latestId)
                    _uiState.update { state ->
                        if (state.aiChatbot.activeConversationId == null &&
                            state.aiChatbot.messages.isEmpty() &&
                            !state.aiChatbot.isSending
                        ) {
                            state.copy(
                                aiChatbot = state.aiChatbot.copy(
                                    activeConversationId = latestId,
                                    messages = loadedMessages
                                )
                            )
                        } else {
                            state
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to restore latest chatbot conversation", t)
            }
        }
        // Collect dedicated AI Chatbot voice player state
        viewModelScope.launch {
            chatbotVoicePlayer.audioState.collect { audio ->
                val activeId = audio.playingMessageId ?: audio.synthesizingMessageId
                val isChannelAudio = activeId != null && (
                    activeId.startsWith(CHANNEL_POST_AUDIO_PREFIX) ||
                        activeId.startsWith(CHANNEL_PHRASE_AUDIO_PREFIX) ||
                        activeId.startsWith(CHANNEL_SEQ_AUDIO_PREFIX)
                    )
                val channelSpeakingPostId = audio.playingMessageId
                    ?.takeIf { it.startsWith(CHANNEL_POST_AUDIO_PREFIX) }
                    ?.removePrefix(CHANNEL_POST_AUDIO_PREFIX)
                    ?.toLongOrNull()
                val channelLoadingPostId = audio.synthesizingMessageId
                    ?.takeIf { it.startsWith(CHANNEL_POST_AUDIO_PREFIX) }
                    ?.removePrefix(CHANNEL_POST_AUDIO_PREFIX)
                    ?.toLongOrNull()
                val channelActivePhraseKey = activeId
                    ?.takeIf { it.startsWith(CHANNEL_PHRASE_AUDIO_PREFIX) }
                    ?.removePrefix(CHANNEL_PHRASE_AUDIO_PREFIX)
                val channelFallbackNotice = if (isChannelAudio && audio.isUsingLocalFallback) {
                    "Voz natural indisponível agora — usando voz do aparelho."
                } else {
                    null
                }
                val isLearnAudio = activeId != null && (
                    activeId.startsWith(LEARN_ITEM_AUDIO_PREFIX) ||
                        activeId.startsWith(LEARN_PHRASE_AUDIO_PREFIX) ||
                        activeId.startsWith(LEARN_SEQ_AUDIO_PREFIX)
                    )
                val learnSpeakingItemId = audio.playingMessageId
                    ?.takeIf { it.startsWith(LEARN_ITEM_AUDIO_PREFIX) }
                    ?.removePrefix(LEARN_ITEM_AUDIO_PREFIX)
                    ?.toLongOrNull()
                val learnLoadingItemId = audio.synthesizingMessageId
                    ?.takeIf { it.startsWith(LEARN_ITEM_AUDIO_PREFIX) }
                    ?.removePrefix(LEARN_ITEM_AUDIO_PREFIX)
                    ?.toLongOrNull()
                val learnActivePhraseKey = activeId
                    ?.takeIf { it.startsWith(LEARN_PHRASE_AUDIO_PREFIX) }
                    ?.removePrefix(LEARN_PHRASE_AUDIO_PREFIX)
                val learnFallbackNotice = if (isLearnAudio && audio.isUsingLocalFallback) {
                    "Voz natural indisponível agora — usando voz do aparelho."
                } else {
                    null
                }
                _uiState.update { state ->
                    state.copy(
                        aiChatbot = state.aiChatbot.copy(
                            synthesizingMessageId = audio.synthesizingMessageId,
                            playingMessageId = audio.playingMessageId,
                            isUsingLocalVoiceFallback = audio.isUsingLocalFallback,
                            ttsNoticeMessage = audio.noticeMessage,
                            ttsErrorMessage = audio.errorMessage
                        ),
                        channel = state.channel.copy(
                            speakingPostId = channelSpeakingPostId,
                            loadingAudioPostId = channelLoadingPostId,
                            activePhraseKey = channelActivePhraseKey,
                            audioFallbackNotice = channelFallbackNotice
                        ),
                        learn = state.learn.copy(
                            speakingItemId = learnSpeakingItemId,
                            loadingAudioItemId = learnLoadingItemId,
                            activePhraseKey = learnActivePhraseKey,
                            audioFallbackNotice = learnFallbackNotice
                        )
                    )
                }
            }
        }

        // Collect Sherpa-onnx VITS models
        viewModelScope.launch {
            sherpaModelManager.models.collect { modelsList ->
                _uiState.update { it.copy(sherpaModels = modelsList) }
            }
        }

        // Collect TTS Engine selection
        viewModelScope.launch {
            audioCoordinator.ttsEngine.collect { engine ->
                _uiState.update { it.copy(ttsEngine = engine) }
            }
        }

        // Collect Voice Gender selection (Helena / Lucas / System)
        viewModelScope.launch {
            audioCoordinator.voiceGender.collect { gender ->
                _uiState.update { it.copy(voiceGender = gender) }
            }
        }

        // Wire AudioFocus and becoming-noisy protections for both TTS and Gemini Live PCM player
        ttsManager.onBeforeSpeak = {
            player.stop()
            audioFocusHelper.requestPlaybackFocus()
        }
        ttsManager.onPlaybackFinished = {
            if (!player.isSpeaking.value && !audioCoordinator.isSpeaking.value) {
                audioFocusHelper.abandonPlaybackFocus()
            }
        }
        ttsManager.onErrorOccurred = { error ->
            _uiState.update { it.copy(fallbackNotice = error) }
        }
        player.onBeforePlayback = {
            audioCoordinator.stop()
            audioFocusHelper.requestPlaybackFocus()
        }
        player.onPlaybackIdle = {
            if (!audioCoordinator.isSpeaking.value) {
                audioFocusHelper.abandonPlaybackFocus()
            }
        }

        // Collect mic amplitude from native speech recognizer or recorder
        viewModelScope.launch {
            speechRecognizerManager.amplitude.collect { amp ->
                if (_uiState.value.voiceEngine == VoiceEngine.NATIVE_MLKIT) {
                    _uiState.update { it.copy(amplitude = amp) }
                }
            }
        }

        // Collect mic decibels
        viewModelScope.launch {
            speechRecognizerManager.currentRmsDb.collect { db ->
                if (_uiState.value.voiceEngine == VoiceEngine.NATIVE_MLKIT) {
                    _uiState.update { it.copy(decibels = db) }
                }
            }
        }

        // Collect Gemini audio recorder amplitude (when in Gemini engine)
        viewModelScope.launch {
            recorder.amplitude.collect { amp ->
                if (_uiState.value.voiceEngine == VoiceEngine.GEMINI_LIVE) {
                    _uiState.update { it.copy(amplitude = amp) }
                    if (amp > 0.04f && !_uiState.value.hasValidApiKey && recorder.isRecording.value) {
                        demoSpeechFrames++
                    }
                }
            }
        }

        // Collect Gemini audio recorder silent-input diagnostic flag
        viewModelScope.launch {
            recorder.isSilentInput.collect { isSilent ->
                _uiState.update { it.copy(isMicSilentDetected = isSilent) }
            }
        }

        // Collect real-time audio buffer health & adaptive sample rate telemetry
        viewModelScope.launch {
            recorder.healthState.collect { health ->
                _uiState.update {
                    it.copy(
                        audioBufferHealthLevel = health.healthLevel,
                        audioBufferHealthScore = health.healthScore,
                        activeSampleRateHz = health.activeSampleRateHz
                    )
                }
            }
        }

        // Collect player speaking state
        viewModelScope.launch {
            player.isSpeaking.collect { isSpeaking ->
                if (isSpeaking && _uiState.value.voiceEngine == VoiceEngine.GEMINI_LIVE) {
                    _uiState.update { it.copy(status = TranslationStatus.SPEAKING) }
                } else if (_uiState.value.status == TranslationStatus.SPEAKING && _uiState.value.voiceEngine == VoiceEngine.GEMINI_LIVE) {
                    val nextStatus = if (recorder.isRecording.value) {
                        TranslationStatus.LISTENING
                    } else {
                        TranslationStatus.IDLE
                    }
                    _uiState.update { it.copy(status = nextStatus) }
                    if (nextStatus == TranslationStatus.IDLE) {
                        scheduleAutoCollapseIfEligible()
                    }
                }
            }
        }

        // Live Audio chunk stream from microphone to WebSocket with dynamic sample rate (for Gemini Live)
        recorder.onSampledAudioChunk = { pcmChunk, sampleRateHz ->
            if (_uiState.value.voiceEngine == VoiceEngine.GEMINI_LIVE) {
                if (!isGeminiAwaitingFirstChunk && _uiState.value.amplitude > 0.05f) {
                    geminiTurnStartTimeMs = SystemClock.elapsedRealtime()
                    isGeminiAwaitingFirstChunk = true
                }
                liveClient.sendAudioChunk(pcmChunk, sampleRateHz)
            }
        }
        liveClient.onQueuePressure = { queuedBytes ->
            recorder.reportDownstreamQueuePressure(queuedBytes)
        }
        liveClient.onUploadBottleneck = { queuedBytes ->
            recorder.reportDownstreamBottleneck("WebSocket queue=${queuedBytes}B", queuedBytes)
        }
        recorder.onErrorOccurred = { errorMsg ->
            viewModelScope.launch(Dispatchers.Main.immediate) {
                val current = _uiState.value
                if (current.voiceEngine == VoiceEngine.GEMINI_LIVE) {
                    Log.w(TAG, "LiveAudioRecorder error: $errorMsg")
                    _uiState.update { state ->
                        val clearProvisional = isProvisionalListeningPlaceholder(state.originalText) &&
                            state.translatedText.isBlank()
                        state.copy(
                            status = TranslationStatus.IDLE,
                            isContinuousLocked = false,
                            amplitude = 0f,
                            decibels = 0,
                            originalText = if (clearProvisional) "" else state.originalText,
                            errorMessage = errorMsg
                        )
                    }
                    scheduleAutoCollapseIfEligible()
                }
            }
        }

        checkMicPermission()

        // Restore user-selected language pairs if previously persisted; otherwise keep system locale default
        viewModelScope.launch {
            try {
                val persisted = languagePreferences.languageSettings.firstOrNull() ?: return@launch
                val hasSavedVoice = !persisted.voiceSource.isNullOrBlank() &&
                    !persisted.voiceTarget.isNullOrBlank() &&
                    BilateralLanguageResolver.isSupported(persisted.voiceSource) &&
                    BilateralLanguageResolver.isSupported(persisted.voiceTarget)
                val hasSavedText = !persisted.textSource.isNullOrBlank() &&
                    !persisted.textTarget.isNullOrBlank() &&
                    (BilateralLanguageResolver.isAutoDetect(persisted.textSource) ||
                        BilateralLanguageResolver.isSupported(persisted.textSource)) &&
                    BilateralLanguageResolver.isSupported(persisted.textTarget)

                if ((hasSavedVoice && !hasManualVoiceLanguageOverride) ||
                    (hasSavedText && !hasManualTextLanguageOverride)
                ) {
                    _uiState.update { state ->
                        var updated = state
                        if (hasSavedVoice && !hasManualVoiceLanguageOverride) {
                            val vSource = BilateralLanguageResolver.resolveSupportedLanguageCode(persisted.voiceSource)
                                ?: state.voiceSourceLanguage
                            val vTarget = BilateralLanguageResolver.resolveSupportedLanguageCode(persisted.voiceTarget)
                                ?: state.voiceTargetLanguage
                            val vAnchor = BilateralLanguageResolver.resolveSupportedLanguageCode(persisted.voiceAnchor)
                                ?: state.preferredPortugueseVoiceLanguage
                            val vPartner = BilateralLanguageResolver.resolveSupportedLanguageCode(persisted.voiceLastPartner)
                                ?: state.lastDetectedForeignVoiceLanguage
                            updated = updated.copy(
                                voiceSourceLanguage = vSource,
                                voiceTargetLanguage = vTarget,
                                preferredPortugueseVoiceLanguage = vAnchor,
                                lastDetectedForeignVoiceLanguage = vPartner
                            )
                        }
                        if (hasSavedText && !hasManualTextLanguageOverride) {
                            val tSource = if (BilateralLanguageResolver.isAutoDetect(persisted.textSource)) {
                                AvailableLanguages.AUTO_DETECT_LANGUAGE_CODE
                            } else {
                                BilateralLanguageResolver.resolveSupportedLanguageCode(persisted.textSource)
                                    ?: state.textTranslation.sourceLanguage
                            }
                            val tTarget = BilateralLanguageResolver.resolveSupportedLanguageCode(persisted.textTarget)
                                ?: state.textTranslation.targetLanguage
                            val tAnchor = BilateralLanguageResolver.resolveSupportedLanguageCode(persisted.textAnchor)
                                ?: state.preferredPortugueseTextLanguage
                            val tPartner = BilateralLanguageResolver.resolveSupportedLanguageCode(persisted.textLastPartner)
                                ?: state.lastDetectedForeignTextLanguage
                            updated = updated.copy(
                                preferredPortugueseTextLanguage = tAnchor,
                                lastDetectedForeignTextLanguage = tPartner,
                                textTranslation = updated.textTranslation.copy(
                                    sourceLanguage = tSource,
                                    targetLanguage = tTarget
                                )
                            )
                        }
                        updated
                    }
                    if (hasSavedVoice && !hasManualVoiceLanguageOverride) {
                        syncGeminiLiveBilateralLanguages(reconnectIfNeeded = false)
                    }
                    refreshDictionarySnapshot(triggerOfflineTranslation = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to restore persisted language pair", t)
            }
        }

        // Background transparent preparation for active pair offline models
        viewModelScope.launch {
            try {
                val activeState = _uiState.value
                val srcBase = BilateralLanguageResolver.normalizeBaseCode(activeState.voiceSourceLanguage)
                val dstBase = BilateralLanguageResolver.normalizeBaseCode(activeState.voiceTargetLanguage)
                preloadVoiceAndTextModels(srcBase, dstBase)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Background ML Kit preload skipped due to error", t)
            }
        }
    }

    private fun activeVoiceAllowedLanguages(): List<String> {
        val current = _uiState.value
        return listOf(
            current.voiceSourceLanguage,
            current.voiceTargetLanguage,
            current.preferredPortugueseVoiceLanguage,
            current.lastDetectedForeignVoiceLanguage
        )
            .filter { BilateralLanguageResolver.isSupported(it) }
            .map { SpeechRecognizerManager.mapLanguageToTag(it) }
            .distinct()
            .take(2)
    }

    private fun activeVoicePreferredDetectionSet(): Set<String> {
        val current = _uiState.value
        return setOf(
            current.voiceSourceLanguage,
            current.voiceTargetLanguage,
            current.preferredPortugueseVoiceLanguage,
            current.lastDetectedForeignVoiceLanguage
        ).filter { BilateralLanguageResolver.isSupported(it) }.toSet()
    }

    private fun activeTextPreferredDetectionSet(): Set<String> {
        val current = _uiState.value
        val textState = current.textTranslation
        return buildSet {
            if (BilateralLanguageResolver.isSupported(textState.sourceLanguage)) {
                add(textState.sourceLanguage)
            }
            textState.detectedSourceLanguage
                ?.takeIf { BilateralLanguageResolver.isSupported(it) }
                ?.let { add(it) }
            if (BilateralLanguageResolver.isSupported(textState.targetLanguage)) {
                add(textState.targetLanguage)
            }
            if (BilateralLanguageResolver.isSupported(current.preferredPortugueseTextLanguage)) {
                add(current.preferredPortugueseTextLanguage)
            }
            if (BilateralLanguageResolver.isSupported(current.lastDetectedForeignTextLanguage)) {
                add(current.lastDetectedForeignTextLanguage)
            }
        }
    }

    private fun persistVoiceLanguages(
        source: String,
        target: String,
        anchor: String,
        lastPartner: String
    ) {
        viewModelScope.launch {
            withContext(NonCancellable) {
                languagePreferences.saveVoiceLanguages(
                    source = source,
                    target = target,
                    anchor = anchor,
                    lastPartner = lastPartner
                )
                cloudSyncCoordinator.onPreferencesChanged()
            }
        }
    }

    private fun persistTextLanguages(
        source: String,
        target: String,
        anchor: String,
        lastPartner: String
    ) {
        viewModelScope.launch {
            withContext(NonCancellable) {
                languagePreferences.saveTextLanguages(
                    source = source,
                    target = target,
                    anchor = anchor,
                    lastPartner = lastPartner
                )
                cloudSyncCoordinator.onPreferencesChanged()
            }
        }
    }

    fun signInWithGoogle(activityContext: Context) {
        cloudSyncCoordinator.signInWithGoogle(activityContext)
    }

    fun attemptSilentGoogleSignIn() {
        cloudSyncCoordinator.attemptSilentSignIn()
    }

    fun signOutFromAccount() {
        cloudSyncCoordinator.signOut()
    }

    fun syncAccountNow() {
        cloudSyncCoordinator.syncNow()
    }

    fun dismissAccountSyncError() {
        cloudSyncCoordinator.dismissErrors()
    }

    fun deleteAccountAndAllData(activityContext: Context) {
        cloudSyncCoordinator.deleteAccountAndAllData(activityContext) {
            wipeEverythingOnAccountDeletion()
        }
    }

    suspend fun buildUserDataExportJson(): String = withContext(Dispatchers.IO) {
        val translations = historyRepository.getAllTranslationsOnce()
        val dictionaryPhrases = customDictionaryRepository.getAllOnce()
        val conversations = chatbotHistoryRepository.getAllConversationsOnce().map { conv ->
            ExportableConversation(
                conversation = conv,
                messages = chatbotHistoryRepository.getMessageEntitiesOnce(conv.id)
            )
        }
        UserDataExportBuilder.buildExportJson(
            preferences = buildUserPreferencesDocFromState(),
            translations = translations,
            dictionaryPhrases = dictionaryPhrases,
            conversations = conversations
        )
    }

    private suspend fun wipeEverythingOnAccountDeletion() {
        withContext(Dispatchers.Main.immediate) {
            startNewChatbotConversation()
            chatbotVoicePlayer.stop()
            audioCoordinator.stop()
            neuralAudioCache.clear()
            batchSyncJob?.cancel()
            pronunciationJobs.values.forEach { it.cancel() }
            pronunciationJobs.clear()
            inFlightPronunciationIds.clear()
            autoAttemptedPronunciationIds.clear()
            _uiState.update { it.copy(history = emptyList(), pronunciationStates = emptyMap()) }
        }
        withContext(Dispatchers.IO) {
            runCatching { historyRepository.clearAll() }
            runCatching { customDictionaryRepository.clearAll() }
            runCatching { chatbotHistoryRepository.clearAll() }
            runCatching { channelRepository.clearAll() }
            runCatching { learnFeedRepository.clearAll() }
            runCatching { learnPreferences.clearAll() }
            runCatching { historyAppearancePreferences.clear() }
            runCatching { longTextConfirmationPreferences.clear() }
            runCatching { translationNaturalizationPreferences.clear() }
            runCatching { voicePreferences.clear() }
            runCatching { ApiKeyManager(getApplication()).clearCustomApiKey() }
        }
        withContext(Dispatchers.Main.immediate) {
            refreshDictionarySnapshot(triggerOfflineTranslation = false)
        }
    }

    private fun buildUserPreferencesDocFromState(): UserPreferencesDoc {
        val state = _uiState.value
        return UserPreferencesDoc(
            voiceSource = state.voiceSourceLanguage,
            voiceTarget = state.voiceTargetLanguage,
            voiceAnchor = state.preferredPortugueseVoiceLanguage,
            voiceLastPartner = state.lastDetectedForeignVoiceLanguage,
            textSource = state.textTranslation.sourceLanguage,
            textTarget = state.textTranslation.targetLanguage,
            textAnchor = state.preferredPortugueseTextLanguage,
            textLastPartner = state.lastDetectedForeignTextLanguage,
            voiceGender = if (state.voiceGender == VoiceGender.MALE) "MALE" else "FEMALE",
            speechRate = state.speechRate.toDouble().coerceIn(0.5, 2.0),
            speechPitch = state.speechPitch.toDouble().coerceIn(0.5, 1.5),
            autoSpeakVoiceTranslation = state.autoSpeakVoiceTranslation,
            naturalizeTranslationEnabled = state.isNaturalizeTranslationEnabled,
            confirmLongTextEnabled = state.isConfirmLongTextEnabled,
            confirmLongTextLimit = state.longTextCharLimit.toLong().coerceIn(100L, 1000L),
            historyGlassEnabled = state.isHistoryGlassEnabled
        )
    }

    private suspend fun applyCloudPreferences(remote: UserPreferencesDoc) {
        val current = _uiState.value
        val vSource = remote.voiceSource?.let { BilateralLanguageResolver.resolveSupportedLanguageCode(it) }
            ?: current.voiceSourceLanguage
        val vTarget = remote.voiceTarget?.let { BilateralLanguageResolver.resolveSupportedLanguageCode(it) }
            ?: current.voiceTargetLanguage
        val vAnchor = remote.voiceAnchor?.let { BilateralLanguageResolver.resolveSupportedLanguageCode(it) }
            ?: current.preferredPortugueseVoiceLanguage
        val vPartner = remote.voiceLastPartner?.let { BilateralLanguageResolver.resolveSupportedLanguageCode(it) }
            ?: current.lastDetectedForeignVoiceLanguage

        val tSource = when {
            remote.textSource == null -> current.textTranslation.sourceLanguage
            BilateralLanguageResolver.isAutoDetect(remote.textSource) -> AvailableLanguages.AUTO_DETECT_LANGUAGE_CODE
            else -> BilateralLanguageResolver.resolveSupportedLanguageCode(remote.textSource)
                ?: current.textTranslation.sourceLanguage
        }
        val tTarget = remote.textTarget?.let { BilateralLanguageResolver.resolveSupportedLanguageCode(it) }
            ?: current.textTranslation.targetLanguage
        val tAnchor = remote.textAnchor?.let { BilateralLanguageResolver.resolveSupportedLanguageCode(it) }
            ?: current.preferredPortugueseTextLanguage
        val tPartner = remote.textLastPartner?.let { BilateralLanguageResolver.resolveSupportedLanguageCode(it) }
            ?: current.lastDetectedForeignTextLanguage

        val resolvedGender = if (remote.voiceGender == "MALE") VoiceGender.MALE else VoiceGender.FEMALE
        val resolvedRate = remote.speechRate.toFloat().coerceIn(0.5f, 2.0f)
        val resolvedPitch = remote.speechPitch.toFloat().coerceIn(0.5f, 1.5f)
        val resolvedLimit = remote.confirmLongTextLimit.toInt().coerceIn(
            LongTextConfirmationPreferences.MIN_CHAR_LIMIT,
            LongTextConfirmationPreferences.MAX_CHAR_LIMIT
        )

        pendingHistoryGlassValue = remote.historyGlassEnabled
        pendingConfirmLongTextValue = remote.confirmLongTextEnabled
        pendingConfirmLongTextLimit = resolvedLimit
        pendingNaturalizeValue = remote.naturalizeTranslationEnabled
        pendingVoiceGenderValue = resolvedGender
        pendingSpeechRateValue = resolvedRate
        pendingSpeechPitchValue = resolvedPitch
        pendingAutoSpeakValue = remote.autoSpeakVoiceTranslation
        longTextConfirmationLimit = resolvedLimit

        withContext(NonCancellable) {
            languagePreferences.saveVoiceLanguages(vSource, vTarget, vAnchor, vPartner)
            languagePreferences.saveTextLanguages(tSource, tTarget, tAnchor, tPartner)
            voicePreferences.setVoiceGender(resolvedGender)
            voicePreferences.setSpeechRate(resolvedRate)
            voicePreferences.setSpeechPitch(resolvedPitch)
            voicePreferences.setAutoSpeakVoiceTranslation(remote.autoSpeakVoiceTranslation)
            translationNaturalizationPreferences.setNaturalizeTranslationEnabled(remote.naturalizeTranslationEnabled)
            longTextConfirmationPreferences.setConfirmLongTextEnabled(remote.confirmLongTextEnabled)
            longTextConfirmationPreferences.setConfirmLongTextLimit(resolvedLimit)
            historyAppearancePreferences.setHistoryGlassEnabled(remote.historyGlassEnabled)
        }

        audioCoordinator.setVoiceGender(resolvedGender)
        audioCoordinator.setSpeechRate(resolvedRate)
        audioCoordinator.setSpeechPitch(resolvedPitch)

        _uiState.update { state ->
            state.copy(
                voiceSourceLanguage = vSource,
                voiceTargetLanguage = vTarget,
                preferredPortugueseVoiceLanguage = vAnchor,
                lastDetectedForeignVoiceLanguage = vPartner,
                preferredPortugueseTextLanguage = tAnchor,
                lastDetectedForeignTextLanguage = tPartner,
                voiceGender = resolvedGender,
                speechRate = resolvedRate,
                speechPitch = resolvedPitch,
                autoSpeakVoiceTranslation = remote.autoSpeakVoiceTranslation,
                isNaturalizeTranslationEnabled = remote.naturalizeTranslationEnabled,
                isConfirmLongTextEnabled = remote.confirmLongTextEnabled,
                longTextCharLimit = resolvedLimit,
                isHistoryGlassEnabled = remote.historyGlassEnabled,
                textTranslation = state.textTranslation.copy(
                    sourceLanguage = tSource,
                    targetLanguage = tTarget
                )
            )
        }
        syncGeminiLiveBilateralLanguages(reconnectIfNeeded = false)
        refreshDictionarySnapshot(triggerOfflineTranslation = false)
    }

    private suspend fun reloadActiveChatbotConversationIfMatching(conversationId: Long) {
        val current = _uiState.value.aiChatbot
        if (current.activeConversationId != conversationId || current.isSending) return
        try {
            val loaded = chatbotHistoryRepository.loadMessages(conversationId)
            _uiState.update { state ->
                if (state.aiChatbot.activeConversationId == conversationId && !state.aiChatbot.isSending) {
                    state.copy(aiChatbot = state.aiChatbot.copy(messages = loaded))
                } else state
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to reload active conversation $conversationId after cloud update", t)
        }
    }

    private suspend fun detectLanguageTag(
        text: String,
        recognizerHint: String? = null,
        preferredLanguages: Set<String> = emptySet()
    ): String? {
        val override = languageDetectorOverride
        return if (override != null) {
            override(text, recognizerHint)
        } else {
            languageDetectionManager.identifyLanguage(
                text = text,
                recognizerHintTag = recognizerHint,
                preferredLanguages = preferredLanguages
            )
        }
    }

    private fun syncGeminiLiveBilateralLanguages(reconnectIfNeeded: Boolean) {
        val current = _uiState.value
        val anchor = BilateralLanguageResolver.resolveEffectiveAnchor(
            preferredAnchorLanguage = current.preferredPortugueseVoiceLanguage,
            currentSource = current.voiceSourceLanguage,
            currentTarget = current.voiceTargetLanguage
        )
        val partner = BilateralLanguageResolver.resolveEffectivePartnerFallback(
            anchorLanguage = anchor,
            lastPartnerLanguage = current.lastDetectedForeignVoiceLanguage,
            currentSource = current.voiceSourceLanguage,
            currentTarget = current.voiceTargetLanguage
        )
        liveClient.configureBilateralLanguages(
            foreignLanguageCode = partner,
            portugueseLanguageCode = anchor,
            reconnectIfNeeded = reconnectIfNeeded
        )
    }

    private fun resolveVoiceBilateralDirection(
        detectedTag: String?
    ): com.example.data.mlkit.BilateralResolution {
        val before = _uiState.value
        val resolution = BilateralLanguageResolver.resolveDirection(
            detectedCode = detectedTag,
            currentSource = before.voiceSourceLanguage,
            currentTarget = before.voiceTargetLanguage,
            lastForeignLanguage = before.lastDetectedForeignVoiceLanguage,
            preferredPortugueseLanguage = before.preferredPortugueseVoiceLanguage
        )
        if (resolution.directionChanged || resolution.foreignLanguageUpdated) {
            _uiState.update {
                it.copy(
                    voiceSourceLanguage = resolution.sourceLanguage,
                    voiceTargetLanguage = resolution.targetLanguage,
                    lastDetectedForeignVoiceLanguage = resolution.mostRecentForeignLanguage,
                    preferredPortugueseVoiceLanguage = resolution.preferredPortugueseLanguage
                )
            }
            if (resolution.directionChanged) {
                refreshDictionarySnapshot(triggerOfflineTranslation = false)
            }
        }
        return resolution
    }

    private fun resolveConcreteTextSourceLanguage(
        textState: TextTranslationState = _uiState.value.textTranslation,
        detectedHint: String? = null
    ): String {
        if (!BilateralLanguageResolver.isAutoDetect(textState.sourceLanguage)) {
            return textState.sourceLanguage
        }
        val stateSnapshot = _uiState.value
        val candidate = detectedHint
            ?.takeIf { BilateralLanguageResolver.isSupported(it) }
            ?.let {
                BilateralLanguageResolver.resolveSupportedLanguageCode(
                    detectedCode = it,
                    preferredVariants = listOf(
                        textState.detectedSourceLanguage ?: "",
                        stateSnapshot.preferredPortugueseTextLanguage,
                        stateSnapshot.lastDetectedForeignTextLanguage
                    )
                )
            }
            ?: textState.detectedSourceLanguage?.takeIf { BilateralLanguageResolver.isSupported(it) }
            ?: BilateralLanguageResolver.resolveEffectiveAnchor(
                preferredAnchorLanguage = stateSnapshot.preferredPortugueseTextLanguage,
                currentSource = textState.targetLanguage,
                currentTarget = stateSnapshot.lastDetectedForeignTextLanguage
            )

        if (!BilateralLanguageResolver.isSameBaseLanguage(candidate, textState.targetLanguage)) {
            return candidate
        }
        val partnerFallback = BilateralLanguageResolver.resolveEffectivePartnerFallback(
            anchorLanguage = candidate,
            lastPartnerLanguage = stateSnapshot.lastDetectedForeignTextLanguage,
            currentSource = candidate,
            currentTarget = textState.targetLanguage
        )
        return if (!BilateralLanguageResolver.isSameBaseLanguage(partnerFallback, textState.targetLanguage)) {
            partnerFallback
        } else {
            BilateralLanguageResolver.defaultPartnerForAnchor(textState.targetLanguage)
        }
    }

    private fun resolveTextDirectionForActiveMode(
        detectedTag: String?
    ): Pair<String, String> {
        val before = _uiState.value
        val beforeText = before.textTranslation
        if (!BilateralLanguageResolver.isAutoDetect(beforeText.sourceLanguage)) {
            val resolution = resolveTextBilateralDirection(detectedTag)
            return resolution.sourceLanguage to resolution.targetLanguage
        }

        val anchor = BilateralLanguageResolver.resolveEffectiveAnchor(
            preferredAnchorLanguage = before.preferredPortugueseTextLanguage,
            currentSource = beforeText.detectedSourceLanguage ?: beforeText.targetLanguage,
            currentTarget = beforeText.targetLanguage
        )
        val partnerFallback = BilateralLanguageResolver.resolveEffectivePartnerFallback(
            anchorLanguage = anchor,
            lastPartnerLanguage = before.lastDetectedForeignTextLanguage,
            currentSource = beforeText.detectedSourceLanguage ?: anchor,
            currentTarget = beforeText.targetLanguage
        )
        val resolvedDetected = BilateralLanguageResolver.resolveSupportedLanguageCode(
            detectedCode = detectedTag,
            preferredVariants = listOf(
                beforeText.detectedSourceLanguage ?: "",
                beforeText.targetLanguage,
                partnerFallback,
                anchor
            )
        )

        if (resolvedDetected == null) {
            val fallbackSource = resolveConcreteTextSourceLanguage(beforeText)
            if (beforeText.detectedSourceLanguage != fallbackSource) {
                _uiState.update {
                    it.copy(
                        textTranslation = it.textTranslation.copy(
                            detectedSourceLanguage = fallbackSource
                        )
                    )
                }
            }
            return fallbackSource to beforeText.targetLanguage
        }

        val currentTarget = beforeText.targetLanguage
        val newTarget = if (BilateralLanguageResolver.isSameBaseLanguage(resolvedDetected, currentTarget)) {
            if (!BilateralLanguageResolver.isSameBaseLanguage(resolvedDetected, anchor)) {
                anchor
            } else {
                partnerFallback
            }
        } else {
            currentTarget
        }

        val nextForeign = if (!BilateralLanguageResolver.isSameBaseLanguage(resolvedDetected, anchor)) {
            resolvedDetected
        } else {
            partnerFallback
        }
        val targetChanged = !newTarget.equals(currentTarget, ignoreCase = true)

        _uiState.update {
            it.copy(
                lastDetectedForeignTextLanguage = nextForeign,
                textTranslation = it.textTranslation.copy(
                    sourceLanguage = AvailableLanguages.AUTO_DETECT_LANGUAGE_CODE,
                    targetLanguage = newTarget,
                    detectedSourceLanguage = resolvedDetected
                )
            )
        }
        if (targetChanged) {
            refreshDictionarySnapshot(triggerOfflineTranslation = false)
        }
        return resolvedDetected to newTarget
    }

    private fun resolveTextBilateralDirection(
        detectedTag: String?
    ): com.example.data.mlkit.BilateralResolution {
        val before = _uiState.value
        val beforeText = before.textTranslation
        if (BilateralLanguageResolver.isAutoDetect(beforeText.sourceLanguage)) {
            val (concreteSource, resolvedTarget) = resolveTextDirectionForActiveMode(detectedTag)
            return com.example.data.mlkit.BilateralResolution(
                sourceLanguage = concreteSource,
                targetLanguage = resolvedTarget,
                mostRecentForeignLanguage = _uiState.value.lastDetectedForeignTextLanguage,
                preferredPortugueseLanguage = _uiState.value.preferredPortugueseTextLanguage,
                directionChanged = resolvedTarget != beforeText.targetLanguage,
                foreignLanguageUpdated = _uiState.value.lastDetectedForeignTextLanguage != before.lastDetectedForeignTextLanguage
            )
        }
        val resolution = BilateralLanguageResolver.resolveDirection(
            detectedCode = detectedTag,
            currentSource = beforeText.sourceLanguage,
            currentTarget = beforeText.targetLanguage,
            lastForeignLanguage = before.lastDetectedForeignTextLanguage,
            preferredPortugueseLanguage = before.preferredPortugueseTextLanguage
        )
        if (resolution.directionChanged || resolution.foreignLanguageUpdated) {
            _uiState.update {
                it.copy(
                    lastDetectedForeignTextLanguage = resolution.mostRecentForeignLanguage,
                    preferredPortugueseTextLanguage = resolution.preferredPortugueseLanguage,
                    textTranslation = it.textTranslation.copy(
                        sourceLanguage = resolution.sourceLanguage,
                        targetLanguage = resolution.targetLanguage,
                        detectedSourceLanguage = resolution.sourceLanguage
                    )
                )
            }
            if (resolution.directionChanged) {
                refreshDictionarySnapshot(triggerOfflineTranslation = false)
            }
        }
        return resolution
    }

    private fun setupSpeechRecognizerCallbacks() {
        speechRecognizerManager.onDetectedLanguage = { detectedTag ->
            latestVoiceRecognizerLanguageTag = detectedTag
        }
        speechRecognizerManager.onSpeechStarted = {
            val current = _uiState.value
            if (current.aiChatbot.isDictating) {
                _uiState.update {
                    it.copy(
                        aiChatbot = it.aiChatbot.copy(
                            isDictating = true,
                            dictationStatus = DictationStatus.LISTENING,
                            errorMessage = null
                        )
                    )
                }
            } else if (current.mode == TranslationMode.TEXT && current.textTranslation.isDictating) {
                _uiState.update {
                    it.copy(
                        textTranslation = it.textTranslation.copy(
                            isDictating = true,
                            dictationStatus = DictationStatus.LISTENING,
                            errorMessage = null
                        )
                    )
                }
            } else if (speechRecognizerManager.isSessionActive() || current.isContinuousLocked) {
                autoCollapseJob?.cancel()
                _uiState.update {
                    it.copy(
                        status = TranslationStatus.LISTENING,
                        errorMessage = null
                    )
                }
            }
        }

        speechRecognizerManager.onPartialTranscript = { partialTranscript ->
            val current = _uiState.value
            if (current.aiChatbot.isDictating) {
                val combined = SmartInputTextProcessor.appendDictationSegment(
                    existingDraft = chatbotDictationBaseDraft,
                    spokenSegment = partialTranscript
                )
                _uiState.update {
                    it.copy(aiChatbot = it.aiChatbot.copy(draftText = combined))
                }
            } else if (current.mode == TranslationMode.TEXT && current.textTranslation.isDictating) {
                val combined = SmartInputTextProcessor.appendDictationSegment(
                    existingDraft = chatDictationBaseDraft,
                    spokenSegment = partialTranscript
                )
                onSourceTextChanged(combined, ChatInputOrigin.VOICE_DICTATION)
            } else if (current.voiceEngine == VoiceEngine.NATIVE_MLKIT) {
                autoCollapseJob?.cancel()
                val stillListening = speechRecognizerManager.isSessionActive() || current.isContinuousLocked
                _uiState.update {
                    it.copy(
                        originalText = partialTranscript,
                        status = if (stillListening) TranslationStatus.TRANSLATING else it.status
                    )
                }
                translateLiveSpeechChunk(partialTranscript)
            }
        }

        speechRecognizerManager.onFinalTranscript = { finalTranscript ->
            val current = _uiState.value
            if (current.aiChatbot.isDictating) {
                val combined = SmartInputTextProcessor.appendDictationSegment(
                    existingDraft = chatbotDictationBaseDraft,
                    spokenSegment = finalTranscript
                )
                chatbotDictationBaseDraft = ""
                // Populate composer draft only — never auto-send without user confirmation.
                _uiState.update {
                    it.copy(
                        aiChatbot = it.aiChatbot.copy(
                            isDictating = false,
                            dictationStatus = DictationStatus.IDLE,
                            draftText = combined
                        )
                    )
                }
                scheduleChatbotLanguageDetection(combined)
            } else if (current.mode == TranslationMode.TEXT && current.textTranslation.isDictating) {
                val combined = SmartInputTextProcessor.appendDictationSegment(
                    existingDraft = chatDictationBaseDraft,
                    spokenSegment = finalTranscript
                )
                chatDictationBaseDraft = ""
                _uiState.update {
                    it.copy(
                        textTranslation = it.textTranslation.copy(
                            isDictating = false,
                            dictationStatus = DictationStatus.IDLE
                        )
                    )
                }
                onSourceTextChanged(combined, ChatInputOrigin.VOICE_DICTATION)
            } else if (current.voiceEngine == VoiceEngine.NATIVE_MLKIT) {
                autoCollapseJob?.cancel()
                _uiState.update {
                    it.copy(
                        originalText = finalTranscript,
                        status = TranslationStatus.TRANSLATING
                    )
                }
                processFinalVoiceTranscript(finalTranscript)
            }
        }

        speechRecognizerManager.onSpeechEnded = {
            // Do not clear textTranslation.isDictating here: Android fires onEndOfSpeech before
            // onResults, so clearing it early would cause onFinalTranscript to drop the final text.
        }

        speechRecognizerManager.onSessionEnded = {
            val current = _uiState.value
            if (current.aiChatbot.isDictating) {
                chatbotDictationBaseDraft = ""
                _uiState.update {
                    it.copy(
                        aiChatbot = it.aiChatbot.copy(
                            isDictating = false,
                            dictationStatus = if (it.aiChatbot.dictationStatus == DictationStatus.PAUSED) {
                                DictationStatus.PAUSED
                            } else {
                                DictationStatus.IDLE
                            }
                        )
                    )
                }
            } else if (current.mode == TranslationMode.TEXT && current.textTranslation.isDictating) {
                _uiState.update {
                    it.copy(
                        textTranslation = it.textTranslation.copy(
                            isDictating = false,
                            dictationStatus = if (it.textTranslation.dictationStatus == DictationStatus.PAUSED) {
                                DictationStatus.PAUSED
                            } else {
                                DictationStatus.IDLE
                            }
                        )
                    )
                }
            } else if (current.voiceEngine == VoiceEngine.NATIVE_MLKIT &&
                !current.isContinuousLocked &&
                current.status == TranslationStatus.LISTENING
            ) {
                _uiState.update { state ->
                    val clearProvisional = isProvisionalListeningPlaceholder(state.originalText) &&
                        state.translatedText.isBlank()
                    state.copy(
                        status = TranslationStatus.IDLE,
                        originalText = if (clearProvisional) "" else state.originalText
                    )
                }
                scheduleAutoCollapseIfEligible()
            }
        }

        speechRecognizerManager.onErrorOccurred = { errorMsg ->
            val current = _uiState.value
            if (current.aiChatbot.isDictating) {
                chatbotDictationBaseDraft = ""
                _uiState.update {
                    it.copy(
                        aiChatbot = it.aiChatbot.copy(
                            isDictating = false,
                            dictationStatus = DictationStatus.IDLE,
                            errorMessage = errorMsg
                        )
                    )
                }
            } else if (current.mode == TranslationMode.TEXT && current.textTranslation.isDictating) {
                chatDictationBaseDraft = ""
                _uiState.update {
                    it.copy(
                        textTranslation = it.textTranslation.copy(
                            isDictating = false,
                            dictationStatus = DictationStatus.IDLE,
                            errorMessage = errorMsg
                        )
                    )
                }
            } else if (current.voiceEngine == VoiceEngine.NATIVE_MLKIT) {
                Log.w(TAG, "SpeechRecognizerManager error: $errorMsg")
                pausedSpeechForTts = false
                resumeSpeechAfterTtsJob?.cancel()
                _uiState.update { state ->
                    val clearProvisional = isProvisionalListeningPlaceholder(state.originalText) &&
                        state.translatedText.isBlank()
                    state.copy(
                        status = TranslationStatus.IDLE,
                        isContinuousLocked = false,
                        originalText = if (clearProvisional) "" else state.originalText,
                        errorMessage = errorMsg
                    )
                }
                scheduleAutoCollapseIfEligible()
            }
        }
    }

    private fun translateLiveSpeechChunk(text: String) {
        val capturedHintTag = speechRecognizerManager.getLastDetectedLanguageTag() ?: latestVoiceRecognizerLanguageTag
        liveVoiceTranslationJob?.cancel()
        liveVoiceTranslationJob = viewModelScope.launch {
            delay(100) // Snappy debounce for streaming live speech
            val startMs = SystemClock.elapsedRealtime()
            val detectedTag = detectLanguageTag(
                text = text,
                recognizerHint = capturedHintTag,
                preferredLanguages = activeVoicePreferredDetectionSet()
            )
            val resolution = resolveVoiceBilateralDirection(detectedTag)
            val sourceLang = resolution.sourceLanguage
            val targetLang = resolution.targetLanguage
            val result = translateChatText(text, sourceLang, targetLang)
            val elapsedMs = SystemClock.elapsedRealtime() - startMs
            val latestState = _uiState.value
            if (latestState.voiceSourceLanguage != sourceLang ||
                latestState.voiceTargetLanguage != targetLang ||
                latestState.mode == TranslationMode.TEXT
            ) {
                return@launch
            }
            result.onSuccess { translated ->
                _uiState.update {
                    val stillListening = speechRecognizerManager.isListening.value || it.isContinuousLocked
                    it.copy(
                        translatedText = translated,
                        currentLatencyMs = elapsedMs,
                        status = if (stillListening) TranslationStatus.LISTENING else TranslationStatus.IDLE
                    )
                }
                if (_uiState.value.status == TranslationStatus.IDLE) {
                    scheduleAutoCollapseIfEligible()
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.e(TAG, "Live translation chunk error", err)
            }
        }
    }

    private fun processFinalVoiceTranscript(text: String) {
        val capturedHintTag = speechRecognizerManager.getLastDetectedLanguageTag() ?: latestVoiceRecognizerLanguageTag
        latestVoiceRecognizerLanguageTag = null
        liveVoiceTranslationJob?.cancel()
        finalVoiceTranslationJob = viewModelScope.launch {
            val startMs = SystemClock.elapsedRealtime()
            val detectedTag = detectLanguageTag(
                text = text,
                recognizerHint = capturedHintTag,
                preferredLanguages = activeVoicePreferredDetectionSet()
            )
            val resolution = resolveVoiceBilateralDirection(detectedTag)
            val sourceLang = resolution.sourceLanguage
            val targetLang = resolution.targetLanguage
            val result = translateChatText(text, sourceLang, targetLang)
            val mlKitElapsedMs = SystemClock.elapsedRealtime() - startMs
            val latestState = _uiState.value
            if (latestState.voiceSourceLanguage != sourceLang ||
                latestState.voiceTargetLanguage != targetLang
            ) {
                return@launch
            }
            result.onSuccess { literalTranslated ->
                val sourceLangInfo = AvailableLanguages.find(sourceLang)
                val targetLangInfo = AvailableLanguages.find(targetLang)

                val onlineNow = isNetworkAvailable()
                if (_uiState.value.isNetworkOnline != onlineNow) {
                    _uiState.update { it.copy(isNetworkOnline = onlineNow) }
                }
                val shouldNaturalizeVoice = _uiState.value.isNaturalizeTranslationEnabled &&
                    onlineNow &&
                    literalTranslated.isNotBlank() &&
                    shouldUseAiNaturalizer()

                if (shouldNaturalizeVoice) {
                    // Instantaneous Stage 1 preview while native AI refinement completes
                    _uiState.update {
                        it.copy(
                            translatedText = if (it.originalText == text) literalTranslated else it.translatedText,
                            currentLatencyMs = mlKitElapsedMs,
                            status = TranslationStatus.TRANSLATING
                        )
                    }
                }

                val shouldRequestPunctuation = shouldNaturalizeVoice &&
                    FirebaseTranslationNaturalizer.needsPunctuationRefinement(text)

                val (finalTranslated, resolvedOriginal) = if (shouldNaturalizeVoice) {
                    naturalizeChatTextDetailed(
                        originalText = text,
                        literalTranslation = literalTranslated,
                        sourceLang = sourceLang,
                        targetLang = targetLang,
                        requestPunctuatedOriginal = shouldRequestPunctuation
                    ).fold(
                        onSuccess = { outcome ->
                            val safeOriginal = if (shouldRequestPunctuation) {
                                FirebaseTranslationNaturalizer.acceptPunctuatedOriginal(
                                    text,
                                    outcome.punctuatedOriginal
                                ) ?: text
                            } else {
                                text
                            }
                            outcome.naturalizedText.trim().ifBlank { literalTranslated } to safeOriginal
                        },
                        onFailure = { err ->
                            if (err is CancellationException) throw err
                            Log.w(TAG, "Voice AI naturalization failed; preserving ML Kit translation", err)
                            literalTranslated to text
                        }
                    )
                } else {
                    literalTranslated to text
                }
                val totalElapsedMs = SystemClock.elapsedRealtime() - startMs

                val postAiState = _uiState.value
                if (postAiState.voiceSourceLanguage != sourceLang ||
                    postAiState.voiceTargetLanguage != targetLang
                ) {
                    return@launch
                }

                val detectedLabel = "${sourceLangInfo.flagEmoji} ${sourceLangInfo.displayName} → ${targetLangInfo.flagEmoji} ${targetLangInfo.displayName}"
                val item = TranslationItem(
                    originalText = resolvedOriginal,
                    translatedText = finalTranslated,
                    sourceLanguage = sourceLang,
                    targetLanguage = targetLang,
                    detectedLanguage = detectedLabel,
                    timestamp = System.currentTimeMillis()
                )

                _uiState.update {
                    val isCurrentUtterance = it.originalText == text
                    it.copy(
                        originalText = if (isCurrentUtterance) resolvedOriginal else it.originalText,
                        translatedText = if (isCurrentUtterance || !shouldNaturalizeVoice) finalTranslated else it.translatedText,
                        currentLatencyMs = totalElapsedMs,
                        history = listOf(item) + it.history,
                        status = if (it.isContinuousLocked && (speechRecognizerManager.isSessionActive() || pausedSpeechForTts)) {
                            TranslationStatus.LISTENING
                        } else {
                            TranslationStatus.IDLE
                        }
                    )
                }
                if (_uiState.value.status == TranslationStatus.IDLE) {
                    scheduleAutoCollapseIfEligible()
                }

                viewModelScope.launch {
                    val newId = historyRepository.saveTranslation(
                        originalText = resolvedOriginal,
                        translatedText = finalTranslated,
                        sourceLanguage = sourceLang,
                        targetLanguage = targetLang,
                        detectedLanguage = detectedLabel
                    )
                    if (newId > 0) {
                        requestPronunciationForItem(
                            databaseId = newId,
                            originalText = resolvedOriginal,
                            translatedText = finalTranslated,
                            sourceLanguage = sourceLang,
                            targetLanguage = targetLang
                        )
                    }
                }

                // If auto-speak is enabled, speak finalized natural translation out loud
                if (_uiState.value.autoSpeakVoiceTranslation && finalTranslated.isNotBlank()) {
                    speakTranslatedText(finalTranslated, targetLang)
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.e(TAG, "Final translation error", err)
                _uiState.update { current ->
                    val nextStatus = if (current.isContinuousLocked && (speechRecognizerManager.isSessionActive() || pausedSpeechForTts)) {
                        TranslationStatus.LISTENING
                    } else {
                        TranslationStatus.IDLE
                    }
                    val clearProvisional = nextStatus == TranslationStatus.IDLE &&
                        isProvisionalListeningPlaceholder(current.originalText) &&
                        current.translatedText.isBlank()
                    current.copy(
                        errorMessage = "Erro na tradução: ${err.localizedMessage ?: "Falha no modelo local"}",
                        status = nextStatus,
                        originalText = if (clearProvisional) "" else current.originalText
                    )
                }
                if (_uiState.value.status == TranslationStatus.IDLE) {
                    scheduleAutoCollapseIfEligible()
                }
            }
        }
    }

    suspend fun preloadVoiceAndTextModels(source: String, target: String) {
        _uiState.update {
            it.copy(
                isVoiceModelDownloading = true,
                textTranslation = it.textTranslation.copy(isDownloadingModel = true)
            )
        }
        val prep1 = mlKitManager.prepareModel(source, target)
        val prep2 = mlKitManager.prepareModel(target, source)
        val isReady = prep1.isSuccess || prep2.isSuccess
        _uiState.update {
            it.copy(
                isVoiceModelDownloading = false,
                isVoiceModelReady = isReady,
                textTranslation = it.textTranslation.copy(
                    isDownloadingModel = false,
                    isModelReady = isReady
                )
            )
        }
    }

    fun setVoiceEngine(engine: VoiceEngine) {
        if (_uiState.value.voiceEngine == engine) return

        // Stop any active listening before switching engine
        pausedSpeechForTts = false
        resumeSpeechAfterTtsJob?.cancel()
        speechRecognizerManager.stopListening()
        if (recorder.isRecording.value) {
            recorder.stopStreaming()
        }
        player.stop()
        audioCoordinator.stop()

        autoCollapseJob?.cancel()
        if (engine == VoiceEngine.GEMINI_LIVE && _uiState.value.mode != TranslationMode.TEXT) {
            syncGeminiLiveBilateralLanguages(reconnectIfNeeded = false)
            if (!liveClient.isConnected.value) {
                liveClient.connect()
            }
        } else {
            liveClient.disconnect()
        }
        _uiState.update { current ->
            val clearProvisional = isProvisionalListeningPlaceholder(current.originalText) &&
                current.translatedText.isBlank()
            current.copy(
                voiceEngine = engine,
                isContinuousLocked = false,
                status = TranslationStatus.IDLE,
                originalText = if (clearProvisional) "" else current.originalText,
                errorMessage = null
            )
        }
        scheduleAutoCollapseIfEligible()
    }

    fun swapVoiceLanguages() {
        hasManualVoiceLanguageOverride = true
        val current = _uiState.value
        val newSource = current.voiceTargetLanguage
        val newTarget = current.voiceSourceLanguage
        val memory = BilateralLanguageResolver.syncMemoryForManualSelection(
            newSource = newSource,
            newTarget = newTarget,
            currentForeignLanguage = current.lastDetectedForeignVoiceLanguage,
            currentPreferredPortuguese = current.preferredPortugueseVoiceLanguage
        )
        val shouldStopActiveNative = current.voiceEngine == VoiceEngine.NATIVE_MLKIT &&
            (current.isContinuousLocked || speechRecognizerManager.isSessionActive())

        if (shouldStopActiveNative) {
            speechRecognizerManager.stopListening()
        }

        liveVoiceTranslationJob?.cancel()
        finalVoiceTranslationJob?.cancel()
        autoCollapseJob?.cancel()
        _uiState.update {
            it.copy(
                voiceSourceLanguage = newSource,
                voiceTargetLanguage = newTarget,
                lastDetectedForeignVoiceLanguage = memory.mostRecentForeignLanguage,
                preferredPortugueseVoiceLanguage = memory.preferredPortugueseLanguage,
                originalText = "",
                translatedText = "",
                currentLatencyMs = null
            )
        }
        persistVoiceLanguages(
            source = newSource,
            target = newTarget,
            anchor = memory.preferredPortugueseLanguage,
            lastPartner = memory.mostRecentForeignLanguage
        )
        syncGeminiLiveBilateralLanguages(
            reconnectIfNeeded = current.voiceEngine == VoiceEngine.GEMINI_LIVE && current.mode != TranslationMode.TEXT
        )
        refreshDictionarySnapshot(triggerOfflineTranslation = false)

        viewModelScope.launch {
            preloadVoiceAndTextModels(newSource, newTarget)
            val latest = _uiState.value
            if (latest.voiceEngine == VoiceEngine.NATIVE_MLKIT &&
                latest.mode == TranslationMode.CONTINUOUS &&
                latest.isContinuousLocked &&
                !audioCoordinator.isSpeaking.value &&
                checkMicPermission()
            ) {
                _uiState.update { it.copy(status = TranslationStatus.LISTENING) }
                speechRecognizerManager.startListening(
                    languageCode = latest.voiceSourceLanguage,
                    continuous = true,
                    autoDetectLanguage = true,
                    allowedLanguageTags = activeVoiceAllowedLanguages()
                )
            }
        }
    }

    fun selectVoiceSourceLanguage(code: String) {
        if (BilateralLanguageResolver.isAutoDetect(code)) return
        hasManualVoiceLanguageOverride = true
        val current = _uiState.value
        if (current.voiceSourceLanguage == code) return
        val newTarget = if (current.voiceTargetLanguage == code) current.voiceSourceLanguage else current.voiceTargetLanguage
        val memory = BilateralLanguageResolver.syncMemoryForManualSelection(
            newSource = code,
            newTarget = newTarget,
            currentForeignLanguage = current.lastDetectedForeignVoiceLanguage,
            currentPreferredPortuguese = current.preferredPortugueseVoiceLanguage
        )
        val shouldStopActiveNative = current.voiceEngine == VoiceEngine.NATIVE_MLKIT &&
            (current.isContinuousLocked || speechRecognizerManager.isSessionActive())

        if (shouldStopActiveNative) {
            speechRecognizerManager.stopListening()
        }

        liveVoiceTranslationJob?.cancel()
        finalVoiceTranslationJob?.cancel()

        _uiState.update {
            it.copy(
                voiceSourceLanguage = code,
                voiceTargetLanguage = newTarget,
                lastDetectedForeignVoiceLanguage = memory.mostRecentForeignLanguage,
                preferredPortugueseVoiceLanguage = memory.preferredPortugueseLanguage
            )
        }
        persistVoiceLanguages(
            source = code,
            target = newTarget,
            anchor = memory.preferredPortugueseLanguage,
            lastPartner = memory.mostRecentForeignLanguage
        )
        syncGeminiLiveBilateralLanguages(
            reconnectIfNeeded = current.voiceEngine == VoiceEngine.GEMINI_LIVE && current.mode != TranslationMode.TEXT
        )
        refreshDictionarySnapshot(triggerOfflineTranslation = false)
        viewModelScope.launch {
            preloadVoiceAndTextModels(code, newTarget)
            val latest = _uiState.value
            if (latest.voiceEngine == VoiceEngine.NATIVE_MLKIT &&
                latest.mode == TranslationMode.CONTINUOUS &&
                latest.isContinuousLocked &&
                !audioCoordinator.isSpeaking.value &&
                checkMicPermission()
            ) {
                _uiState.update { it.copy(status = TranslationStatus.LISTENING) }
                speechRecognizerManager.startListening(
                    languageCode = latest.voiceSourceLanguage,
                    continuous = true,
                    autoDetectLanguage = true,
                    allowedLanguageTags = activeVoiceAllowedLanguages()
                )
            }
        }
    }

    fun selectVoiceTargetLanguage(code: String) {
        if (BilateralLanguageResolver.isAutoDetect(code)) return
        hasManualVoiceLanguageOverride = true
        val current = _uiState.value
        if (current.voiceTargetLanguage == code) return
        liveVoiceTranslationJob?.cancel()
        finalVoiceTranslationJob?.cancel()
        val newSource = if (current.voiceSourceLanguage == code) current.voiceTargetLanguage else current.voiceSourceLanguage
        val memory = BilateralLanguageResolver.syncMemoryForManualSelection(
            newSource = newSource,
            newTarget = code,
            currentForeignLanguage = current.lastDetectedForeignVoiceLanguage,
            currentPreferredPortuguese = current.preferredPortugueseVoiceLanguage
        )

        _uiState.update {
            it.copy(
                voiceSourceLanguage = newSource,
                voiceTargetLanguage = code,
                lastDetectedForeignVoiceLanguage = memory.mostRecentForeignLanguage,
                preferredPortugueseVoiceLanguage = memory.preferredPortugueseLanguage
            )
        }
        persistVoiceLanguages(
            source = newSource,
            target = code,
            anchor = memory.preferredPortugueseLanguage,
            lastPartner = memory.mostRecentForeignLanguage
        )
        syncGeminiLiveBilateralLanguages(
            reconnectIfNeeded = current.voiceEngine == VoiceEngine.GEMINI_LIVE && current.mode != TranslationMode.TEXT
        )
        refreshDictionarySnapshot(triggerOfflineTranslation = false)
        viewModelScope.launch {
            preloadVoiceAndTextModels(newSource, code)
        }
    }

    fun openLanguagePicker(target: LanguagePickerTarget) {
        _uiState.update { it.copy(activeLanguagePickerTarget = target) }
        refreshDownloadedModels()
    }

    fun closeLanguagePicker() {
        _uiState.update { it.copy(activeLanguagePickerTarget = null) }
    }

    fun selectLanguageFromPicker(code: String) {
        val target = _uiState.value.activeLanguagePickerTarget
        when (target) {
            LanguagePickerTarget.VOICE_SOURCE -> selectVoiceSourceLanguage(code)
            LanguagePickerTarget.VOICE_TARGET -> selectVoiceTargetLanguage(code)
            LanguagePickerTarget.TEXT_SOURCE -> selectSourceLanguage(code)
            LanguagePickerTarget.TEXT_TARGET -> selectTargetLanguage(code)
            LanguagePickerTarget.DICTIONARY_SOURCE -> selectDictionarySourceLanguage(code)
            LanguagePickerTarget.DICTIONARY_TARGET -> selectDictionaryTargetLanguage(code)
            null -> {}
        }
        _uiState.update { it.copy(activeLanguagePickerTarget = null) }
    }

    fun swapDictionaryLanguages() {
        if (_uiState.value.mode == TranslationMode.TEXT) {
            swapTextLanguages()
        } else {
            swapVoiceLanguages()
        }
        refreshDictionarySnapshot(triggerOfflineTranslation = true)
    }

    fun selectDictionarySourceLanguage(code: String) {
        if (_uiState.value.mode == TranslationMode.TEXT) {
            selectSourceLanguage(code)
        } else {
            selectVoiceSourceLanguage(code)
        }
        refreshDictionarySnapshot(triggerOfflineTranslation = true)
    }

    fun selectDictionaryTargetLanguage(code: String) {
        if (_uiState.value.mode == TranslationMode.TEXT) {
            selectTargetLanguage(code)
        } else {
            selectVoiceTargetLanguage(code)
        }
        refreshDictionarySnapshot(triggerOfflineTranslation = true)
    }

    fun refreshDownloadedModels() {
        viewModelScope.launch {
            val result = mlKitManager.getDownloadedLanguages()
            result.onSuccess { downloadedSet ->
                _uiState.update { it.copy(downloadedModels = downloadedSet) }
            }
        }
    }

    fun downloadModelPackage(code: String) {
        if (_uiState.value.downloadingModels.contains(code)) return
        _uiState.update { it.copy(downloadingModels = it.downloadingModels + code) }
        viewModelScope.launch {
            val result = mlKitManager.downloadLanguageModel(code)
            result.onSuccess {
                _uiState.update { current ->
                    current.copy(
                        downloadingModels = current.downloadingModels - code,
                        downloadedModels = current.downloadedModels + code
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.e(TAG, "Failed to download model package for $code", err)
                _uiState.update { current ->
                    current.copy(
                        downloadingModels = current.downloadingModels - code,
                        errorMessage = "Falha ao baixar pacote offline: ${err.localizedMessage ?: "Erro de rede"}"
                    )
                }
            }
        }
    }

    fun deleteModelPackage(code: String) {
        viewModelScope.launch {
            val result = mlKitManager.deleteLanguageModel(code)
            result.onSuccess {
                _uiState.update { current ->
                    current.copy(
                        downloadedModels = current.downloadedModels - code
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.e(TAG, "Failed to delete model package for $code", err)
            }
        }
    }

    fun toggleAutoSpeakVoiceTranslation() {
        val next = !_uiState.value.autoSpeakVoiceTranslation
        pendingAutoSpeakValue = next
        _uiState.update { it.copy(autoSpeakVoiceTranslation = next) }
        viewModelScope.launch {
            voicePreferences.setAutoSpeakVoiceTranslation(next)
            cloudSyncCoordinator.onPreferencesChanged()
        }
    }

    fun speakTranslatedVoiceText() {
        val text = _uiState.value.translatedText
        if (text.isNotBlank()) {
            speakTranslatedText(text, _uiState.value.voiceTargetLanguage)
        }
    }

    fun speakTranslatedText(text: String, languageCode: String) {
        chatbotVoicePlayer.stop()
        audioCoordinator.speak(text, languageCode) { notice ->
            _uiState.update { it.copy(fallbackNotice = notice) }
        }
    }

    fun clearFallbackNotice() {
        _uiState.update { it.copy(fallbackNotice = null) }
    }

    fun stopTtsSpeaking() {
        audioCoordinator.stop()
    }

    @Suppress("DEPRECATION")
    fun setTtsEngine(engine: TtsEngine) {
        val normalized = if (engine == TtsEngine.SHERPA_ONNX_VITS) {
            TtsEngine.NATURAL_NEURAL
        } else {
            engine
        }
        pendingTtsEngineValue = normalized
        audioCoordinator.setTtsEngine(normalized)
        _uiState.update { it.copy(ttsEngine = normalized) }
        viewModelScope.launch {
            voicePreferences.setTtsEngine(normalized)
        }
    }

    fun setVoiceGender(gender: VoiceGender) {
        pendingVoiceGenderValue = gender
        audioCoordinator.setVoiceGender(gender)
        _uiState.update { it.copy(voiceGender = gender) }
        viewModelScope.launch {
            voicePreferences.setVoiceGender(gender)
            cloudSyncCoordinator.onPreferencesChanged()
        }
    }

    fun previewVoicePersona(gender: VoiceGender) {
        chatbotVoicePlayer.stop()
        audioCoordinator.previewPersona(gender)
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.5f, 2.0f)
        pendingSpeechRateValue = clamped
        audioCoordinator.setSpeechRate(clamped)
        _uiState.update { it.copy(speechRate = clamped) }
        viewModelScope.launch {
            voicePreferences.setSpeechRate(clamped)
            cloudSyncCoordinator.onPreferencesChanged()
        }
    }

    fun setSpeechPitch(pitch: Float) {
        val clamped = pitch.coerceIn(0.5f, 1.5f)
        pendingSpeechPitchValue = clamped
        audioCoordinator.setSpeechPitch(clamped)
        _uiState.update { it.copy(speechPitch = clamped) }
        viewModelScope.launch {
            voicePreferences.setSpeechPitch(clamped)
            cloudSyncCoordinator.onPreferencesChanged()
        }
    }

    fun resetSpeechSettings() {
        pendingSpeechRateValue = 1.0f
        pendingSpeechPitchValue = 1.0f
        audioCoordinator.setSpeechRate(1.0f)
        audioCoordinator.setSpeechPitch(1.0f)
        _uiState.update { it.copy(speechRate = 1.0f, speechPitch = 1.0f) }
        viewModelScope.launch {
            voicePreferences.resetSpeechTuning()
            cloudSyncCoordinator.onPreferencesChanged()
        }
    }

    fun selectSherpaModel(modelId: String) {
        audioCoordinator.setSelectedModelId(modelId)
        _uiState.update { it.copy(selectedSherpaModelId = modelId) }
    }

    fun downloadSherpaModel(modelId: String) {
        sherpaModelManager.downloadModel(modelId)
    }

    fun deleteSherpaModel(modelId: String) {
        sherpaModelManager.deleteModel(modelId)
    }

    fun previewSherpaVoice(model: SherpaVoiceModel) {
        audioCoordinator.previewVoice(model)
    }

    fun refreshApiKeyStatus() {
        val hasKey = apiKeyManager.hasValidApiKey()
        _uiState.update {
            it.copy(
                hasValidApiKey = hasKey,
                currentApiKeyMasked = apiKeyManager.getMaskedKey(),
                isDemoModeActive = !hasKey
            )
        }
    }

    fun saveApiKey(newKey: String) {
        apiKeyManager.saveCustomApiKey(newKey)
        refreshApiKeyStatus()
        liveClient.disconnect()
        if (_uiState.value.voiceEngine == VoiceEngine.GEMINI_LIVE && _uiState.value.mode != TranslationMode.TEXT) {
            syncGeminiLiveBilateralLanguages(reconnectIfNeeded = false)
            liveClient.connect()
        }
    }

    fun clearApiKey() {
        apiKeyManager.clearCustomApiKey()
        refreshApiKeyStatus()
        liveClient.disconnect()
        if (_uiState.value.voiceEngine == VoiceEngine.GEMINI_LIVE && _uiState.value.mode != TranslationMode.TEXT) {
            syncGeminiLiveBilateralLanguages(reconnectIfNeeded = false)
            liveClient.connect()
        }
    }

    private fun triggerDemoVoiceFeedback() {
        demoSpeechFrames = 0
        demoTurnJob?.cancel()
        demoTurnJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    status = TranslationStatus.TRANSLATING,
                    originalText = "Fala capturada pelo microfone (Modo Teste)",
                    translatedText = "Processando áudio…"
                )
            }
            delay(400)
            liveClient.simulateDemoTurn(
                originalPhrase = "Fala capturada pelo microfone",
                portugueseTranslation = "Áudio capturado com sucesso! Microfone funcionando no modo de teste."
            )
        }
    }

    fun checkMicPermission(): Boolean {
        val granted = try {
            ContextCompat.checkSelfPermission(
                getApplication(),
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to query RECORD_AUDIO permission", t)
            false
        }
        _uiState.update { it.copy(hasMicPermission = granted) }
        return granted
    }

    fun onMicPermissionResult(
        isGranted: Boolean,
        shouldShowRationale: Boolean,
        triggerActionAfterGrant: Boolean = false
    ) {
        if (isGranted) {
            _uiState.update {
                it.copy(
                    hasMicPermission = true,
                    showPermissionErrorDialog = false,
                    isPermissionPermanentlyDenied = false,
                    errorMessage = null,
                    status = if (it.status == TranslationStatus.ERROR) TranslationStatus.IDLE else it.status
                )
            }
            if (triggerActionAfterGrant && _uiState.value.isContinuousLocked) {
                lockContinuous()
            }
        } else {
            _uiState.update {
                it.copy(
                    hasMicPermission = false,
                    showPermissionErrorDialog = true,
                    isPermissionPermanentlyDenied = !shouldShowRationale,
                    status = TranslationStatus.ERROR,
                    errorMessage = "Permissão de microfone negada. O app precisa de acesso para interpretar sua voz."
                )
            }
        }
    }

    fun dismissPermissionErrorDialog() {
        _uiState.update {
            it.copy(
                showPermissionErrorDialog = false,
                status = if (it.status == TranslationStatus.ERROR) TranslationStatus.IDLE else it.status
            )
        }
    }

    fun toggleContinuous() {
        if (!checkMicPermission()) return
        if (_uiState.value.isContinuousLocked) {
            stopContinuous()
        } else {
            lockContinuous()
        }
    }

    fun lockContinuous() {
        if (!checkMicPermission()) return
        autoCollapseJob?.cancel()
        _uiState.update { it.copy(mode = TranslationMode.CONTINUOUS, isContinuousLocked = true, quickTapHintVisible = false) }

        if (_uiState.value.voiceEngine == VoiceEngine.NATIVE_MLKIT) {
            audioCoordinator.stop()
            _uiState.update {
                it.copy(
                    status = TranslationStatus.LISTENING,
                    errorMessage = null,
                    originalText = if (it.originalText.isBlank()) "Ouvindo sua fala…" else it.originalText
                )
            }
            speechRecognizerManager.startListening(
                languageCode = _uiState.value.voiceSourceLanguage,
                continuous = true,
                autoDetectLanguage = true,
                allowedLanguageTags = activeVoiceAllowedLanguages()
            )
            return
        }

        // Gemini Live Engine path: if already streaming from push-to-talk drag, keep stream seamless
        if (recorder.isRecording.value) {
            _uiState.update {
                it.copy(
                    status = TranslationStatus.LISTENING,
                    errorMessage = null
                )
            }
            return
        }

        syncGeminiLiveBilateralLanguages(reconnectIfNeeded = false)
        if (!liveClient.isConnected.value) {
            liveClient.connect()
        }
        player.stop()
        accumulatedTranslatedText.clear()
        accumulatedGeminiInputText.clear()
        pendingGeminiForeignSync = null
        demoSpeechFrames = 0
        _uiState.update {
            it.copy(
                status = TranslationStatus.LISTENING,
                errorMessage = null,
                originalText = if (it.hasValidApiKey) "Ouvindo com atenção…" else "Ouvindo (Modo Teste sem chave)…",
                translatedText = ""
            )
        }
        recorder.startStreaming()
    }

    fun stopContinuous() {
        pausedSpeechForTts = false
        resumeSpeechAfterTtsJob?.cancel()
        _uiState.update { it.copy(isContinuousLocked = false) }

        if (_uiState.value.voiceEngine == VoiceEngine.NATIVE_MLKIT) {
            speechRecognizerManager.stopListening()
            _uiState.update { current ->
                val clearProvisional = isProvisionalListeningPlaceholder(current.originalText) &&
                    current.translatedText.isBlank()
                current.copy(
                    status = TranslationStatus.IDLE,
                    originalText = if (clearProvisional) "" else current.originalText
                )
            }
            scheduleAutoCollapseIfEligible()
            return
        }

        if (recorder.isRecording.value) {
            recorder.stopStreaming()
            player.stop()
            if (demoSpeechFrames > 5 && !_uiState.value.hasValidApiKey) {
                triggerDemoVoiceFeedback()
            } else {
                _uiState.update { current ->
                    val clearProvisional = isProvisionalListeningPlaceholder(current.originalText) &&
                        current.translatedText.isBlank()
                    current.copy(
                        status = TranslationStatus.IDLE,
                        originalText = if (clearProvisional) "" else current.originalText
                    )
                }
                scheduleAutoCollapseIfEligible()
            }
        } else {
            _uiState.update { current ->
                val clearProvisional = isProvisionalListeningPlaceholder(current.originalText) &&
                    current.translatedText.isBlank()
                current.copy(
                    status = TranslationStatus.IDLE,
                    originalText = if (clearProvisional) "" else current.originalText
                )
            }
            scheduleAutoCollapseIfEligible()
        }
    }

    fun startPushToTalk() {
        if (!checkMicPermission()) return
        autoCollapseJob?.cancel()
        _uiState.update { it.copy(mode = TranslationMode.WALKIE_TALKIE, isContinuousLocked = false, quickTapHintVisible = false) }

        if (_uiState.value.voiceEngine == VoiceEngine.NATIVE_MLKIT) {
            audioCoordinator.stop()
            _uiState.update {
                it.copy(
                    status = TranslationStatus.LISTENING,
                    errorMessage = null,
                    originalText = "Ouvindo…",
                    translatedText = "",
                    currentLatencyMs = null
                )
            }
            speechRecognizerManager.startListening(
                languageCode = _uiState.value.voiceSourceLanguage,
                continuous = false,
                autoDetectLanguage = true,
                allowedLanguageTags = activeVoiceAllowedLanguages()
            )
            return
        }

        syncGeminiLiveBilateralLanguages(reconnectIfNeeded = false)
        if (!liveClient.isConnected.value) {
            liveClient.connect()
        }
        player.stop()
        accumulatedTranslatedText.clear()
        accumulatedGeminiInputText.clear()
        pendingGeminiForeignSync = null
        demoSpeechFrames = 0
        _uiState.update {
            it.copy(
                status = TranslationStatus.LISTENING,
                errorMessage = null,
                originalText = if (it.hasValidApiKey) "Ouvindo com atenção…" else "Ouvindo (Modo Teste)…",
                translatedText = "",
                currentLatencyMs = null
            )
        }
        recorder.startStreaming()
    }

    fun stopPushToTalk() {
        if (_uiState.value.voiceEngine == VoiceEngine.NATIVE_MLKIT) {
            speechRecognizerManager.stopListening()
            _uiState.update { current ->
                val clearProvisional = isProvisionalListeningPlaceholder(current.originalText) &&
                    current.translatedText.isBlank()
                current.copy(
                    status = TranslationStatus.IDLE,
                    originalText = if (clearProvisional) "" else current.originalText
                )
            }
            scheduleAutoCollapseIfEligible()
            return
        }

        recorder.stopStreaming()
        if (demoSpeechFrames > 3 && !_uiState.value.hasValidApiKey) {
            triggerDemoVoiceFeedback()
        } else {
            val nextStatus = if (player.isSpeaking.value) TranslationStatus.SPEAKING else TranslationStatus.IDLE
            _uiState.update { current ->
                val clearProvisional = nextStatus == TranslationStatus.IDLE &&
                    isProvisionalListeningPlaceholder(current.originalText) &&
                    current.translatedText.isBlank()
                current.copy(
                    status = nextStatus,
                    originalText = if (clearProvisional) "" else current.originalText
                )
            }
            if (nextStatus == TranslationStatus.IDLE) {
                scheduleAutoCollapseIfEligible()
            }
        }
    }

    fun setCardUserInteracting(interacting: Boolean) {
        if (isCardUserInteracting == interacting) return
        isCardUserInteracting = interacting
        if (interacting) {
            autoCollapseJob?.cancel()
        } else {
            scheduleAutoCollapseIfEligible()
        }
    }

    private fun isProvisionalListeningPlaceholder(text: String): Boolean {
        val trimmed = text.trim()
        return trimmed == "Ouvindo…" ||
            trimmed == "Ouvindo sua fala…" ||
            trimmed == "Ouvindo com atenção…" ||
            trimmed == "Ouvindo (Modo Teste)…" ||
            trimmed == "Ouvindo (Modo Teste sem chave)…"
    }

    internal fun scheduleAutoCollapseIfEligible() {
        autoCollapseJob?.cancel()
        val current = _uiState.value
        val hasAnyContent = current.originalText.isNotBlank() || current.translatedText.isNotBlank()
        if (current.status != TranslationStatus.IDLE ||
            current.isContinuousLocked ||
            current.isTtsSpeaking ||
            isCardUserInteracting ||
            !hasAnyContent
        ) {
            return
        }

        // Collapse immediately if only an orphaned provisional listening placeholder remains
        if (current.translatedText.isBlank() && isProvisionalListeningPlaceholder(current.originalText)) {
            _uiState.update {
                it.copy(
                    originalText = "",
                    currentLatencyMs = null
                )
            }
            return
        }

        autoCollapseJob = viewModelScope.launch {
            delay(autoCollapseDelayMs)
            val latest = _uiState.value
            if (latest.status == TranslationStatus.IDLE &&
                !latest.isContinuousLocked &&
                !latest.isTtsSpeaking &&
                !isCardUserInteracting
            ) {
                _uiState.update {
                    it.copy(
                        originalText = "",
                        translatedText = "",
                        currentLatencyMs = null
                    )
                }
            }
        }
    }

    fun showQuickTapHint() {
        _uiState.update { it.copy(quickTapHintVisible = true) }
        viewModelScope.launch {
            delay(2600)
            _uiState.update { it.copy(quickTapHintVisible = false) }
        }
    }

    fun dismissQuickTapHint() {
        _uiState.update { it.copy(quickTapHintVisible = false) }
    }

    fun setMode(newMode: TranslationMode) {
        if (_uiState.value.mode == newMode) return
        pausedSpeechForTts = false
        resumeSpeechAfterTtsJob?.cancel()
        speechRecognizerManager.stopListening()
        if (recorder.isRecording.value) {
            recorder.stopStreaming()
        }
        player.stop()
        audioCoordinator.stop()
        autoCollapseJob?.cancel()
        if (newMode == TranslationMode.TEXT) {
            liveClient.disconnect()
        } else if (_uiState.value.voiceEngine == VoiceEngine.GEMINI_LIVE) {
            syncGeminiLiveBilateralLanguages(reconnectIfNeeded = false)
            if (!liveClient.isConnected.value) {
                liveClient.connect()
            }
        }
        _uiState.update { current ->
            val clearProvisional = isProvisionalListeningPlaceholder(current.originalText) &&
                current.translatedText.isBlank()
            current.copy(
                mode = newMode,
                isContinuousLocked = false,
                status = TranslationStatus.IDLE,
                originalText = if (clearProvisional) "" else current.originalText,
                textTranslation = current.textTranslation.copy(isDictating = false)
            )
        }
        refreshDictionarySnapshot(triggerOfflineTranslation = false)
        scheduleAutoCollapseIfEligible()
    }

    fun switchMode() {
        val newMode = if (_uiState.value.mode == TranslationMode.CONTINUOUS) {
            TranslationMode.WALKIE_TALKIE
        } else {
            TranslationMode.CONTINUOUS
        }
        setMode(newMode)
    }

    fun testDemoPhrase(original: String, translation: String) {
        player.stop()
        accumulatedTranslatedText.clear()
        _uiState.update {
            it.copy(
                status = TranslationStatus.TRANSLATING,
                originalText = original,
                translatedText = "",
                errorMessage = null
            )
        }
        liveClient.simulateDemoTurn(original, translation)
    }

    fun dismissEarphoneWarning() {
        _uiState.update { it.copy(showEarphoneWarning = false) }
    }

    fun clearHistory() {
        batchSyncJob?.cancel()
        pronunciationJobs.values.forEach { it.cancel() }
        pronunciationJobs.clear()
        inFlightPronunciationIds.clear()
        autoAttemptedPronunciationIds.clear()
        _uiState.update { it.copy(history = emptyList(), pronunciationStates = emptyMap()) }
        viewModelScope.launch {
            historyRepository.clearAll()
        }
    }

    fun clearAllLocalData() {
        val wasSignedIn = _uiState.value.accountSync.isSignedIn
        startNewChatbotConversation()
        chatbotVoicePlayer.stop()
        audioCoordinator.stop()
        neuralAudioCache.clear()
        batchSyncJob?.cancel()
        pronunciationJobs.values.forEach { it.cancel() }
        pronunciationJobs.clear()
        inFlightPronunciationIds.clear()
        autoAttemptedPronunciationIds.clear()
        _uiState.update { it.copy(history = emptyList(), pronunciationStates = emptyMap()) }
        viewModelScope.launch {
            if (wasSignedIn) {
                cloudSyncCoordinator.signOutBlockingBeforeLocalClear()
            }
            historyRepository.clearAll()
            try {
                chatbotHistoryRepository.clearAll()
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to clear chatbot conversations", t)
            }
        }
    }

    fun deleteHistoryItem(databaseId: Long) {
        pronunciationJobs.remove(databaseId)?.cancel()
        inFlightPronunciationIds.remove(databaseId)
        autoAttemptedPronunciationIds.remove(databaseId)
        _uiState.update { current ->
            current.copy(pronunciationStates = current.pronunciationStates - databaseId)
        }
        viewModelScope.launch {
            val existing = historyRepository.getByIdOnce(databaseId)
            historyRepository.deleteById(databaseId)
            if (existing != null && existing.isSaved) {
                cloudSyncCoordinator.onSavedTranslationDeleted(existing)
            }
        }
    }

    fun toggleSaveTranslation(databaseId: Long, isSaved: Boolean) {
        _uiState.update { current ->
            val updated = current.history.map {
                if (it.databaseId == databaseId) it.copy(isSaved = isSaved) else it
            }
            current.copy(history = updated)
        }
        refreshDictionarySnapshot(triggerOfflineTranslation = false)
        viewModelScope.launch {
            historyRepository.toggleSaved(databaseId, isSaved)
            val updatedItem = historyRepository.getByIdOnce(databaseId)
            if (updatedItem != null) {
                cloudSyncCoordinator.onTranslationSavedChanged(updatedItem, isSaved)
            }
        }
    }

    fun activeDictionaryLanguagePair(): Pair<String, String> {
        val current = _uiState.value
        return if (current.mode == TranslationMode.TEXT) {
            val concreteSource = resolveConcreteTextSourceLanguage(current.textTranslation)
            concreteSource to current.textTranslation.targetLanguage
        } else {
            current.voiceSourceLanguage to current.voiceTargetLanguage
        }
    }

    fun ensureDictionaryLoaded() {
        refreshDictionarySnapshot(triggerOfflineTranslation = true)
    }

    fun refreshDictionarySnapshot(triggerOfflineTranslation: Boolean = false) {
        val (sourceLang, targetLang) = activeDictionaryLanguagePair()
        val snapshot = phrasebookRepository.buildSnapshot(
            sourceLanguage = sourceLang,
            targetLanguage = targetLang,
            savedHistoryItems = _uiState.value.history,
            customUserPhrases = customDictionaryPhrases
        )
        _uiState.update {
            it.copy(
                dictionaryPhrases = snapshot,
                dictionaryNotice = if (phrasebookRepository.isBuiltInPair(sourceLang, targetLang)) null else it.dictionaryNotice
            )
        }

        if (triggerOfflineTranslation && !phrasebookRepository.isBuiltInPair(sourceLang, targetLang)) {
            dictionaryTranslationJob?.cancel()
            dictionaryTranslationJob = viewModelScope.launch {
                _uiState.update {
                    it.copy(
                        isDictionaryTranslating = true,
                        dictionaryNotice = null
                    )
                }
                val result = phrasebookRepository.prepareTranslationsForPair(
                    sourceLanguage = sourceLang,
                    targetLanguage = targetLang,
                    onBatchUpdated = {
                        val updatedSnapshot = phrasebookRepository.buildSnapshot(
                            sourceLanguage = sourceLang,
                            targetLanguage = targetLang,
                            savedHistoryItems = _uiState.value.history,
                            customUserPhrases = customDictionaryPhrases
                        )
                        _uiState.update { state -> state.copy(dictionaryPhrases = updatedSnapshot) }
                    }
                )
                result.onSuccess {
                    val finalSnapshot = phrasebookRepository.buildSnapshot(
                        sourceLanguage = sourceLang,
                        targetLanguage = targetLang,
                        savedHistoryItems = _uiState.value.history,
                        customUserPhrases = customDictionaryPhrases
                    )
                    _uiState.update { state ->
                        state.copy(
                            dictionaryPhrases = finalSnapshot,
                            isDictionaryTranslating = false,
                            dictionaryNotice = null
                        )
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "Offline phrasebook translation incomplete for $sourceLang->$targetLang", err)
                    _uiState.update { state ->
                        state.copy(
                            isDictionaryTranslating = false,
                            dictionaryNotice = err.localizedMessage
                                ?: "Baixe o pacote offline deste idioma para traduzir todo o dicionário."
                        )
                    }
                }
            }
        }
    }

    fun addHistoryItemToDictionary(item: TranslationItem) {
        if (item.originalText.isBlank() || item.translatedText.isBlank()) return
        val signature = dictionaryPairSignature(item.originalText, item.translatedText)
        _uiState.update { current ->
            current.copy(dictionaryPhraseSignatures = current.dictionaryPhraseSignatures + signature)
        }
        viewModelScope.launch {
            val newId = customDictionaryRepository.addPhraseIfNotExists(
                originalText = item.originalText,
                translatedText = item.translatedText,
                pronunciation = item.pronunciation,
                sourceLanguage = item.sourceLanguage,
                targetLanguage = item.targetLanguage
            )
            if (newId > 0L) {
                customDictionaryRepository.getByIdOnce(newId)?.let { created ->
                    cloudSyncCoordinator.onDictionaryPhraseAdded(created)
                }
            }
        }
    }

    fun deleteCustomDictionaryPhrase(customDatabaseId: Long) {
        if (customDatabaseId <= 0) return
        viewModelScope.launch {
            val existing = customDictionaryRepository.getByIdOnce(customDatabaseId)
            customDictionaryRepository.deleteById(customDatabaseId)
            if (existing != null) {
                cloudSyncCoordinator.onDictionaryPhraseDeleted(existing)
            }
        }
    }

    fun toggleSaveDictionaryPhrase(phrase: DictionaryPhraseItem) {
        val existing = _uiState.value.history.find { item ->
            item.originalText.trim().equals(phrase.originalText.trim(), ignoreCase = true) &&
                item.translatedText.trim().equals(phrase.translatedText.trim(), ignoreCase = true)
        }

        if (existing != null && existing.databaseId > 0) {
            val nextSaved = !existing.isSaved
            toggleSaveTranslation(existing.databaseId, nextSaved)
            return
        }

        val sourceInfo = AvailableLanguages.find(phrase.sourceLanguage)
        val targetInfo = AvailableLanguages.find(phrase.targetLanguage)
        val detectedLabel = "${sourceInfo.flagEmoji} ${sourceInfo.displayName} → ${targetInfo.flagEmoji} ${targetInfo.displayName}"

        _uiState.update { current ->
            current.copy(
                dictionaryPhrases = current.dictionaryPhrases.map {
                    if (it.id == phrase.id) it.copy(isSaved = true) else it
                }
            )
        }

        viewModelScope.launch {
            val newId = historyRepository.saveTranslation(
                originalText = phrase.originalText,
                translatedText = phrase.translatedText,
                sourceLanguage = phrase.sourceLanguage,
                targetLanguage = phrase.targetLanguage,
                detectedLanguage = detectedLabel,
                isSaved = true,
                pronunciation = phrase.pronunciation.takeIf { it.isNotBlank() }
            )
            if (newId > 0) {
                historyRepository.getByIdOnce(newId)?.let { savedItem ->
                    cloudSyncCoordinator.onTranslationSavedChanged(savedItem, true)
                }
                if (isNetworkAvailable()) {
                    requestPronunciationForItem(
                        databaseId = newId,
                        originalText = phrase.originalText,
                        translatedText = phrase.translatedText,
                        sourceLanguage = phrase.sourceLanguage,
                        targetLanguage = phrase.targetLanguage,
                        existingPronunciation = phrase.pronunciation
                    )
                }
            }
        }
    }

    fun setHistoryGlassEnabled(enabled: Boolean) {
        if (_uiState.value.isHistoryGlassEnabled == enabled && pendingHistoryGlassValue == enabled) return
        pendingHistoryGlassValue = enabled
        _uiState.update { it.copy(isHistoryGlassEnabled = enabled) }
        viewModelScope.launch {
            withContext(NonCancellable) {
                historyAppearancePreferences.setHistoryGlassEnabled(enabled)
                cloudSyncCoordinator.onPreferencesChanged()
            }
        }
    }

    fun toggleHistoryGlass() {
        setHistoryGlassEnabled(!_uiState.value.isHistoryGlassEnabled)
    }

    fun setConfirmLongTextEnabled(enabled: Boolean) {
        val stateChanged = _uiState.value.isConfirmLongTextEnabled != enabled
        if (!stateChanged && pendingConfirmLongTextValue == enabled) return
        pendingConfirmLongTextValue = enabled
        _uiState.update { it.copy(isConfirmLongTextEnabled = enabled) }
        reevaluateCurrentTextForLongTextSetting(enabled)
        viewModelScope.launch {
            withContext(NonCancellable) {
                longTextConfirmationPreferences.setConfirmLongTextEnabled(enabled)
                cloudSyncCoordinator.onPreferencesChanged()
            }
        }
    }

    fun toggleConfirmLongTextEnabled() {
        setConfirmLongTextEnabled(!_uiState.value.isConfirmLongTextEnabled)
    }

    fun setConfirmLongTextLimit(limit: Int) {
        val clamped = limit.coerceIn(
            LongTextConfirmationPreferences.MIN_CHAR_LIMIT,
            LongTextConfirmationPreferences.MAX_CHAR_LIMIT
        )
        val changed = _uiState.value.longTextCharLimit != clamped || longTextConfirmationLimit != clamped
        if (!changed && pendingConfirmLongTextLimit == clamped) return
        pendingConfirmLongTextLimit = clamped
        longTextConfirmationLimit = clamped
        _uiState.update { it.copy(longTextCharLimit = clamped) }
        reevaluateCurrentTextForLongTextSetting(_uiState.value.isConfirmLongTextEnabled)
        viewModelScope.launch {
            withContext(NonCancellable) {
                longTextConfirmationPreferences.setConfirmLongTextLimit(clamped)
                cloudSyncCoordinator.onPreferencesChanged()
            }
        }
    }

    fun setNaturalizeTranslationEnabled(enabled: Boolean) {
        val stateChanged = _uiState.value.isNaturalizeTranslationEnabled != enabled
        val online = isNetworkAvailable()
        if (!stateChanged && pendingNaturalizeValue == enabled && _uiState.value.isNetworkOnline == online) {
            return
        }
        pendingNaturalizeValue = enabled
        _uiState.update {
            it.copy(
                isNaturalizeTranslationEnabled = enabled,
                isNetworkOnline = online
            )
        }
        viewModelScope.launch {
            withContext(NonCancellable) {
                translationNaturalizationPreferences.setNaturalizeTranslationEnabled(enabled)
                cloudSyncCoordinator.onPreferencesChanged()
            }
        }
        reevaluateActiveDraftNaturalization(enabled = enabled, online = online)
    }

    fun toggleNaturalizeTranslationEnabled() {
        setNaturalizeTranslationEnabled(!_uiState.value.isNaturalizeTranslationEnabled)
    }

    internal fun refreshNetworkConnectivity() {
        val online = isNetworkAvailable()
        if (_uiState.value.isNetworkOnline != online) {
            _uiState.update { it.copy(isNetworkOnline = online) }
        }
    }

    private fun registerNetworkConnectivityMonitor() {
        try {
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    refreshNetworkConnectivity()
                }

                override fun onLost(network: Network) {
                    refreshNetworkConnectivity()
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    refreshNetworkConnectivity()
                }

                override fun onUnavailable() {
                    refreshNetworkConnectivity()
                }
            }
            cm.registerDefaultNetworkCallback(callback)
            networkCallback = callback
        } catch (t: Throwable) {
            Log.d(TAG, "Unable to register default network callback", t)
        }
    }

    private fun reevaluateActiveDraftNaturalization(enabled: Boolean, online: Boolean) {
        val textState = _uiState.value.textTranslation
        val activeSource = textState.sourceText
        if (activeSource.isBlank()) {
            if (!enabled) {
                naturalizationJob?.cancel()
                val submittedSig = if (textState.lastOriginalText.isNotBlank()) {
                    buildChatSignature(textState.sourceLanguage, textState.targetLanguage, textState.lastOriginalText)
                } else {
                    null
                }
                val literal = if (submittedSig != null && submittedSig == lastLiteralSignature) {
                    lastLiteralTranslation
                } else {
                    null
                }
                _uiState.update {
                    it.copy(
                        textTranslation = it.textTranslation.copy(
                            isNaturalizing = false,
                            isManualNaturalizeConfirmed = false,
                            translatedText = literal ?: it.textTranslation.translatedText
                        )
                    )
                }
            }
            return
        }

        val currentSig = buildChatSignature(textState.sourceLanguage, textState.targetLanguage, activeSource)
        if (!enabled) {
            naturalizationJob?.cancel()
            val literal = if (currentSig == lastLiteralSignature) lastLiteralTranslation else null
            _uiState.update {
                it.copy(
                    textTranslation = it.textTranslation.copy(
                        isNaturalizing = false,
                        isManualNaturalizeConfirmed = false,
                        translatedText = literal ?: it.textTranslation.translatedText
                    )
                )
            }
            return
        }

        if (online &&
            !textState.isTranslating &&
            !textState.isAwaitingLongTextConfirmation &&
            textState.translatedText.isNotBlank() &&
            lastLiteralSignature == currentSig &&
            lastNaturalizedSignature != currentSig &&
            shouldUseAiNaturalizer()
        ) {
            val literalText = lastLiteralTranslation ?: textState.translatedText
            scheduleDraftNaturalization(
                requestedText = activeSource,
                literalTranslation = literalText,
                requestedSource = textState.sourceLanguage,
                requestedTarget = textState.targetLanguage,
                pauseDelayMs = CHAT_NATURALIZE_EXTRA_PAUSE_MS
            )
        }
    }

    private fun reevaluateCurrentTextForLongTextSetting(enabled: Boolean) {
        val currentTextState = _uiState.value.textTranslation
        if (currentTextState.sourceText.isBlank()) {
            if (currentTextState.isAwaitingLongTextConfirmation) {
                _uiState.update {
                    it.copy(textTranslation = it.textTranslation.copy(isAwaitingLongTextConfirmation = false))
                }
            }
            return
        }
        if (currentTextState.lastInputOrigin == ChatInputOrigin.VOICE_DICTATION) return

        if (enabled && currentTextState.sourceText.length > longTextConfirmationLimit) {
            textTranslationJob?.cancel()
            _uiState.update {
                it.copy(
                    textTranslation = it.textTranslation.copy(
                        isTranslating = false,
                        isAwaitingLongTextConfirmation = true
                    )
                )
            }
        } else if ((!enabled || currentTextState.sourceText.length <= longTextConfirmationLimit) &&
            currentTextState.isAwaitingLongTextConfirmation
        ) {
            onSourceTextChanged(currentTextState.sourceText, currentTextState.lastInputOrigin)
        }
    }

    fun pruneExpiredHistory() {
        viewModelScope.launch {
            historyRepository.pruneExpiredTemporaryTranslations()
        }
    }

    fun ensureHistoryPronunciations() {
        ensureDatabasePronunciations(forceRetry = false)
    }

    fun retryAllFailedPronunciations() {
        ensureDatabasePronunciations(forceRetry = true)
    }

    fun ensureDatabasePronunciations(forceRetry: Boolean = false) {
        if (forceRetry) {
            batchSyncJob?.cancel()
            autoAttemptedPronunciationIds.clear()
        } else if (batchSyncJob?.isActive == true) {
            return
        }

        batchSyncJob = viewModelScope.launch {
            val missingFromDb = historyRepository.getTranslationsWithoutPronunciation()
            val retryableFromState = if (forceRetry) {
                _uiState.value.history.filter { item ->
                    val status = _uiState.value.pronunciationStates[item.databaseId]
                    status is PronunciationStatus.Error || status is PronunciationStatus.OfflineFallback
                }
            } else {
                emptyList()
            }
            val candidateItems = (missingFromDb + retryableFromState).distinctBy { it.databaseId }
            val pending = candidateItems.filter { item ->
                val dbId = item.databaseId
                dbId > 0 &&
                    item.translatedText.isNotBlank() &&
                    !inFlightPronunciationIds.contains(dbId) &&
                    (forceRetry || (!autoAttemptedPronunciationIds.contains(dbId) &&
                        _uiState.value.pronunciationStates[dbId] !is PronunciationStatus.Error &&
                        _uiState.value.pronunciationStates[dbId] !is PronunciationStatus.OfflineFallback))
            }
            if (pending.isEmpty()) return@launch

            val pendingIds = pending.map { it.databaseId }
            inFlightPronunciationIds.addAll(pendingIds)
            autoAttemptedPronunciationIds.addAll(pendingIds)
            _uiState.update { current ->
                val loadingEntries = pendingIds.associateWith { PronunciationStatus.Loading }
                current.copy(pronunciationStates = current.pronunciationStates + loadingEntries)
            }

            try {
                if (!isNetworkAvailable()) {
                    applyOfflineFallbackBatch(
                        items = pending,
                        notice = "Modo offline • Toque para refinar com IA"
                    )
                    return@launch
                }

                pending.chunked(6).forEach { chunk ->
                    val chunkIds = chunk.map { it.databaseId }
                    try {
                        val requests = chunk.map { item ->
                            val sourceLangInfo = AvailableLanguages.find(item.sourceLanguage)
                            val targetLangInfo = AvailableLanguages.find(item.targetLanguage)
                            PronunciationRequest(
                                id = item.databaseId,
                                originalText = item.originalText,
                                translatedText = item.translatedText,
                                sourceLanguageCode = sourceLangInfo.code,
                                sourceLanguageName = sourceLangInfo.displayName,
                                targetLanguageCode = targetLangInfo.code,
                                targetLanguageName = targetLangInfo.displayName
                            )
                        }
                        val generated = pronunciationSemaphore.withPermit {
                            pronunciationGenerator.generatePronunciationsBatch(requests)
                        }
                        if (generated.isNotEmpty()) {
                            historyRepository.updatePronunciations(generated)
                            generated.keys.forEach { updatedId ->
                                historyRepository.getByIdOnce(updatedId)?.let { updatedItem ->
                                    if (updatedItem.isSaved) {
                                        cloudSyncCoordinator.onSavedTranslationUpdated(updatedItem)
                                    }
                                }
                            }
                        }
                        val unresolvedItems = chunk.filter {
                            !generated.containsKey(it.databaseId) || generated[it.databaseId].isNullOrBlank()
                        }
                        _uiState.update { current ->
                            val updatedHistory = current.history.map { item ->
                                val pron = generated[item.databaseId]
                                if (!pron.isNullOrBlank()) item.copy(pronunciation = pron) else item
                            }
                            val clearedStates = current.pronunciationStates - generated.keys
                            current.copy(
                                history = updatedHistory,
                                pronunciationStates = clearedStates
                            )
                        }
                        if (unresolvedItems.isNotEmpty()) {
                            applyOfflineFallbackBatch(
                                items = unresolvedItems,
                                notice = "Gerada localmente • Toque para refinar com IA"
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: TimeoutCancellationException) {
                        Log.w(TAG, "Batch pronunciation generation timed out for $chunkIds; using offline fallback", e)
                        applyOfflineFallbackBatch(
                            items = chunk,
                            notice = "Gerada localmente • Toque para refinar com IA"
                        )
                    } catch (e: Exception) {
                        Log.w(TAG, "Batch pronunciation generation failed for $chunkIds; using offline fallback", e)
                        applyOfflineFallbackBatch(
                            items = chunk,
                            notice = "Gerada localmente • Toque para refinar com IA"
                        )
                    }
                }
            } finally {
                inFlightPronunciationIds.removeAll(pendingIds.toSet())
            }
        }
    }

    private suspend fun applyOfflineFallbackBatch(
        items: List<TranslationItem>,
        notice: String
    ) {
        val fallbackById = mutableMapOf<Long, String>()
        val statusById = mutableMapOf<Long, PronunciationStatus>()

        items.forEach { item ->
            val targetLangInfo = AvailableLanguages.find(item.targetLanguage)
            val generatedOffline = OfflinePhoneticPronunciationEngine.generate(
                translatedText = item.translatedText,
                targetLanguageCode = targetLangInfo.code
            )
            if (generatedOffline.isNotBlank()) {
                fallbackById[item.databaseId] = generatedOffline
                statusById[item.databaseId] = PronunciationStatus.OfflineFallback(notice)
            } else if (!item.pronunciation.isNullOrBlank()) {
                statusById[item.databaseId] = PronunciationStatus.OfflineFallback(notice)
            } else {
                statusById[item.databaseId] = PronunciationStatus.Error("Não foi possível gerar a pronúncia deste item.")
            }
        }

        if (fallbackById.isNotEmpty()) {
            historyRepository.updatePronunciations(fallbackById)
            fallbackById.keys.forEach { updatedId ->
                historyRepository.getByIdOnce(updatedId)?.let { updatedItem ->
                    if (updatedItem.isSaved) {
                        cloudSyncCoordinator.onSavedTranslationUpdated(updatedItem)
                    }
                }
            }
        }

        _uiState.update { current ->
            val updatedHistory = current.history.map { item ->
                val pron = fallbackById[item.databaseId]
                if (!pron.isNullOrBlank()) item.copy(pronunciation = pron) else item
            }
            current.copy(
                history = updatedHistory,
                pronunciationStates = current.pronunciationStates + statusById
            )
        }
    }

    fun retryPronunciation(item: TranslationItem) {
        if (item.databaseId <= 0 || item.translatedText.isBlank()) return
        requestPronunciationForItem(
            databaseId = item.databaseId,
            originalText = item.originalText,
            translatedText = item.translatedText,
            sourceLanguage = item.sourceLanguage,
            targetLanguage = item.targetLanguage,
            existingPronunciation = item.pronunciation,
            forceRetry = true
        )
    }

    private fun requestPronunciationForItem(
        databaseId: Long,
        originalText: String = "",
        translatedText: String,
        sourceLanguage: String = "auto",
        targetLanguage: String,
        existingPronunciation: String? = null,
        forceRetry: Boolean = false
    ) {
        if (databaseId <= 0 || translatedText.isBlank()) return
        if (!forceRetry && inFlightPronunciationIds.contains(databaseId)) return
        if (!forceRetry) {
            val currentStatus = _uiState.value.pronunciationStates[databaseId]
            if (currentStatus is PronunciationStatus.Error || currentStatus is PronunciationStatus.OfflineFallback) {
                return
            }
        }

        inFlightPronunciationIds.add(databaseId)
        if (forceRetry) {
            pronunciationJobs.remove(databaseId)?.cancel()
        }
        _uiState.update { current ->
            current.copy(
                pronunciationStates = current.pronunciationStates + (databaseId to PronunciationStatus.Loading)
            )
        }

        val sourceLangInfo = AvailableLanguages.find(sourceLanguage)
        val targetLangInfo = AvailableLanguages.find(targetLanguage)
        val job = viewModelScope.launch {
            try {
                if (!isNetworkAvailable()) {
                    applyOfflineFallbackSingle(
                        databaseId = databaseId,
                        translatedText = translatedText,
                        targetLanguageCode = targetLangInfo.code,
                        existingPronunciation = existingPronunciation,
                        notice = "Modo offline • Toque para refinar com IA"
                    )
                    return@launch
                }

                val pronunciation = pronunciationSemaphore.withPermit {
                    pronunciationGenerator.generatePronunciation(
                        translatedText = translatedText,
                        targetLanguageCode = targetLangInfo.code,
                        targetLanguageName = targetLangInfo.displayName,
                        originalText = originalText,
                        sourceLanguageCode = sourceLangInfo.code,
                        sourceLanguageName = sourceLangInfo.displayName
                    )
                }
                historyRepository.updatePronunciation(databaseId, pronunciation)
                historyRepository.getByIdOnce(databaseId)?.let { updatedItem ->
                    if (updatedItem.isSaved) {
                        cloudSyncCoordinator.onSavedTranslationUpdated(updatedItem)
                    }
                }
                _uiState.update { current ->
                    current.copy(
                        history = current.history.map {
                            if (it.databaseId == databaseId) it.copy(pronunciation = pronunciation) else it
                        },
                        pronunciationStates = current.pronunciationStates - databaseId
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: TimeoutCancellationException) {
                Log.w(TAG, "Pronunciation generation timed out for item $databaseId; using offline fallback", e)
                applyOfflineFallbackSingle(
                    databaseId = databaseId,
                    translatedText = translatedText,
                    targetLanguageCode = targetLangInfo.code,
                    existingPronunciation = existingPronunciation,
                    notice = "Gerada localmente • Toque para refinar com IA"
                )
            } catch (e: Exception) {
                Log.w(TAG, "Pronunciation generation failed for item $databaseId; using offline fallback", e)
                applyOfflineFallbackSingle(
                    databaseId = databaseId,
                    translatedText = translatedText,
                    targetLanguageCode = targetLangInfo.code,
                    existingPronunciation = existingPronunciation,
                    notice = "Gerada localmente • Toque para refinar com IA"
                )
            } finally {
                inFlightPronunciationIds.remove(databaseId)
                pronunciationJobs.remove(databaseId)
            }
        }
        pronunciationJobs[databaseId] = job
    }

    private suspend fun applyOfflineFallbackSingle(
        databaseId: Long,
        translatedText: String,
        targetLanguageCode: String,
        existingPronunciation: String?,
        notice: String
    ) {
        val offlinePronunciation = OfflinePhoneticPronunciationEngine.generate(
            translatedText = translatedText,
            targetLanguageCode = targetLanguageCode
        )
        if (offlinePronunciation.isNotBlank()) {
            historyRepository.updatePronunciation(databaseId, offlinePronunciation)
            historyRepository.getByIdOnce(databaseId)?.let { updatedItem ->
                if (updatedItem.isSaved) {
                    cloudSyncCoordinator.onSavedTranslationUpdated(updatedItem)
                }
            }
            _uiState.update { current ->
                current.copy(
                    history = current.history.map {
                        if (it.databaseId == databaseId) it.copy(pronunciation = offlinePronunciation) else it
                    },
                    pronunciationStates = current.pronunciationStates + (
                        databaseId to PronunciationStatus.OfflineFallback(notice)
                    )
                )
            }
        } else if (!existingPronunciation.isNullOrBlank()) {
            _uiState.update { current ->
                current.copy(
                    pronunciationStates = current.pronunciationStates + (
                        databaseId to PronunciationStatus.OfflineFallback(notice)
                    )
                )
            }
        } else {
            _uiState.update { current ->
                current.copy(
                    pronunciationStates = current.pronunciationStates + (
                        databaseId to PronunciationStatus.Error("Não foi possível gerar a pronúncia.")
                    )
                )
            }
        }
    }

    private fun checkDeviceNetworkConnectivity(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val capabilities = cm.getNetworkCapabilities(network) ?: return false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    fun saveCurrentVoiceTranslation() {
        val original = _uiState.value.originalText
        val translated = _uiState.value.translatedText
        if (translated.isBlank() || translated == "Aguardando tradução simultânea…") return

        val targetLangCode = _uiState.value.voiceTargetLanguage
        val sourceLangInfo = AvailableLanguages.find(_uiState.value.voiceSourceLanguage)
        val targetLangInfo = AvailableLanguages.find(targetLangCode)

        viewModelScope.launch {
            val newId = historyRepository.saveTranslation(
                originalText = original.ifBlank { "Voz detectada" },
                translatedText = translated,
                sourceLanguage = _uiState.value.voiceSourceLanguage,
                targetLanguage = targetLangCode,
                detectedLanguage = "${sourceLangInfo.flagEmoji} ${sourceLangInfo.displayName} → ${targetLangInfo.flagEmoji} ${targetLangInfo.displayName}",
                isSaved = true
            )
            _uiState.update { current ->
                val updated = current.history.map {
                    if (it.databaseId == newId || (it.translatedText == translated && it.originalText == original)) {
                        it.copy(isSaved = true, databaseId = if (newId > 0) newId else it.databaseId)
                    } else it
                }
                current.copy(history = updated)
            }
            if (newId > 0) {
                historyRepository.getByIdOnce(newId)?.let { savedItem ->
                    cloudSyncCoordinator.onTranslationSavedChanged(savedItem, true)
                }
                requestPronunciationForItem(
                    databaseId = newId,
                    originalText = original.ifBlank { "Voz detectada" },
                    translatedText = translated,
                    sourceLanguage = _uiState.value.voiceSourceLanguage,
                    targetLanguage = targetLangCode
                )
            }
        }
    }

    private suspend fun translateChatText(
        text: String,
        sourceLang: String,
        targetLang: String
    ): Result<String> {
        val override = textTranslatorOverride
        return if (override != null) {
            override(text, sourceLang, targetLang)
        } else {
            mlKitManager.translate(text, sourceLang, targetLang)
        }
    }

    private fun buildChatSignature(sourceLang: String, targetLang: String, text: String): String {
        return "$sourceLang|$targetLang|${text.trim()}"
    }

    private fun shouldUseAiNaturalizer(): Boolean {
        return textTranslatorOverride == null ||
            translationNaturalizerOverride != null ||
            naturalizationRequestOverride != null ||
            naturalizationDetailedOverride != null ||
            translationNaturalizer !is FirebaseTranslationNaturalizer
    }

    internal fun buildRecentNaturalizationContext(
        sourceLang: String,
        targetLang: String,
        currentOriginal: String
    ): List<NaturalizationContextTurn> {
        val cleanCurrent = currentOriginal.trim()
        val sourceBase = sourceLang.substringBefore('-').lowercase()
        val targetBase = targetLang.substringBefore('-').lowercase()
        val matchingDirection = _uiState.value.history.filter { item ->
            item.originalText.isNotBlank() &&
                item.translatedText.isNotBlank() &&
                item.originalText.trim() != cleanCurrent &&
                (item.sourceLanguage == "auto" || item.sourceLanguage.substringBefore('-').equals(sourceBase, ignoreCase = true)) &&
                item.targetLanguage.substringBefore('-').equals(targetBase, ignoreCase = true)
        }
        val candidates = if (matchingDirection.isNotEmpty()) {
            matchingDirection
        } else {
            _uiState.value.history.filter { item ->
                item.originalText.isNotBlank() &&
                    item.translatedText.isNotBlank() &&
                    item.originalText.trim() != cleanCurrent
            }
        }
        return candidates
            .take(FirebaseTranslationNaturalizer.MAX_CONTEXT_TURNS)
            .reversed()
            .map { NaturalizationContextTurn(originalText = it.originalText, translatedText = it.translatedText) }
    }

    private suspend fun naturalizeChatTextDetailed(
        originalText: String,
        literalTranslation: String,
        sourceLang: String,
        targetLang: String,
        requestPunctuatedOriginal: Boolean = false
    ): Result<NaturalizationOutcome> {
        val detailedOverride = naturalizationDetailedOverride
        val simpleOverride = translationNaturalizerOverride
        if (simpleOverride != null && naturalizationRequestOverride == null && detailedOverride == null) {
            return simpleOverride(originalText, literalTranslation, sourceLang, targetLang)
                .map { NaturalizationOutcome(naturalizedText = it) }
        }
        val sourceInfo = AvailableLanguages.find(sourceLang)
        val targetInfo = AvailableLanguages.find(targetLang)
        val request = NaturalizationRequest(
            originalText = originalText,
            literalTranslation = literalTranslation,
            sourceLanguageCode = sourceInfo.code,
            sourceLanguageName = sourceInfo.displayName,
            sourceLanguageNativeName = sourceInfo.nativeName,
            sourceCountryName = sourceInfo.countryName,
            targetLanguageCode = targetInfo.code,
            targetLanguageName = targetInfo.displayName,
            targetLanguageNativeName = targetInfo.nativeName,
            targetCountryName = targetInfo.countryName,
            conversationHistory = buildRecentNaturalizationContext(sourceLang, targetLang, originalText),
            requestPunctuatedOriginal = requestPunctuatedOriginal
        )
        if (detailedOverride != null) {
            return detailedOverride(request)
        }
        val requestOverride = naturalizationRequestOverride
        if (requestOverride != null) {
            return requestOverride(request).map { NaturalizationOutcome(naturalizedText = it) }
        }
        return translationNaturalizer.naturalizeTranslationDetailed(request)
    }

    private suspend fun naturalizeChatText(
        originalText: String,
        literalTranslation: String,
        sourceLang: String,
        targetLang: String
    ): Result<String> {
        return naturalizeChatTextDetailed(
            originalText = originalText,
            literalTranslation = literalTranslation,
            sourceLang = sourceLang,
            targetLang = targetLang
        ).map { it.naturalizedText }
    }

    private fun scheduleDraftNaturalization(
        requestedText: String,
        literalTranslation: String,
        requestedSource: String,
        requestedTarget: String,
        pauseDelayMs: Long = CHAT_NATURALIZE_EXTRA_PAUSE_MS
    ) {
        val sig = buildChatSignature(requestedSource, requestedTarget, requestedText)
        naturalizationJob?.cancel()
        naturalizationJob = viewModelScope.launch {
            delay(pauseDelayMs)
            val beforeStart = _uiState.value
            val online = isNetworkAvailable()
            if (beforeStart.isNetworkOnline != online) {
                _uiState.update { it.copy(isNetworkOnline = online) }
            }
            if (!beforeStart.isNaturalizeTranslationEnabled ||
                !online ||
                !shouldUseAiNaturalizer()
            ) {
                return@launch
            }
            val currentText = beforeStart.textTranslation
            val sourceMatches = currentText.sourceLanguage == requestedSource ||
                BilateralLanguageResolver.isAutoDetect(currentText.sourceLanguage)
            if (currentText.sourceText != requestedText ||
                !sourceMatches ||
                currentText.targetLanguage != requestedTarget ||
                currentText.isAwaitingLongTextConfirmation
            ) {
                return@launch
            }

            _uiState.update {
                it.copy(
                    textTranslation = it.textTranslation.copy(isNaturalizing = true)
                )
            }

            val shouldRequestPunctuation = currentText.lastInputOrigin == ChatInputOrigin.VOICE_DICTATION &&
                FirebaseTranslationNaturalizer.needsPunctuationRefinement(requestedText)

            val result = naturalizeChatTextDetailed(
                originalText = requestedText,
                literalTranslation = literalTranslation,
                sourceLang = requestedSource,
                targetLang = requestedTarget,
                requestPunctuatedOriginal = shouldRequestPunctuation
            )

            val afterState = _uiState.value
            val afterText = afterState.textTranslation
            val afterSourceMatches = afterText.sourceLanguage == requestedSource ||
                BilateralLanguageResolver.isAutoDetect(afterText.sourceLanguage)
            if (afterText.sourceText != requestedText ||
                !afterSourceMatches ||
                afterText.targetLanguage != requestedTarget
            ) {
                return@launch
            }

            result.onSuccess { outcome ->
                val finalOutput = outcome.naturalizedText.trim().ifBlank { literalTranslation }
                val safePunctuated = if (
                    shouldRequestPunctuation &&
                    afterText.lastInputOrigin == ChatInputOrigin.VOICE_DICTATION
                ) {
                    FirebaseTranslationNaturalizer.acceptPunctuatedOriginal(
                        requestedText,
                        outcome.punctuatedOriginal
                    )
                } else {
                    null
                }
                val resolvedSourceText = safePunctuated ?: requestedText
                val resolvedSig = buildChatSignature(requestedSource, requestedTarget, resolvedSourceText)
                lastNaturalizedSignature = resolvedSig
                if (safePunctuated != null) {
                    lastLiteralSignature = resolvedSig
                    lastLiteralTranslation = literalTranslation
                    if (manualTextLanguageLockedForText?.trim() == requestedText.trim()) {
                        manualTextLanguageLockedForText = resolvedSourceText
                    }
                }
                _uiState.update {
                    it.copy(
                        textTranslation = it.textTranslation.copy(
                            sourceText = if (safePunctuated != null) resolvedSourceText else it.textTranslation.sourceText,
                            lastOriginalText = if (safePunctuated != null) resolvedSourceText else it.textTranslation.lastOriginalText,
                            translatedText = finalOutput,
                            isNaturalizing = false
                        )
                    )
                }
                if (_uiState.value.autoSpeakVoiceTranslation && finalOutput.isNotBlank()) {
                    speakTranslatedText(finalOutput, requestedTarget)
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.w(TAG, "Chat draft AI naturalization failed; keeping ML Kit output", err)
                _uiState.update {
                    it.copy(
                        textTranslation = it.textTranslation.copy(isNaturalizing = false)
                    )
                }
                if (_uiState.value.autoSpeakVoiceTranslation && literalTranslation.isNotBlank()) {
                    speakTranslatedText(literalTranslation, requestedTarget)
                }
            }
        }
    }

    fun dismissManualNaturalizeConfirmation() {
        if (_uiState.value.textTranslation.isManualNaturalizeConfirmed) {
            _uiState.update {
                it.copy(
                    textTranslation = it.textTranslation.copy(isManualNaturalizeConfirmed = false)
                )
            }
        }
    }

    fun naturalizeCurrentChatTranslationManually() {
        val current = _uiState.value.textTranslation
        val hasDraft = current.sourceText.isNotBlank()
        val original = if (hasDraft) current.sourceText.trim() else current.lastOriginalText.trim()
        if (original.isBlank()) {
            _uiState.update {
                it.copy(
                    fallbackNotice = getApplication<Application>().getString(
                        com.example.R.string.chat_manual_naturalize_empty_hint
                    )
                )
            }
            return
        }

        val online = isNetworkAvailable()
        if (_uiState.value.isNetworkOnline != online) {
            _uiState.update { it.copy(isNetworkOnline = online) }
        }
        if (!online) {
            _uiState.update {
                it.copy(
                    fallbackNotice = getApplication<Application>().getString(
                        com.example.R.string.chat_manual_naturalize_offline_hint
                    )
                )
            }
            return
        }

        if (current.isNaturalizing || !shouldUseAiNaturalizer()) return

        val sourceLang = resolveConcreteTextSourceLanguage(current)
        val targetLang = current.targetLanguage
        val sig = buildChatSignature(sourceLang, targetLang, original)

        naturalizationJob?.cancel()
        if (hasDraft && current.isTranslating) {
            textTranslationJob?.cancel()
        }

        _uiState.update {
            it.copy(
                textTranslation = it.textTranslation.copy(
                    isNaturalizing = true,
                    isManualNaturalizeConfirmed = false,
                    isAwaitingLongTextConfirmation = false,
                    errorMessage = null
                )
            )
        }

        naturalizationJob = viewModelScope.launch {
            val cachedLiteral = if (lastLiteralSignature == sig && !lastLiteralTranslation.isNullOrBlank()) {
                lastLiteralTranslation
            } else if (!current.isTranslating &&
                current.translatedText.isNotBlank() &&
                ((hasDraft && current.lastOriginalText.trim() == original) || !hasDraft)
            ) {
                current.translatedText
            } else {
                null
            }

            val literalText = if (cachedLiteral != null) {
                cachedLiteral
            } else {
                val startMs = SystemClock.elapsedRealtime()
                val literalResult = translateChatText(
                    text = original,
                    sourceLang = sourceLang,
                    targetLang = targetLang
                )
                val elapsedMs = SystemClock.elapsedRealtime() - startMs
                val resolvedLiteral = literalResult.getOrElse { err ->
                    if (err is CancellationException) throw err
                    Log.e(TAG, "Manual naturalize literal translation error", err)
                    _uiState.update {
                        it.copy(
                            textTranslation = it.textTranslation.copy(
                                isTranslating = false,
                                isNaturalizing = false,
                                isManualNaturalizeConfirmed = false,
                                errorMessage = "Não foi possível traduzir o texto: ${err.localizedMessage ?: "Erro offline"}"
                            )
                        )
                    }
                    return@launch
                }
                lastLiteralSignature = sig
                lastLiteralTranslation = resolvedLiteral
                _uiState.update {
                    it.copy(
                        currentLatencyMs = elapsedMs,
                        textTranslation = it.textTranslation.copy(
                            translatedText = resolvedLiteral,
                            lastOriginalText = original,
                            isTranslating = false,
                            isModelReady = true
                        )
                    )
                }
                resolvedLiteral
            }

            val aiResult = naturalizeChatText(
                originalText = original,
                literalTranslation = literalText,
                sourceLang = sourceLang,
                targetLang = targetLang
            )

            val latest = _uiState.value.textTranslation
            val stillSameDraft = hasDraft && latest.sourceText.trim() == original
            val stillSameSubmitted = !hasDraft && latest.sourceText.isBlank() && latest.lastOriginalText.trim() == original
            val latestSourceMatches = latest.sourceLanguage == sourceLang ||
                BilateralLanguageResolver.isAutoDetect(latest.sourceLanguage)
            if (!latestSourceMatches ||
                latest.targetLanguage != targetLang ||
                (!stillSameDraft && !stillSameSubmitted)
            ) {
                return@launch
            }

            aiResult.onSuccess { naturalized ->
                val finalOutput = naturalized.trim().ifBlank { literalText }
                lastNaturalizedSignature = sig
                _uiState.update {
                    it.copy(
                        textTranslation = it.textTranslation.copy(
                            translatedText = finalOutput,
                            lastOriginalText = original,
                            isTranslating = false,
                            isNaturalizing = false,
                            manualNaturalizeEventId = it.textTranslation.manualNaturalizeEventId + 1L,
                            isManualNaturalizeConfirmed = true,
                            errorMessage = null
                        )
                    )
                }
                if (_uiState.value.autoSpeakVoiceTranslation && finalOutput.isNotBlank()) {
                    speakTranslatedText(finalOutput, targetLang)
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.w(TAG, "Manual AI naturalization failed; preserving literal translation", err)
                _uiState.update {
                    it.copy(
                        fallbackNotice = getApplication<Application>().getString(
                            com.example.R.string.chat_manual_naturalize_error_hint
                        ),
                        textTranslation = it.textTranslation.copy(
                            isTranslating = false,
                            isNaturalizing = false,
                            isManualNaturalizeConfirmed = false
                        )
                    )
                }
            }
        }
    }

    private fun shouldUseMultimodalImageAi(): Boolean {
        return imageOcrOverride == null ||
            multimodalImageTranslatorOverride != null ||
            multimodalImageTranslator !is FirebaseMultimodalImageTranslator
    }

    private suspend fun recognizeImageText(bitmap: Bitmap): Result<String> {
        val override = imageOcrOverride
        return if (override != null) {
            override(bitmap)
        } else {
            withContext(Dispatchers.Default) {
                mlKitTextRecognizerManager.recognizeText(bitmap)
            }
        }
    }

    private suspend fun runMultimodalImageTranslation(request: ImageTranslationRequest): Result<ImageTranslationResult> {
        val override = multimodalImageTranslatorOverride
        return if (override != null) {
            override(request)
        } else {
            multimodalImageTranslator.translateImage(request)
        }
    }

    fun translateImageFromUri(uri: Uri) {
        processImageForChatTranslation {
            val decoder = imageUriDecoderOverride
            if (decoder != null) {
                decoder(uri)
            } else {
                withContext(Dispatchers.IO) {
                    ImagePreparationHelper.decodeAndNormalizeUri(getApplication(), uri)
                }
            }
        }
    }

    fun translateCapturedBitmap(bitmap: Bitmap) {
        processImageForChatTranslation {
            withContext(Dispatchers.Default) {
                ImagePreparationHelper.normalizeCapturedBitmap(
                    bitmap = bitmap,
                    rotationDegrees = 0,
                    maxDimensionPx = ImagePreparationHelper.resolveVisionMaxDimensionPx(
                        width = bitmap.width,
                        height = bitmap.height
                    )
                )
            }
        }
    }

    private fun processImageForChatTranslation(bitmapProvider: suspend () -> Bitmap?) {
        val app = getApplication<Application>()
        textTranslationJob?.cancel()
        naturalizationJob?.cancel()
        imageTranslationJob?.cancel()
        if (_uiState.value.textTranslation.isDictating) {
            speechRecognizerManager.stopListening()
        }
        lastLiteralSignature = null
        lastLiteralTranslation = null
        lastNaturalizedSignature = null

        val priorTextState = _uiState.value.textTranslation
        val configuredSourceLanguage = priorTextState.sourceLanguage
        var sourceLang = resolveConcreteTextSourceLanguage(priorTextState)
        var targetLang = priorTextState.targetLanguage

        _uiState.update {
            it.copy(
                mode = TranslationMode.TEXT,
                textTranslation = it.textTranslation.copy(
                    sourceText = "",
                    lastOriginalText = "",
                    translatedText = "",
                    isDictating = false,
                    isTranslating = true,
                    isNaturalizing = false,
                    isProcessingImage = true,
                    imageProcessingStatus = app.getString(com.example.R.string.chat_image_reading),
                    isManualNaturalizeConfirmed = false,
                    isAwaitingLongTextConfirmation = false,
                    lastInputOrigin = ChatInputOrigin.IMAGE_OCR,
                    errorMessage = null
                )
            )
        }

        imageTranslationJob = viewModelScope.launch {
            val startMs = SystemClock.elapsedRealtime()
            val bitmap = bitmapProvider()
            if (bitmap == null) {
                _uiState.update {
                    it.copy(
                        textTranslation = it.textTranslation.copy(
                            sourceText = priorTextState.sourceText,
                            lastOriginalText = priorTextState.lastOriginalText,
                            translatedText = priorTextState.translatedText,
                            lastInputOrigin = if (priorTextState.translatedText.isBlank() && priorTextState.sourceText.isBlank()) {
                                ChatInputOrigin.IMAGE_OCR
                            } else {
                                priorTextState.lastInputOrigin
                            },
                            isTranslating = false,
                            isNaturalizing = false,
                            isProcessingImage = false,
                            imageProcessingStatus = null,
                            errorMessage = app.getString(com.example.R.string.chat_image_load_error)
                        )
                    )
                }
                return@launch
            }

            // Stage 1: Instant on-device Latin OCR + ML Kit local translation
            val ocrResult = recognizeImageText(bitmap)
            ocrResult.exceptionOrNull()?.let { err ->
                if (err is CancellationException) throw err
            }
            val ocrText = ocrResult.getOrNull()?.trim().orEmpty()
            var ocrLiteral = ""
            var ocrMlKitFailure: Throwable? = null

            if (ocrText.isNotBlank()) {
                if (BilateralLanguageResolver.isAutoDetect(configuredSourceLanguage)) {
                    val detectedTag = detectLanguageTag(
                        text = ocrText,
                        preferredLanguages = activeTextPreferredDetectionSet()
                    )
                    val (resolvedSource, resolvedTarget) = resolveTextDirectionForActiveMode(detectedTag)
                    sourceLang = resolvedSource
                    targetLang = resolvedTarget
                }

                _uiState.update {
                    it.copy(
                        textTranslation = it.textTranslation.copy(
                            sourceText = ocrText,
                            lastOriginalText = ocrText,
                            lastInputOrigin = ChatInputOrigin.IMAGE_OCR
                        )
                    )
                }
                val literalInput = MlKitTextRecognizerManager.prepareTextForOfflineTranslation(ocrText)
                val literalResult = translateChatText(
                    text = literalInput,
                    sourceLang = sourceLang,
                    targetLang = targetLang
                )
                literalResult.onSuccess { literal ->
                    ocrLiteral = literal.trim()
                    val sig = buildChatSignature(sourceLang, targetLang, ocrText)
                    lastLiteralSignature = sig
                    lastLiteralTranslation = ocrLiteral
                    val mlKitMs = SystemClock.elapsedRealtime() - startMs
                    _uiState.update {
                        it.copy(
                            currentLatencyMs = mlKitMs,
                            textTranslation = it.textTranslation.copy(
                                sourceText = ocrText,
                                lastOriginalText = ocrText,
                                translatedText = ocrLiteral,
                                isTranslating = false,
                                isModelReady = true
                            )
                        )
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    ocrMlKitFailure = err
                    Log.w(TAG, "Stage 1 ML Kit OCR translation fallback deferred", err)
                }
            }

            // Stage 2: Online multimodal AI extraction + native naturalization
            val onlineNow = isNetworkAvailable()
            if (_uiState.value.isNetworkOnline != onlineNow) {
                _uiState.update { it.copy(isNetworkOnline = onlineNow) }
            }
            val shouldRunMultimodal = onlineNow && shouldUseMultimodalImageAi()

            if (!shouldRunMultimodal) {
                val elapsedMs = SystemClock.elapsedRealtime() - startMs
                _uiState.update { current ->
                    val errMsg = when {
                        ocrText.isBlank() -> app.getString(
                            if (onlineNow) com.example.R.string.chat_image_no_text
                            else com.example.R.string.chat_image_offline_non_latin
                        )
                        ocrMlKitFailure != null -> "Não foi possível traduzir o texto: ${ocrMlKitFailure?.localizedMessage ?: "Erro offline"}"
                        else -> null
                    }
                    current.copy(
                        currentLatencyMs = elapsedMs,
                        textTranslation = current.textTranslation.copy(
                            isTranslating = false,
                            isNaturalizing = false,
                            isProcessingImage = false,
                            imageProcessingStatus = null,
                            errorMessage = errMsg
                        )
                    )
                }
                if (_uiState.value.autoSpeakVoiceTranslation && ocrLiteral.isNotBlank()) {
                    speakTranslatedText(ocrLiteral, targetLang)
                }
                return@launch
            }

            val naturalizeEnabled = _uiState.value.isNaturalizeTranslationEnabled
            _uiState.update {
                it.copy(
                    textTranslation = it.textTranslation.copy(
                        isTranslating = ocrText.isBlank(),
                        isNaturalizing = naturalizeEnabled,
                        isProcessingImage = true,
                        imageProcessingStatus = app.getString(com.example.R.string.chat_image_refining_ai)
                    )
                )
            }

            val sourceInfo = AvailableLanguages.find(sourceLang)
            val targetInfo = AvailableLanguages.find(targetLang)
            val aiRequest = ImageTranslationRequest(
                bitmap = bitmap,
                ocrDraftText = ocrText,
                ocrDraftLiteralTranslation = ocrLiteral,
                sourceLanguageCode = sourceInfo.code,
                sourceLanguageName = sourceInfo.displayName,
                sourceLanguageNativeName = sourceInfo.nativeName,
                sourceCountryName = sourceInfo.countryName,
                targetLanguageCode = targetInfo.code,
                targetLanguageName = targetInfo.displayName,
                targetLanguageNativeName = targetInfo.nativeName,
                targetCountryName = targetInfo.countryName,
                naturalizeOutput = naturalizeEnabled,
                conversationHistory = buildRecentNaturalizationContext(sourceLang, targetLang, ocrText)
            )

            val aiResult = runMultimodalImageTranslation(aiRequest)
            val totalElapsedMs = SystemClock.elapsedRealtime() - startMs

            aiResult.onSuccess { multimodal ->
                val finalExtracted = multimodal.extractedText.trim().ifBlank { ocrText }
                val finalTranslated = multimodal.translatedText.trim().ifBlank { ocrLiteral }

                if (finalExtracted.isBlank() && finalTranslated.isBlank()) {
                    _uiState.update {
                        it.copy(
                            currentLatencyMs = totalElapsedMs,
                            textTranslation = it.textTranslation.copy(
                                isTranslating = false,
                                isNaturalizing = false,
                                isProcessingImage = false,
                                imageProcessingStatus = null,
                                errorMessage = app.getString(com.example.R.string.chat_image_no_text)
                            )
                        )
                    }
                    return@launch
                }

                val sig = buildChatSignature(sourceLang, targetLang, finalExtracted)
                if (naturalizeEnabled && finalTranslated.isNotBlank()) {
                    lastNaturalizedSignature = sig
                    if (finalExtracted != ocrText || ocrLiteral.isBlank()) {
                        lastLiteralSignature = null
                        lastLiteralTranslation = null
                    }
                } else {
                    lastNaturalizedSignature = null
                    if (finalTranslated.isNotBlank()) {
                        lastLiteralSignature = sig
                        lastLiteralTranslation = finalTranslated
                    }
                }

                _uiState.update {
                    it.copy(
                        currentLatencyMs = totalElapsedMs,
                        textTranslation = it.textTranslation.copy(
                            sourceText = finalExtracted,
                            lastOriginalText = finalExtracted,
                            translatedText = finalTranslated,
                            isTranslating = false,
                            isNaturalizing = false,
                            isProcessingImage = false,
                            imageProcessingStatus = null,
                            isModelReady = true,
                            lastInputOrigin = ChatInputOrigin.IMAGE_OCR,
                            errorMessage = null
                        )
                    )
                }
                if (_uiState.value.autoSpeakVoiceTranslation && finalTranslated.isNotBlank()) {
                    speakTranslatedText(finalTranslated, targetLang)
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.w(TAG, "Stage 2 multimodal image translation failed", err)
                _uiState.update { current ->
                    val hasLocalFallback = ocrText.isNotBlank() && ocrLiteral.isNotBlank()
                    current.copy(
                        currentLatencyMs = totalElapsedMs,
                        fallbackNotice = if (hasLocalFallback) {
                            app.getString(com.example.R.string.chat_image_ai_fallback_notice)
                        } else {
                            current.fallbackNotice
                        },
                        textTranslation = current.textTranslation.copy(
                            isTranslating = false,
                            isNaturalizing = false,
                            isProcessingImage = false,
                            imageProcessingStatus = null,
                            errorMessage = if (hasLocalFallback) {
                                null
                            } else {
                                err.localizedMessage ?: app.getString(com.example.R.string.chat_image_no_text)
                            }
                        )
                    )
                }
                if (_uiState.value.autoSpeakVoiceTranslation && ocrLiteral.isNotBlank()) {
                    speakTranslatedText(ocrLiteral, targetLang)
                }
            }
        }
    }

    // ML Kit On-Device Text Translation Methods
    fun onSourceTextChanged(
        newText: String,
        origin: ChatInputOrigin = ChatInputOrigin.TYPED
    ) {
        val online = isNetworkAvailable()
        if (_uiState.value.isNetworkOnline != online) {
            _uiState.update { it.copy(isNetworkOnline = online) }
        }

        if (newText.isBlank()) {
            manualTextLanguageLockedForText = null
            textTranslationJob?.cancel()
            naturalizationJob?.cancel()
            imageTranslationJob?.cancel()
            chatReviewJob?.cancel()
            lastLiteralSignature = null
            lastLiteralTranslation = null
            lastNaturalizedSignature = null
            _uiState.update {
                it.copy(
                    textTranslation = it.textTranslation.copy(
                        sourceText = newText,
                        translatedText = "",
                        lastOriginalText = "",
                        detectedSourceLanguage = if (BilateralLanguageResolver.isAutoDetect(it.textTranslation.sourceLanguage)) {
                            null
                        } else {
                            it.textTranslation.detectedSourceLanguage
                        },
                        isTranslating = false,
                        isNaturalizing = false,
                        isProcessingImage = false,
                        imageProcessingStatus = null,
                        isManualNaturalizeConfirmed = false,
                        reviewState = SmartInputReviewUiState(),
                        dictationStatus = if (it.textTranslation.isDictating) {
                            DictationStatus.LISTENING
                        } else {
                            DictationStatus.IDLE
                        },
                        isAwaitingLongTextConfirmation = false,
                        lastInputOrigin = origin,
                        errorMessage = null
                    )
                )
            }
            return
        }

        if (manualTextLanguageLockedForText != null &&
            manualTextLanguageLockedForText?.trim() != newText.trim()
        ) {
            manualTextLanguageLockedForText = null
        }

        val shouldPauseForLongText = origin != ChatInputOrigin.VOICE_DICTATION &&
            _uiState.value.isConfirmLongTextEnabled &&
            newText.length > longTextConfirmationLimit

        if (shouldPauseForLongText) {
            textTranslationJob?.cancel()
            naturalizationJob?.cancel()
            imageTranslationJob?.cancel()
            _uiState.update {
                it.copy(
                    textTranslation = it.textTranslation.copy(
                        sourceText = newText,
                        isTranslating = false,
                        isNaturalizing = false,
                        isProcessingImage = false,
                        imageProcessingStatus = null,
                        isManualNaturalizeConfirmed = false,
                        isAwaitingLongTextConfirmation = true,
                        lastInputOrigin = origin,
                        errorMessage = null
                    )
                )
            }
            return
        }

        val capturedDictationHint = if (origin == ChatInputOrigin.VOICE_DICTATION) {
            speechRecognizerManager.getLastDetectedLanguageTag() ?: latestVoiceRecognizerLanguageTag
        } else {
            null
        }

        textTranslationJob?.cancel()
        naturalizationJob?.cancel()
        imageTranslationJob?.cancel()
        chatReviewJob?.cancel()
        _uiState.update {
            it.copy(
                textTranslation = it.textTranslation.copy(
                    sourceText = newText,
                    isNaturalizing = false,
                    isProcessingImage = false,
                    imageProcessingStatus = null,
                    isManualNaturalizeConfirmed = false,
                    reviewState = if (origin != ChatInputOrigin.VOICE_DICTATION) SmartInputReviewUiState() else it.textTranslation.reviewState,
                    isAwaitingLongTextConfirmation = false,
                    lastInputOrigin = origin,
                    errorMessage = null
                )
            )
        }

        textTranslationJob = viewModelScope.launch {
            delay(CHAT_DEBOUNCE_MS) // Debounce typing
            _uiState.update {
                it.copy(
                    textTranslation = it.textTranslation.copy(
                        isTranslating = true,
                        isNaturalizing = false,
                        errorMessage = null
                    )
                )
            }
            val startMs = SystemClock.elapsedRealtime()
            val current = _uiState.value.textTranslation
            val requestedText = current.sourceText
            if (requestedText.isBlank()) {
                _uiState.update {
                    it.copy(textTranslation = it.textTranslation.copy(isTranslating = false))
                }
                return@launch
            }
            val shouldAutoDetect = BilateralLanguageResolver.isAutoDetect(current.sourceLanguage) ||
                manualTextLanguageLockedForText == null ||
                manualTextLanguageLockedForText?.trim() != requestedText.trim()
            val (requestedSource, requestedTarget) = if (shouldAutoDetect) {
                val detectedTag = detectLanguageTag(
                    text = requestedText,
                    recognizerHint = capturedDictationHint,
                    preferredLanguages = activeTextPreferredDetectionSet()
                )
                resolveTextDirectionForActiveMode(detectedTag)
            } else {
                resolveConcreteTextSourceLanguage(current) to current.targetLanguage
            }
            val result = translateChatText(
                text = requestedText,
                sourceLang = requestedSource,
                targetLang = requestedTarget
            )
            val elapsedMs = SystemClock.elapsedRealtime() - startMs
            val latest = _uiState.value.textTranslation
            val latestSourceMatches = latest.sourceLanguage == requestedSource ||
                BilateralLanguageResolver.isAutoDetect(latest.sourceLanguage)
            if (latest.sourceText != requestedText ||
                !latestSourceMatches ||
                latest.targetLanguage != requestedTarget
            ) {
                return@launch
            }
            result.onSuccess { translation ->
                val sig = buildChatSignature(requestedSource, requestedTarget, requestedText)
                lastLiteralSignature = sig
                lastLiteralTranslation = translation
                if (lastNaturalizedSignature != sig) {
                    lastNaturalizedSignature = null
                }
                _uiState.update {
                    it.copy(
                        currentLatencyMs = elapsedMs,
                        textTranslation = it.textTranslation.copy(
                            translatedText = translation,
                            lastOriginalText = requestedText,
                            isTranslating = false,
                            isModelReady = true,
                            errorMessage = null
                        )
                    )
                }

                val currentlyOnline = isNetworkAvailable()
                if (_uiState.value.isNetworkOnline != currentlyOnline) {
                    _uiState.update { it.copy(isNetworkOnline = currentlyOnline) }
                }
                val willAutoNaturalize = _uiState.value.isNaturalizeTranslationEnabled &&
                    currentlyOnline &&
                    translation.isNotBlank() &&
                    shouldUseAiNaturalizer()

                if (willAutoNaturalize) {
                    scheduleDraftNaturalization(
                        requestedText = requestedText,
                        literalTranslation = translation,
                        requestedSource = requestedSource,
                        requestedTarget = requestedTarget,
                        pauseDelayMs = CHAT_NATURALIZE_EXTRA_PAUSE_MS
                    )
                } else if (_uiState.value.autoSpeakVoiceTranslation && translation.isNotBlank()) {
                    speakTranslatedText(translation, requestedTarget)
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.e(TAG, "ML Kit text translation error", err)
                _uiState.update {
                    it.copy(
                        textTranslation = it.textTranslation.copy(
                            isTranslating = false,
                            isNaturalizing = false,
                            errorMessage = "Não foi possível traduzir o texto: ${err.localizedMessage ?: "Erro offline"}"
                        )
                    )
                }
            }
        }
    }

    fun submitChatTextTranslation() {
        val current = _uiState.value.textTranslation
        val textToSend = current.sourceText.trim()
        if (textToSend.isBlank()) return

        val shouldAutoDetectOnSubmit = BilateralLanguageResolver.isAutoDetect(current.sourceLanguage) ||
            manualTextLanguageLockedForText == null ||
            manualTextLanguageLockedForText?.trim() != textToSend
        manualTextLanguageLockedForText = null
        val wasVoiceDictation = current.lastInputOrigin == ChatInputOrigin.VOICE_DICTATION
        val capturedDictationHint = if (wasVoiceDictation) {
            speechRecognizerManager.getLastDetectedLanguageTag() ?: latestVoiceRecognizerLanguageTag
        } else {
            null
        }

        textTranslationJob?.cancel()
        naturalizationJob?.cancel()
        chatReviewJob?.cancel()
        chatDictationBaseDraft = ""
        if (current.isDictating) {
            speechRecognizerManager.stopListening()
        }

        val sourceLang = resolveConcreteTextSourceLanguage(current)
        val targetLang = current.targetLanguage
        val sig = buildChatSignature(sourceLang, targetLang, textToSend)
        val online = isNetworkAvailable()
        if (_uiState.value.isNetworkOnline != online) {
            _uiState.update { it.copy(isNetworkOnline = online) }
        }
        val shouldNaturalizeOnSend = _uiState.value.isNaturalizeTranslationEnabled &&
            online &&
            shouldUseAiNaturalizer()

        val hasFreshTranslation = !current.isTranslating &&
            !current.isAwaitingLongTextConfirmation &&
            current.translatedText.isNotBlank() &&
            current.lastOriginalText.trim() == textToSend

        val alreadyNaturalized = hasFreshTranslation && lastNaturalizedSignature == sig

        _uiState.update {
            it.copy(
                textTranslation = it.textTranslation.copy(
                    sourceText = "",
                    lastOriginalText = textToSend,
                    isDictating = false,
                    dictationStatus = DictationStatus.IDLE,
                    reviewState = SmartInputReviewUiState(),
                    isTranslating = !hasFreshTranslation,
                    isNaturalizing = hasFreshTranslation && shouldNaturalizeOnSend && !alreadyNaturalized,
                    isManualNaturalizeConfirmed = false,
                    isAwaitingLongTextConfirmation = false,
                    lastInputOrigin = ChatInputOrigin.TYPED,
                    errorMessage = null
                )
            )
        }

        if (hasFreshTranslation && (!shouldNaturalizeOnSend || alreadyNaturalized)) {
            val readyText = if (!shouldNaturalizeOnSend && lastLiteralSignature == sig && !lastLiteralTranslation.isNullOrBlank()) {
                lastLiteralTranslation!!
            } else {
                current.translatedText
            }
            if (readyText != current.translatedText) {
                _uiState.update {
                    it.copy(textTranslation = it.textTranslation.copy(translatedText = readyText))
                }
            }
            recordSubmittedChatTranslationToHistory(
                originalText = textToSend,
                translatedText = readyText,
                sourceLanguage = sourceLang,
                targetLanguage = targetLang
            )
            if (_uiState.value.autoSpeakVoiceTranslation && readyText.isNotBlank()) {
                speakTranslatedText(readyText, targetLang)
            }
            return
        }

        textTranslationJob = viewModelScope.launch {
            val startMs = SystemClock.elapsedRealtime()
            var resolvedSource = sourceLang
            var resolvedTarget = targetLang
            var resolvedSig = sig
            val literalResult: Result<String> = if (hasFreshTranslation) {
                val cachedLiteral = if (lastLiteralSignature == sig && !lastLiteralTranslation.isNullOrBlank()) {
                    lastLiteralTranslation!!
                } else {
                    current.translatedText
                }
                Result.success(cachedLiteral)
            } else {
                if (shouldAutoDetectOnSubmit) {
                    val detectedTag = detectLanguageTag(
                        text = textToSend,
                        recognizerHint = capturedDictationHint,
                        preferredLanguages = activeTextPreferredDetectionSet()
                    )
                    val pair = resolveTextDirectionForActiveMode(detectedTag)
                    resolvedSource = pair.first
                    resolvedTarget = pair.second
                    resolvedSig = buildChatSignature(resolvedSource, resolvedTarget, textToSend)
                }
                translateChatText(
                    text = textToSend,
                    sourceLang = resolvedSource,
                    targetLang = resolvedTarget
                )
            }
            val elapsedMs = SystemClock.elapsedRealtime() - startMs

            val literalText = literalResult.getOrElse { err ->
                if (err is CancellationException) throw err
                Log.e(TAG, "Chat submit translation error", err)
                val latest = _uiState.value.textTranslation
                val latestSourceOk = latest.sourceLanguage == resolvedSource ||
                    BilateralLanguageResolver.isAutoDetect(latest.sourceLanguage)
                if (latest.sourceText.isBlank() &&
                    latest.lastOriginalText == textToSend &&
                    latestSourceOk &&
                    latest.targetLanguage == resolvedTarget
                ) {
                    _uiState.update {
                        it.copy(
                            textTranslation = it.textTranslation.copy(
                                isTranslating = false,
                                isNaturalizing = false,
                                errorMessage = "Não foi possível traduzir o texto: ${err.localizedMessage ?: "Erro offline"}"
                            )
                        )
                    }
                }
                return@launch
            }

            lastLiteralSignature = resolvedSig
            lastLiteralTranslation = literalText

            val midState = _uiState.value
            val midText = midState.textTranslation
            val midSourceOk = midText.sourceLanguage == resolvedSource ||
                BilateralLanguageResolver.isAutoDetect(midText.sourceLanguage)
            if (midText.sourceText.isNotBlank() ||
                midText.lastOriginalText != textToSend ||
                !midSourceOk ||
                midText.targetLanguage != resolvedTarget
            ) {
                return@launch
            }

            val onlineNow = isNetworkAvailable()
            if (midState.isNetworkOnline != onlineNow) {
                _uiState.update { it.copy(isNetworkOnline = onlineNow) }
            }
            val runAiNow = midState.isNaturalizeTranslationEnabled &&
                onlineNow &&
                literalText.isNotBlank() &&
                shouldUseAiNaturalizer()

            _uiState.update {
                it.copy(
                    currentLatencyMs = if (!hasFreshTranslation) elapsedMs else it.currentLatencyMs,
                    textTranslation = it.textTranslation.copy(
                        translatedText = literalText,
                        lastOriginalText = textToSend,
                        isTranslating = false,
                        isNaturalizing = runAiNow,
                        isModelReady = true,
                        errorMessage = null
                    )
                )
            }

            val shouldRequestPunctuation = runAiNow &&
                wasVoiceDictation &&
                FirebaseTranslationNaturalizer.needsPunctuationRefinement(textToSend)

            val (finalTranslation, resolvedOriginalText) = if (runAiNow) {
                val aiResult = naturalizeChatTextDetailed(
                    originalText = textToSend,
                    literalTranslation = literalText,
                    sourceLang = resolvedSource,
                    targetLang = resolvedTarget,
                    requestPunctuatedOriginal = shouldRequestPunctuation
                )
                aiResult.fold(
                    onSuccess = { outcome ->
                        val trimmed = outcome.naturalizedText.trim().ifBlank { literalText }
                        val safeOriginal = if (shouldRequestPunctuation) {
                            FirebaseTranslationNaturalizer.acceptPunctuatedOriginal(
                                textToSend,
                                outcome.punctuatedOriginal
                            ) ?: textToSend
                        } else {
                            textToSend
                        }
                        lastNaturalizedSignature = buildChatSignature(
                            resolvedSource,
                            resolvedTarget,
                            safeOriginal
                        )
                        trimmed to safeOriginal
                    },
                    onFailure = { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "Chat submit AI naturalization failed; falling back to ML Kit", err)
                        literalText to textToSend
                    }
                )
            } else {
                literalText to textToSend
            }

            val latest = _uiState.value.textTranslation
            val latestSourceOk = latest.sourceLanguage == resolvedSource ||
                BilateralLanguageResolver.isAutoDetect(latest.sourceLanguage)
            if (latest.sourceText.isNotBlank() ||
                latest.lastOriginalText != textToSend ||
                !latestSourceOk ||
                latest.targetLanguage != resolvedTarget
            ) {
                return@launch
            }

            _uiState.update {
                it.copy(
                    textTranslation = it.textTranslation.copy(
                        translatedText = finalTranslation,
                        lastOriginalText = resolvedOriginalText,
                        isTranslating = false,
                        isNaturalizing = false,
                        isModelReady = true,
                        errorMessage = null
                    )
                )
            }
            if (finalTranslation.isNotBlank()) {
                recordSubmittedChatTranslationToHistory(
                    originalText = resolvedOriginalText,
                    translatedText = finalTranslation,
                    sourceLanguage = resolvedSource,
                    targetLanguage = resolvedTarget
                )
            }
            if (_uiState.value.autoSpeakVoiceTranslation && finalTranslation.isNotBlank()) {
                speakTranslatedText(finalTranslation, resolvedTarget)
            }
        }
    }

    private fun recordSubmittedChatTranslationToHistory(
        originalText: String,
        translatedText: String,
        sourceLanguage: String,
        targetLanguage: String
    ) {
        if (originalText.isBlank() || translatedText.isBlank()) return
        val sourceLangInfo = AvailableLanguages.find(sourceLanguage)
        val targetLangInfo = AvailableLanguages.find(targetLanguage)
        val detectedLabel = "${sourceLangInfo.flagEmoji} ${sourceLangInfo.displayName} → ${targetLangInfo.flagEmoji} ${targetLangInfo.displayName}"

        val item = TranslationItem(
            originalText = originalText,
            translatedText = translatedText,
            sourceLanguage = sourceLanguage,
            targetLanguage = targetLanguage,
            detectedLanguage = detectedLabel,
            timestamp = System.currentTimeMillis(),
            isSaved = false
        )
        _uiState.update {
            it.copy(history = listOf(item) + it.history)
        }

        viewModelScope.launch {
            val newId = historyRepository.saveTranslation(
                originalText = originalText,
                translatedText = translatedText,
                sourceLanguage = sourceLanguage,
                targetLanguage = targetLanguage,
                detectedLanguage = detectedLabel,
                isSaved = false
            )
            if (newId > 0) {
                requestPronunciationForItem(
                    databaseId = newId,
                    originalText = originalText,
                    translatedText = translatedText,
                    sourceLanguage = sourceLanguage,
                    targetLanguage = targetLanguage
                )
            }
        }
    }

    fun toggleChatAutoDetectSource() {
        val current = _uiState.value.textTranslation
        if (BilateralLanguageResolver.isAutoDetect(current.sourceLanguage)) {
            val concreteSource = resolveConcreteTextSourceLanguage(current)
            selectSourceLanguage(concreteSource)
        } else {
            selectSourceLanguage(AvailableLanguages.AUTO_DETECT_LANGUAGE_CODE)
        }
    }

    fun swapTextLanguages() {
        hasManualTextLanguageOverride = true
        textTranslationJob?.cancel()
        naturalizationJob?.cancel()
        imageTranslationJob?.cancel()
        lastLiteralSignature = null
        lastLiteralTranslation = null
        lastNaturalizedSignature = null
        val uiSnapshot = _uiState.value
        val current = uiSnapshot.textTranslation
        val concreteOldSource = resolveConcreteTextSourceLanguage(current)
        val newSource = current.targetLanguage
        val newTarget = if (BilateralLanguageResolver.isSameBaseLanguage(concreteOldSource, newSource)) {
            BilateralLanguageResolver.defaultPartnerForAnchor(newSource)
        } else {
            concreteOldSource
        }
        val newSourceText = if (current.translatedText.isNotBlank()) current.translatedText else current.sourceText
        val memory = BilateralLanguageResolver.syncMemoryForManualSelection(
            newSource = newSource,
            newTarget = newTarget,
            currentForeignLanguage = uiSnapshot.lastDetectedForeignTextLanguage,
            currentPreferredPortuguese = uiSnapshot.preferredPortugueseTextLanguage
        )
        manualTextLanguageLockedForText = newSourceText.takeIf { it.isNotBlank() }

        _uiState.update {
            it.copy(
                lastDetectedForeignTextLanguage = memory.mostRecentForeignLanguage,
                preferredPortugueseTextLanguage = memory.preferredPortugueseLanguage,
                textTranslation = it.textTranslation.copy(
                    sourceLanguage = newSource,
                    targetLanguage = newTarget,
                    detectedSourceLanguage = newSource,
                    sourceText = newSourceText,
                    translatedText = "",
                    isTranslating = false,
                    isNaturalizing = false,
                    isProcessingImage = false,
                    imageProcessingStatus = null,
                    isManualNaturalizeConfirmed = false
                )
            )
        }
        persistTextLanguages(
            source = newSource,
            target = newTarget,
            anchor = memory.preferredPortugueseLanguage,
            lastPartner = memory.mostRecentForeignLanguage
        )
        refreshDictionarySnapshot(triggerOfflineTranslation = false)
        if (newSourceText.isNotBlank()) {
            onSourceTextChanged(newSourceText, current.lastInputOrigin)
        }
    }

    fun selectSourceLanguage(code: String) {
        hasManualTextLanguageOverride = true
        val uiSnapshot = _uiState.value
        val current = uiSnapshot.textTranslation
        if (current.sourceLanguage == code) return
        textTranslationJob?.cancel()
        naturalizationJob?.cancel()
        imageTranslationJob?.cancel()
        lastLiteralSignature = null
        lastLiteralTranslation = null
        lastNaturalizedSignature = null

        if (BilateralLanguageResolver.isAutoDetect(code)) {
            val previousConcreteSource = if (current.sourceText.isNotBlank()) {
                current.sourceLanguage
                    .takeUnless { BilateralLanguageResolver.isAutoDetect(it) }
                    ?: current.detectedSourceLanguage
            } else {
                null
            }
            val memory = BilateralLanguageResolver.syncMemoryForManualSelection(
                newSource = AvailableLanguages.AUTO_DETECT_LANGUAGE_CODE,
                newTarget = current.targetLanguage,
                currentForeignLanguage = uiSnapshot.lastDetectedForeignTextLanguage,
                currentPreferredPortuguese = uiSnapshot.preferredPortugueseTextLanguage
            )
            manualTextLanguageLockedForText = null
            _uiState.update {
                it.copy(
                    lastDetectedForeignTextLanguage = memory.mostRecentForeignLanguage,
                    preferredPortugueseTextLanguage = memory.preferredPortugueseLanguage,
                    textTranslation = it.textTranslation.copy(
                        sourceLanguage = AvailableLanguages.AUTO_DETECT_LANGUAGE_CODE,
                        detectedSourceLanguage = previousConcreteSource,
                        isTranslating = false,
                        isNaturalizing = false,
                        isProcessingImage = false,
                        imageProcessingStatus = null,
                        isManualNaturalizeConfirmed = false
                    )
                )
            }
            persistTextLanguages(
                source = AvailableLanguages.AUTO_DETECT_LANGUAGE_CODE,
                target = current.targetLanguage,
                anchor = memory.preferredPortugueseLanguage,
                lastPartner = memory.mostRecentForeignLanguage
            )
            refreshDictionarySnapshot(triggerOfflineTranslation = false)
            val latestTextState = _uiState.value.textTranslation
            if (latestTextState.sourceText.isNotBlank()) {
                onSourceTextChanged(latestTextState.sourceText, latestTextState.lastInputOrigin)
            }
            return
        }

        val newTarget = if (current.targetLanguage == code) {
            resolveConcreteTextSourceLanguage(current)
        } else {
            current.targetLanguage
        }
        val memory = BilateralLanguageResolver.syncMemoryForManualSelection(
            newSource = code,
            newTarget = newTarget,
            currentForeignLanguage = uiSnapshot.lastDetectedForeignTextLanguage,
            currentPreferredPortuguese = uiSnapshot.preferredPortugueseTextLanguage
        )
        manualTextLanguageLockedForText = current.sourceText.takeIf { it.isNotBlank() }
        _uiState.update {
            it.copy(
                lastDetectedForeignTextLanguage = memory.mostRecentForeignLanguage,
                preferredPortugueseTextLanguage = memory.preferredPortugueseLanguage,
                textTranslation = it.textTranslation.copy(
                    sourceLanguage = code,
                    targetLanguage = newTarget,
                    detectedSourceLanguage = code,
                    isTranslating = false,
                    isNaturalizing = false,
                    isProcessingImage = false,
                    imageProcessingStatus = null,
                    isManualNaturalizeConfirmed = false
                )
            )
        }
        persistTextLanguages(
            source = code,
            target = newTarget,
            anchor = memory.preferredPortugueseLanguage,
            lastPartner = memory.mostRecentForeignLanguage
        )
        refreshDictionarySnapshot(triggerOfflineTranslation = false)
        val latestTextState = _uiState.value.textTranslation
        if (latestTextState.sourceText.isNotBlank()) {
            onSourceTextChanged(latestTextState.sourceText, latestTextState.lastInputOrigin)
        }
    }

    fun selectTargetLanguage(code: String) {
        if (BilateralLanguageResolver.isAutoDetect(code)) return
        hasManualTextLanguageOverride = true
        val uiSnapshot = _uiState.value
        val current = uiSnapshot.textTranslation
        if (current.targetLanguage == code) return
        textTranslationJob?.cancel()
        naturalizationJob?.cancel()
        imageTranslationJob?.cancel()
        lastLiteralSignature = null
        lastLiteralTranslation = null
        lastNaturalizedSignature = null

        val isAutoSource = BilateralLanguageResolver.isAutoDetect(current.sourceLanguage)
        val newSource = when {
            isAutoSource -> AvailableLanguages.AUTO_DETECT_LANGUAGE_CODE
            current.sourceLanguage == code -> current.targetLanguage
            else -> current.sourceLanguage
        }
        val newDetected = if (isAutoSource && BilateralLanguageResolver.isSameBaseLanguage(current.detectedSourceLanguage, code)) {
            current.targetLanguage
        } else if (isAutoSource) {
            current.detectedSourceLanguage
        } else {
            newSource
        }
        val memory = BilateralLanguageResolver.syncMemoryForManualSelection(
            newSource = newSource,
            newTarget = code,
            currentForeignLanguage = uiSnapshot.lastDetectedForeignTextLanguage,
            currentPreferredPortuguese = uiSnapshot.preferredPortugueseTextLanguage
        )
        manualTextLanguageLockedForText = if (isAutoSource) null else current.sourceText.takeIf { it.isNotBlank() }
        _uiState.update {
            it.copy(
                lastDetectedForeignTextLanguage = memory.mostRecentForeignLanguage,
                preferredPortugueseTextLanguage = memory.preferredPortugueseLanguage,
                textTranslation = it.textTranslation.copy(
                    sourceLanguage = newSource,
                    targetLanguage = code,
                    detectedSourceLanguage = newDetected,
                    isTranslating = false,
                    isNaturalizing = false,
                    isProcessingImage = false,
                    imageProcessingStatus = null,
                    isManualNaturalizeConfirmed = false
                )
            )
        }
        persistTextLanguages(
            source = newSource,
            target = code,
            anchor = memory.preferredPortugueseLanguage,
            lastPartner = memory.mostRecentForeignLanguage
        )
        refreshDictionarySnapshot(triggerOfflineTranslation = false)
        val latestTextState = _uiState.value.textTranslation
        if (latestTextState.sourceText.isNotBlank()) {
            onSourceTextChanged(latestTextState.sourceText, latestTextState.lastInputOrigin)
        }
    }

    fun clearTextTranslation() {
        manualTextLanguageLockedForText = null
        textTranslationJob?.cancel()
        naturalizationJob?.cancel()
        imageTranslationJob?.cancel()
        chatReviewJob?.cancel()
        chatDictationBaseDraft = ""
        lastLiteralSignature = null
        lastLiteralTranslation = null
        lastNaturalizedSignature = null
        if (_uiState.value.textTranslation.isDictating) {
            speechRecognizerManager.stopListening()
        }
        _uiState.update {
            it.copy(
                textTranslation = it.textTranslation.copy(
                    sourceText = "",
                    lastOriginalText = "",
                    translatedText = "",
                    detectedSourceLanguage = if (BilateralLanguageResolver.isAutoDetect(it.textTranslation.sourceLanguage)) {
                        null
                    } else {
                        it.textTranslation.detectedSourceLanguage
                    },
                    isTranslating = false,
                    isNaturalizing = false,
                    isProcessingImage = false,
                    imageProcessingStatus = null,
                    isManualNaturalizeConfirmed = false,
                    isDictating = false,
                    dictationStatus = DictationStatus.IDLE,
                    reviewState = SmartInputReviewUiState(),
                    isAwaitingLongTextConfirmation = false,
                    lastInputOrigin = ChatInputOrigin.TYPED,
                    errorMessage = null
                )
            )
        }
    }

    fun toggleChatDictation() {
        val current = _uiState.value.textTranslation
        if (current.isDictating) {
            stopChatDictation()
            return
        }
        startOrResumeChatDictation()
    }

    fun pauseChatDictation() {
        val current = _uiState.value.textTranslation
        if (!current.isDictating) return
        chatDictationBaseDraft = current.sourceText.trim()
        _uiState.update {
            it.copy(
                textTranslation = it.textTranslation.copy(
                    isDictating = false,
                    dictationStatus = DictationStatus.PAUSED
                )
            )
        }
        speechRecognizerManager.stopListening()
    }

    fun togglePauseResumeChatDictation() {
        when (_uiState.value.textTranslation.dictationStatus) {
            DictationStatus.LISTENING -> pauseChatDictation()
            DictationStatus.PAUSED -> startOrResumeChatDictation()
            DictationStatus.IDLE -> toggleChatDictation()
        }
    }

    fun finishChatDictation() {
        stopChatDictation()
    }

    private fun startOrResumeChatDictation() {
        if (!checkMicPermission()) return
        audioCoordinator.stop()
        player.stop()
        val currentTextState = _uiState.value.textTranslation
        chatDictationBaseDraft = currentTextState.sourceText.trim()
        val concreteSourceLang = resolveConcreteTextSourceLanguage(currentTextState)
        val allowedTags = activeTextPreferredDetectionSet()
            .map { SpeechRecognizerManager.mapLanguageToTag(it) }
            .distinct()
            .take(4)
        _uiState.update {
            it.copy(
                textTranslation = it.textTranslation.copy(
                    isDictating = true,
                    dictationStatus = DictationStatus.LISTENING,
                    errorMessage = null
                )
            )
        }
        speechRecognizerManager.startListening(
            languageCode = concreteSourceLang,
            continuous = false,
            autoDetectLanguage = true,
            allowedLanguageTags = allowedTags
        )
    }

    fun stopChatDictation() {
        chatDictationBaseDraft = ""
        speechRecognizerManager.stopListening()
        _uiState.update {
            it.copy(
                textTranslation = it.textTranslation.copy(
                    isDictating = false,
                    dictationStatus = DictationStatus.IDLE
                )
            )
        }
    }

    fun requestChatTextReview() {
        val current = _uiState.value.textTranslation
        val raw = current.sourceText.trim()
        if (raw.length < 3 || current.isDictating || current.reviewState.isReviewing) return

        val langHint = current.detectedSourceLanguage
            ?: resolveConcreteTextSourceLanguage(current)
        val local = SmartInputTextProcessor.analyzeLocalHygiene(raw, langHint)
        val online = isNetworkAvailable()
        val shouldCallAi = online && raw.split(Regex("\\s+")).count { it.isNotBlank() } >= 2

        chatReviewJob?.cancel()
        if (!shouldCallAi) {
            val result = SmartInputReviewResult(
                originalText = raw,
                correctedText = local.cleanedText,
                reformulatedText = null,
                changeSummary = if (local.hasImprovements) {
                    "Ajustes locais prontos para aplicar."
                } else {
                    "Texto revisado localmente — tudo certo."
                },
                isAiGenerated = false,
                badges = local.summaryBadges
            )
            _uiState.update {
                it.copy(
                    textTranslation = it.textTranslation.copy(
                        reviewState = SmartInputReviewUiState(isReviewing = false, result = result)
                    )
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                textTranslation = it.textTranslation.copy(
                    reviewState = SmartInputReviewUiState(isReviewing = true)
                )
            )
        }
        chatReviewJob = viewModelScope.launch {
            val request = SmartInputReviewRequest(
                text = raw,
                languageHintCode = langHint,
                targetLanguageCode = current.targetLanguage,
                includeReformulation = true
            )
            val outcome = smartInputReviewOverride?.invoke(request)
                ?: smartInputReviewService.reviewText(request)
            outcome.onSuccess { aiResult ->
                _uiState.update {
                    it.copy(
                        textTranslation = it.textTranslation.copy(
                            reviewState = SmartInputReviewUiState(isReviewing = false, result = aiResult)
                        )
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val fallbackResult = if (local.hasImprovements) {
                    SmartInputReviewResult(
                        originalText = raw,
                        correctedText = local.cleanedText,
                        reformulatedText = null,
                        changeSummary = "Revisão local aplicada como alternativa (IA indisponível).",
                        isAiGenerated = false,
                        badges = local.summaryBadges
                    )
                } else {
                    null
                }
                _uiState.update {
                    it.copy(
                        textTranslation = it.textTranslation.copy(
                            reviewState = SmartInputReviewUiState(
                                isReviewing = false,
                                result = fallbackResult,
                                errorMessage = if (fallbackResult == null) {
                                    err.localizedMessage ?: "Não foi possível revisar o texto agora."
                                } else {
                                    null
                                }
                            )
                        )
                    )
                }
            }
        }
    }

    fun applyChatReviewText(reviewedText: String) {
        val clean = reviewedText.trim()
        chatReviewJob?.cancel()
        if (clean.isNotBlank()) {
            onSourceTextChanged(clean, ChatInputOrigin.TYPED)
        } else {
            dismissChatReview()
        }
    }

    fun dismissChatReview() {
        chatReviewJob?.cancel()
        _uiState.update {
            it.copy(
                textTranslation = it.textTranslation.copy(
                    reviewState = SmartInputReviewUiState()
                )
            )
        }
    }

    fun saveCurrentTextTranslationToHistory() {
        val current = _uiState.value.textTranslation
        val originalToSave = current.sourceText.ifBlank { current.lastOriginalText }.trim()
        if (originalToSave.isBlank() || current.translatedText.isBlank()) return

        val existingEntry = _uiState.value.history.firstOrNull {
            it.databaseId > 0L &&
                it.originalText == originalToSave &&
                it.translatedText == current.translatedText
        }
        if (existingEntry != null) {
            if (!existingEntry.isSaved) {
                toggleSaveTranslation(existingEntry.databaseId, true)
            }
            return
        }

        val resolvedSourceCode = resolveConcreteTextSourceLanguage(current)
        val sourceLangInfo = AvailableLanguages.find(resolvedSourceCode)
        val targetLangInfo = AvailableLanguages.find(current.targetLanguage)

        val item = TranslationItem(
            originalText = originalToSave,
            translatedText = current.translatedText,
            sourceLanguage = resolvedSourceCode,
            targetLanguage = current.targetLanguage,
            detectedLanguage = "${sourceLangInfo.flagEmoji} ${sourceLangInfo.displayName} → ${targetLangInfo.flagEmoji} ${targetLangInfo.displayName}",
            timestamp = System.currentTimeMillis(),
            isSaved = true
        )
        _uiState.update {
            it.copy(history = listOf(item) + it.history)
        }

        viewModelScope.launch {
            val newId = historyRepository.saveTranslation(
                originalText = originalToSave,
                translatedText = current.translatedText,
                sourceLanguage = resolvedSourceCode,
                targetLanguage = current.targetLanguage,
                detectedLanguage = "${sourceLangInfo.flagEmoji} ${sourceLangInfo.displayName} → ${targetLangInfo.flagEmoji} ${targetLangInfo.displayName}",
                isSaved = true
            )
            if (newId > 0) {
                historyRepository.getByIdOnce(newId)?.let { savedItem ->
                    cloudSyncCoordinator.onTranslationSavedChanged(savedItem, true)
                }
                requestPronunciationForItem(
                    databaseId = newId,
                    originalText = originalToSave,
                    translatedText = current.translatedText,
                    sourceLanguage = resolvedSourceCode,
                    targetLanguage = current.targetLanguage
                )
            }
        }
    }

    // GeminiLiveListener Callbacks
    override fun onConnected() {
        Log.d(TAG, "Gemini Live connected")
        if (_uiState.value.status == TranslationStatus.ERROR) {
            _uiState.update { it.copy(status = TranslationStatus.IDLE, errorMessage = null) }
        }
    }

    override fun onSetupCompleted() {
        Log.d(TAG, "Gemini Live setupComplete handshake received")
        if (_uiState.value.status == TranslationStatus.ERROR) {
            _uiState.update { it.copy(status = TranslationStatus.IDLE, errorMessage = null) }
        }
    }

    override fun onDisconnected(reason: String) {
        Log.d(TAG, "Gemini Live disconnected: $reason")
    }

    override fun onAudioChunkReceived(pcmBytes: ByteArray) {
        autoCollapseJob?.cancel()
        player.enqueueAudioChunk(pcmBytes)
        val elapsed = if (isGeminiAwaitingFirstChunk && geminiTurnStartTimeMs > 0L) {
            val diff = SystemClock.elapsedRealtime() - geminiTurnStartTimeMs
            isGeminiAwaitingFirstChunk = false
            diff
        } else {
            _uiState.value.currentLatencyMs
        }
        _uiState.update {
            it.copy(
                status = TranslationStatus.SPEAKING,
                currentLatencyMs = elapsed,
                translatedText = if (accumulatedTranslatedText.isNotEmpty()) accumulatedTranslatedText.toString() else "Traduzindo fala em áudio…"
            )
        }
    }

    override fun onTextReceived(text: String) {
        autoCollapseJob?.cancel()
        val elapsed = if (isGeminiAwaitingFirstChunk && geminiTurnStartTimeMs > 0L) {
            val diff = SystemClock.elapsedRealtime() - geminiTurnStartTimeMs
            isGeminiAwaitingFirstChunk = false
            diff
        } else {
            _uiState.value.currentLatencyMs
        }
        accumulatedTranslatedText.append(text)
        _uiState.update {
            it.copy(
                currentLatencyMs = elapsed,
                translatedText = accumulatedTranslatedText.toString()
            )
        }
    }

    override fun onInputTranscriptionReceived(text: String) {
        if (text.isBlank()) return
        autoCollapseJob?.cancel()
        accumulatedGeminiInputText.append(text)
        val fullTranscript = accumulatedGeminiInputText.toString().trim()
        if (fullTranscript.isEmpty()) return

        _uiState.update {
            it.copy(originalText = fullTranscript)
        }

        geminiInputDetectJob?.cancel()
        geminiInputDetectJob = viewModelScope.launch {
            val detectedTag = detectLanguageTag(
                text = fullTranscript,
                recognizerHint = null,
                preferredLanguages = activeVoicePreferredDetectionSet()
            )
            val resolution = resolveVoiceBilateralDirection(detectedTag)
            if (resolution.foreignLanguageUpdated) {
                pendingGeminiForeignSync = resolution.mostRecentForeignLanguage
            }
        }
    }

    override fun onTurnCompleted() {
        isGeminiAwaitingFirstChunk = false
        val pendingDetectJob = geminiInputDetectJob
        val finalInputTranscript = accumulatedGeminiInputText.toString().trim()
        val finalTranslation = accumulatedTranslatedText.toString().trim()

        val current = _uiState.value
        val nextStatus = when {
            current.status == TranslationStatus.SPEAKING && player.isSpeaking.value -> TranslationStatus.SPEAKING
            current.isContinuousLocked && (recorder.isRecording.value || speechRecognizerManager.isListening.value) -> TranslationStatus.LISTENING
            else -> TranslationStatus.IDLE
        }
        if (current.status != nextStatus) {
            _uiState.update { it.copy(status = nextStatus) }
        }
        accumulatedTranslatedText.clear()
        accumulatedGeminiInputText.clear()
        if (nextStatus == TranslationStatus.IDLE) {
            scheduleAutoCollapseIfEligible()
        }

        viewModelScope.launch {
            if (finalInputTranscript.isNotBlank()) {
                if (pendingDetectJob?.isActive == true) {
                    pendingDetectJob.join()
                } else {
                    val detectedTag = detectLanguageTag(
                        text = finalInputTranscript,
                        recognizerHint = null,
                        preferredLanguages = activeVoicePreferredDetectionSet()
                    )
                    val res = resolveVoiceBilateralDirection(detectedTag)
                    if (res.foreignLanguageUpdated) {
                        pendingGeminiForeignSync = res.mostRecentForeignLanguage
                    }
                }
            }

            if (finalTranslation.isNotEmpty()) {
                val original = if (finalInputTranscript.isNotBlank()) {
                    finalInputTranscript
                } else {
                    _uiState.value.originalText.takeIf { !isProvisionalListeningPlaceholder(it) }.orEmpty().ifBlank { "Voz detectada" }
                }
                val currentForSave = _uiState.value
                val sourceLangCode = currentForSave.voiceSourceLanguage
                val targetLangCode = currentForSave.voiceTargetLanguage
                val sourceInfo = AvailableLanguages.find(sourceLangCode)
                val targetInfo = AvailableLanguages.find(targetLangCode)
                val detectedLabel = "${sourceInfo.flagEmoji} ${sourceInfo.displayName} → ${targetInfo.flagEmoji} ${targetInfo.displayName}"
                val item = TranslationItem(
                    originalText = original,
                    translatedText = finalTranslation,
                    sourceLanguage = sourceLangCode,
                    targetLanguage = targetLangCode,
                    detectedLanguage = detectedLabel,
                    timestamp = System.currentTimeMillis()
                )
                _uiState.update { state ->
                    state.copy(
                        history = listOf(item) + state.history
                    )
                }
                val newId = historyRepository.saveTranslation(
                    originalText = original,
                    translatedText = finalTranslation,
                    sourceLanguage = sourceLangCode,
                    targetLanguage = targetLangCode,
                    detectedLanguage = detectedLabel
                )
                if (newId > 0) {
                    requestPronunciationForItem(
                        databaseId = newId,
                        originalText = original,
                        translatedText = finalTranslation,
                        sourceLanguage = sourceLangCode,
                        targetLanguage = targetLangCode
                    )
                }
            }

            val pendingForeign = pendingGeminiForeignSync
            pendingGeminiForeignSync = null
            if (pendingForeign != null) {
                liveClient.configureBilateralLanguages(
                    foreignLanguageCode = pendingForeign,
                    portugueseLanguageCode = _uiState.value.preferredPortugueseVoiceLanguage,
                    reconnectIfNeeded = true
                )
            }
        }
    }

    override fun onInterrupted() {
        isGeminiAwaitingFirstChunk = false
        geminiInputDetectJob?.cancel()
        pendingGeminiForeignSync = null
        Log.d(TAG, "Interruption detected: stopping playback")
        player.stop()
        accumulatedTranslatedText.clear()
        accumulatedGeminiInputText.clear()
        val nextStatus = if (_uiState.value.isContinuousLocked && recorder.isRecording.value) {
            TranslationStatus.LISTENING
        } else {
            TranslationStatus.IDLE
        }
        _uiState.update { it.copy(status = nextStatus) }
        if (nextStatus == TranslationStatus.IDLE) {
            scheduleAutoCollapseIfEligible()
        }
    }

    override fun onError(errorMessage: String) {
        Log.e(TAG, "Gemini Live error: $errorMessage")
        _uiState.update {
            it.copy(
                status = TranslationStatus.ERROR,
                errorMessage = errorMessage
            )
        }
    }

    private fun onAudioInterrupted() {
        demoTurnJob?.cancel()
        audioCoordinator.stop()
        player.stop()
        audioFocusHelper.abandonPlaybackFocus()
        _uiState.update { current ->
            val nextStatus = when {
                current.status == TranslationStatus.SPEAKING && current.isContinuousLocked &&
                    (recorder.isRecording.value || speechRecognizerManager.isListening.value) ->
                    TranslationStatus.LISTENING
                current.status == TranslationStatus.SPEAKING -> TranslationStatus.IDLE
                else -> current.status
            }
            current.copy(status = nextStatus, isTtsSpeaking = false)
        }
        if (_uiState.value.status == TranslationStatus.IDLE) {
            scheduleAutoCollapseIfEligible()
        }
    }

    /**
     * Pauses active microphone capture, audio playback, and background Gemini Live sockets when
     * the app enters the background (excluding configuration changes such as screen rotation).
     */
    fun onAppBackgrounded() {
        pausedSpeechForTts = false
        resumeSpeechAfterTtsJob?.cancel()
        demoTurnJob?.cancel()
        liveVoiceTranslationJob?.cancel()
        finalVoiceTranslationJob?.cancel()
        chatReviewJob?.cancel()
        chatbotReviewJob?.cancel()
        chatbotLangDetectJob?.cancel()
        chatDictationBaseDraft = ""
        chatbotDictationBaseDraft = ""
        speechRecognizerManager.stopListening()
        shortAudioClipRecorder.cancelRecording()
        shortAudioClipPlayer.stop()
        if (recorder.isRecording.value) {
            recorder.stopStreaming()
        }
        player.stop()
        audioCoordinator.stop()
        chatbotVoicePlayer.onBackgrounded()
        audioFocusHelper.abandonPlaybackFocus()
        liveClient.disconnect()
        _uiState.update { current ->
            val clearProvisional = isProvisionalListeningPlaceholder(current.originalText) &&
                current.translatedText.isBlank()
            current.copy(
                isContinuousLocked = false,
                status = TranslationStatus.IDLE,
                isTtsSpeaking = false,
                originalText = if (clearProvisional) "" else current.originalText,
                textTranslation = current.textTranslation.copy(
                    isDictating = false,
                    dictationStatus = DictationStatus.IDLE
                ),
                aiChatbot = current.aiChatbot.copy(
                    isDictating = false,
                    dictationStatus = DictationStatus.IDLE
                )
            )
        }
        scheduleAutoCollapseIfEligible()
    }

    fun updateChatbotDraft(text: String) {
        chatbotReviewJob?.cancel()
        _uiState.update { state ->
            state.copy(
                aiChatbot = state.aiChatbot.copy(
                    draftText = text,
                    reviewState = SmartInputReviewUiState(),
                    dictationStatus = if (text.isBlank() && state.aiChatbot.dictationStatus == DictationStatus.PAUSED) {
                        DictationStatus.IDLE
                    } else {
                        state.aiChatbot.dictationStatus
                    },
                    detectedInputLanguageCode = if (text.isBlank()) null else state.aiChatbot.detectedInputLanguageCode,
                    detectedInputLanguageName = if (text.isBlank()) null else state.aiChatbot.detectedInputLanguageName
                )
            )
        }
        scheduleChatbotLanguageDetection(text)
    }

    private fun scheduleChatbotLanguageDetection(text: String) {
        chatbotLangDetectJob?.cancel()
        val trimmed = text.trim()
        if (trimmed.length < 4) {
            _uiState.update { state ->
                state.copy(
                    aiChatbot = state.aiChatbot.copy(
                        detectedInputLanguageCode = null,
                        detectedInputLanguageName = null
                    )
                )
            }
            return
        }
        chatbotLangDetectJob = viewModelScope.launch {
            delay(220L)
            val detected = try {
                languageDetectorOverride?.invoke(trimmed, null)
                    ?: languageDetectionManager.identifyLanguage(
                        text = trimmed,
                        recognizerHintTag = speechRecognizerManager.getLastDetectedLanguageTag(),
                        preferredLanguages = activeTextPreferredDetectionSet()
                    )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
            if (_uiState.value.aiChatbot.draftText.trim() != trimmed) return@launch
            val langInfo = detected?.let { AvailableLanguages.find(it) }
            _uiState.update { state ->
                state.copy(
                    aiChatbot = state.aiChatbot.copy(
                        detectedInputLanguageCode = langInfo?.code,
                        detectedInputLanguageName = langInfo?.displayName
                    )
                )
            }
        }
    }

    fun toggleChatbotDictation() {
        val current = _uiState.value
        if (current.aiChatbot.isDictating) {
            stopChatbotDictation()
            return
        }
        startOrResumeChatbotDictation()
    }

    fun pauseChatbotDictation() {
        val current = _uiState.value.aiChatbot
        if (!current.isDictating) return
        chatbotDictationBaseDraft = current.draftText.trim()
        _uiState.update { state ->
            state.copy(
                aiChatbot = state.aiChatbot.copy(
                    isDictating = false,
                    dictationStatus = DictationStatus.PAUSED
                )
            )
        }
        speechRecognizerManager.stopListening()
    }

    fun togglePauseResumeChatbotDictation() {
        when (_uiState.value.aiChatbot.dictationStatus) {
            DictationStatus.LISTENING -> pauseChatbotDictation()
            DictationStatus.PAUSED -> startOrResumeChatbotDictation()
            DictationStatus.IDLE -> toggleChatbotDictation()
        }
    }

    fun finishChatbotDictation() {
        stopChatbotDictation()
    }

    private fun startOrResumeChatbotDictation() {
        val current = _uiState.value
        if (current.aiChatbot.isSending || current.aiChatbot.audioClipRecording.isRecording) return
        if (!checkMicPermission()) return

        audioCoordinator.stop()
        player.stop()
        chatbotVoicePlayer.stop()
        shortAudioClipPlayer.stop()
        if (current.textTranslation.isDictating) {
            stopChatDictation()
        }
        if (current.isContinuousLocked || recorder.isRecording.value) {
            stopContinuous()
        }

        val dictationLang = if (current.mode == TranslationMode.TEXT) {
            resolveConcreteTextSourceLanguage(current.textTranslation)
        } else {
            current.voiceSourceLanguage
        }
        val allowedTags = activeTextPreferredDetectionSet()
            .map { SpeechRecognizerManager.mapLanguageToTag(it) }
            .distinct()
            .take(4)
        chatbotDictationBaseDraft = current.aiChatbot.draftText.trim()
        _uiState.update { state ->
            state.copy(
                aiChatbot = state.aiChatbot.copy(
                    isDictating = true,
                    dictationStatus = DictationStatus.LISTENING,
                    errorMessage = null
                )
            )
        }
        speechRecognizerManager.startListening(
            languageCode = dictationLang,
            continuous = false,
            autoDetectLanguage = true,
            allowedLanguageTags = allowedTags
        )
    }

    fun stopChatbotDictation() {
        chatbotDictationBaseDraft = ""
        speechRecognizerManager.stopListening()
        _uiState.update { state ->
            state.copy(
                aiChatbot = state.aiChatbot.copy(
                    isDictating = false,
                    dictationStatus = DictationStatus.IDLE
                )
            )
        }
    }

    fun requestChatbotTextReview() {
        val current = _uiState.value.aiChatbot
        val raw = current.draftText.trim()
        if (raw.length < 3 || current.isDictating || current.isSending || current.reviewState.isReviewing) return

        val langHint = current.detectedInputLanguageCode ?: "pt-BR"
        val local = SmartInputTextProcessor.analyzeLocalHygiene(raw, langHint)
        val online = isNetworkAvailable()
        val shouldCallAi = online && raw.split(Regex("\\s+")).count { it.isNotBlank() } >= 2

        chatbotReviewJob?.cancel()
        if (!shouldCallAi) {
            val result = SmartInputReviewResult(
                originalText = raw,
                correctedText = local.cleanedText,
                reformulatedText = null,
                changeSummary = if (local.hasImprovements) {
                    "Ajustes locais prontos para aplicar."
                } else {
                    "Texto revisado localmente — tudo certo."
                },
                isAiGenerated = false,
                badges = local.summaryBadges
            )
            _uiState.update { state ->
                state.copy(
                    aiChatbot = state.aiChatbot.copy(
                        reviewState = SmartInputReviewUiState(isReviewing = false, result = result)
                    )
                )
            }
            return
        }

        _uiState.update { state ->
            state.copy(
                aiChatbot = state.aiChatbot.copy(
                    reviewState = SmartInputReviewUiState(isReviewing = true)
                )
            )
        }
        chatbotReviewJob = viewModelScope.launch {
            val request = SmartInputReviewRequest(
                text = raw,
                languageHintCode = langHint,
                includeReformulation = true
            )
            val outcome = smartInputReviewOverride?.invoke(request)
                ?: smartInputReviewService.reviewText(request)
            outcome.onSuccess { aiResult ->
                _uiState.update { state ->
                    state.copy(
                        aiChatbot = state.aiChatbot.copy(
                            reviewState = SmartInputReviewUiState(isReviewing = false, result = aiResult)
                        )
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val fallbackResult = if (local.hasImprovements) {
                    SmartInputReviewResult(
                        originalText = raw,
                        correctedText = local.cleanedText,
                        reformulatedText = null,
                        changeSummary = "Revisão local disponível (IA indisponível no momento).",
                        isAiGenerated = false,
                        badges = local.summaryBadges
                    )
                } else {
                    null
                }
                _uiState.update { state ->
                    state.copy(
                        aiChatbot = state.aiChatbot.copy(
                            reviewState = SmartInputReviewUiState(
                                isReviewing = false,
                                result = fallbackResult,
                                errorMessage = if (fallbackResult == null) {
                                    err.localizedMessage ?: "Não foi possível revisar o texto agora."
                                } else {
                                    null
                                }
                            )
                        )
                    )
                }
            }
        }
    }

    fun applyChatbotReviewText(reviewedText: String) {
        val clean = reviewedText.trim()
        chatbotReviewJob?.cancel()
        if (clean.isNotBlank()) {
            updateChatbotDraft(clean)
        } else {
            dismissChatbotReview()
        }
    }

    fun dismissChatbotReview() {
        chatbotReviewJob?.cancel()
        _uiState.update { state ->
            state.copy(
                aiChatbot = state.aiChatbot.copy(reviewState = SmartInputReviewUiState())
            )
        }
    }

    fun attachChatbotCapturedBitmap(bitmap: Bitmap) {
        viewModelScope.launch {
            val normalized = withContext(Dispatchers.Default) {
                ImagePreparationHelper.normalizeCapturedBitmap(
                    bitmap = bitmap,
                    rotationDegrees = 0,
                    maxDimensionPx = ImagePreparationHelper.resolveVisionMaxDimensionPx(
                        width = bitmap.width,
                        height = bitmap.height
                    )
                )
            }
            addChatbotAttachment(
                SmartInputAttachment.ImageAttachment(
                    id = "img_${java.util.UUID.randomUUID()}",
                    displayName = "Foto da câmera",
                    sizeBytes = normalized.allocationByteCount.toLong(),
                    bitmap = normalized,
                    widthPx = normalized.width,
                    heightPx = normalized.height
                )
            )
        }
    }

    fun attachChatbotImageFromUri(uri: Uri) {
        viewModelScope.launch {
            val decoded = imageUriDecoderOverride?.invoke(uri) ?: withContext(Dispatchers.IO) {
                ImagePreparationHelper.decodeAndNormalizeUri(getApplication(), uri)
            }
            if (decoded == null) {
                val msg = getApplication<Application>().getString(com.example.R.string.chat_image_load_error)
                _uiState.update { state ->
                    state.copy(aiChatbot = state.aiChatbot.copy(errorMessage = msg))
                }
                return@launch
            }
            addChatbotAttachment(
                SmartInputAttachment.ImageAttachment(
                    id = "img_${java.util.UUID.randomUUID()}",
                    displayName = "Imagem da galeria",
                    sizeBytes = decoded.allocationByteCount.toLong(),
                    bitmap = decoded,
                    widthPx = decoded.width,
                    heightPx = decoded.height
                )
            )
        }
    }

    private fun addChatbotAttachment(attachment: SmartInputAttachment) {
        val currentAttachments = _uiState.value.aiChatbot.pendingAttachments
        if (currentAttachments.size >= 3) {
            if (attachment is SmartInputAttachment.AudioAttachment) {
                shortAudioClipRecorder.deleteAttachmentFile(attachment.filePath)
            }
            val limitMsg = getApplication<Application>().getString(com.example.R.string.chatbot_attachment_limit_error)
            _uiState.update { state ->
                state.copy(aiChatbot = state.aiChatbot.copy(errorMessage = limitMsg))
            }
            return
        }
        _uiState.update { state ->
            state.copy(
                aiChatbot = state.aiChatbot.copy(
                    pendingAttachments = state.aiChatbot.pendingAttachments + attachment,
                    errorMessage = null
                )
            )
        }
    }

    fun removeChatbotAttachment(attachmentId: String) {
        val removed = _uiState.value.aiChatbot.pendingAttachments.firstOrNull { it.id == attachmentId }
        if (removed is SmartInputAttachment.AudioAttachment) {
            if (_uiState.value.aiChatbot.playingAttachmentId == removed.id) {
                shortAudioClipPlayer.stop()
            }
            shortAudioClipRecorder.deleteAttachmentFile(removed.filePath)
        }
        _uiState.update { state ->
            state.copy(
                aiChatbot = state.aiChatbot.copy(
                    pendingAttachments = state.aiChatbot.pendingAttachments.filterNot { it.id == attachmentId }
                )
            )
        }
    }

    fun startChatbotAudioClipRecording() {
        val current = _uiState.value
        if (current.aiChatbot.isSending || current.aiChatbot.audioClipRecording.isRecording) return
        if (current.aiChatbot.pendingAttachments.size >= 3) {
            val limitMsg = getApplication<Application>().getString(com.example.R.string.chatbot_attachment_limit_error)
            _uiState.update { state ->
                state.copy(aiChatbot = state.aiChatbot.copy(errorMessage = limitMsg))
            }
            return
        }
        if (!checkMicPermission()) return
        if (current.aiChatbot.isDictating) {
            stopChatbotDictation()
        }
        if (current.textTranslation.isDictating) {
            stopChatDictation()
        }
        if (current.isContinuousLocked || recorder.isRecording.value) {
            stopContinuous()
        }
        audioCoordinator.stop()
        player.stop()
        chatbotVoicePlayer.stop()
        shortAudioClipPlayer.stop()
        shortAudioClipRecorder.startRecording()
    }

    fun cancelChatbotAudioClipRecording() {
        shortAudioClipRecorder.cancelRecording()
    }

    fun finishAndAttachChatbotAudioClip() {
        val clip = shortAudioClipRecorder.stopAndBuildAttachment()
        if (clip == null) {
            val msg = getApplication<Application>().getString(com.example.R.string.chatbot_audio_clip_too_short)
            _uiState.update { state ->
                state.copy(aiChatbot = state.aiChatbot.copy(errorMessage = msg))
            }
            return
        }
        addChatbotAttachment(clip)
    }

    fun togglePlayChatbotAttachment(attachment: SmartInputAttachment.AudioAttachment) {
        audioCoordinator.stop()
        player.stop()
        chatbotVoicePlayer.stop()
        shortAudioClipPlayer.togglePlayback(attachment.id, attachment.filePath)
    }

    fun toggleSpeakChatbotMessage(messageId: String, text: String, languageCode: String) {
        if (_uiState.value.aiChatbot.isDictating) {
            stopChatbotDictation()
        }
        shortAudioClipPlayer.stop()
        chatbotVoicePlayer.togglePlayback(
            messageId = messageId,
            rawMarkdownText = text,
            languageCode = languageCode
        )
    }

    fun stopChatbotVoice() {
        chatbotVoicePlayer.stop()
    }

    fun dismissChatbotAudioNoticeOrError() {
        chatbotVoicePlayer.clearNoticesAndErrors()
    }

    fun setChatbotExpanded(expanded: Boolean) {
        _uiState.update { state ->
            if (state.aiChatbot.isExpanded == expanded) {
                state
            } else {
                state.copy(aiChatbot = state.aiChatbot.copy(isExpanded = expanded))
            }
        }
    }

    fun onChatbotDismissed() {
        stopChatbotDictation()
        shortAudioClipRecorder.cancelRecording()
        shortAudioClipPlayer.stop()
        chatbotVoicePlayer.stop()
        setChatbotExpanded(false)
    }

    fun sendChatbotMessage(rawText: String, clearDraft: Boolean = true) {
        val currentState = _uiState.value
        val attachments = currentState.aiChatbot.pendingAttachments
        val cleanPrompt = FirebaseAiChatbotService.sanitizeChatInput(rawText)
        if (cleanPrompt.isBlank() && attachments.isEmpty()) return
        if (currentState.aiChatbot.isSending) return
        if (currentState.aiChatbot.isDictating) {
            stopChatbotDictation()
        }
        if (currentState.aiChatbot.audioClipRecording.isRecording) {
            shortAudioClipRecorder.cancelRecording()
        }
        shortAudioClipPlayer.stop()
        chatbotReviewJob?.cancel()

        val app = getApplication<Application>()
        val attachmentSummaries = attachments.map { item ->
            when (item) {
                is SmartInputAttachment.ImageAttachment -> ChatbotAttachmentSummary(
                    kind = ChatbotAttachmentKind.IMAGE,
                    label = item.displayName,
                    detail = "${item.widthPx}×${item.heightPx}"
                )
                is SmartInputAttachment.AudioAttachment -> ChatbotAttachmentSummary(
                    kind = ChatbotAttachmentKind.AUDIO,
                    label = item.displayName,
                    detail = SmartInputTextProcessor.formatDurationMmSs(item.durationMs)
                )
            }
        }
        val effectiveMessageText = when {
            cleanPrompt.isNotBlank() -> cleanPrompt
            attachments.any { it is SmartInputAttachment.ImageAttachment } &&
                attachments.none { it is SmartInputAttachment.AudioAttachment } ->
                app.getString(com.example.R.string.chatbot_attachment_only_image_label)
            attachments.any { it is SmartInputAttachment.AudioAttachment } &&
                attachments.none { it is SmartInputAttachment.ImageAttachment } ->
                app.getString(com.example.R.string.chatbot_attachment_only_audio_label)
            else -> "Imagem e áudio anexados"
        }

        val currentMessages = currentState.aiChatbot.messages
        val reuseExistingFailedUserTurn =
            attachments.isEmpty() &&
                currentState.aiChatbot.lastFailedPrompt == effectiveMessageText &&
                currentMessages.lastOrNull()?.role == ChatbotRole.USER &&
                currentMessages.lastOrNull()?.text == effectiveMessageText

        val historyBeforeTurn = if (reuseExistingFailedUserTurn) {
            currentMessages.dropLast(1)
        } else {
            currentMessages
        }

        val userMsg = if (reuseExistingFailedUserTurn) {
            currentMessages.last()
        } else {
            ChatbotMessage(
                id = "user_${java.util.UUID.randomUUID()}",
                role = ChatbotRole.USER,
                text = effectiveMessageText,
                attachments = attachmentSummaries
            )
        }

        val online = isNetworkAvailable()
        if (currentState.isNetworkOnline != online) {
            _uiState.update { it.copy(isNetworkOnline = online) }
        }
        if (!online) {
            val offlineMsg = app.getString(com.example.R.string.chatbot_offline_error)
            _uiState.update { state ->
                state.copy(
                    aiChatbot = state.aiChatbot.copy(
                        messages = historyBeforeTurn + userMsg,
                        draftText = if (clearDraft) "" else state.aiChatbot.draftText,
                        isSending = false,
                        errorMessage = offlineMsg,
                        lastFailedPrompt = effectiveMessageText,
                        reviewState = SmartInputReviewUiState()
                    )
                )
            }
            return
        }

        val assistantId = "assistant_${java.util.UUID.randomUUID()}"
        val placeholderAssistant = ChatbotMessage(
            id = assistantId,
            role = ChatbotRole.ASSISTANT,
            text = "",
            isStreaming = true
        )

        _uiState.update { state ->
            state.copy(
                aiChatbot = state.aiChatbot.copy(
                    messages = historyBeforeTurn + userMsg + placeholderAssistant,
                    draftText = if (clearDraft) "" else state.aiChatbot.draftText,
                    pendingAttachments = if (clearDraft) emptyList() else state.aiChatbot.pendingAttachments,
                    isSending = true,
                    errorMessage = null,
                    lastFailedPrompt = null,
                    reviewState = SmartInputReviewUiState(),
                    detectedInputLanguageCode = if (clearDraft) null else state.aiChatbot.detectedInputLanguageCode,
                    detectedInputLanguageName = if (clearDraft) null else state.aiChatbot.detectedInputLanguageName
                )
            )
        }

        launchChatbotStreamingTurn(
            userMsg = userMsg,
            rawPromptText = cleanPrompt,
            attachments = attachments,
            historyBeforeTurn = historyBeforeTurn,
            assistantId = assistantId,
            shouldPersistUserMsg = true
        )
    }

    fun regenerateChatbotResponse(assistantMessageId: String) {
        val currentState = _uiState.value
        if (currentState.aiChatbot.isSending) return
        if (currentState.aiChatbot.isDictating) {
            stopChatbotDictation()
        }

        val audioState = chatbotVoicePlayer.audioState.value
        if (audioState.playingMessageId == assistantMessageId ||
            audioState.synthesizingMessageId == assistantMessageId
        ) {
            chatbotVoicePlayer.stop()
        }

        val messages = currentState.aiChatbot.messages
        val targetIndex = messages.indexOfFirst {
            it.id == assistantMessageId && it.role == ChatbotRole.ASSISTANT
        }
        if (targetIndex < 0) return

        val precedingUserIndex = (targetIndex - 1 downTo 0).firstOrNull { idx ->
            messages[idx].role == ChatbotRole.USER
        } ?: return

        val userMsg = messages[precedingUserIndex]
        val historyBeforeTurn = messages.subList(0, precedingUserIndex)

        val online = isNetworkAvailable()
        if (currentState.isNetworkOnline != online) {
            _uiState.update { it.copy(isNetworkOnline = online) }
        }
        if (!online) {
            val offlineMsg = getApplication<Application>().getString(com.example.R.string.chatbot_offline_error)
            _uiState.update { state ->
                state.copy(
                    aiChatbot = state.aiChatbot.copy(
                        errorMessage = offlineMsg,
                        lastFailedPrompt = userMsg.text
                    )
                )
            }
            return
        }

        val newAssistantId = "assistant_${java.util.UUID.randomUUID()}"
        val placeholderAssistant = ChatbotMessage(
            id = newAssistantId,
            role = ChatbotRole.ASSISTANT,
            text = "",
            isStreaming = true
        )

        val activeConvId = currentState.aiChatbot.activeConversationId
        if (activeConvId != null) {
            viewModelScope.launch {
                try {
                    val anchorOrder = chatbotHistoryRepository.getMessageEntitiesOnce(activeConvId)
                        .firstOrNull { it.id == userMsg.id }?.orderIndex
                    chatbotHistoryRepository.truncateAfterMessage(activeConvId, userMsg.id)
                    if (anchorOrder != null) {
                        cloudSyncCoordinator.onChatbotMessagesTruncated(activeConvId, anchorOrder)
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "Unable to truncate trailing messages before regenerate", t)
                }
            }
        }

        _uiState.update { state ->
            state.copy(
                aiChatbot = state.aiChatbot.copy(
                    messages = historyBeforeTurn + userMsg + placeholderAssistant,
                    isSending = true,
                    errorMessage = null,
                    lastFailedPrompt = null
                )
            )
        }

        launchChatbotStreamingTurn(
            userMsg = userMsg,
            rawPromptText = userMsg.text,
            attachments = emptyList(),
            historyBeforeTurn = historyBeforeTurn,
            assistantId = newAssistantId,
            shouldPersistUserMsg = false
        )
    }

    private fun launchChatbotStreamingTurn(
        userMsg: ChatbotMessage,
        rawPromptText: String,
        attachments: List<SmartInputAttachment>,
        historyBeforeTurn: List<ChatbotMessage>,
        assistantId: String,
        shouldPersistUserMsg: Boolean
    ) {
        val currentState = _uiState.value
        val (srcCode, tgtCode) = if (currentState.mode == TranslationMode.TEXT) {
            resolveConcreteTextSourceLanguage(currentState.textTranslation) to currentState.textTranslation.targetLanguage
        } else {
            currentState.voiceSourceLanguage to currentState.voiceTargetLanguage
        }
        val srcInfo = AvailableLanguages.find(srcCode)
        val tgtInfo = AvailableLanguages.find(tgtCode)

        chatbotActiveStreamAssistantId = assistantId
        aiChatbotJob?.cancel()
        aiChatbotJob = viewModelScope.launch {
            val imageAttachments = attachments
                .filterIsInstance<SmartInputAttachment.ImageAttachment>()
                .map { it.bitmap }
            val audioFilesToCleanup = mutableListOf<String>()
            val audioAttachments = withContext(Dispatchers.IO) {
                attachments.filterIsInstance<SmartInputAttachment.AudioAttachment>().mapNotNull { clip ->
                    audioFilesToCleanup.add(clip.filePath)
                    runCatching {
                        val file = java.io.File(clip.filePath)
                        if (file.exists() && file.length() in 1L..ShortAudioClipRecorder.MAX_CLIP_BYTES) {
                            AudioInlineAttachment(bytes = file.readBytes(), mimeType = clip.mimeType)
                        } else {
                            null
                        }
                    }.getOrNull()
                }
            }

            val request = AiChatbotRequest(
                prompt = rawPromptText,
                history = historyBeforeTurn,
                sourceLanguageCode = srcInfo.code,
                sourceLanguageName = srcInfo.displayName,
                targetLanguageCode = tgtInfo.code,
                targetLanguageName = tgtInfo.displayName,
                imageAttachments = imageAttachments,
                audioAttachments = audioAttachments
            )

            val activeConversationId = ensureActiveChatbotConversationId(userMsg.text)
            if (shouldPersistUserMsg && activeConversationId != null) {
                try {
                    chatbotHistoryRepository.saveMessage(
                        conversationId = activeConversationId,
                        message = userMsg,
                        updateTitleIfFirstUserTurn = true
                    )
                    cloudSyncCoordinator.onChatbotMessageSaved(activeConversationId, userMsg)
                } catch (t: Throwable) {
                    Log.w(TAG, "Failed to persist chatbot user turn", t)
                }
            }

            val accumulated = StringBuilder()
            try {
                val stream = aiChatbotStreamOverride?.invoke(request) ?: aiChatbotService.streamReply(request)
                stream.collect { chunk ->
                    if (chunk.isNotEmpty()) {
                        accumulated.append(chunk)
                        val partial = accumulated.toString()
                        _uiState.update { state ->
                            state.copy(
                                aiChatbot = state.aiChatbot.copy(
                                    messages = state.aiChatbot.messages.map { msg ->
                                        if (msg.id == assistantId) msg.copy(text = partial) else msg
                                    }
                                )
                            )
                        }
                    }
                }
                val finalReply = accumulated.toString().trim()
                if (finalReply.isBlank()) {
                    val emptyMsg = getApplication<Application>().getString(com.example.R.string.chatbot_empty_error)
                    _uiState.update { state ->
                        state.copy(
                            aiChatbot = state.aiChatbot.copy(
                                messages = state.aiChatbot.messages.filterNot { it.id == assistantId },
                                isSending = false,
                                errorMessage = emptyMsg,
                                lastFailedPrompt = userMsg.text
                            )
                        )
                    }
                } else {
                    val completedAssistant = ChatbotMessage(
                        id = assistantId,
                        role = ChatbotRole.ASSISTANT,
                        text = finalReply,
                        isStreaming = false
                    )
                    if (activeConversationId != null) {
                        try {
                            chatbotHistoryRepository.saveMessage(activeConversationId, completedAssistant)
                            cloudSyncCoordinator.onChatbotMessageSaved(activeConversationId, completedAssistant)
                        } catch (t: Throwable) {
                            Log.w(TAG, "Failed to persist completed assistant reply", t)
                        }
                    }
                    _uiState.update { state ->
                        state.copy(
                            aiChatbot = state.aiChatbot.copy(
                                messages = state.aiChatbot.messages.map { msg ->
                                    if (msg.id == assistantId) completedAssistant else msg
                                },
                                isSending = false,
                                errorMessage = null,
                                lastFailedPrompt = null
                            )
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI Chatbot streaming timed out", e)
                val timeoutMsg = getApplication<Application>().getString(com.example.R.string.chatbot_timeout_error)
                finalizePartialOrFailedChatbotTurn(
                    assistantId = assistantId,
                    activeConversationId = activeConversationId,
                    userPrompt = userMsg.text,
                    errorMessage = timeoutMsg
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Chatbot request failed", e)
                val surfacedError = classifyChatbotError(e)
                finalizePartialOrFailedChatbotTurn(
                    assistantId = assistantId,
                    activeConversationId = activeConversationId,
                    userPrompt = userMsg.text,
                    errorMessage = surfacedError
                )
            } finally {
                audioFilesToCleanup.forEach { path ->
                    shortAudioClipRecorder.deleteAttachmentFile(path)
                }
                if (chatbotActiveStreamAssistantId == assistantId) {
                    chatbotActiveStreamAssistantId = null
                }
            }
        }
    }

    private suspend fun ensureActiveChatbotConversationId(seedTitle: String): Long? {
        val existingId = _uiState.value.aiChatbot.activeConversationId
        if (existingId != null) return existingId
        return try {
            val newId = chatbotHistoryRepository.createConversation(seedTitle)
            _uiState.update { state ->
                if (state.aiChatbot.activeConversationId == null) {
                    state.copy(aiChatbot = state.aiChatbot.copy(activeConversationId = newId))
                } else {
                    state
                }
            }
            _uiState.value.aiChatbot.activeConversationId ?: newId
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to create Room chatbot conversation", t)
            null
        }
    }

    private suspend fun finalizePartialOrFailedChatbotTurn(
        assistantId: String,
        activeConversationId: Long?,
        userPrompt: String,
        errorMessage: String
    ) {
        val partialMessage = _uiState.value.aiChatbot.messages
            .firstOrNull { it.id == assistantId }
            ?.let { msg -> msg.copy(text = msg.text.trim(), isStreaming = false) }
            ?.takeIf { it.text.isNotBlank() }

        if (activeConversationId != null && partialMessage != null) {
            try {
                chatbotHistoryRepository.saveMessage(activeConversationId, partialMessage)
                cloudSyncCoordinator.onChatbotMessageSaved(activeConversationId, partialMessage)
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to persist partial assistant message", t)
            }
        }

        _uiState.update { state ->
            state.copy(
                aiChatbot = state.aiChatbot.copy(
                    messages = state.aiChatbot.messages.mapNotNull { msg ->
                        if (msg.id == assistantId) partialMessage else msg
                    },
                    isSending = false,
                    errorMessage = errorMessage,
                    lastFailedPrompt = userPrompt
                )
            )
        }
    }

    private fun classifyChatbotError(e: Throwable): String {
        val rawMsg = buildString {
            append(e.message.orEmpty())
            append(' ')
            append(e.cause?.message.orEmpty())
            append(' ')
            append(e::class.java.simpleName)
        }.lowercase()

        val app = getApplication<Application>()
        return when {
            rawMsg.contains("app check") || rawMsg.contains("attestation") -> {
                val detail = e.localizedMessage?.trim().takeIf { !it.isNullOrBlank() }
                    ?: "Firebase App Check token invalid"
                app.getString(com.example.R.string.chatbot_app_check_error, detail)
            }
            rawMsg.contains("429") ||
                rawMsg.contains("quota") ||
                rawMsg.contains("resource_exhausted") ||
                rawMsg.contains("rate limit") ||
                rawMsg.contains("too many requests") -> {
                app.getString(com.example.R.string.chatbot_quota_error)
            }
            else -> {
                val candidate = e.localizedMessage?.trim().orEmpty()
                if (candidate.isNotBlank() && !candidate.contains("http", ignoreCase = true)) {
                    candidate
                } else {
                    app.getString(com.example.R.string.chatbot_generic_error)
                }
            }
        }
    }

    fun stopChatbotGeneration() {
        val currentState = _uiState.value.aiChatbot
        if (!currentState.isSending) return

        val streamingId = chatbotActiveStreamAssistantId
        aiChatbotJob?.cancel()
        aiChatbotJob = null
        chatbotActiveStreamAssistantId = null

        val lastUserPrompt = currentState.messages.lastOrNull { it.role == ChatbotRole.USER }?.text
        val convId = currentState.activeConversationId
        var persistedPartial: ChatbotMessage? = null

        _uiState.update { state ->
            val updatedMessages = state.aiChatbot.messages.mapNotNull { msg ->
                if (msg.id == streamingId || msg.isStreaming) {
                    val trimmed = msg.text.trim()
                    if (trimmed.isBlank()) {
                        null
                    } else {
                        msg.copy(text = trimmed, isStreaming = false).also { persistedPartial = it }
                    }
                } else {
                    msg
                }
            }
            state.copy(
                aiChatbot = state.aiChatbot.copy(
                    messages = updatedMessages,
                    isSending = false,
                    lastFailedPrompt = if (persistedPartial == null) lastUserPrompt else state.aiChatbot.lastFailedPrompt
                )
            )
        }

        val finalPartial = persistedPartial
        if (convId != null && finalPartial != null) {
            viewModelScope.launch {
                try {
                    chatbotHistoryRepository.saveMessage(convId, finalPartial)
                    cloudSyncCoordinator.onChatbotMessageSaved(convId, finalPartial)
                } catch (t: Throwable) {
                    Log.w(TAG, "Failed to persist stopped partial assistant reply", t)
                }
            }
        }
    }

    fun retryLastChatbotMessage() {
        val lastPrompt = _uiState.value.aiChatbot.lastFailedPrompt ?: return
        sendChatbotMessage(lastPrompt, clearDraft = false)
    }

    fun startNewChatbotConversation() {
        aiChatbotJob?.cancel()
        aiChatbotJob = null
        chatbotActiveStreamAssistantId = null
        stopChatbotDictation()
        shortAudioClipRecorder.cancelRecording()
        shortAudioClipRecorder.purgeAllCachedClips()
        shortAudioClipPlayer.stop()
        chatbotVoicePlayer.stop()
        chatbotReviewJob?.cancel()
        chatbotLangDetectJob?.cancel()
        _uiState.update { state ->
            state.copy(
                aiChatbot = state.aiChatbot.copy(
                    activeConversationId = null,
                    messages = emptyList(),
                    draftText = "",
                    pendingAttachments = emptyList(),
                    reviewState = SmartInputReviewUiState(),
                    detectedInputLanguageCode = null,
                    detectedInputLanguageName = null,
                    isSending = false,
                    errorMessage = null,
                    lastFailedPrompt = null
                )
            )
        }
    }

    fun selectChatbotConversation(conversationId: Long) {
        if (_uiState.value.aiChatbot.activeConversationId == conversationId &&
            _uiState.value.aiChatbot.messages.isNotEmpty()
        ) {
            return
        }
        aiChatbotJob?.cancel()
        aiChatbotJob = null
        chatbotActiveStreamAssistantId = null
        stopChatbotDictation()
        chatbotVoicePlayer.stop()
        viewModelScope.launch {
            try {
                val loaded = chatbotHistoryRepository.loadMessages(conversationId)
                _uiState.update { state ->
                    state.copy(
                        aiChatbot = state.aiChatbot.copy(
                            activeConversationId = conversationId,
                            messages = loaded,
                            isSending = false,
                            errorMessage = null,
                            lastFailedPrompt = null
                        )
                    )
                }
                cloudSyncCoordinator.refreshChatbotConversationMessagesIfSignedIn(conversationId)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to load chatbot conversation $conversationId", t)
            }
        }
    }

    fun deleteChatbotConversation(conversationId: Long) {
        val isActive = _uiState.value.aiChatbot.activeConversationId == conversationId
        if (isActive) {
            startNewChatbotConversation()
        }
        viewModelScope.launch {
            try {
                chatbotHistoryRepository.deleteConversation(conversationId)
                cloudSyncCoordinator.onChatbotConversationDeleted(conversationId)
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to delete chatbot conversation $conversationId", t)
            }
        }
    }

    fun togglePinChatbotConversation(conversationId: Long) {
        val target = _uiState.value.aiChatbot.conversations.firstOrNull { it.id == conversationId } ?: return
        viewModelScope.launch {
            try {
                chatbotHistoryRepository.setConversationPinned(conversationId, !target.isPinned)
                cloudSyncCoordinator.onChatbotConversationUpdated(conversationId)
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to toggle pin for chatbot conversation $conversationId", t)
            }
        }
    }

    fun renameChatbotConversation(conversationId: Long, newTitle: String) {
        val clean = newTitle.trim().take(80)
        if (clean.isBlank()) return
        viewModelScope.launch {
            try {
                chatbotHistoryRepository.renameConversation(conversationId, clean)
                cloudSyncCoordinator.onChatbotConversationUpdated(conversationId)
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to rename chatbot conversation $conversationId", t)
            }
        }
    }

    fun clearChatbotConversation() {
        val activeId = _uiState.value.aiChatbot.activeConversationId
        aiChatbotJob?.cancel()
        aiChatbotJob = null
        chatbotActiveStreamAssistantId = null
        stopChatbotDictation()
        chatbotVoicePlayer.stop()
        _uiState.update { state ->
            state.copy(
                aiChatbot = state.aiChatbot.copy(
                    activeConversationId = null,
                    messages = emptyList(),
                    draftText = "",
                    isSending = false,
                    errorMessage = null,
                    lastFailedPrompt = null
                )
            )
        }
        if (activeId != null) {
            viewModelScope.launch {
                try {
                    chatbotHistoryRepository.deleteConversation(activeId)
                    cloudSyncCoordinator.onChatbotConversationDeleted(activeId)
                } catch (t: Throwable) {
                    Log.w(TAG, "Failed to delete cleared chatbot conversation", t)
                }
            }
        }
    }

    fun dismissChatbotError() {
        _uiState.update { state ->
            state.copy(
                aiChatbot = state.aiChatbot.copy(errorMessage = null)
            )
        }
    }

    // -------------------------------------------------------------------------
    // Language Channels (Canais da Ana)
    // -------------------------------------------------------------------------

    private fun resolveDefaultChannelLanguage(): String {
        val state = _uiState.value
        val (activeSource, activeTarget) = if (state.mode == TranslationMode.TEXT) {
            state.textTranslation.sourceLanguage to state.textTranslation.targetLanguage
        } else {
            state.voiceSourceLanguage to state.voiceTargetLanguage
        }
        val preferredTarget = activeTarget.takeIf {
            it.isNotBlank() &&
                !it.equals("auto", ignoreCase = true) &&
                !it.startsWith("pt", ignoreCase = true)
        }
        if (preferredTarget != null) {
            return ChannelRepository.normalizeChannelLanguage(preferredTarget)
        }
        val preferredSource = activeSource.takeIf {
            it.isNotBlank() &&
                !it.equals("auto", ignoreCase = true) &&
                !it.startsWith("pt", ignoreCase = true)
        }
        if (preferredSource != null) {
            return ChannelRepository.normalizeChannelLanguage(preferredSource)
        }
        return "en-US"
    }

    fun openLanguageChannel(preferredLanguageCode: String? = null) {
        val targetLang = ChannelRepository.normalizeChannelLanguage(
            preferredLanguageCode ?: resolveDefaultChannelLanguage()
        )
        _uiState.update { state ->
            state.copy(
                channel = state.channel.copy(
                    activeChannelLanguage = targetLang,
                    selectedPostId = null,
                    reactionSheetPostId = null,
                    fullscreenCardPostId = null,
                    errorMessage = null,
                    noticeMessage = null
                )
            )
        }

        channelPostsJob?.cancel()
        channelPostsJob = viewModelScope.launch {
            channelRepository.observePosts(targetLang).collect { posts ->
                _uiState.update { state ->
                    val currentSelected = state.channel.selectedPostId
                    val validSelected = if (currentSelected != null && posts.any { it.id == currentSelected }) {
                        currentSelected
                    } else {
                        null
                    }
                    state.copy(
                        channel = state.channel.copy(
                            posts = posts,
                            selectedPostId = validSelected
                        )
                    )
                }
            }
        }

        channelDailySyncJob?.cancel()
        channelDailySyncJob = viewModelScope.launch {
            try {
                channelRepository.ensureStarterPostsIfEmpty(targetLang)
                val todayKey = ChannelRepository.formatDayKey()
                val alreadyGeneratedToday = channelRepository.hasGeneratedForDay(targetLang, todayKey)
                if (!alreadyGeneratedToday && isNetworkAvailable()) {
                    _uiState.update { it.copy(channel = it.channel.copy(isDailySyncRunning = true)) }
                    try {
                        val existingPosts = channelRepository.getPostsOnce(targetLang)
                        val request = buildChannelContentRequest(targetLang, existingPosts)
                        val generated = generateChannelPostInternal(request)
                        channelRepository.insertPost(
                            channelLanguage = targetLang,
                            postType = generated.postType,
                            title = generated.title,
                            payload = generated.payload,
                            caption = generated.caption,
                            mediaSizeLabel = generated.mediaSizeLabel,
                            dayKey = todayKey
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        Log.w(TAG, "Passive daily channel sync skipped for $targetLang", t)
                    } finally {
                        _uiState.update { it.copy(channel = it.channel.copy(isDailySyncRunning = false)) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to initialize language channel $targetLang", t)
            }
        }
    }

    fun selectChannelLanguage(languageCode: String) {
        stopChannelAudioAndSequence()
        _uiState.update { state ->
            state.copy(
                channel = state.channel.copy(
                    showOnlyStarred = false,
                    fullscreenCardPostId = null,
                    activeSequencePostId = null,
                    activeSequenceIndex = -1
                )
            )
        }
        openLanguageChannel(languageCode)
    }

    fun requestNewChannelPost() {
        val currentChannel = _uiState.value.channel
        if (currentChannel.isGenerating) return
        if (!isNetworkAvailable()) {
            _uiState.update { state ->
                state.copy(
                    channel = state.channel.copy(
                        errorMessage = "Você está offline. Conecte-se à internet para pedir uma nova pílula à Ana."
                    )
                )
            }
            return
        }

        val targetLang = currentChannel.activeChannelLanguage
        channelGenerateJob?.cancel()
        channelGenerateJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    channel = state.channel.copy(
                        isGenerating = true,
                        errorMessage = null,
                        noticeMessage = null
                    )
                )
            }
            try {
                val existingPosts = channelRepository.getPostsOnce(targetLang)
                val request = buildChannelContentRequest(targetLang, existingPosts)
                val generated = generateChannelPostInternal(request)
                channelRepository.insertPost(
                    channelLanguage = targetLang,
                    postType = generated.postType,
                    title = generated.title,
                    payload = generated.payload,
                    caption = generated.caption,
                    mediaSizeLabel = generated.mediaSizeLabel,
                    dayKey = ChannelRepository.formatDayKey()
                )
                _uiState.update { state ->
                    state.copy(
                        channel = state.channel.copy(
                            isGenerating = false,
                            noticeMessage = "Nova pílula publicada pela Ana!"
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to generate on-demand channel post for $targetLang", t)
                val msg = if (t is TimeoutCancellationException) {
                    "A Ana demorou para responder. Tente novamente no menu ⋮."
                } else {
                    "Não foi possível gerar uma nova pílula agora. Tente novamente em instantes."
                }
                _uiState.update { state ->
                    state.copy(
                        channel = state.channel.copy(
                            isGenerating = false,
                            errorMessage = msg
                        )
                    )
                }
            }
        }
    }

    private fun buildChannelContentRequest(
        languageCode: String,
        existingPosts: List<ChannelPostItem>
    ): ChannelContentRequest {
        val rotation = listOf(
            ChannelPostType.DIALOGUE_SCENE,
            ChannelPostType.NATURAL_VS_LITERAL,
            ChannelPostType.EXPRESSION_LIST,
            ChannelPostType.VIDEO_PRONUNCIATION,
            ChannelPostType.QUICK_TIP
        )
        val lastType = existingPosts.lastOrNull()?.postType
        val nextType = if (lastType == null) {
            rotation.first()
        } else {
            val idx = rotation.indexOf(lastType)
            rotation[(idx + 1) % rotation.size]
        }
        val lang = AvailableLanguages.find(languageCode)
        return ChannelContentRequest(
            languageCode = lang.code,
            languageDisplayName = lang.displayName,
            preferredType = nextType,
            recentTitles = existingPosts.takeLast(8).map { it.title }.filter { it.isNotBlank() }
        )
    }

    private suspend fun generateChannelPostInternal(
        request: ChannelContentRequest
    ): ChannelGeneratedPost {
        return channelContentGeneratorOverride?.invoke(request)
            ?: channelContentGenerator.generatePost(request)
    }

    fun selectChannelPost(postId: Long?) {
        _uiState.update { state ->
            state.copy(
                channel = state.channel.copy(selectedPostId = postId)
            )
        }
    }

    fun openChannelReactionSheet(postId: Long?) {
        _uiState.update { state ->
            state.copy(
                channel = state.channel.copy(reactionSheetPostId = postId)
            )
        }
    }

    fun toggleChannelReaction(postId: Long, emoji: String) {
        val currentPost = _uiState.value.channel.posts.firstOrNull { it.id == postId }
        val nextEmoji = if (currentPost?.userReactionEmoji == emoji) null else emoji
        _uiState.update { state ->
            state.copy(
                channel = state.channel.copy(selectedPostId = null)
            )
        }
        viewModelScope.launch {
            channelRepository.setReaction(postId, nextEmoji)
        }
    }

    fun toggleChannelPostStarred(postId: Long) {
        val currentPost = _uiState.value.channel.posts.firstOrNull { it.id == postId } ?: return
        val nextStarred = !currentPost.isStarred
        _uiState.update { state ->
            state.copy(
                channel = state.channel.copy(
                    selectedPostId = null,
                    noticeMessage = if (nextStarred) "Aviso salvo ★" else "Removido dos salvos"
                )
            )
        }
        viewModelScope.launch {
            channelRepository.setStarred(postId, nextStarred)
        }
    }

    fun openChannelFullscreenCard(postId: Long?) {
        _uiState.update { state ->
            state.copy(
                channel = state.channel.copy(fullscreenCardPostId = postId)
            )
        }
    }

    fun toggleChannelFilterStarred() {
        _uiState.update { state ->
            state.copy(
                channel = state.channel.copy(
                    showOnlyStarred = !state.channel.showOnlyStarred,
                    selectedPostId = null
                )
            )
        }
    }

    fun dismissChannelError() {
        _uiState.update { state ->
            state.copy(channel = state.channel.copy(errorMessage = null))
        }
    }

    fun dismissChannelNotice() {
        _uiState.update { state ->
            state.copy(channel = state.channel.copy(noticeMessage = null))
        }
    }

    fun saveChannelPostToDictionary(post: ChannelPostItem) {
        val entries = post.allDictionaryEntries()
        if (entries.isEmpty()) {
            _uiState.update { state ->
                state.copy(
                    channel = state.channel.copy(
                        selectedPostId = null,
                        noticeMessage = "Nenhuma frase disponível para salvar neste aviso."
                    )
                )
            }
            return
        }
        val addedSignatures = entries.map { entry ->
            dictionaryPairSignature(entry.portugueseMeaning, entry.targetPhrase)
        }.toSet()
        _uiState.update { state ->
            state.copy(
                dictionaryPhraseSignatures = state.dictionaryPhraseSignatures + addedSignatures,
                channel = state.channel.copy(selectedPostId = null)
            )
        }
        viewModelScope.launch {
            var insertedCount = 0
            entries.forEach { entry ->
                val newId = customDictionaryRepository.addPhraseIfNotExists(
                    originalText = entry.portugueseMeaning,
                    translatedText = entry.targetPhrase,
                    pronunciation = entry.phoneticGuide.ifBlank { null },
                    sourceLanguage = "pt-BR",
                    targetLanguage = post.channelLanguage
                )
                if (newId > 0L) {
                    insertedCount++
                    customDictionaryRepository.getByIdOnce(newId)?.let { created ->
                        cloudSyncCoordinator.onDictionaryPhraseAdded(created)
                    }
                }
            }
            val notice = when {
                insertedCount > 1 -> "$insertedCount frases salvas no Dicionário!"
                insertedCount == 1 -> "Frase salva no Dicionário!"
                else -> "Salvo! Frases já estão no Dicionário."
            }
            _uiState.update { state ->
                state.copy(channel = state.channel.copy(noticeMessage = notice))
            }
        }
    }

    fun speakChannelPhrase(phraseKey: String, text: String, languageCode: String) {
        if (text.isBlank()) return
        channelDrillJob?.cancel()
        channelDrillJob = null
        _uiState.update { state ->
            state.copy(
                channel = state.channel.copy(
                    activeSequencePostId = null,
                    activeSequenceIndex = -1
                )
            )
        }
        chatbotVoicePlayer.togglePlayback(
            messageId = "${CHANNEL_PHRASE_AUDIO_PREFIX}$phraseKey",
            rawMarkdownText = text,
            languageCode = languageCode
        )
    }

    fun toggleSpeakChannelPost(post: ChannelPostItem) {
        channelDrillJob?.cancel()
        channelDrillJob = null
        _uiState.update { state ->
            state.copy(
                channel = state.channel.copy(
                    activeSequencePostId = null,
                    activeSequenceIndex = -1
                )
            )
        }
        val spokenText = post.buildSpokenTargetText().ifBlank { post.title }
        if (spokenText.isBlank()) return
        chatbotVoicePlayer.togglePlayback(
            messageId = "${CHANNEL_POST_AUDIO_PREFIX}${post.id}",
            rawMarkdownText = spokenText,
            languageCode = post.channelLanguage
        )
    }

    fun toggleSpeakChannelSequence(post: ChannelPostItem) {
        if (_uiState.value.channel.activeSequencePostId == post.id) {
            stopChannelAudioAndSequence()
            return
        }
        val phrases = post.sequencePhrases()
        if (phrases.isEmpty()) {
            toggleSpeakChannelPost(post)
            return
        }
        stopChannelAudioAndSequence()
        channelDrillJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    channel = state.channel.copy(
                        activeSequencePostId = post.id,
                        activeSequenceIndex = 0
                    )
                )
            }
            try {
                phrases.forEachIndexed { index, phrase ->
                    _uiState.update { state ->
                        state.copy(
                            channel = state.channel.copy(
                                activeSequencePostId = post.id,
                                activeSequenceIndex = index
                            )
                        )
                    }
                    val msgId = "${CHANNEL_SEQ_AUDIO_PREFIX}${post.id}_$index"
                    chatbotVoicePlayer.togglePlayback(
                        messageId = msgId,
                        rawMarkdownText = phrase,
                        languageCode = post.channelLanguage
                    )
                    // Wait until playback starts or completes (bounded per phrase so UI never stalls)
                    val startedWaitStart = SystemClock.elapsedRealtime()
                    while (SystemClock.elapsedRealtime() - startedWaitStart < 1500L) {
                        val a = chatbotVoicePlayer.audioState.value
                        if (a.playingMessageId == msgId || a.synthesizingMessageId == msgId) break
                        delay(50L)
                    }
                    val playWaitStart = SystemClock.elapsedRealtime()
                    while (SystemClock.elapsedRealtime() - playWaitStart < 9000L) {
                        val a = chatbotVoicePlayer.audioState.value
                        if (a.playingMessageId != msgId && a.synthesizingMessageId != msgId) break
                        delay(100L)
                    }
                    delay(260L)
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _uiState.update { state ->
                    state.copy(
                        channel = state.channel.copy(
                            activeSequencePostId = null,
                            activeSequenceIndex = -1
                        )
                    )
                }
            }
        }
    }

    fun startPracticeWithAnaFromChannel(post: ChannelPostItem) {
        stopChannelAudioAndSequence()
        startNewChatbotConversation()
        sendChatbotMessage(post.buildPracticePrompt(), clearDraft = true)
    }

    private fun stopChannelVoiceIfChannelActive() {
        val audio = chatbotVoicePlayer.audioState.value
        val activeId = audio.playingMessageId ?: audio.synthesizingMessageId
        if (activeId != null && (
                activeId.startsWith(CHANNEL_POST_AUDIO_PREFIX) ||
                    activeId.startsWith(CHANNEL_PHRASE_AUDIO_PREFIX) ||
                    activeId.startsWith(CHANNEL_SEQ_AUDIO_PREFIX)
                )
        ) {
            chatbotVoicePlayer.stop()
        }
    }

    private fun stopChannelAudioAndSequence() {
        channelDrillJob?.cancel()
        channelDrillJob = null
        stopChannelVoiceIfChannelActive()
        _uiState.update { state ->
            state.copy(
                channel = state.channel.copy(
                    activeSequencePostId = null,
                    activeSequenceIndex = -1
                )
            )
        }
    }

    fun onChannelDismissed() {
        stopChannelAudioAndSequence()
        _uiState.update { state ->
            state.copy(
                channel = state.channel.copy(
                    selectedPostId = null,
                    reactionSheetPostId = null,
                    fullscreenCardPostId = null,
                    audioFallbackNotice = null
                )
            )
        }
    }

    // =========================================================================
    // Canal Aprender (LearnBottomSheet) — Phase 2
    // =========================================================================

    fun openLearnChannel() {
        val nativeLang = learnPreferences.nativeLanguage
        val targetLang = learnPreferences.targetLanguage
        val level = learnPreferences.cefrLevel
        val theme = learnPreferences.getThemeConfig()
        val todayKey = LearnEditionSlot.formatDayKey()

        _uiState.update { state ->
            state.copy(
                learn = state.learn.copy(
                    nativeLanguage = nativeLang,
                    targetLanguage = targetLang,
                    cefrLevel = level,
                    themeConfig = theme,
                    errorMessage = null,
                    dailyGenerationsUsed = learnPreferences.getDailyFeedGenerationsUsed(todayKey)
                )
            )
        }

        learnFeedJob?.cancel()
        learnFeedJob = viewModelScope.launch {
            learnFeedRepository.observeFeed(nativeLang, targetLang).collect { items ->
                _uiState.update { state ->
                    state.copy(
                        learn = state.learn.copy(
                            feedItems = items,
                            savedCount = items.count { it.isSaved }
                        )
                    )
                }
            }
        }

        learnSyncJob?.cancel()
        learnSyncJob = viewModelScope.launch {
            _uiState.update { it.copy(learn = it.learn.copy(isSyncingEdition = true)) }
            try {
                val outcome = learnEditionOrchestrator.ensureEditionForCurrentSlot(forceNewEdition = false)
                val usedNow = learnPreferences.getDailyFeedGenerationsUsed(LearnEditionSlot.formatDayKey())
                _uiState.update { state ->
                    val notice = when (outcome) {
                        is LearnEditionSyncOutcome.Generated -> "Nova edição publicada pela Ana!"
                        is LearnEditionSyncOutcome.SeededOfflineStarter -> "Edição offline carregada para começar."
                        else -> state.learn.noticeMessage
                    }
                    state.copy(
                        learn = state.learn.copy(
                            isSyncingEdition = false,
                            dailyGenerationsUsed = usedNow,
                            noticeMessage = notice
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Learn channel initial sync failed", t)
                _uiState.update { it.copy(learn = it.learn.copy(isSyncingEdition = false)) }
            }
        }
    }

    fun refreshLearnEdition() {
        val current = _uiState.value.learn
        if (current.isManualRefreshing || current.isSyncingEdition) return
        if (!isNetworkAvailable()) {
            _uiState.update { state ->
                state.copy(
                    learn = state.learn.copy(
                        errorMessage = "Você está offline. Conecte-se à internet para pedir uma nova edição à Ana."
                    )
                )
            }
            return
        }

        learnSyncJob?.cancel()
        learnSyncJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    learn = it.learn.copy(
                        isManualRefreshing = true,
                        errorMessage = null,
                        noticeMessage = null
                    )
                )
            }
            try {
                val outcome = learnEditionOrchestrator.ensureEditionForCurrentSlot(forceNewEdition = true)
                val usedNow = learnPreferences.getDailyFeedGenerationsUsed(LearnEditionSlot.formatDayKey())
                _uiState.update { state ->
                    when (outcome) {
                        is LearnEditionSyncOutcome.Generated -> state.copy(
                            learn = state.learn.copy(
                                isManualRefreshing = false,
                                dailyGenerationsUsed = usedNow,
                                noticeMessage = "Nova edição da Ana: ${outcome.topicTitle}"
                            )
                        )
                        LearnEditionSyncOutcome.DailyQuotaReached -> state.copy(
                            learn = state.learn.copy(
                                isManualRefreshing = false,
                                dailyGenerationsUsed = usedNow,
                                errorMessage = "Limite diário de ${LearnPreferences.MAX_DAILY_FEED_GENERATIONS} edições atingido. Volte amanhã!"
                            )
                        )
                        LearnEditionSyncOutcome.OfflineCacheOnly -> state.copy(
                            learn = state.learn.copy(
                                isManualRefreshing = false,
                                errorMessage = "Sem conexão no momento. Exibindo edições em cache."
                            )
                        )
                        is LearnEditionSyncOutcome.Failed -> state.copy(
                            learn = state.learn.copy(
                                isManualRefreshing = false,
                                errorMessage = "Não foi possível gerar uma nova edição agora. Tente novamente em instantes."
                            )
                        )
                        else -> state.copy(
                            learn = state.learn.copy(
                                isManualRefreshing = false,
                                dailyGenerationsUsed = usedNow
                            )
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Manual learn refresh failed", t)
                _uiState.update {
                    it.copy(
                        learn = it.learn.copy(
                            isManualRefreshing = false,
                            errorMessage = "Não foi possível atualizar agora. Tente novamente."
                        )
                    )
                }
            }
        }
    }

    fun selectLearnLanguageAndLevel(nativeLanguage: String, targetLanguage: String, level: LearnLevel) {
        stopLearnAudioAndSequence()
        learnPreferences.nativeLanguage = nativeLanguage
        learnPreferences.targetLanguage = targetLanguage
        learnPreferences.cefrLevel = level
        _uiState.update { state ->
            state.copy(
                learn = state.learn.copy(
                    nativeLanguage = nativeLanguage,
                    targetLanguage = targetLanguage,
                    cefrLevel = level,
                    showOnlySaved = false,
                    isSearchActive = false,
                    searchQuery = "",
                    lightboxTarget = null,
                    errorMessage = null,
                    noticeMessage = null
                )
            )
        }
        openLearnChannel()
    }

    fun toggleLearnSearch() {
        _uiState.update { state ->
            val nextActive = !state.learn.isSearchActive
            state.copy(
                learn = state.learn.copy(
                    isSearchActive = nextActive,
                    searchQuery = if (nextActive) state.learn.searchQuery else ""
                )
            )
        }
    }

    fun updateLearnSearchQuery(query: String) {
        _uiState.update { state ->
            state.copy(learn = state.learn.copy(searchQuery = query))
        }
    }

    fun toggleLearnSavedFilter() {
        _uiState.update { state ->
            state.copy(learn = state.learn.copy(showOnlySaved = !state.learn.showOnlySaved))
        }
    }

    fun toggleSaveLearnItem(itemId: Long) {
        val current = _uiState.value.learn.feedItems.firstOrNull { it.id == itemId } ?: return
        val nextSaved = !current.isSaved
        _uiState.update { state ->
            state.copy(
                learn = state.learn.copy(
                    noticeMessage = if (nextSaved) "Mensagem salva permanentemente ★" else "Removida das salvas"
                )
            )
        }
        viewModelScope.launch {
            learnFeedRepository.setSaved(itemId, nextSaved)
        }
    }

    fun answerLearnQuiz(itemId: Long, selectedIndex: Int) {
        viewModelScope.launch {
            learnFeedRepository.recordQuizSelection(itemId, selectedIndex)
        }
    }

    fun clearLearnConversation(keepSaved: Boolean) {
        stopLearnAudioAndSequence()
        val nativeLang = _uiState.value.learn.nativeLanguage
        val targetLang = _uiState.value.learn.targetLanguage
        viewModelScope.launch {
            learnFeedRepository.clearConversation(
                nativeLanguage = nativeLang,
                targetLanguage = targetLang,
                keepSaved = keepSaved
            )
            _uiState.update { state ->
                state.copy(
                    learn = state.learn.copy(
                        noticeMessage = if (keepSaved) {
                            "Conversa limpa mantendo suas mensagens salvas."
                        } else {
                            "Conversa do canal limpa."
                        }
                    )
                )
            }
        }
    }

    fun recoverLearnItemMedia(item: LearnFeedItem) {
        if (item.id in _uiState.value.learn.recoveringItemIds) return
        if (!isNetworkAvailable()) {
            _uiState.update { state ->
                state.copy(
                    learn = state.learn.copy(
                        noticeMessage = "Conecte-se à internet para recuperar a imagem."
                    )
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(learn = state.learn.copy(recoveringItemIds = state.learn.recoveringItemIds + item.id))
            }
            try {
                val recovered = learnEditionOrchestrator.recoverMediaForItem(item.id)
                _uiState.update { state ->
                    state.copy(
                        learn = state.learn.copy(
                            recoveringItemIds = state.learn.recoveringItemIds - item.id,
                            noticeMessage = if (recovered) "Mídia recuperada com sucesso!" else "Não foi possível recuperar a mídia agora."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                _uiState.update { state ->
                    state.copy(learn = state.learn.copy(recoveringItemIds = state.learn.recoveringItemIds - item.id))
                }
            }
        }
    }

    fun openLearnLightbox(target: LearnLightboxTarget?) {
        _uiState.update { state ->
            state.copy(learn = state.learn.copy(lightboxTarget = target))
        }
    }

    fun speakLearnPhrase(phraseKey: String, text: String, languageCode: String) {
        if (text.isBlank()) return
        learnSequenceJob?.cancel()
        learnSequenceJob = null
        _uiState.update { state ->
            state.copy(
                learn = state.learn.copy(
                    activeSequenceItemId = null,
                    activeSequenceIndex = -1
                )
            )
        }
        chatbotVoicePlayer.togglePlayback(
            messageId = "${LEARN_PHRASE_AUDIO_PREFIX}$phraseKey",
            rawMarkdownText = text,
            languageCode = languageCode
        )
    }

    fun toggleSpeakLearnItem(item: LearnFeedItem) {
        learnSequenceJob?.cancel()
        learnSequenceJob = null
        _uiState.update { state ->
            state.copy(
                learn = state.learn.copy(
                    activeSequenceItemId = null,
                    activeSequenceIndex = -1
                )
            )
        }
        val spokenText = buildString {
            if (item.payload.targetPhrase.isNotBlank()) append(item.payload.targetPhrase.trim())
            if (item.payload.exampleTarget.isNotBlank() &&
                !item.payload.exampleTarget.equals(item.payload.targetPhrase, ignoreCase = true)
            ) {
                if (isNotEmpty()) append(". ")
                append(item.payload.exampleTarget.trim())
            }
            if (isEmpty()) {
                val seq = extractLearnSequencePhrases(item)
                if (seq.isNotEmpty()) append(seq.first())
            }
        }
        if (spokenText.isBlank()) return
        chatbotVoicePlayer.togglePlayback(
            messageId = "${LEARN_ITEM_AUDIO_PREFIX}${item.id}",
            rawMarkdownText = spokenText,
            languageCode = item.targetLanguage
        )
    }

    fun toggleSpeakLearnSequence(item: LearnFeedItem) {
        if (_uiState.value.learn.activeSequenceItemId == item.id) {
            stopLearnAudioAndSequence()
            return
        }
        val phrases = extractLearnSequencePhrases(item)
        if (phrases.isEmpty()) {
            toggleSpeakLearnItem(item)
            return
        }
        stopLearnAudioAndSequence()
        learnSequenceJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    learn = state.learn.copy(
                        activeSequenceItemId = item.id,
                        activeSequenceIndex = 0
                    )
                )
            }
            try {
                phrases.forEachIndexed { index, phrase ->
                    _uiState.update { state ->
                        state.copy(
                            learn = state.learn.copy(
                                activeSequenceItemId = item.id,
                                activeSequenceIndex = index
                            )
                        )
                    }
                    val msgId = "${LEARN_SEQ_AUDIO_PREFIX}${item.id}_$index"
                    chatbotVoicePlayer.togglePlayback(
                        messageId = msgId,
                        rawMarkdownText = phrase,
                        languageCode = item.targetLanguage
                    )
                    val startWait = SystemClock.elapsedRealtime()
                    while (SystemClock.elapsedRealtime() - startWait < 1500L) {
                        val a = chatbotVoicePlayer.audioState.value
                        if (a.playingMessageId == msgId || a.synthesizingMessageId == msgId) break
                        delay(50L)
                    }
                    val playWait = SystemClock.elapsedRealtime()
                    while (SystemClock.elapsedRealtime() - playWait < 9000L) {
                        val a = chatbotVoicePlayer.audioState.value
                        if (a.playingMessageId != msgId && a.synthesizingMessageId != msgId) break
                        delay(100L)
                    }
                    delay(260L)
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _uiState.update { state ->
                    state.copy(
                        learn = state.learn.copy(
                            activeSequenceItemId = null,
                            activeSequenceIndex = -1
                        )
                    )
                }
            }
        }
    }

    fun startPracticeWithAnaFromLearn(item: LearnFeedItem) {
        stopLearnAudioAndSequence()
        val targetName = AvailableLanguages.find(item.targetLanguage).displayName
        val focusPhrase = item.payload.targetPhrase.ifBlank {
            extractLearnSequencePhrases(item).firstOrNull().orEmpty()
        }
        val prompt = buildString {
            append("Ana, quero praticar o conteúdo do Canal Aprender de ")
            append(targetName)
            append(" (nível ")
            append(item.cefrLevel.cefrBadge)
            append("): \"")
            append(item.payload.headline)
            append("\".")
            if (focusPhrase.isNotBlank()) {
                append(" Frase-chave: \"")
                append(focusPhrase)
                append("\".")
            }
            append(" Vamos simular um diálogo curto em que você inicia a conversa em ")
            append(targetName)
            append(" e me corrige com naturalidade?")
        }
        startNewChatbotConversation()
        sendChatbotMessage(prompt, clearDraft = true)
    }

    fun dismissLearnError() {
        _uiState.update { state ->
            state.copy(learn = state.learn.copy(errorMessage = null))
        }
    }

    fun dismissLearnNotice() {
        _uiState.update { state ->
            state.copy(learn = state.learn.copy(noticeMessage = null))
        }
    }

    private fun stopLearnVoiceIfActive() {
        val audio = chatbotVoicePlayer.audioState.value
        val activeId = audio.playingMessageId ?: audio.synthesizingMessageId
        if (activeId != null && (
                activeId.startsWith(LEARN_ITEM_AUDIO_PREFIX) ||
                    activeId.startsWith(LEARN_PHRASE_AUDIO_PREFIX) ||
                    activeId.startsWith(LEARN_SEQ_AUDIO_PREFIX)
                )
        ) {
            chatbotVoicePlayer.stop()
        }
    }

    private fun stopLearnAudioAndSequence() {
        learnSequenceJob?.cancel()
        learnSequenceJob = null
        stopLearnVoiceIfActive()
        _uiState.update { state ->
            state.copy(
                learn = state.learn.copy(
                    activeSequenceItemId = null,
                    activeSequenceIndex = -1
                )
            )
        }
    }

    fun onLearnDismissed() {
        stopLearnAudioAndSequence()
        _uiState.update { state ->
            state.copy(
                learn = state.learn.copy(
                    lightboxTarget = null,
                    isSearchActive = false,
                    searchQuery = "",
                    audioFallbackNotice = null
                )
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        textTranslationJob?.cancel()
        naturalizationJob?.cancel()
        imageTranslationJob?.cancel()
        aiChatbotJob?.cancel()
        channelPostsJob?.cancel()
        channelDailySyncJob?.cancel()
        channelGenerateJob?.cancel()
        channelDrillJob?.cancel()
        learnFeedJob?.cancel()
        learnSyncJob?.cancel()
        learnSequenceJob?.cancel()
        chatReviewJob?.cancel()
        chatbotReviewJob?.cancel()
        chatbotLangDetectJob?.cancel()
        liveVoiceTranslationJob?.cancel()
        finalVoiceTranslationJob?.cancel()
        autoCollapseJob?.cancel()
        demoTurnJob?.cancel()
        geminiInputDetectJob?.cancel()
        resumeSpeechAfterTtsJob?.cancel()
        batchSyncJob?.cancel()
        dictionaryTranslationJob?.cancel()
        pronunciationJobs.values.forEach { it.cancel() }
        pronunciationJobs.clear()
        inFlightPronunciationIds.clear()
        autoAttemptedPronunciationIds.clear()
        networkCallback?.let { cb ->
            try {
                val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.unregisterNetworkCallback(cb)
            } catch (_: Throwable) {
            }
            networkCallback = null
        }
        speechRecognizerManager.destroy()
        shortAudioClipRecorder.release()
        shortAudioClipPlayer.stop()
        chatbotVoicePlayer.release()
        audioCoordinator.shutdown()
        recorder.release()
        player.release()
        liveClient.release()
        mlKitManager.close()
        mlKitTextRecognizerManager.close()
        languageDetectionManager.close()
        audioFocusHelper.release()
    }
}
