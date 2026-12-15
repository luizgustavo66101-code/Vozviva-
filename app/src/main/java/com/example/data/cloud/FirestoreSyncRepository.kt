package com.example.data.cloud

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreSyncRepository(
    private val firestoreProvider: () -> FirebaseFirestore?,
    private val authProvider: () -> FirebaseAuth? = {
        try {
            Firebase.auth
        } catch (_: Throwable) {
            null
        }
    }
) : CloudSyncStore {
    constructor(db: FirebaseFirestore, auth: FirebaseAuth = Firebase.auth) : this(
        firestoreProvider = { db },
        authProvider = { auth }
    )

    constructor(context: Context) : this(
        firestoreProvider = {
            try {
                val appContext = context.applicationContext ?: context
                if (FirebaseApp.getApps(appContext).isEmpty()) {
                    FirebaseApp.initializeApp(appContext)
                }
                val databaseId = appContext.getString(R.string.firestore_database_id)
                FirebaseFirestore.getInstance(databaseId)
            } catch (t: Throwable) {
                Log.w(TAG, "FirebaseFirestore unavailable in current environment", t)
                null
            }
        },
        authProvider = {
            try {
                Firebase.auth
            } catch (_: Throwable) {
                null
            }
        }
    )

    companion object {
        private const val TAG = "FirestoreSyncRepo"
        private const val COL_USERS = "users"
        private const val COL_SAVED_TRANSLATIONS = "saved_translations"
        private const val COL_DICTIONARY_PHRASES = "dictionary_phrases"
        private const val COL_CHATBOT_CONVERSATIONS = "chatbot_conversations"
        private const val COL_CHATBOT_MESSAGES = "messages"
        private const val COL_PREFERENCES = "preferences"
        private const val DOC_APP_PREFERENCES = "app"
    }

    private fun requireActiveUid(expectedUid: String): String {
        val currentUid = authProvider()?.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(currentUid == expectedUid) { "Signed-in user changed; refusing cross-user Firestore operation." }
        return currentUid
    }

    private fun requireDb(): FirebaseFirestore =
        firestoreProvider() ?: throw IllegalStateException("Firestore instance unavailable.")

    private inline fun <T> unwrapSnapshotStreamErrors(
        uid: String,
        path: String,
        crossinline flowBuilder: (FirebaseFirestore) -> Flow<T>
    ): Flow<T> = flow {
        val activeUid = authProvider()?.currentUser?.uid
        if (activeUid.isNullOrBlank() || activeUid != uid) {
            return@flow
        }
        val db = firestoreProvider() ?: return@flow
        emitAll(
            flowBuilder(db).catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val toLog = firestoreError ?: (error as? Exception)
                if (toLog != null && authProvider()?.currentUser?.uid == uid) {
                    handleFirestoreError(toLog, OperationType.LIST, path)
                }
                throw error
            }
        )
    }

    // --- User Profile ---

    override suspend fun ensureUserProfile(
        uid: String,
        displayName: String?,
        email: String?
    ): Result<Unit> {
        val path = "$COL_USERS/$uid"
        return try {
            requireActiveUid(uid)
            val docRef = requireDb().collection(COL_USERS).document(uid)
            val snapshot = docRef.get().await()
            val cleanName = displayName?.trim()?.take(120)?.takeIf { it.isNotEmpty() }
            val cleanEmail = email?.trim()?.take(254)?.takeIf { it.isNotEmpty() }
            if (!snapshot.exists()) {
                val createPayload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "email" to cleanEmail,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(createPayload).await()
            } else {
                val existingName = snapshot.getString("displayName")?.trim()?.take(120)?.takeIf { it.isNotEmpty() }
                val existingEmail = snapshot.getString("email")?.trim()?.take(254)?.takeIf { it.isNotEmpty() }
                if (existingName == cleanName && existingEmail == cleanEmail) {
                    return Result.success(Unit)
                }
                val updatePayload = mutableMapOf<String, Any?>(
                    "displayName" to cleanName,
                    "email" to cleanEmail,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Saved Translations ---

    override fun observeSavedTranslations(uid: String): Flow<RemoteSyncSnapshot<List<SavedTranslationDoc>>> {
        val path = "$COL_USERS/$uid/$COL_SAVED_TRANSLATIONS"
        return unwrapSnapshotStreamErrors(uid, path) { db ->
            db.collection(COL_USERS).document(uid)
                .collection(COL_SAVED_TRANSLATIONS)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    RemoteSyncSnapshot(
                        data = snap.toObjects(
                            SavedTranslationDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ),
                        isFromCache = snap.metadata.isFromCache
                    )
                }
        }
    }

    override suspend fun upsertSavedTranslation(
        uid: String,
        docId: String,
        originalText: String,
        translatedText: String,
        pronunciation: String?,
        sourceLanguage: String,
        targetLanguage: String,
        detectedLanguage: String,
        clientCreatedAtMs: Long
    ): Result<Unit> {
        val cleanDocId = SyncIdUtils.sanitizeDocumentId(docId, "tr")
        val path = "$COL_USERS/$uid/$COL_SAVED_TRANSLATIONS/$cleanDocId"
        return try {
            requireActiveUid(uid)
            val cleanOriginal = originalText.trim().take(8000)
            val cleanTranslated = translatedText.trim().take(8000)
            require(cleanOriginal.isNotEmpty() && cleanTranslated.isNotEmpty()) {
                "Original and translated text must not be blank"
            }
            val cleanPronunciation = pronunciation?.trim()?.take(8000)?.takeIf { it.isNotEmpty() }
            val cleanSource = sourceLanguage.trim().ifBlank { "auto" }.take(32)
            val cleanTarget = targetLanguage.trim().ifBlank { "en" }.take(32)
            val cleanDetected = detectedLanguage.trim().ifBlank { "Detectado" }.take(64)
            val safeCreatedMs = clientCreatedAtMs.coerceAtLeast(0L)

            val docRef = requireDb().collection(COL_USERS).document(uid)
                .collection(COL_SAVED_TRANSLATIONS).document(cleanDocId)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mutableMapOf<String, Any?>(
                    "originalText" to cleanOriginal,
                    "translatedText" to cleanTranslated,
                    "pronunciation" to cleanPronunciation,
                    "sourceLanguage" to cleanSource,
                    "targetLanguage" to cleanTarget,
                    "detectedLanguage" to cleanDetected,
                    "clientCreatedAtMs" to safeCreatedMs,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            } else {
                val existingPronunciation = existing.getString("pronunciation")?.trim()
                val existingDetected = existing.getString("detectedLanguage")?.trim()
                if (cleanPronunciation == existingPronunciation && cleanDetected == existingDetected) {
                    return Result.success(Unit)
                }
                val updatePayload = mutableMapOf<String, Any?>(
                    "pronunciation" to cleanPronunciation,
                    "detectedLanguage" to cleanDetected,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteSavedTranslation(uid: String, docId: String): Result<Unit> {
        val cleanDocId = SyncIdUtils.sanitizeDocumentId(docId, "tr")
        val path = "$COL_USERS/$uid/$COL_SAVED_TRANSLATIONS/$cleanDocId"
        return try {
            requireActiveUid(uid)
            requireDb().collection(COL_USERS).document(uid)
                .collection(COL_SAVED_TRANSLATIONS).document(cleanDocId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Custom Dictionary Phrases ---

    override fun observeDictionaryPhrases(uid: String): Flow<RemoteSyncSnapshot<List<DictionaryPhraseDoc>>> {
        val path = "$COL_USERS/$uid/$COL_DICTIONARY_PHRASES"
        return unwrapSnapshotStreamErrors(uid, path) { db ->
            db.collection(COL_USERS).document(uid)
                .collection(COL_DICTIONARY_PHRASES)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    RemoteSyncSnapshot(
                        data = snap.toObjects(
                            DictionaryPhraseDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ),
                        isFromCache = snap.metadata.isFromCache
                    )
                }
        }
    }

    override suspend fun upsertDictionaryPhrase(
        uid: String,
        docId: String,
        originalText: String,
        translatedText: String,
        pronunciation: String,
        sourceLanguage: String,
        targetLanguage: String,
        clientCreatedAtMs: Long
    ): Result<Unit> {
        val cleanDocId = SyncIdUtils.sanitizeDocumentId(docId, "dict")
        val path = "$COL_USERS/$uid/$COL_DICTIONARY_PHRASES/$cleanDocId"
        return try {
            requireActiveUid(uid)
            val cleanOrig = originalText.trim().take(2000)
            val cleanTrans = translatedText.trim().take(2000)
            require(cleanOrig.isNotEmpty() && cleanTrans.isNotEmpty()) {
                "Dictionary phrase text must not be blank"
            }
            val cleanPron = pronunciation.trim().take(2000)
            val cleanSrc = sourceLanguage.trim().ifBlank { "pt-BR" }.take(32)
            val cleanTgt = targetLanguage.trim().ifBlank { "en-US" }.take(32)
            val safeCreatedMs = clientCreatedAtMs.coerceAtLeast(0L)

            val docRef = requireDb().collection(COL_USERS).document(uid)
                .collection(COL_DICTIONARY_PHRASES).document(cleanDocId)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "originalText" to cleanOrig,
                    "translatedText" to cleanTrans,
                    "pronunciation" to cleanPron,
                    "sourceLanguage" to cleanSrc,
                    "targetLanguage" to cleanTgt,
                    "clientCreatedAtMs" to safeCreatedMs,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else if (existing.getString("pronunciation")?.trim() != cleanPron) {
                docRef.update(
                    mapOf(
                        "pronunciation" to cleanPron,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteDictionaryPhrase(uid: String, docId: String): Result<Unit> {
        val cleanDocId = SyncIdUtils.sanitizeDocumentId(docId, "dict")
        val path = "$COL_USERS/$uid/$COL_DICTIONARY_PHRASES/$cleanDocId"
        return try {
            requireActiveUid(uid)
            requireDb().collection(COL_USERS).document(uid)
                .collection(COL_DICTIONARY_PHRASES).document(cleanDocId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Ana Chatbot Conversations & Messages ---

    override fun observeConversations(uid: String): Flow<RemoteSyncSnapshot<List<ChatbotConversationDoc>>> {
        val path = "$COL_USERS/$uid/$COL_CHATBOT_CONVERSATIONS"
        return unwrapSnapshotStreamErrors(uid, path) { db ->
            db.collection(COL_USERS).document(uid)
                .collection(COL_CHATBOT_CONVERSATIONS)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    RemoteSyncSnapshot(
                        data = snap.toObjects(
                            ChatbotConversationDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ),
                        isFromCache = snap.metadata.isFromCache
                    )
                }
        }
    }

    override suspend fun getMessagesOnce(uid: String, convSyncId: String): Result<List<ChatbotMessageDoc>> {
        val cleanConvId = SyncIdUtils.sanitizeDocumentId(convSyncId, "conv")
        val path = "$COL_USERS/$uid/$COL_CHATBOT_CONVERSATIONS/$cleanConvId/$COL_CHATBOT_MESSAGES"
        return try {
            requireActiveUid(uid)
            val snap = requireDb().collection(COL_USERS).document(uid)
                .collection(COL_CHATBOT_CONVERSATIONS).document(cleanConvId)
                .collection(COL_CHATBOT_MESSAGES)
                .orderBy("orderIndex")
                .get()
                .await()
            val messages = snap.toObjects(
                ChatbotMessageDoc::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(messages)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    fun observeMessages(uid: String, convSyncId: String): Flow<RemoteSyncSnapshot<List<ChatbotMessageDoc>>> {
        val cleanConvId = SyncIdUtils.sanitizeDocumentId(convSyncId, "conv")
        val path = "$COL_USERS/$uid/$COL_CHATBOT_CONVERSATIONS/$cleanConvId/$COL_CHATBOT_MESSAGES"
        return unwrapSnapshotStreamErrors(uid, path) { db ->
            db.collection(COL_USERS).document(uid)
                .collection(COL_CHATBOT_CONVERSATIONS).document(cleanConvId)
                .collection(COL_CHATBOT_MESSAGES)
                .orderBy("orderIndex")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    RemoteSyncSnapshot(
                        data = snap.toObjects(
                            ChatbotMessageDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ),
                        isFromCache = snap.metadata.isFromCache
                    )
                }
        }
    }

    override suspend fun saveConversationMessageAtomic(
        uid: String,
        convSyncId: String,
        title: String,
        pinned: Boolean,
        convCreatedAtMs: Long,
        convUpdatedAtMs: Long,
        messageId: String,
        role: String,
        text: String,
        orderIndex: Long,
        msgCreatedAtMs: Long
    ): Result<Unit> {
        val cleanConvId = SyncIdUtils.sanitizeDocumentId(convSyncId, "conv")
        val cleanMsgId = SyncIdUtils.sanitizeDocumentId(messageId, "msg")
        val path = "$COL_USERS/$uid/$COL_CHATBOT_CONVERSATIONS/$cleanConvId/$COL_CHATBOT_MESSAGES/$cleanMsgId"
        return try {
            requireActiveUid(uid)
            val cleanTitle = title.trim().ifBlank { "Nova conversa" }.take(120)
            val cleanText = text.trim().take(16000)
            require(cleanText.isNotEmpty()) { "Chatbot message text must not be blank" }
            val normalizedRole = if (role == "USER") "USER" else "ASSISTANT"

            val db = requireDb()
            val convRef = db.collection(COL_USERS).document(uid)
                .collection(COL_CHATBOT_CONVERSATIONS).document(cleanConvId)
            val msgRef = convRef.collection(COL_CHATBOT_MESSAGES).document(cleanMsgId)

            val existingConv = convRef.get().await()
            val existingMsg = msgRef.get().await()
            val batch = db.batch()

            if (!existingConv.exists()) {
                batch.set(
                    convRef,
                    mapOf(
                        "title" to cleanTitle,
                        "pinned" to pinned,
                        "clientCreatedAtMs" to convCreatedAtMs.coerceAtLeast(0L),
                        "clientUpdatedAtMs" to convUpdatedAtMs.coerceAtLeast(0L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    convRef,
                    mapOf(
                        "title" to cleanTitle,
                        "pinned" to pinned,
                        "clientUpdatedAtMs" to convUpdatedAtMs.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (!existingMsg.exists()) {
                batch.set(
                    msgRef,
                    mapOf(
                        "role" to normalizedRole,
                        "text" to cleanText,
                        "orderIndex" to orderIndex.coerceAtLeast(0L),
                        "clientCreatedAtMs" to msgCreatedAtMs.coerceAtLeast(0L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    msgRef,
                    mapOf(
                        "text" to cleanText,
                        "orderIndex" to orderIndex.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateConversationMeta(
        uid: String,
        convSyncId: String,
        title: String,
        pinned: Boolean,
        clientUpdatedAtMs: Long
    ): Result<Unit> {
        val cleanConvId = SyncIdUtils.sanitizeDocumentId(convSyncId, "conv")
        val path = "$COL_USERS/$uid/$COL_CHATBOT_CONVERSATIONS/$cleanConvId"
        return try {
            requireActiveUid(uid)
            val convRef = requireDb().collection(COL_USERS).document(uid)
                .collection(COL_CHATBOT_CONVERSATIONS).document(cleanConvId)
            val existing = convRef.get().await()
            if (!existing.exists()) {
                return Result.success(Unit)
            }
            convRef.update(
                mapOf(
                    "title" to title.trim().ifBlank { "Nova conversa" }.take(120),
                    "pinned" to pinned,
                    "clientUpdatedAtMs" to clientUpdatedAtMs.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteMessagesAfterOrder(
        uid: String,
        convSyncId: String,
        afterOrderIndex: Long
    ): Result<Unit> {
        val cleanConvId = SyncIdUtils.sanitizeDocumentId(convSyncId, "conv")
        val path = "$COL_USERS/$uid/$COL_CHATBOT_CONVERSATIONS/$cleanConvId/$COL_CHATBOT_MESSAGES"
        return try {
            requireActiveUid(uid)
            val db = requireDb()
            val msgsRef = db.collection(COL_USERS).document(uid)
                .collection(COL_CHATBOT_CONVERSATIONS).document(cleanConvId)
                .collection(COL_CHATBOT_MESSAGES)
            val toDelete = msgsRef.whereGreaterThan("orderIndex", afterOrderIndex).get().await()
            if (toDelete.isEmpty) return Result.success(Unit)
            val batch = db.batch()
            toDelete.documents.forEach { doc -> batch.delete(doc.reference) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteConversationAndMessages(uid: String, convSyncId: String): Result<Unit> {
        val cleanConvId = SyncIdUtils.sanitizeDocumentId(convSyncId, "conv")
        val path = "$COL_USERS/$uid/$COL_CHATBOT_CONVERSATIONS/$cleanConvId"
        return try {
            requireActiveUid(uid)
            val db = requireDb()
            val convRef = db.collection(COL_USERS).document(uid)
                .collection(COL_CHATBOT_CONVERSATIONS).document(cleanConvId)
            val messages = convRef.collection(COL_CHATBOT_MESSAGES).get().await()
            for (chunk in messages.documents.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            convRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- User Preferences ---

    override fun observePreferences(uid: String): Flow<RemoteSyncSnapshot<UserPreferencesDoc?>> {
        val path = "$COL_USERS/$uid/$COL_PREFERENCES/$DOC_APP_PREFERENCES"
        return unwrapSnapshotStreamErrors(uid, path) { db ->
            db.collection(COL_USERS).document(uid)
                .collection(COL_PREFERENCES).document(DOC_APP_PREFERENCES)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    val doc = if (!snap.exists()) null
                    else snap.toObject(
                        UserPreferencesDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    RemoteSyncSnapshot(
                        data = doc,
                        isFromCache = snap.metadata.isFromCache
                    )
                }
        }
    }

    override suspend fun upsertPreferences(
        uid: String,
        prefsDoc: UserPreferencesDoc
    ): Result<Unit> {
        val path = "$COL_USERS/$uid/$COL_PREFERENCES/$DOC_APP_PREFERENCES"
        return try {
            requireActiveUid(uid)
            val docRef = requireDb().collection(COL_USERS).document(uid)
                .collection(COL_PREFERENCES).document(DOC_APP_PREFERENCES)
            val existing = docRef.get().await()
            val baseFields = mutableMapOf<String, Any?>(
                "voiceSource" to prefsDoc.voiceSource?.trim()?.take(32)?.takeIf { it.isNotEmpty() },
                "voiceTarget" to prefsDoc.voiceTarget?.trim()?.take(32)?.takeIf { it.isNotEmpty() },
                "voiceAnchor" to prefsDoc.voiceAnchor?.trim()?.take(32)?.takeIf { it.isNotEmpty() },
                "voiceLastPartner" to prefsDoc.voiceLastPartner?.trim()?.take(32)?.takeIf { it.isNotEmpty() },
                "textSource" to prefsDoc.textSource?.trim()?.take(32)?.takeIf { it.isNotEmpty() },
                "textTarget" to prefsDoc.textTarget?.trim()?.take(32)?.takeIf { it.isNotEmpty() },
                "textAnchor" to prefsDoc.textAnchor?.trim()?.take(32)?.takeIf { it.isNotEmpty() },
                "textLastPartner" to prefsDoc.textLastPartner?.trim()?.take(32)?.takeIf { it.isNotEmpty() },
                "voiceGender" to if (prefsDoc.voiceGender == "MALE") "MALE" else "FEMALE",
                "speechRate" to prefsDoc.speechRate.coerceIn(0.5, 2.0),
                "speechPitch" to prefsDoc.speechPitch.coerceIn(0.5, 1.5),
                "autoSpeakVoiceTranslation" to prefsDoc.autoSpeakVoiceTranslation,
                "naturalizeTranslationEnabled" to prefsDoc.naturalizeTranslationEnabled,
                "confirmLongTextEnabled" to prefsDoc.confirmLongTextEnabled,
                "confirmLongTextLimit" to prefsDoc.confirmLongTextLimit.coerceIn(100L, 1000L),
                "historyGlassEnabled" to prefsDoc.historyGlassEnabled,
                "clientUpdatedAtMs" to prefsDoc.clientUpdatedAtMs.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as MutableMap<String, Any>

            if (!existing.exists()) {
                baseFields["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(baseFields).await()
            } else {
                docRef.update(baseFields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Full Account Data Deletion (Google Play / LGPD) ---

    override suspend fun deleteAllUserData(uid: String): Result<Unit> {
        val rootPath = "$COL_USERS/$uid"
        return try {
            requireActiveUid(uid)
            val db = requireDb()
            val userRef = db.collection(COL_USERS).document(uid)

            suspend fun deleteCollectionDocs(docs: List<DocumentSnapshot>) {
                for (chunk in docs.chunked(400)) {
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }

            // 1. Saved translations
            val savedSnap = userRef.collection(COL_SAVED_TRANSLATIONS).get().await()
            if (!savedSnap.isEmpty) {
                deleteCollectionDocs(savedSnap.documents)
            }

            // 2. Dictionary phrases
            val dictSnap = userRef.collection(COL_DICTIONARY_PHRASES).get().await()
            if (!dictSnap.isEmpty) {
                deleteCollectionDocs(dictSnap.documents)
            }

            // 3. Chatbot conversations + nested messages subcollections
            val convSnap = userRef.collection(COL_CHATBOT_CONVERSATIONS).get().await()
            for (convDoc in convSnap.documents) {
                val msgSnap = convDoc.reference.collection(COL_CHATBOT_MESSAGES).get().await()
                if (!msgSnap.isEmpty) {
                    deleteCollectionDocs(msgSnap.documents)
                }
                convDoc.reference.delete().await()
            }

            // 4. Synced preferences doc ('app')
            val prefDoc = userRef.collection(COL_PREFERENCES).document(DOC_APP_PREFERENCES).get().await()
            if (prefDoc.exists()) {
                prefDoc.reference.delete().await()
            }

            // 5. User profile root document
            val profileDoc = userRef.get().await()
            if (profileDoc.exists()) {
                userRef.delete().await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, rootPath)
            Result.failure(e)
        }
    }
}
