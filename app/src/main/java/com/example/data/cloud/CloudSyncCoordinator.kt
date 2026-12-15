package com.example.data.cloud

import android.content.Context
import android.util.Log
import com.example.data.ai.ChatbotMessage
import com.example.data.local.ChatbotHistoryRepository
import com.example.data.local.ChatbotMessageEntity
import com.example.data.local.CustomDictionaryEntity
import com.example.data.local.CustomDictionaryRepository
import com.example.data.local.TranslationHistoryRepository
import com.example.data.model.TranslationItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class CloudSyncCoordinator internal constructor(
    context: Context,
    private val scope: CoroutineScope,
    private val authGateway: CloudAuthGateway,
    private val firestoreRepo: CloudSyncStore,
    private val historyRepository: TranslationHistoryRepository,
    private val customDictionaryRepository: CustomDictionaryRepository,
    private val chatbotHistoryRepository: ChatbotHistoryRepository,
    private val readLocalPreferences: () -> UserPreferencesDoc,
    private val applyRemotePreferences: suspend (UserPreferencesDoc) -> Unit,
    private val onConversationUpdatedFromCloud: suspend (localConversationId: Long) -> Unit,
    private val isNetworkAvailable: () -> Boolean
) {
    constructor(
        context: Context,
        scope: CoroutineScope,
        authManager: GoogleAuthManager,
        firestoreRepo: FirestoreSyncRepository,
        historyRepository: TranslationHistoryRepository,
        customDictionaryRepository: CustomDictionaryRepository,
        chatbotHistoryRepository: ChatbotHistoryRepository,
        readLocalPreferences: () -> UserPreferencesDoc,
        applyRemotePreferences: suspend (UserPreferencesDoc) -> Unit,
        onConversationUpdatedFromCloud: suspend (localConversationId: Long) -> Unit,
        isNetworkAvailable: () -> Boolean
    ) : this(
        context = context,
        scope = scope,
        authGateway = authManager,
        firestoreRepo = firestoreRepo,
        historyRepository = historyRepository,
        customDictionaryRepository = customDictionaryRepository,
        chatbotHistoryRepository = chatbotHistoryRepository,
        readLocalPreferences = readLocalPreferences,
        applyRemotePreferences = applyRemotePreferences,
        onConversationUpdatedFromCloud = onConversationUpdatedFromCloud,
        isNetworkAvailable = isNetworkAvailable
    )

    private val appContext: Context = context.applicationContext ?: context
    private val syncPrefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _accountState = MutableStateFlow(AccountSyncUiState())
    val accountState: StateFlow<AccountSyncUiState> = _accountState.asStateFlow()

    @Volatile
    private var activeUid: String? = null

    @Volatile
    private var isApplyingRemotePrefs: Boolean = false

    private var syncSessionJob: Job? = null
    private var prefsDebounceJob: Job? = null
    private val mergeMutex = Mutex()
    private val prefsWriteMutex = Mutex()
    private var lastPrefsWriteElapsedMs: Long = 0L

    private val savedDocWriteMutexes = ConcurrentHashMap<String, Mutex>()
    private val lastSavedDocWriteElapsedMs = ConcurrentHashMap<String, Long>()

    private val channelErrors = ConcurrentHashMap<String, String>()
    private val activeInitialSyncChannels = ConcurrentHashMap.newKeySet<String>()

    private val knownRemoteSavedIds = ConcurrentHashMap.newKeySet<String>()
    private val pendingSavedUploads = ConcurrentHashMap.newKeySet<String>()
    private val pendingSavedDeletes = ConcurrentHashMap.newKeySet<String>()

    private val knownRemoteDictIds = ConcurrentHashMap.newKeySet<String>()
    private val pendingDictUploads = ConcurrentHashMap.newKeySet<String>()
    private val pendingDictDeletes = ConcurrentHashMap.newKeySet<String>()

    private val knownRemoteConvIds = ConcurrentHashMap.newKeySet<String>()
    private val pendingConvUploads = ConcurrentHashMap.newKeySet<String>()
    private val pendingConvDeletes = ConcurrentHashMap.newKeySet<String>()
    private val remoteConvVersions = ConcurrentHashMap<String, String>()
    private val knownRemoteMsgIds = ConcurrentHashMap<String, Set<String>>()

    companion object {
        private const val TAG = "CloudSyncCoordinator"
        private const val PREFS_NAME = "vozviva_cloud_sync_map"
        private const val KEY_CONV_SYNC_PREFIX = "conv_sync_"
        private const val KEY_CONV_LOCAL_PREFIX = "conv_local_"
        private const val KEY_CONFIRMED_SAVED_PREFIX = "confirmed_saved_"
        private const val KEY_CONFIRMED_DICT_PREFIX = "confirmed_dict_"
        private const val KEY_CONFIRMED_CONV_PREFIX = "confirmed_conv_"
        private const val KEY_LOCAL_PREFS_UPDATED_AT = "local_prefs_updated_at"
        private const val KEY_LAST_SYNCED_PREFIX = "last_synced_at_"
        private const val PREFS_DEBOUNCE_MS = 1250L
        private const val MIN_PREFS_WRITE_INTERVAL_MS = 1250L
        private const val MIN_SAVED_WRITE_INTERVAL_MS = 1200L

        private const val CH_PROFILE = "profile"
        private const val CH_SAVED = "saved"
        private const val CH_DICTIONARY = "dictionary"
        private const val CH_CONVERSATIONS = "conversations"
        private const val CH_PREFERENCES = "preferences"
    }

    fun start() {
        scope.launch {
            authGateway.observeCloudAuthState()
                .catch { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "Auth state observation terminated", error)
                }
                .collect { user ->
                    if (user == null) {
                        handleSignedOutState()
                    } else {
                        handleSignedInState(user)
                    }
                }
        }
    }

    fun attemptSilentSignIn() {
        if (activeUid != null) return
        scope.launch(Dispatchers.IO) {
            try {
                authGateway.attemptSilentCloudAutoSignIn()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Silent sign-in skipped", t)
            }
        }
    }

    fun signInWithGoogle(activityContext: Context) {
        if (_accountState.value.isAuthBusy) return
        _accountState.update {
            it.copy(
                isAuthBusy = true,
                authErrorMessage = null,
                syncErrorMessage = null
            )
        }
        scope.launch {
            when (val outcome = authGateway.signInWithGoogleCloud(activityContext)) {
                is CloudSignInResult.Success -> {
                    val user = outcome.user
                    _accountState.update {
                        it.copy(
                            isSignedIn = true,
                            userId = user.uid,
                            displayName = user.displayName,
                            email = user.email,
                            isAuthBusy = false,
                            authErrorMessage = null
                        )
                    }
                    if (activeUid != user.uid) {
                        handleSignedInState(user)
                    }
                }

                CloudSignInResult.Cancelled -> {
                    _accountState.update {
                        it.copy(
                            isAuthBusy = false,
                            authErrorMessage = null
                        )
                    }
                }

                is CloudSignInResult.Error -> {
                    _accountState.update {
                        it.copy(
                            isAuthBusy = false,
                            authErrorMessage = outcome.message
                        )
                    }
                }
            }
        }
    }

    fun signOut() {
        if (_accountState.value.isAuthBusy) return
        val uidToClear = activeUid
        _accountState.update {
            it.copy(
                isAuthBusy = true,
                authErrorMessage = null,
                syncErrorMessage = null
            )
        }
        scope.launch {
            authGateway.signOutCloud {
                stopSyncSessionAndWait()
                if (uidToClear != null) {
                    clearConfirmedSetsForUser(uidToClear)
                }
            }
            handleSignedOutState()
        }
    }

    suspend fun signOutBlockingBeforeLocalClear() {
        val uidToClear = activeUid
        withContext(NonCancellable) {
            authGateway.signOutCloud {
                stopSyncSessionAndWait()
                if (uidToClear != null) {
                    clearConfirmedSetsForUser(uidToClear)
                }
            }
            handleSignedOutState()
        }
    }

    fun syncNow() {
        val user = authGateway.getCurrentCloudUser() ?: return
        scope.launch {
            startSyncSessionForUser(user, forceRestart = true)
        }
    }

    fun dismissErrors() {
        channelErrors.clear()
        _accountState.update {
            it.copy(
                authErrorMessage = null,
                syncErrorMessage = null,
                accountActionNotice = null
            )
        }
    }

    fun deleteAccountAndAllData(
        activityContext: Context,
        wipeAllLocalData: suspend () -> Unit
    ) {
        if (_accountState.value.isAuthBusy) return
        if (!isNetworkAvailable()) {
            _accountState.update {
                it.copy(
                    authErrorMessage = appContext.getString(com.example.R.string.account_delete_offline_error),
                    accountActionNotice = null
                )
            }
            return
        }

        _accountState.update {
            it.copy(
                isAuthBusy = true,
                authErrorMessage = null,
                syncErrorMessage = null,
                accountActionNotice = null
            )
        }

        scope.launch {
            val outcome = authGateway.deleteCurrentCloudAccount(activityContext) { uid ->
                stopSyncSessionAndWait()
                firestoreRepo.deleteAllUserData(uid).getOrThrow()
                clearConfirmedSetsForUser(uid)
            }

            when (outcome) {
                AccountDeleteOutcome.Success -> {
                    syncPrefs.edit().clear().apply()
                    withContext(NonCancellable) {
                        wipeAllLocalData()
                    }
                    handleSignedOutState()
                    _accountState.update {
                        it.copy(
                            accountActionNotice = appContext.getString(com.example.R.string.account_delete_success_notice)
                        )
                    }
                }

                AccountDeleteOutcome.Cancelled -> {
                    _accountState.update { it.copy(isAuthBusy = false) }
                    authGateway.getCurrentCloudUser()?.let { user ->
                        if (syncSessionJob?.isActive != true) {
                            startSyncSessionForUser(user, forceRestart = true)
                        }
                    }
                }

                is AccountDeleteOutcome.Error -> {
                    _accountState.update {
                        it.copy(
                            isAuthBusy = false,
                            authErrorMessage = outcome.message
                        )
                    }
                    authGateway.getCurrentCloudUser()?.let { user ->
                        if (syncSessionJob?.isActive != true) {
                            startSyncSessionForUser(user, forceRestart = true)
                        }
                    }
                }
            }
        }
    }

    private suspend fun handleSignedOutState() {
        stopSyncSessionAndWait()
        activeUid = null
        clearInMemoryTracking()
        _accountState.update { current ->
            AccountSyncUiState(
                isSignedIn = false,
                userId = null,
                displayName = null,
                email = null,
                isAuthBusy = false,
                isSyncing = false,
                authErrorMessage = current.authErrorMessage,
                syncErrorMessage = null,
                lastSyncedAtMs = null
            )
        }
    }

    private suspend fun handleSignedInState(user: CloudAuthUser) {
        if (activeUid == user.uid && syncSessionJob?.isActive == true) {
            _accountState.update {
                it.copy(
                    isSignedIn = true,
                    userId = user.uid,
                    displayName = user.displayName,
                    email = user.email,
                    isAuthBusy = false,
                    authErrorMessage = null
                )
            }
            return
        }
        startSyncSessionForUser(user, forceRestart = true)
    }

    private suspend fun startSyncSessionForUser(user: CloudAuthUser, forceRestart: Boolean) {
        if (forceRestart) {
            stopSyncSessionAndWait()
            clearInMemoryTracking()
        }
        activeUid = user.uid
        activeInitialSyncChannels.clear()
        activeInitialSyncChannels.addAll(
            listOf(CH_SAVED, CH_DICTIONARY, CH_CONVERSATIONS, CH_PREFERENCES)
        )
        val lastSavedSync = getLastSyncedAtMs(user.uid).takeIf { it > 0L }
        _accountState.update {
            it.copy(
                isSignedIn = true,
                userId = user.uid,
                displayName = user.displayName,
                email = user.email,
                isAuthBusy = false,
                isSyncing = true,
                authErrorMessage = null,
                syncErrorMessage = null,
                lastSyncedAtMs = lastSavedSync
            )
        }

        val uid = user.uid
        val sessionJob = scope.launch(Dispatchers.IO) {
            supervisorScope {
                launch {
                    firestoreRepo.ensureUserProfile(uid, user.displayName, user.email)
                        .onSuccess {
                            if (activeUid == uid) {
                                channelErrors.remove(CH_PROFILE)
                                refreshAccountSyncFlags(uid)
                            }
                        }
                        .onFailure { err ->
                            Log.w(TAG, "ensureUserProfile failed", err)
                            markChannelError(uid, CH_PROFILE, err, finishedInitialSync = false)
                        }
                }

                launch { observeAndSyncSavedTranslations(uid) }
                launch { observeAndSyncDictionary(uid) }
                launch { observeAndSyncConversations(uid) }
                launch { observeAndSyncPreferences(uid) }
            }
        }
        syncSessionJob = sessionJob
    }

    private suspend fun stopSyncSessionAndWait() {
        prefsDebounceJob?.cancel()
        prefsDebounceJob = null
        val job = syncSessionJob
        syncSessionJob = null
        if (job != null) {
            try {
                job.cancelAndJoin()
            } catch (_: CancellationException) {
            }
        }
    }

    private fun clearInMemoryTracking() {
        channelErrors.clear()
        activeInitialSyncChannels.clear()
        knownRemoteSavedIds.clear()
        pendingSavedUploads.clear()
        pendingSavedDeletes.clear()
        savedDocWriteMutexes.clear()
        lastSavedDocWriteElapsedMs.clear()
        lastPrefsWriteElapsedMs = 0L
        knownRemoteDictIds.clear()
        pendingDictUploads.clear()
        pendingDictDeletes.clear()
        knownRemoteConvIds.clear()
        pendingConvUploads.clear()
        pendingConvDeletes.clear()
        remoteConvVersions.clear()
        knownRemoteMsgIds.clear()
    }

    // --- Saved Translations Sync ---

    private suspend fun observeAndSyncSavedTranslations(uid: String) {
        var initialEmissionHandled = false
        firestoreRepo.observeSavedTranslations(uid)
            .catch { err ->
                if (err is CancellationException) throw err
                Log.w(TAG, "Saved translations listener stopped", err)
                markChannelError(uid, CH_SAVED, err, finishedInitialSync = true)
            }
            .collect { snapshot ->
                if (activeUid != uid) return@collect
                if (snapshot.isFromCache) {
                    if (snapshot.data.isNotEmpty()) {
                        mergeMutex.withLock {
                            if (activeUid != uid) return@withLock
                            pullSavedTranslationsOnly(snapshot.data)
                        }
                    }
                    if (!isNetworkAvailable()) {
                        finishChannelWithoutClearingErrors(uid, CH_SAVED)
                    }
                    return@collect
                }

                var hadWriteFailures = false
                mergeMutex.withLock {
                    if (activeUid != uid) return@withLock
                    hadWriteFailures = reconcileSavedTranslations(
                        uid = uid,
                        remoteDocs = snapshot.data,
                        isFirstSnapshot = !initialEmissionHandled
                    )
                    initialEmissionHandled = true
                }
                if (hadWriteFailures) {
                    finishChannelWithoutClearingErrors(uid, CH_SAVED)
                } else {
                    markChannelSuccess(uid, CH_SAVED)
                }
            }
    }

    private suspend fun pullSavedTranslationsOnly(remoteDocs: List<SavedTranslationDoc>) {
        val localByDocId = historyRepository.getSavedTranslationsOnce().associateBy { itemDocId(it) }
        for (remote in remoteDocs) {
            val docId = remote.id
            if (pendingSavedDeletes.contains(docId)) continue
            val local = localByDocId[docId]
            val remoteTs = remote.clientCreatedAtMs.takeIf { it > 0L }
                ?: remote.createdAt?.toDate()?.time
                ?: System.currentTimeMillis()
            if (local == null ||
                (local.pronunciation.isNullOrBlank() && !remote.pronunciation.isNullOrBlank()) ||
                (local.detectedLanguage == "Detectado" && remote.detectedLanguage.isNotBlank())
            ) {
                historyRepository.upsertSavedFromCloud(
                    originalText = remote.originalText,
                    translatedText = remote.translatedText,
                    pronunciation = remote.pronunciation,
                    sourceLanguage = remote.sourceLanguage,
                    targetLanguage = remote.targetLanguage,
                    detectedLanguage = remote.detectedLanguage,
                    timestampMs = remoteTs,
                    matchesDocId = { itemDocId(it) == docId }
                )
            }
        }
    }

    private suspend fun reconcileSavedTranslations(
        uid: String,
        remoteDocs: List<SavedTranslationDoc>,
        isFirstSnapshot: Boolean
    ): Boolean {
        val remoteById = remoteDocs.associateBy { it.id }
        val localSaved = historyRepository.getSavedTranslationsOnce()
        val localByDocId = localSaved.associateBy { itemDocId(it) }
        var hadWriteFailures = false

        // 1. Pull remote items missing locally or needing pronunciation/detectedLanguage enrichment
        for ((docId, remote) in remoteById) {
            if (pendingSavedDeletes.contains(docId)) continue
            val local = localByDocId[docId]
            val remoteTs = remote.clientCreatedAtMs.takeIf { it > 0L }
                ?: remote.createdAt?.toDate()?.time
                ?: System.currentTimeMillis()
            if (local == null ||
                (local.pronunciation.isNullOrBlank() && !remote.pronunciation.isNullOrBlank()) ||
                (local.detectedLanguage == "Detectado" && remote.detectedLanguage.isNotBlank())
            ) {
                historyRepository.upsertSavedFromCloud(
                    originalText = remote.originalText,
                    translatedText = remote.translatedText,
                    pronunciation = remote.pronunciation,
                    sourceLanguage = remote.sourceLanguage,
                    targetLanguage = remote.targetLanguage,
                    detectedLanguage = remote.detectedLanguage,
                    timestampMs = remoteTs,
                    matchesDocId = { itemDocId(it) == docId }
                )
            }
            pendingSavedUploads.remove(docId)
        }

        val confirmedBefore = getConfirmedSet(KEY_CONFIRMED_SAVED_PREFIX, uid)

        // 2. Push local saved items not yet in remote
        for ((docId, local) in localByDocId) {
            if (!remoteById.containsKey(docId) && !pendingSavedDeletes.contains(docId)) {
                val deletedRemotelyWhileActive =
                    !isFirstSnapshot && knownRemoteSavedIds.contains(docId) && !pendingSavedUploads.contains(docId)
                val deletedRemotelyOffline =
                    isFirstSnapshot && confirmedBefore.contains(docId)
                if (deletedRemotelyWhileActive || deletedRemotelyOffline) {
                    historyRepository.deleteSavedByMatcher { itemDocId(it) == docId }
                } else {
                    pendingSavedUploads.add(docId)
                    val writeResult = upsertSavedTranslationWithSpacing(
                        uid = uid,
                        docId = docId,
                        originalText = local.originalText,
                        translatedText = local.translatedText,
                        pronunciation = local.pronunciation,
                        sourceLanguage = local.sourceLanguage,
                        targetLanguage = local.targetLanguage,
                        detectedLanguage = local.detectedLanguage,
                        clientCreatedAtMs = local.timestamp
                    )
                    if (writeResult.isFailure) {
                        pendingSavedUploads.remove(docId)
                        hadWriteFailures = true
                        writeResult.exceptionOrNull()?.let {
                            markChannelError(uid, CH_SAVED, it, finishedInitialSync = false)
                        }
                    }
                }
            }
        }

        // 3. Handle remote removals of items seen earlier in this session
        val removedFromRemote = knownRemoteSavedIds.filter {
            !remoteById.containsKey(it) && !pendingSavedUploads.contains(it)
        }
        for (removedId in removedFromRemote) {
            historyRepository.deleteSavedByMatcher { itemDocId(it) == removedId }
            pendingSavedDeletes.remove(removedId)
        }

        knownRemoteSavedIds.clear()
        knownRemoteSavedIds.addAll(remoteById.keys)
        // Store only server-confirmed IDs so failed uploads are retried rather than treated as deleted
        saveConfirmedSet(KEY_CONFIRMED_SAVED_PREFIX, uid, remoteById.keys)
        return hadWriteFailures
    }

    // --- Custom Dictionary Sync ---

    private suspend fun observeAndSyncDictionary(uid: String) {
        var initialEmissionHandled = false
        firestoreRepo.observeDictionaryPhrases(uid)
            .catch { err ->
                if (err is CancellationException) throw err
                Log.w(TAG, "Dictionary listener stopped", err)
                markChannelError(uid, CH_DICTIONARY, err, finishedInitialSync = true)
            }
            .collect { snapshot ->
                if (activeUid != uid) return@collect
                if (snapshot.isFromCache) {
                    if (snapshot.data.isNotEmpty()) {
                        mergeMutex.withLock {
                            if (activeUid != uid) return@withLock
                            pullDictionaryPhrasesOnly(snapshot.data)
                        }
                    }
                    if (!isNetworkAvailable()) {
                        finishChannelWithoutClearingErrors(uid, CH_DICTIONARY)
                    }
                    return@collect
                }

                var hadWriteFailures = false
                mergeMutex.withLock {
                    if (activeUid != uid) return@withLock
                    hadWriteFailures = reconcileDictionary(
                        uid = uid,
                        remoteDocs = snapshot.data,
                        isFirstSnapshot = !initialEmissionHandled
                    )
                    initialEmissionHandled = true
                }
                if (hadWriteFailures) {
                    finishChannelWithoutClearingErrors(uid, CH_DICTIONARY)
                } else {
                    markChannelSuccess(uid, CH_DICTIONARY)
                }
            }
    }

    private suspend fun pullDictionaryPhrasesOnly(remoteDocs: List<DictionaryPhraseDoc>) {
        val localByDocId = customDictionaryRepository.getAllOnce().associateBy { dictDocId(it) }
        for (remote in remoteDocs) {
            val docId = remote.id
            if (pendingDictDeletes.contains(docId)) continue
            val local = localByDocId[docId]
            val remoteTs = remote.clientCreatedAtMs.takeIf { it > 0L }
                ?: remote.createdAt?.toDate()?.time
                ?: System.currentTimeMillis()
            if (local == null || (local.pronunciation.isBlank() && remote.pronunciation.isNotBlank())) {
                customDictionaryRepository.upsertFromCloud(
                    originalText = remote.originalText,
                    translatedText = remote.translatedText,
                    pronunciation = remote.pronunciation,
                    sourceLanguage = remote.sourceLanguage,
                    targetLanguage = remote.targetLanguage,
                    createdAtMs = remoteTs
                )
            }
        }
    }

    private suspend fun reconcileDictionary(
        uid: String,
        remoteDocs: List<DictionaryPhraseDoc>,
        isFirstSnapshot: Boolean
    ): Boolean {
        val remoteById = remoteDocs.associateBy { it.id }
        val localList = customDictionaryRepository.getAllOnce()
        val localByDocId = localList.associateBy { dictDocId(it) }
        var hadWriteFailures = false

        for ((docId, remote) in remoteById) {
            if (pendingDictDeletes.contains(docId)) continue
            val local = localByDocId[docId]
            val remoteTs = remote.clientCreatedAtMs.takeIf { it > 0L }
                ?: remote.createdAt?.toDate()?.time
                ?: System.currentTimeMillis()
            if (local == null || (local.pronunciation.isBlank() && remote.pronunciation.isNotBlank())) {
                customDictionaryRepository.upsertFromCloud(
                    originalText = remote.originalText,
                    translatedText = remote.translatedText,
                    pronunciation = remote.pronunciation,
                    sourceLanguage = remote.sourceLanguage,
                    targetLanguage = remote.targetLanguage,
                    createdAtMs = remoteTs
                )
            }
            pendingDictUploads.remove(docId)
        }

        val confirmedBefore = getConfirmedSet(KEY_CONFIRMED_DICT_PREFIX, uid)

        for ((docId, local) in localByDocId) {
            if (!remoteById.containsKey(docId) && !pendingDictDeletes.contains(docId)) {
                val deletedRemotelyWhileActive =
                    !isFirstSnapshot && knownRemoteDictIds.contains(docId) && !pendingDictUploads.contains(docId)
                val deletedRemotelyOffline =
                    isFirstSnapshot && confirmedBefore.contains(docId)
                if (deletedRemotelyWhileActive || deletedRemotelyOffline) {
                    customDictionaryRepository.deleteByMatcher { dictDocId(it) == docId }
                } else {
                    pendingDictUploads.add(docId)
                    val writeResult = firestoreRepo.upsertDictionaryPhrase(
                        uid = uid,
                        docId = docId,
                        originalText = local.originalText,
                        translatedText = local.translatedText,
                        pronunciation = local.pronunciation,
                        sourceLanguage = local.sourceLanguage,
                        targetLanguage = local.targetLanguage,
                        clientCreatedAtMs = local.createdAt
                    )
                    if (writeResult.isFailure) {
                        pendingDictUploads.remove(docId)
                        hadWriteFailures = true
                        writeResult.exceptionOrNull()?.let {
                            markChannelError(uid, CH_DICTIONARY, it, finishedInitialSync = false)
                        }
                    }
                }
            }
        }

        val removedFromRemote = knownRemoteDictIds.filter {
            !remoteById.containsKey(it) && !pendingDictUploads.contains(it)
        }
        for (removedId in removedFromRemote) {
            customDictionaryRepository.deleteByMatcher { dictDocId(it) == removedId }
            pendingDictDeletes.remove(removedId)
        }

        knownRemoteDictIds.clear()
        knownRemoteDictIds.addAll(remoteById.keys)
        // Store only server-confirmed IDs so failed uploads are retried rather than treated as deleted
        saveConfirmedSet(KEY_CONFIRMED_DICT_PREFIX, uid, remoteById.keys)
        return hadWriteFailures
    }

    // --- Ana Chatbot Conversations & Messages Sync ---

    private suspend fun observeAndSyncConversations(uid: String) {
        var initialEmissionHandled = false
        firestoreRepo.observeConversations(uid)
            .catch { err ->
                if (err is CancellationException) throw err
                Log.w(TAG, "Chatbot conversations listener stopped", err)
                markChannelError(uid, CH_CONVERSATIONS, err, finishedInitialSync = true)
            }
            .collect { snapshot ->
                if (activeUid != uid) return@collect
                if (snapshot.isFromCache) {
                    if (snapshot.data.isNotEmpty()) {
                        mergeMutex.withLock {
                            if (activeUid != uid) return@withLock
                            pullConversationsOnly(uid, snapshot.data)
                        }
                    }
                    if (!isNetworkAvailable()) {
                        finishChannelWithoutClearingErrors(uid, CH_CONVERSATIONS)
                    }
                    return@collect
                }

                var hadWriteFailures = false
                mergeMutex.withLock {
                    if (activeUid != uid) return@withLock
                    hadWriteFailures = reconcileConversations(
                        uid = uid,
                        remoteDocs = snapshot.data,
                        isFirstSnapshot = !initialEmissionHandled
                    )
                    initialEmissionHandled = true
                }
                if (hadWriteFailures) {
                    finishChannelWithoutClearingErrors(uid, CH_CONVERSATIONS)
                } else {
                    markChannelSuccess(uid, CH_CONVERSATIONS)
                }
            }
    }

    private suspend fun pullConversationsOnly(uid: String, remoteDocs: List<ChatbotConversationDoc>) {
        for (remote in remoteDocs) {
            val syncId = remote.id
            if (pendingConvDeletes.contains(syncId)) continue
            val mappedLocalId = getLocalConvId(syncId)
            val createdMs = remote.clientCreatedAtMs.takeIf { it > 0L }
                ?: remote.createdAt?.toDate()?.time
                ?: System.currentTimeMillis()
            val updatedMs = remote.clientUpdatedAtMs.takeIf { it > 0L }
                ?: remote.updatedAt?.toDate()?.time
                ?: createdMs

            val localId = chatbotHistoryRepository.upsertConversationFromCloud(
                existingLocalId = mappedLocalId,
                title = remote.title,
                isPinned = remote.pinned,
                createdAtMs = createdMs,
                updatedAtMs = updatedMs
            )
            saveConversationMapping(localId, syncId)

            val versionToken = "${remote.clientUpdatedAtMs}|${remote.updatedAt?.seconds ?: 0L}|${remote.title}|${remote.pinned}"
            if (remoteConvVersions[syncId] != versionToken) {
                firestoreRepo.getMessagesOnce(uid, syncId).onSuccess { remoteMsgs ->
                    if (remoteMsgs.isNotEmpty()) {
                        val entities = remoteMsgs.map { msgDoc ->
                            ChatbotMessageEntity(
                                id = msgDoc.id,
                                conversationId = localId,
                                role = if (msgDoc.role == "USER") "USER" else "ASSISTANT",
                                text = msgDoc.text,
                                orderIndex = msgDoc.orderIndex,
                                createdAt = msgDoc.clientCreatedAtMs.takeIf { it > 0L }
                                    ?: msgDoc.createdAt?.toDate()?.time
                                    ?: System.currentTimeMillis()
                            )
                        }
                        chatbotHistoryRepository.reconcileMessagesFromCloud(localId, entities)
                        onConversationUpdatedFromCloud(localId)
                    }
                }
            }
        }
    }

    private suspend fun reconcileConversations(
        uid: String,
        remoteDocs: List<ChatbotConversationDoc>,
        isFirstSnapshot: Boolean
    ): Boolean {
        val remoteBySyncId = remoteDocs.associateBy { it.id }
        var hadWriteFailures = false

        // 1. Pull new or modified remote conversations & their messages
        for ((syncId, remote) in remoteBySyncId) {
            if (pendingConvDeletes.contains(syncId)) continue
            val mappedLocalId = getLocalConvId(syncId)
            val createdMs = remote.clientCreatedAtMs.takeIf { it > 0L }
                ?: remote.createdAt?.toDate()?.time
                ?: System.currentTimeMillis()
            val updatedMs = remote.clientUpdatedAtMs.takeIf { it > 0L }
                ?: remote.updatedAt?.toDate()?.time
                ?: createdMs

            val localConvBeforeUpsert = mappedLocalId?.let { chatbotHistoryRepository.getConversationByIdOnce(it) }
            val localId = chatbotHistoryRepository.upsertConversationFromCloud(
                existingLocalId = mappedLocalId,
                title = remote.title,
                isPinned = remote.pinned,
                createdAtMs = createdMs,
                updatedAtMs = updatedMs
            )
            saveConversationMapping(localId, syncId)

            val versionToken = "${remote.clientUpdatedAtMs}|${remote.updatedAt?.seconds ?: 0L}|${remote.title}|${remote.pinned}"
            val prevVersion = remoteConvVersions[syncId]
            if (prevVersion != versionToken) {
                val msgsResult = firestoreRepo.getMessagesOnce(uid, syncId)
                msgsResult.onSuccess { remoteMsgs ->
                    remoteConvVersions[syncId] = versionToken
                    val entities = remoteMsgs.map { msgDoc ->
                        ChatbotMessageEntity(
                            id = msgDoc.id,
                            conversationId = localId,
                            role = if (msgDoc.role == "USER") "USER" else "ASSISTANT",
                            text = msgDoc.text,
                            orderIndex = msgDoc.orderIndex,
                            createdAt = msgDoc.clientCreatedAtMs.takeIf { it > 0L }
                                ?: msgDoc.createdAt?.toDate()?.time
                                ?: System.currentTimeMillis()
                        )
                    }
                    val remoteIds = entities.map { it.id }.toSet()
                    val prevKnown = knownRemoteMsgIds[syncId].orEmpty()
                    val localMsgs = chatbotHistoryRepository.getMessageEntitiesOnce(localId)
                    val localUnsyncedToKeep = localMsgs.filter { localMsg ->
                        !remoteIds.contains(localMsg.id) &&
                            !prevKnown.contains(localMsg.id) &&
                            (localConvBeforeUpsert == null || localConvBeforeUpsert.updatedAt >= updatedMs)
                    }
                    val mergedEntities = (entities + localUnsyncedToKeep)
                        .distinctBy { it.id }
                        .sortedBy { it.orderIndex }
                    if (mergedEntities.isNotEmpty()) {
                        chatbotHistoryRepository.reconcileMessagesFromCloud(localId, mergedEntities)
                        onConversationUpdatedFromCloud(localId)
                    }
                    for (unsynced in localUnsyncedToKeep) {
                        firestoreRepo.saveConversationMessageAtomic(
                            uid = uid,
                            convSyncId = syncId,
                            title = remote.title,
                            pinned = remote.pinned,
                            convCreatedAtMs = createdMs,
                            convUpdatedAtMs = maxOf(updatedMs, localConvBeforeUpsert?.updatedAt ?: updatedMs),
                            messageId = unsynced.id,
                            role = unsynced.role,
                            text = unsynced.text,
                            orderIndex = unsynced.orderIndex,
                            msgCreatedAtMs = unsynced.createdAt
                        ).onFailure { err ->
                            hadWriteFailures = true
                            markChannelError(uid, CH_CONVERSATIONS, err, finishedInitialSync = false)
                        }
                    }
                    knownRemoteMsgIds[syncId] = remoteIds + localUnsyncedToKeep.map { it.id }
                }.onFailure { err ->
                    hadWriteFailures = true
                    markChannelError(uid, CH_CONVERSATIONS, err, finishedInitialSync = false)
                }
            }
            pendingConvUploads.remove(syncId)
        }

        // 2. Push local conversations missing in remote (unless deleted on another device)
        val confirmedBefore = getConfirmedSet(KEY_CONFIRMED_CONV_PREFIX, uid)
        val localConvs = chatbotHistoryRepository.getAllConversationsOnce()
        for (localConv in localConvs) {
            val existingSyncId = getSyncIdForLocalConv(localConv.id)
            if (existingSyncId != null && remoteBySyncId.containsKey(existingSyncId)) {
                continue
            }
            if (existingSyncId != null && pendingConvDeletes.contains(existingSyncId)) {
                continue
            }
            val deletedRemotelyWhileActive = existingSyncId != null &&
                !isFirstSnapshot &&
                knownRemoteConvIds.contains(existingSyncId) &&
                !pendingConvUploads.contains(existingSyncId)
            val deletedRemotelyOffline = existingSyncId != null &&
                isFirstSnapshot &&
                confirmedBefore.contains(existingSyncId)

            if (deletedRemotelyWhileActive || deletedRemotelyOffline) {
                chatbotHistoryRepository.deleteConversation(localConv.id)
                removeConversationMapping(localConv.id, existingSyncId)
                continue
            }

            val messages = chatbotHistoryRepository.getMessageEntitiesOnce(localConv.id)
            if (messages.isEmpty()) continue

            val syncId = existingSyncId ?: SyncIdUtils.newConversationSyncId().also {
                saveConversationMapping(localConv.id, it)
            }
            pendingConvUploads.add(syncId)
            var convFailed = false
            for (msg in messages) {
                val res = firestoreRepo.saveConversationMessageAtomic(
                    uid = uid,
                    convSyncId = syncId,
                    title = localConv.title,
                    pinned = localConv.isPinned,
                    convCreatedAtMs = localConv.createdAt,
                    convUpdatedAtMs = localConv.updatedAt,
                    messageId = msg.id,
                    role = msg.role,
                    text = msg.text,
                    orderIndex = msg.orderIndex,
                    msgCreatedAtMs = msg.createdAt
                )
                if (res.isFailure) {
                    convFailed = true
                    hadWriteFailures = true
                    res.exceptionOrNull()?.let {
                        markChannelError(uid, CH_CONVERSATIONS, it, finishedInitialSync = false)
                    }
                }
            }
            if (convFailed) {
                pendingConvUploads.remove(syncId)
            }
        }

        // 3. Delete locally if removed remotely during active session
        val removedRemote = knownRemoteConvIds.filter {
            !remoteBySyncId.containsKey(it) && !pendingConvUploads.contains(it)
        }
        for (removedSyncId in removedRemote) {
            val localId = getLocalConvId(removedSyncId)
            if (localId != null) {
                chatbotHistoryRepository.deleteConversation(localId)
            }
            removeConversationMapping(localId, removedSyncId)
            remoteConvVersions.remove(removedSyncId)
            pendingConvDeletes.remove(removedSyncId)
        }

        knownRemoteConvIds.clear()
        knownRemoteConvIds.addAll(remoteBySyncId.keys)
        // Store only server-confirmed IDs so failed uploads are retried rather than treated as deleted
        saveConfirmedSet(KEY_CONFIRMED_CONV_PREFIX, uid, remoteBySyncId.keys)
        return hadWriteFailures
    }

    // --- Preferences Sync ---

    private suspend fun observeAndSyncPreferences(uid: String) {
        var initialHandled = false
        firestoreRepo.observePreferences(uid)
            .catch { err ->
                if (err is CancellationException) throw err
                Log.w(TAG, "Preferences listener stopped", err)
                markChannelError(uid, CH_PREFERENCES, err, finishedInitialSync = true)
            }
            .collect { snapshot ->
                if (activeUid != uid) return@collect
                val remotePrefs = snapshot.data

                if (snapshot.isFromCache) {
                    // Never upload default preferences or overwrite cloud data from a cached (possibly empty) snapshot
                    if (remotePrefs != null && !isNetworkAvailable()) {
                        val currentLocal = readLocalPreferences()
                        val hasSyncedBefore = getLastSyncedAtMs(uid) > 0L
                        val shouldApplyCached = (!hasSyncedBefore || remotePrefs.clientUpdatedAtMs > getLocalPrefsUpdatedAtMs()) &&
                            !prefsEquivalent(currentLocal, remotePrefs)
                        if (shouldApplyCached) {
                            applyRemotePreferencesSafely(remotePrefs)
                        }
                    }
                    if (!isNetworkAvailable()) {
                        finishChannelWithoutClearingErrors(uid, CH_PREFERENCES)
                    }
                    return@collect
                }

                val hasSyncedWithCloudOnce = getLastSyncedAtMs(uid) > 0L
                var writeResult: Result<Unit> = Result.success(Unit)
                if (remotePrefs == null) {
                    val localDoc = readLocalPreferences().copy(
                        clientUpdatedAtMs = getLocalPrefsUpdatedAtMs().takeIf { it > 0L }
                            ?: System.currentTimeMillis()
                    )
                    writeResult = upsertPreferencesWithSpacing(uid, localDoc)
                } else {
                    val localUpdatedMs = getLocalPrefsUpdatedAtMs()
                    val currentLocal = readLocalPreferences()
                    if (!initialHandled &&
                        hasSyncedWithCloudOnce &&
                        localUpdatedMs > remotePrefs.clientUpdatedAtMs &&
                        !prefsEquivalent(currentLocal, remotePrefs)
                    ) {
                        writeResult = upsertPreferencesWithSpacing(
                            uid,
                            currentLocal.copy(clientUpdatedAtMs = localUpdatedMs)
                        )
                    } else if (!prefsEquivalent(currentLocal, remotePrefs)) {
                        applyRemotePreferencesSafely(remotePrefs)
                    }
                }
                initialHandled = true
                writeResult
                    .onSuccess { markChannelSuccess(uid, CH_PREFERENCES) }
                    .onFailure { err ->
                        markChannelError(uid, CH_PREFERENCES, err, finishedInitialSync = true)
                    }
            }
    }

    private suspend fun applyRemotePreferencesSafely(remotePrefs: UserPreferencesDoc) {
        try {
            isApplyingRemotePrefs = true
            applyRemotePreferences(remotePrefs)
            setLocalPrefsUpdatedAtMs(remotePrefs.clientUpdatedAtMs)
        } finally {
            isApplyingRemotePrefs = false
        }
    }

    private suspend fun upsertPreferencesWithSpacing(uid: String, prefsDoc: UserPreferencesDoc): Result<Unit> {
        return prefsWriteMutex.withLock {
            val nowMs = monotonicNowMs()
            val elapsed = nowMs - lastPrefsWriteElapsedMs
            if (lastPrefsWriteElapsedMs > 0L && elapsed in 0 until MIN_PREFS_WRITE_INTERVAL_MS) {
                delay(MIN_PREFS_WRITE_INTERVAL_MS - elapsed)
            }
            val result = firestoreRepo.upsertPreferences(uid, prefsDoc)
            lastPrefsWriteElapsedMs = monotonicNowMs()
            result
        }
    }

    private suspend fun upsertSavedTranslationWithSpacing(
        uid: String,
        docId: String,
        originalText: String,
        translatedText: String,
        pronunciation: String?,
        sourceLanguage: String,
        targetLanguage: String,
        detectedLanguage: String,
        clientCreatedAtMs: Long,
        abortIfPendingDelete: Boolean = false
    ): Result<Unit> {
        val docMutex = savedDocWriteMutexes.computeIfAbsent(docId) { Mutex() }
        return docMutex.withLock {
            val lastWriteMs = lastSavedDocWriteElapsedMs[docId] ?: 0L
            val elapsed = monotonicNowMs() - lastWriteMs
            if (lastWriteMs > 0L && elapsed in 0 until MIN_SAVED_WRITE_INTERVAL_MS) {
                delay(MIN_SAVED_WRITE_INTERVAL_MS - elapsed)
            }
            if (abortIfPendingDelete && (activeUid != uid || pendingSavedDeletes.contains(docId))) {
                return@withLock Result.success(Unit)
            }
            val result = firestoreRepo.upsertSavedTranslation(
                uid = uid,
                docId = docId,
                originalText = originalText,
                translatedText = translatedText,
                pronunciation = pronunciation,
                sourceLanguage = sourceLanguage,
                targetLanguage = targetLanguage,
                detectedLanguage = detectedLanguage,
                clientCreatedAtMs = clientCreatedAtMs
            )
            lastSavedDocWriteElapsedMs[docId] = monotonicNowMs()
            result
        }
    }

    // --- Local Mutation Hooks (Called from TranslationViewModel) ---

    fun onTranslationSavedChanged(item: TranslationItem, isSaved: Boolean) {
        val uid = activeUid ?: return
        val docId = itemDocId(item)
        scope.launch(Dispatchers.IO) {
            if (isSaved) {
                pendingSavedDeletes.remove(docId)
                pendingSavedUploads.add(docId)
                upsertSavedTranslationWithSpacing(
                    uid = uid,
                    docId = docId,
                    originalText = item.originalText,
                    translatedText = item.translatedText,
                    pronunciation = item.pronunciation,
                    sourceLanguage = item.sourceLanguage,
                    targetLanguage = item.targetLanguage,
                    detectedLanguage = item.detectedLanguage,
                    clientCreatedAtMs = item.timestamp
                ).onSuccess {
                    pendingSavedUploads.remove(docId)
                    markChannelSuccess(uid, CH_SAVED)
                }.onFailure { err ->
                    pendingSavedUploads.remove(docId)
                    markChannelError(uid, CH_SAVED, err, finishedInitialSync = false)
                }
            } else {
                pendingSavedUploads.remove(docId)
                pendingSavedDeletes.add(docId)
                val docMutex = savedDocWriteMutexes.computeIfAbsent(docId) { Mutex() }
                docMutex.withLock {
                    firestoreRepo.deleteSavedTranslation(uid, docId)
                }.onSuccess {
                    pendingSavedDeletes.remove(docId)
                    markChannelSuccess(uid, CH_SAVED)
                }.onFailure { err ->
                    markChannelError(uid, CH_SAVED, err, finishedInitialSync = false)
                }
            }
        }
    }

    fun onSavedTranslationUpdated(item: TranslationItem) {
        if (!item.isSaved) return
        val uid = activeUid ?: return
        val docId = itemDocId(item)
        scope.launch(Dispatchers.IO) {
            upsertSavedTranslationWithSpacing(
                uid = uid,
                docId = docId,
                originalText = item.originalText,
                translatedText = item.translatedText,
                pronunciation = item.pronunciation,
                sourceLanguage = item.sourceLanguage,
                targetLanguage = item.targetLanguage,
                detectedLanguage = item.detectedLanguage,
                clientCreatedAtMs = item.timestamp,
                abortIfPendingDelete = true
            ).onSuccess { markChannelSuccess(uid, CH_SAVED) }
                .onFailure { err -> markChannelError(uid, CH_SAVED, err, finishedInitialSync = false) }
        }
    }

    fun onSavedTranslationDeleted(item: TranslationItem) {
        if (!item.isSaved) return
        onTranslationSavedChanged(item, isSaved = false)
    }

    fun onDictionaryPhraseAdded(phrase: CustomDictionaryEntity) {
        val uid = activeUid ?: return
        val docId = dictDocId(phrase)
        scope.launch(Dispatchers.IO) {
            pendingDictDeletes.remove(docId)
            pendingDictUploads.add(docId)
            firestoreRepo.upsertDictionaryPhrase(
                uid = uid,
                docId = docId,
                originalText = phrase.originalText,
                translatedText = phrase.translatedText,
                pronunciation = phrase.pronunciation,
                sourceLanguage = phrase.sourceLanguage,
                targetLanguage = phrase.targetLanguage,
                clientCreatedAtMs = phrase.createdAt
            ).onSuccess {
                pendingDictUploads.remove(docId)
                markChannelSuccess(uid, CH_DICTIONARY)
            }.onFailure { err ->
                pendingDictUploads.remove(docId)
                markChannelError(uid, CH_DICTIONARY, err, finishedInitialSync = false)
            }
        }
    }

    fun onDictionaryPhraseDeleted(phrase: CustomDictionaryEntity) {
        val uid = activeUid ?: return
        val docId = dictDocId(phrase)
        scope.launch(Dispatchers.IO) {
            pendingDictUploads.remove(docId)
            pendingDictDeletes.add(docId)
            firestoreRepo.deleteDictionaryPhrase(uid, docId)
                .onSuccess {
                    pendingDictDeletes.remove(docId)
                    markChannelSuccess(uid, CH_DICTIONARY)
                }
                .onFailure { err ->
                    markChannelError(uid, CH_DICTIONARY, err, finishedInitialSync = false)
                }
        }
    }

    fun onChatbotMessageSaved(conversationId: Long, message: ChatbotMessage) {
        val uid = activeUid ?: return
        scope.launch(Dispatchers.IO) {
            val conv = chatbotHistoryRepository.getConversationByIdOnce(conversationId) ?: return@launch
            val msgEntities = chatbotHistoryRepository.getMessageEntitiesOnce(conversationId)
            val entity = msgEntities.firstOrNull { it.id == message.id } ?: return@launch
            val syncId = getSyncIdForLocalConv(conversationId)
                ?: SyncIdUtils.newConversationSyncId().also { saveConversationMapping(conversationId, it) }

            pendingConvDeletes.remove(syncId)
            pendingConvUploads.add(syncId)
            firestoreRepo.saveConversationMessageAtomic(
                uid = uid,
                convSyncId = syncId,
                title = conv.title,
                pinned = conv.isPinned,
                convCreatedAtMs = conv.createdAt,
                convUpdatedAtMs = conv.updatedAt,
                messageId = entity.id,
                role = entity.role,
                text = entity.text,
                orderIndex = entity.orderIndex,
                msgCreatedAtMs = entity.createdAt
            ).onSuccess {
                pendingConvUploads.remove(syncId)
                markChannelSuccess(uid, CH_CONVERSATIONS)
            }.onFailure { err ->
                pendingConvUploads.remove(syncId)
                markChannelError(uid, CH_CONVERSATIONS, err, finishedInitialSync = false)
            }
        }
    }

    fun onChatbotMessagesTruncated(conversationId: Long, afterOrderIndex: Long) {
        val uid = activeUid ?: return
        val syncId = getSyncIdForLocalConv(conversationId) ?: return
        scope.launch(Dispatchers.IO) {
            firestoreRepo.deleteMessagesAfterOrder(uid, syncId, afterOrderIndex)
                .onSuccess { markChannelSuccess(uid, CH_CONVERSATIONS) }
                .onFailure { err -> markChannelError(uid, CH_CONVERSATIONS, err, finishedInitialSync = false) }
        }
    }

    fun onChatbotConversationUpdated(conversationId: Long) {
        val uid = activeUid ?: return
        val syncId = getSyncIdForLocalConv(conversationId) ?: return
        scope.launch(Dispatchers.IO) {
            val conv = chatbotHistoryRepository.getConversationByIdOnce(conversationId) ?: return@launch
            firestoreRepo.updateConversationMeta(
                uid = uid,
                convSyncId = syncId,
                title = conv.title,
                pinned = conv.isPinned,
                clientUpdatedAtMs = conv.updatedAt
            ).onSuccess { markChannelSuccess(uid, CH_CONVERSATIONS) }
                .onFailure { err -> markChannelError(uid, CH_CONVERSATIONS, err, finishedInitialSync = false) }
        }
    }

    fun onChatbotConversationDeleted(conversationId: Long) {
        val uid = activeUid ?: return
        val syncId = getSyncIdForLocalConv(conversationId) ?: return
        scope.launch(Dispatchers.IO) {
            pendingConvUploads.remove(syncId)
            pendingConvDeletes.add(syncId)
            firestoreRepo.deleteConversationAndMessages(uid, syncId)
                .onSuccess {
                    pendingConvDeletes.remove(syncId)
                    removeConversationMapping(conversationId, syncId)
                    markChannelSuccess(uid, CH_CONVERSATIONS)
                }
                .onFailure { err ->
                    markChannelError(uid, CH_CONVERSATIONS, err, finishedInitialSync = false)
                }
        }
    }

    fun refreshChatbotConversationMessagesIfSignedIn(conversationId: Long) {
        val uid = activeUid ?: return
        val syncId = getSyncIdForLocalConv(conversationId) ?: return
        scope.launch(Dispatchers.IO) {
            if (!isNetworkAvailable()) return@launch
            firestoreRepo.getMessagesOnce(uid, syncId).onSuccess { remoteMsgs ->
                if (remoteMsgs.isEmpty()) return@onSuccess
                val entities = remoteMsgs.map { msgDoc ->
                    ChatbotMessageEntity(
                        id = msgDoc.id,
                        conversationId = conversationId,
                        role = if (msgDoc.role == "USER") "USER" else "ASSISTANT",
                        text = msgDoc.text,
                        orderIndex = msgDoc.orderIndex,
                        createdAt = msgDoc.clientCreatedAtMs.takeIf { it > 0L }
                            ?: msgDoc.createdAt?.toDate()?.time
                            ?: System.currentTimeMillis()
                    )
                }
                chatbotHistoryRepository.reconcileMessagesFromCloud(conversationId, entities)
                onConversationUpdatedFromCloud(conversationId)
            }
        }
    }

    fun onPreferencesChanged() {
        if (isApplyingRemotePrefs) return
        val now = System.currentTimeMillis()
        setLocalPrefsUpdatedAtMs(now)
        val uid = activeUid ?: return
        prefsDebounceJob?.cancel()
        prefsDebounceJob = scope.launch(Dispatchers.IO) {
            delay(PREFS_DEBOUNCE_MS)
            if (activeUid != uid) return@launch
            val doc = readLocalPreferences().copy(clientUpdatedAtMs = now)
            upsertPreferencesWithSpacing(uid, doc)
                .onSuccess { markChannelSuccess(uid, CH_PREFERENCES) }
                .onFailure { err -> markChannelError(uid, CH_PREFERENCES, err, finishedInitialSync = false) }
        }
    }

    // --- Helpers ---

    private fun monotonicNowMs(): Long = System.nanoTime() / 1_000_000L

    private fun itemDocId(item: TranslationItem): String =
        SyncIdUtils.savedTranslationDocId(
            sourceLanguage = item.sourceLanguage,
            targetLanguage = item.targetLanguage,
            originalText = item.originalText,
            translatedText = item.translatedText
        )

    private fun dictDocId(phrase: CustomDictionaryEntity): String =
        SyncIdUtils.dictionaryPhraseDocId(
            originalText = phrase.originalText,
            translatedText = phrase.translatedText
        )

    private fun getSyncIdForLocalConv(localId: Long): String? =
        syncPrefs.getString("$KEY_CONV_SYNC_PREFIX$localId", null)?.takeIf { it.isNotBlank() }

    private fun getLocalConvId(syncId: String): Long? {
        val raw = syncPrefs.getLong("$KEY_CONV_LOCAL_PREFIX$syncId", -1L)
        return raw.takeIf { it > 0L }
    }

    private fun saveConversationMapping(localId: Long, syncId: String) {
        syncPrefs.edit()
            .putString("$KEY_CONV_SYNC_PREFIX$localId", syncId)
            .putLong("$KEY_CONV_LOCAL_PREFIX$syncId", localId)
            .apply()
    }

    private fun removeConversationMapping(localId: Long?, syncId: String?) {
        syncPrefs.edit().apply {
            if (localId != null) remove("$KEY_CONV_SYNC_PREFIX$localId")
            if (syncId != null) remove("$KEY_CONV_LOCAL_PREFIX$syncId")
        }.apply()
    }

    private fun getConfirmedSet(prefix: String, uid: String): Set<String> =
        syncPrefs.getStringSet("$prefix$uid", emptySet())?.toSet() ?: emptySet()

    private fun saveConfirmedSet(prefix: String, uid: String, values: Set<String>) {
        syncPrefs.edit().putStringSet("$prefix$uid", HashSet(values)).apply()
    }

    private fun clearConfirmedSetsForUser(uid: String) {
        syncPrefs.edit()
            .remove("$KEY_CONFIRMED_SAVED_PREFIX$uid")
            .remove("$KEY_CONFIRMED_DICT_PREFIX$uid")
            .remove("$KEY_CONFIRMED_CONV_PREFIX$uid")
            .apply()
    }

    private fun getLocalPrefsUpdatedAtMs(): Long =
        syncPrefs.getLong(KEY_LOCAL_PREFS_UPDATED_AT, 0L)

    private fun setLocalPrefsUpdatedAtMs(timestampMs: Long) {
        syncPrefs.edit().putLong(KEY_LOCAL_PREFS_UPDATED_AT, timestampMs).apply()
    }

    private fun getLastSyncedAtMs(uid: String): Long =
        syncPrefs.getLong("$KEY_LAST_SYNCED_PREFIX$uid", 0L)

    private fun refreshAccountSyncFlags(uid: String, newSyncTimestampMs: Long? = null) {
        val remainingError = channelErrors.values.firstOrNull()
        val stillSyncing = activeInitialSyncChannels.isNotEmpty()
        _accountState.update {
            if (it.userId == uid) {
                it.copy(
                    isSyncing = stillSyncing,
                    syncErrorMessage = remainingError,
                    lastSyncedAtMs = if (remainingError == null && newSyncTimestampMs != null) {
                        newSyncTimestampMs
                    } else {
                        it.lastSyncedAtMs
                    }
                )
            } else it
        }
    }

    private fun markChannelSuccess(uid: String, channel: String) {
        if (activeUid != uid) return
        channelErrors.remove(channel)
        activeInitialSyncChannels.remove(channel)
        val now = System.currentTimeMillis()
        syncPrefs.edit().putLong("$KEY_LAST_SYNCED_PREFIX$uid", now).apply()
        refreshAccountSyncFlags(uid, newSyncTimestampMs = now)
    }

    private fun finishChannelWithoutClearingErrors(uid: String, channel: String) {
        if (activeUid != uid) return
        activeInitialSyncChannels.remove(channel)
        refreshAccountSyncFlags(uid)
    }

    private fun markChannelError(
        uid: String,
        channel: String,
        err: Throwable,
        finishedInitialSync: Boolean
    ) {
        if (activeUid != uid) return
        val message = err.localizedMessage?.takeIf { it.isNotBlank() }
            ?: "Não foi possível sincronizar agora."
        channelErrors[channel] = message
        if (finishedInitialSync) {
            activeInitialSyncChannels.remove(channel)
        }
        refreshAccountSyncFlags(uid)
    }

    private fun prefsEquivalent(a: UserPreferencesDoc, b: UserPreferencesDoc): Boolean {
        return a.voiceSource == b.voiceSource &&
            a.voiceTarget == b.voiceTarget &&
            a.voiceAnchor == b.voiceAnchor &&
            a.voiceLastPartner == b.voiceLastPartner &&
            a.textSource == b.textSource &&
            a.textTarget == b.textTarget &&
            a.textAnchor == b.textAnchor &&
            a.textLastPartner == b.textLastPartner &&
            a.voiceGender == b.voiceGender &&
            kotlin.math.abs(a.speechRate - b.speechRate) < 0.01 &&
            kotlin.math.abs(a.speechPitch - b.speechPitch) < 0.01 &&
            a.autoSpeakVoiceTranslation == b.autoSpeakVoiceTranslation &&
            a.naturalizeTranslationEnabled == b.naturalizeTranslationEnabled &&
            a.confirmLongTextEnabled == b.confirmLongTextEnabled &&
            a.confirmLongTextLimit == b.confirmLongTextLimit &&
            a.historyGlassEnabled == b.historyGlassEnabled
    }
}
