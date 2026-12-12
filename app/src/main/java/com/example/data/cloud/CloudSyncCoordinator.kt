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
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class CloudSyncCoordinator(
    context: Context,
    private val scope: CoroutineScope,
    private val authManager: GoogleAuthManager,
    private val firestoreRepo: FirestoreSyncRepository,
    private val historyRepository: TranslationHistoryRepository,
    private val customDictionaryRepository: CustomDictionaryRepository,
    private val chatbotHistoryRepository: ChatbotHistoryRepository,
    private val readLocalPreferences: () -> UserPreferencesDoc,
    private val applyRemotePreferences: suspend (UserPreferencesDoc) -> Unit,
    private val onConversationUpdatedFromCloud: suspend (localConversationId: Long) -> Unit,
    private val isNetworkAvailable: () -> Boolean
) {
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
        private const val PREFS_DEBOUNCE_MS = 300L
    }

    fun start() {
        scope.launch {
            authManager.observeAuthState()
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
                authManager.attemptSilentAutoSignIn()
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
            when (val outcome = authManager.signInWithGoogle(activityContext)) {
                is GoogleSignInOutcome.Success -> {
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

                GoogleSignInOutcome.Cancelled -> {
                    _accountState.update {
                        it.copy(
                            isAuthBusy = false,
                            authErrorMessage = null
                        )
                    }
                }

                is GoogleSignInOutcome.Error -> {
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
            authManager.signOut {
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
            authManager.signOut {
                stopSyncSessionAndWait()
                if (uidToClear != null) {
                    clearConfirmedSetsForUser(uidToClear)
                }
            }
            handleSignedOutState()
        }
    }

    fun syncNow() {
        val user = authManager.getCurrentUser() ?: return
        scope.launch {
            startSyncSessionForUser(user, forceRestart = true)
        }
    }

    fun dismissErrors() {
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
            val outcome = authManager.deleteCurrentAccount(activityContext) { uid ->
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
                    authManager.getCurrentUser()?.let { user ->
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
                    authManager.getCurrentUser()?.let { user ->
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

    private suspend fun handleSignedInState(user: FirebaseUser) {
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

    private suspend fun startSyncSessionForUser(user: FirebaseUser, forceRestart: Boolean) {
        if (forceRestart) {
            stopSyncSessionAndWait()
            clearInMemoryTracking()
        }
        activeUid = user.uid
        val lastSavedSync = syncPrefs.getLong("$KEY_LAST_SYNCED_PREFIX${user.uid}", 0L)
            .takeIf { it > 0L }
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
                firestoreRepo.ensureUserProfile(uid, user.displayName, user.email)
                    .onFailure { err ->
                        Log.w(TAG, "ensureUserProfile failed", err)
                        markSyncError(err)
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
        knownRemoteSavedIds.clear()
        pendingSavedUploads.clear()
        pendingSavedDeletes.clear()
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
                markSyncError(err)
            }
            .collect { remoteDocs ->
                if (activeUid != uid) return@collect
                mergeMutex.withLock {
                    if (activeUid != uid) return@withLock
                    reconcileSavedTranslations(uid, remoteDocs, isFirstSnapshot = !initialEmissionHandled)
                    initialEmissionHandled = true
                }
                markSyncSuccess(uid)
            }
    }

    private suspend fun reconcileSavedTranslations(
        uid: String,
        remoteDocs: List<SavedTranslationDoc>,
        isFirstSnapshot: Boolean
    ) {
        val remoteById = remoteDocs.associateBy { it.id }
        val localSaved = historyRepository.getSavedTranslationsOnce()
        val localByDocId = localSaved.associateBy { itemDocId(it) }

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
                    firestoreRepo.upsertSavedTranslation(
                        uid = uid,
                        docId = docId,
                        originalText = local.originalText,
                        translatedText = local.translatedText,
                        pronunciation = local.pronunciation,
                        sourceLanguage = local.sourceLanguage,
                        targetLanguage = local.targetLanguage,
                        detectedLanguage = local.detectedLanguage,
                        clientCreatedAtMs = local.timestamp
                    ).onFailure { markSyncError(it) }
                }
            }
        }

        // 3. Handle remote removals of items seen earlier in this session
        val removedFromRemote = knownRemoteSavedIds.filter { !remoteById.containsKey(it) && !pendingSavedUploads.contains(it) }
        for (removedId in removedFromRemote) {
            historyRepository.deleteSavedByMatcher { itemDocId(it) == removedId }
            pendingSavedDeletes.remove(removedId)
        }

        knownRemoteSavedIds.clear()
        knownRemoteSavedIds.addAll(remoteById.keys)
        val newConfirmed = (remoteById.keys + pendingSavedUploads).toSet()
        saveConfirmedSet(KEY_CONFIRMED_SAVED_PREFIX, uid, newConfirmed)
    }

    // --- Custom Dictionary Sync ---

    private suspend fun observeAndSyncDictionary(uid: String) {
        var initialEmissionHandled = false
        firestoreRepo.observeDictionaryPhrases(uid)
            .catch { err ->
                if (err is CancellationException) throw err
                Log.w(TAG, "Dictionary listener stopped", err)
                markSyncError(err)
            }
            .collect { remoteDocs ->
                if (activeUid != uid) return@collect
                mergeMutex.withLock {
                    if (activeUid != uid) return@withLock
                    reconcileDictionary(uid, remoteDocs, isFirstSnapshot = !initialEmissionHandled)
                    initialEmissionHandled = true
                }
                markSyncSuccess(uid)
            }
    }

    private suspend fun reconcileDictionary(
        uid: String,
        remoteDocs: List<DictionaryPhraseDoc>,
        isFirstSnapshot: Boolean
    ) {
        val remoteById = remoteDocs.associateBy { it.id }
        val localList = customDictionaryRepository.getAllOnce()
        val localByDocId = localList.associateBy { dictDocId(it) }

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
                    firestoreRepo.upsertDictionaryPhrase(
                        uid = uid,
                        docId = docId,
                        originalText = local.originalText,
                        translatedText = local.translatedText,
                        pronunciation = local.pronunciation,
                        sourceLanguage = local.sourceLanguage,
                        targetLanguage = local.targetLanguage,
                        clientCreatedAtMs = local.createdAt
                    ).onFailure { markSyncError(it) }
                }
            }
        }

        val removedFromRemote = knownRemoteDictIds.filter { !remoteById.containsKey(it) && !pendingDictUploads.contains(it) }
        for (removedId in removedFromRemote) {
            customDictionaryRepository.deleteByMatcher { dictDocId(it) == removedId }
            pendingDictDeletes.remove(removedId)
        }

        knownRemoteDictIds.clear()
        knownRemoteDictIds.addAll(remoteById.keys)
        saveConfirmedSet(KEY_CONFIRMED_DICT_PREFIX, uid, (remoteById.keys + pendingDictUploads).toSet())
    }

    // --- Ana Chatbot Conversations & Messages Sync ---

    private suspend fun observeAndSyncConversations(uid: String) {
        var initialEmissionHandled = false
        firestoreRepo.observeConversations(uid)
            .catch { err ->
                if (err is CancellationException) throw err
                Log.w(TAG, "Chatbot conversations listener stopped", err)
                markSyncError(err)
            }
            .collect { remoteDocs ->
                if (activeUid != uid) return@collect
                mergeMutex.withLock {
                    if (activeUid != uid) return@withLock
                    reconcileConversations(uid, remoteDocs, isFirstSnapshot = !initialEmissionHandled)
                    initialEmissionHandled = true
                }
                markSyncSuccess(uid)
            }
    }

    private suspend fun reconcileConversations(
        uid: String,
        remoteDocs: List<ChatbotConversationDoc>,
        isFirstSnapshot: Boolean
    ) {
        val remoteBySyncId = remoteDocs.associateBy { it.id }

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
                remoteConvVersions[syncId] = versionToken
                val msgsResult = firestoreRepo.getMessagesOnce(uid, syncId)
                msgsResult.onSuccess { remoteMsgs ->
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
                        )
                    }
                    knownRemoteMsgIds[syncId] = remoteIds + localUnsyncedToKeep.map { it.id }
                }.onFailure { markSyncError(it) }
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
            for (msg in messages) {
                firestoreRepo.saveConversationMessageAtomic(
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
                ).onFailure { markSyncError(it) }
            }
        }

        // 3. Delete locally if removed remotely during active session
        val removedRemote = knownRemoteConvIds.filter { !remoteBySyncId.containsKey(it) && !pendingConvUploads.contains(it) }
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
        saveConfirmedSet(KEY_CONFIRMED_CONV_PREFIX, uid, (remoteBySyncId.keys + pendingConvUploads).toSet())
    }

    // --- Preferences Sync ---

    private suspend fun observeAndSyncPreferences(uid: String) {
        var initialHandled = false
        firestoreRepo.observePreferences(uid)
            .catch { err ->
                if (err is CancellationException) throw err
                Log.w(TAG, "Preferences listener stopped", err)
                markSyncError(err)
            }
            .collect { remotePrefs ->
                if (activeUid != uid) return@collect
                if (remotePrefs == null) {
                    val localDoc = readLocalPreferences().copy(
                        clientUpdatedAtMs = getLocalPrefsUpdatedAtMs().takeIf { it > 0L }
                            ?: System.currentTimeMillis()
                    )
                    firestoreRepo.upsertPreferences(uid, localDoc)
                        .onFailure { markSyncError(it) }
                } else {
                    val localUpdatedMs = getLocalPrefsUpdatedAtMs()
                    val currentLocal = readLocalPreferences()
                    if (!initialHandled && localUpdatedMs > remotePrefs.clientUpdatedAtMs && !prefsEquivalent(currentLocal, remotePrefs)) {
                        firestoreRepo.upsertPreferences(uid, currentLocal.copy(clientUpdatedAtMs = localUpdatedMs))
                            .onFailure { markSyncError(it) }
                    } else if (!prefsEquivalent(currentLocal, remotePrefs)) {
                        try {
                            isApplyingRemotePrefs = true
                            applyRemotePreferences(remotePrefs)
                            setLocalPrefsUpdatedAtMs(remotePrefs.clientUpdatedAtMs)
                        } finally {
                            isApplyingRemotePrefs = false
                        }
                    }
                }
                initialHandled = true
                markSyncSuccess(uid)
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
                firestoreRepo.upsertSavedTranslation(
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
                    markSyncSuccess(uid)
                }.onFailure { markSyncError(it) }
            } else {
                pendingSavedUploads.remove(docId)
                pendingSavedDeletes.add(docId)
                firestoreRepo.deleteSavedTranslation(uid, docId)
                    .onSuccess {
                        pendingSavedDeletes.remove(docId)
                        markSyncSuccess(uid)
                    }
                    .onFailure { markSyncError(it) }
            }
        }
    }

    fun onSavedTranslationUpdated(item: TranslationItem) {
        if (!item.isSaved) return
        val uid = activeUid ?: return
        val docId = itemDocId(item)
        scope.launch(Dispatchers.IO) {
            firestoreRepo.upsertSavedTranslation(
                uid = uid,
                docId = docId,
                originalText = item.originalText,
                translatedText = item.translatedText,
                pronunciation = item.pronunciation,
                sourceLanguage = item.sourceLanguage,
                targetLanguage = item.targetLanguage,
                detectedLanguage = item.detectedLanguage,
                clientCreatedAtMs = item.timestamp
            ).onSuccess { markSyncSuccess(uid) }
                .onFailure { markSyncError(it) }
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
                markSyncSuccess(uid)
            }.onFailure { markSyncError(it) }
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
                    markSyncSuccess(uid)
                }
                .onFailure { markSyncError(it) }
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
                markSyncSuccess(uid)
            }.onFailure { markSyncError(it) }
        }
    }

    fun onChatbotMessagesTruncated(conversationId: Long, afterOrderIndex: Long) {
        val uid = activeUid ?: return
        val syncId = getSyncIdForLocalConv(conversationId) ?: return
        scope.launch(Dispatchers.IO) {
            firestoreRepo.deleteMessagesAfterOrder(uid, syncId, afterOrderIndex)
                .onSuccess { markSyncSuccess(uid) }
                .onFailure { markSyncError(it) }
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
            ).onSuccess { markSyncSuccess(uid) }
                .onFailure { markSyncError(it) }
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
                    markSyncSuccess(uid)
                }
                .onFailure { markSyncError(it) }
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
            firestoreRepo.upsertPreferences(uid, doc)
                .onSuccess { markSyncSuccess(uid) }
                .onFailure { markSyncError(it) }
        }
    }

    // --- Helpers ---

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

    private fun markSyncSuccess(uid: String) {
        val now = System.currentTimeMillis()
        syncPrefs.edit().putLong("$KEY_LAST_SYNCED_PREFIX$uid", now).apply()
        _accountState.update {
            if (it.userId == uid) {
                it.copy(
                    isSyncing = false,
                    syncErrorMessage = null,
                    lastSyncedAtMs = now
                )
            } else it
        }
    }

    private fun markSyncError(err: Throwable) {
        val message = err.localizedMessage?.takeIf { it.isNotBlank() }
            ?: "Não foi possível sincronizar agora."
        _accountState.update {
            it.copy(
                isSyncing = false,
                syncErrorMessage = message
            )
        }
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
