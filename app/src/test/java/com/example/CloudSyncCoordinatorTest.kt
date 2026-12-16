package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import com.example.data.cloud.AccountDeleteOutcome
import com.example.data.cloud.AccountSyncUiState
import com.example.data.cloud.ChatbotConversationDoc
import com.example.data.cloud.ChatbotMessageDoc
import com.example.data.cloud.CloudAuthGateway
import com.example.data.cloud.CloudAuthUser
import com.example.data.cloud.CloudSignInResult
import com.example.data.cloud.CloudSyncCoordinator
import com.example.data.cloud.CloudSyncStore
import com.example.data.cloud.DictionaryPhraseDoc
import com.example.data.cloud.GoogleAuthManager
import com.example.data.cloud.GoogleSignInOutcome
import com.example.data.cloud.RemoteSyncSnapshot
import com.example.data.cloud.SavedTranslationDoc
import com.example.data.cloud.SyncIdUtils
import com.example.data.cloud.UserPreferencesDoc
import com.example.data.local.AppDatabase
import com.example.data.local.ChatbotHistoryRepository
import com.example.data.local.CustomDictionaryRepository
import com.example.data.local.HistoryAppearancePreferences
import com.example.data.local.LongTextConfirmationPreferences
import com.example.data.local.TranslationHistoryRepository
import com.example.data.local.TranslationNaturalizationPreferences
import com.example.data.local.VoicePreferences
import com.example.ui.TranslationViewModel
import com.example.ui.components.HamburgerDrawerSheet
import com.example.ui.components.SimpleSettingsBottomSheet
import com.example.ui.components.settings.SettingsAccountSection
import com.example.ui.theme.VozVivaTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class CloudSyncCoordinatorTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var viewModelStore: ViewModelStore
    private lateinit var viewModel: TranslationViewModel

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        runBlocking {
            HistoryAppearancePreferences(app).clear()
            LongTextConfirmationPreferences(app).clear()
            TranslationNaturalizationPreferences(app).clear()
            VoicePreferences(app).clear()
            app.getSharedPreferences("vozviva_cloud_sync_map", Context.MODE_PRIVATE)
                .edit().clear().commit()
            val db = AppDatabase.getInstance(app)
            db.translationDao().clearAll()
            db.customDictionaryDao().clearAll()
            db.chatbotDao().clearAllMessages()
            db.chatbotDao().clearAllConversations()
        }
        viewModelStore = ViewModelStore()
        viewModel = ViewModelProvider(
            viewModelStore,
            ViewModelProvider.AndroidViewModelFactory(app)
        )[TranslationViewModel::class.java]
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        runBlocking {
            HistoryAppearancePreferences(app).clear()
            LongTextConfirmationPreferences(app).clear()
            TranslationNaturalizationPreferences(app).clear()
            VoicePreferences(app).clear()
            app.getSharedPreferences("vozviva_cloud_sync_map", Context.MODE_PRIVATE)
                .edit().clear().commit()
            val db = AppDatabase.getInstance(app)
            db.translationDao().clearAll()
            db.customDictionaryDao().clearAll()
            db.chatbotDao().clearAllMessages()
            db.chatbotDao().clearAllConversations()
        }
    }

    @Test
    fun `sync id utils produce deterministic cross-platform IDs and sanitize invalid IDs`() {
        val trId1 = SyncIdUtils.savedTranslationDocId("PT-BR ", " en-US", " Bom dia ", " Good morning ")
        val trId2 = SyncIdUtils.savedTranslationDocId("pt-br", "en-us", "Bom dia", "Good morning")
        assertEquals(trId1, trId2)
        assertTrue(trId1.matches(Regex("^tr_[0-9a-f]{24}$")))

        val dictId1 = SyncIdUtils.dictionaryPhraseDocId(" Bom Dia ", " Good Morning ")
        val dictId2 = SyncIdUtils.dictionaryPhraseDocId("bom dia", "good morning")
        assertEquals(dictId1, dictId2)
        assertTrue(dictId1.matches(Regex("^dict_[0-9a-f]{24}$")))

        val conv1 = SyncIdUtils.newConversationSyncId()
        val conv2 = SyncIdUtils.newConversationSyncId()
        assertNotEquals(conv1, conv2)
        assertTrue(conv1.matches(Regex("^conv_[0-9a-f]{24}$")))

        assertEquals("valid_id-123", SyncIdUtils.sanitizeDocumentId(" valid_id-123 ", "tr"))
        val sanitized = SyncIdUtils.sanitizeDocumentId("bad/id with spaces", "tr")
        assertTrue(sanitized.matches(Regex("^tr_[0-9a-f]{24}$")))
    }

    @Test
    fun `settings account section renders signed out CTA and triggers Google sign-in`() {
        var signInClicked = false
        composeTestRule.setContent {
            VozVivaTheme {
                SettingsAccountSection(
                    accountState = AccountSyncUiState(isSignedIn = false),
                    onSignInClick = { signInClicked = true },
                    onSyncNowClick = {},
                    onSignOutClick = {},
                    onDismissError = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_account_section").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_account_google_sign_in")
            .assertIsDisplayed()
            .performClick()
        assertTrue(signInClicked)
    }

    @Test
    fun `settings account section shows signed in card, sync status, error dismiss, and sign-out confirmation`() {
        var syncClicked = false
        var signOutConfirmed = false
        var errorDismissed = false

        composeTestRule.setContent {
            VozVivaTheme {
                SettingsAccountSection(
                    accountState = AccountSyncUiState(
                        isSignedIn = true,
                        userId = "uid_123",
                        displayName = "Luiz Gustavo",
                        email = "luiz@vozviva.app",
                        lastSyncedAtMs = 1_700_000_000_000L,
                        syncErrorMessage = "Falha de rede temporária"
                    ),
                    onSignInClick = {},
                    onSyncNowClick = { syncClicked = true },
                    onSignOutClick = { signOutConfirmed = true },
                    onDismissError = { errorDismissed = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("account_signed_in_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("Luiz Gustavo").assertIsDisplayed()
        composeTestRule.onNodeWithText("luiz@vozviva.app").assertIsDisplayed()
        composeTestRule.onNodeWithTag("account_sync_status_text").assertIsDisplayed()

        composeTestRule.onNodeWithTag("btn_account_sync_now").performClick()
        assertTrue(syncClicked)

        composeTestRule.onNodeWithTag("account_error_banner").assertIsDisplayed().performClick()
        assertTrue(errorDismissed)

        composeTestRule.onNodeWithTag("btn_account_sign_out").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("account_sign_out_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_account_sign_out_confirm").performClick()
        composeTestRule.waitForIdle()
        assertTrue(signOutConfirmed)
    }

    @Test
    fun `settings bottom sheet integrates account section cleanly`() {
        composeTestRule.setContent {
            VozVivaTheme {
                SimpleSettingsBottomSheet(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        assertFalse(viewModel.uiState.value.accountSync.isSignedIn)
        composeTestRule.onNodeWithTag("settings_account_section")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_account_google_sign_in")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `hamburger drawer renders account card in signed-in state and invokes callback`() {
        var accountCardClicked = false
        composeTestRule.setContent {
            VozVivaTheme {
                HamburgerDrawerSheet(
                    isVoiceModeActive = true,
                    isChatModeActive = false,
                    onOpenAiChatbot = {},
                    onSelectVoiceMode = {},
                    onSelectChatMode = {},
                    onOpenHistory = {},
                    onOpenSettings = {},
                    onCloseDrawer = {},
                    accountSync = AccountSyncUiState(
                        isSignedIn = true,
                        userId = "uid_abc",
                        displayName = "Maria Clara",
                        email = "maria@example.com"
                    ),
                    onAccountClick = { accountCardClicked = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("drawer_account_card")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.onNodeWithText("Maria Clara").assertIsDisplayed()
        assertTrue(accountCardClicked)
    }

    @Test
    fun `hamburger drawer shows sync error indicator when syncErrorMessage is present`() {
        composeTestRule.setContent {
            VozVivaTheme {
                HamburgerDrawerSheet(
                    isVoiceModeActive = true,
                    isChatModeActive = false,
                    onOpenAiChatbot = {},
                    onSelectVoiceMode = {},
                    onSelectChatMode = {},
                    onOpenHistory = {},
                    onOpenSettings = {},
                    onCloseDrawer = {},
                    accountSync = AccountSyncUiState(
                        isSignedIn = true,
                        userId = "uid_err",
                        displayName = "Bismarck",
                        email = "bismarck@example.com",
                        syncErrorMessage = "PERMISSION_DENIED"
                    ),
                    onAccountClick = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("drawer_account_card")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Bismarck").assertIsDisplayed()
        composeTestRule.onNodeWithText("Falha na sincronização").assertIsDisplayed()
    }

    @Test
    fun `cached empty snapshots do not upload default preferences or drop local items before server responds`() = runBlocking {
        val db = AppDatabase.getInstance(app)
        val historyRepo = TranslationHistoryRepository(db.translationDao())
        val dictRepo = CustomDictionaryRepository(db.customDictionaryDao())
        val chatRepo = ChatbotHistoryRepository(db.chatbotDao())

        historyRepo.saveTranslation(
            originalText = "Bom dia",
            translatedText = "Good morning",
            sourceLanguage = "pt",
            targetLanguage = "en",
            detectedLanguage = "Português",
            isSaved = true
        )
        dictRepo.addPhraseIfNotExists(
            originalText = "Como vai?",
            translatedText = "How are you?",
            pronunciation = "rau ar iu",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US"
        )

        var currentLocalPrefs = UserPreferencesDoc(textSource = "auto", textTarget = "en", voiceGender = "FEMALE")
        val appliedRemotePrefs = mutableListOf<UserPreferencesDoc>()

        val auth = FakeCloudAuthGateway()
        val store = FakeCloudSyncStore()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val coordinator = CloudSyncCoordinator(
            context = app,
            scope = scope,
            authGateway = auth,
            firestoreRepo = store,
            historyRepository = historyRepo,
            customDictionaryRepository = dictRepo,
            chatbotHistoryRepository = chatRepo,
            readLocalPreferences = { currentLocalPrefs },
            applyRemotePreferences = { doc ->
                appliedRemotePrefs.add(doc)
                currentLocalPrefs = doc
            },
            onConversationUpdatedFromCloud = {},
            isNetworkAvailable = { true }
        )

        try {
            coordinator.start()
            val user = CloudAuthUser("uid_cache_test", "Bismarck", "b@example.com")
            auth.emitUser(user)

            // Wait for sync session initialization
            awaitCondition {
                coordinator.accountState.value.isSignedIn &&
                    coordinator.accountState.value.isSyncing &&
                    store.profileCalls > 0
            }

            // Emit empty cache snapshots (just like a restarted/fresh emulator before server replies)
            store.savedFlow.value = RemoteSyncSnapshot(emptyList(), isFromCache = true)
            store.dictFlow.value = RemoteSyncSnapshot(emptyList(), isFromCache = true)
            store.convFlow.value = RemoteSyncSnapshot(emptyList(), isFromCache = true)
            store.prefsFlow.value = RemoteSyncSnapshot(null, isFromCache = true)

            kotlinx.coroutines.delay(150L)

            // Must NOT overwrite cloud preferences or lose local items on cached emissions
            assertEquals(0, store.upsertedPreferences.size)
            assertEquals(0, store.upsertedSaved.size)
            assertEquals(0, store.upsertedDict.size)
            assertEquals(1, historyRepo.getSavedTranslationsOnce().size)
            assertEquals(1, dictRepo.getAllOnce().size)
            assertTrue(coordinator.accountState.value.isSyncing)

            // Now server responds with customized remote preferences & empty collections
            val remotePrefs = UserPreferencesDoc(
                textSource = "pt",
                textTarget = "es",
                voiceGender = "MALE",
                speechRate = 1.4,
                naturalizeTranslationEnabled = false,
                clientUpdatedAtMs = 50_000L
            )
            store.savedFlow.value = RemoteSyncSnapshot(emptyList(), isFromCache = false)
            store.dictFlow.value = RemoteSyncSnapshot(emptyList(), isFromCache = false)
            store.convFlow.value = RemoteSyncSnapshot(emptyList(), isFromCache = false)
            store.prefsFlow.value = RemoteSyncSnapshot(remotePrefs, isFromCache = false)

            awaitCondition { !coordinator.accountState.value.isSyncing }

            assertNull(coordinator.accountState.value.syncErrorMessage)
            assertEquals(1, appliedRemotePrefs.size)
            assertEquals("MALE", currentLocalPrefs.voiceGender)
            assertEquals("es", currentLocalPrefs.textTarget)
            assertEquals(0, store.upsertedPreferences.size)
            assertEquals(1, store.upsertedSaved.size)
            assertEquals(1, store.upsertedDict.size)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `failed dictionary upload is never confirmed and retries on subsequent snapshot without deleting local phrase`() = runBlocking {
        val db = AppDatabase.getInstance(app)
        val historyRepo = TranslationHistoryRepository(db.translationDao())
        val dictRepo = CustomDictionaryRepository(db.customDictionaryDao())
        val chatRepo = ChatbotHistoryRepository(db.chatbotDao())

        dictRepo.addPhraseIfNotExists(
            originalText = "Obrigado",
            translatedText = "Thank you",
            pronunciation = "tenk iu",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US"
        )
        val phraseDocId = SyncIdUtils.dictionaryPhraseDocId("Obrigado", "Thank you")

        val auth = FakeCloudAuthGateway()
        val store = FakeCloudSyncStore().apply {
            dictUpsertError = IllegalStateException("Falha simulada na escrita do dicionário")
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val coordinator = CloudSyncCoordinator(
            context = app,
            scope = scope,
            authGateway = auth,
            firestoreRepo = store,
            historyRepository = historyRepo,
            customDictionaryRepository = dictRepo,
            chatbotHistoryRepository = chatRepo,
            readLocalPreferences = { UserPreferencesDoc() },
            applyRemotePreferences = {},
            onConversationUpdatedFromCloud = {},
            isNetworkAvailable = { true }
        )

        try {
            coordinator.start()
            val uid = "uid_retry_test"
            auth.emitUser(CloudAuthUser(uid, "Bismarck", "b@example.com"))
            awaitCondition { coordinator.accountState.value.isSignedIn && coordinator.accountState.value.isSyncing }

            store.savedFlow.value = RemoteSyncSnapshot(emptyList(), isFromCache = false)
            store.dictFlow.value = RemoteSyncSnapshot(emptyList(), isFromCache = false)
            store.convFlow.value = RemoteSyncSnapshot(emptyList(), isFromCache = false)
            store.prefsFlow.value = RemoteSyncSnapshot(UserPreferencesDoc(), isFromCache = false)

            awaitCondition {
                !coordinator.accountState.value.isSyncing &&
                    coordinator.accountState.value.syncErrorMessage != null
            }

            // Failed item must NOT be marked confirmed and MUST stay in Room
            val confirmed = app.getSharedPreferences("vozviva_cloud_sync_map", Context.MODE_PRIVATE)
                .getStringSet("confirmed_dict_$uid", emptySet())
                ?: emptySet()
            assertFalse(confirmed.contains(phraseDocId))
            assertEquals(1, dictRepo.getAllOnce().size)

            // Re-enable writes and trigger a retry via syncNow / fresh server snapshot
            store.dictUpsertError = null
            coordinator.syncNow()

            awaitCondition { store.upsertedDict.containsKey(phraseDocId) }

            assertEquals(1, dictRepo.getAllOnce().size)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `healthy channel completion does not mask error from another channel`() = runBlocking {
        val db = AppDatabase.getInstance(app)
        val historyRepo = TranslationHistoryRepository(db.translationDao())
        val dictRepo = CustomDictionaryRepository(db.customDictionaryDao())
        val chatRepo = ChatbotHistoryRepository(db.chatbotDao())

        val auth = FakeCloudAuthGateway()
        val store = FakeCloudSyncStore().apply {
            profileError = IllegalStateException("Erro de perfil persistente")
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val coordinator = CloudSyncCoordinator(
            context = app,
            scope = scope,
            authGateway = auth,
            firestoreRepo = store,
            historyRepository = historyRepo,
            customDictionaryRepository = dictRepo,
            chatbotHistoryRepository = chatRepo,
            readLocalPreferences = { UserPreferencesDoc() },
            applyRemotePreferences = {},
            onConversationUpdatedFromCloud = {},
            isNetworkAvailable = { true }
        )

        try {
            coordinator.start()
            auth.emitUser(CloudAuthUser("uid_err_mask", "Bismarck", "b@example.com"))
            awaitCondition { coordinator.accountState.value.isSignedIn && coordinator.accountState.value.isSyncing }

            store.savedFlow.value = RemoteSyncSnapshot(emptyList(), isFromCache = false)
            store.dictFlow.value = RemoteSyncSnapshot(emptyList(), isFromCache = false)
            store.convFlow.value = RemoteSyncSnapshot(emptyList(), isFromCache = false)
            store.prefsFlow.value = RemoteSyncSnapshot(UserPreferencesDoc(), isFromCache = false)

            awaitCondition {
                !coordinator.accountState.value.isSyncing &&
                    coordinator.accountState.value.syncErrorMessage != null
            }

            assertEquals("Erro de perfil persistente", coordinator.accountState.value.syncErrorMessage)
            assertNull(coordinator.accountState.value.lastSyncedAtMs)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `fresh device restores remote preferences even if user interacted before signing in`() = runBlocking {
        val db = AppDatabase.getInstance(app)
        val historyRepo = TranslationHistoryRepository(db.translationDao())
        val dictRepo = CustomDictionaryRepository(db.customDictionaryDao())
        val chatRepo = ChatbotHistoryRepository(db.chatbotDao())

        var currentLocalPrefs = UserPreferencesDoc(textSource = "auto", textTarget = "en", voiceGender = "FEMALE")
        val remotePrefs = UserPreferencesDoc(
            textSource = "pt",
            textTarget = "fr",
            voiceGender = "MALE",
            clientUpdatedAtMs = 1_000L // Much older than System.currentTimeMillis() from pre-login tap
        )

        val auth = FakeCloudAuthGateway()
        val store = FakeCloudSyncStore()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val coordinator = CloudSyncCoordinator(
            context = app,
            scope = scope,
            authGateway = auth,
            firestoreRepo = store,
            historyRepository = historyRepo,
            customDictionaryRepository = dictRepo,
            chatbotHistoryRepository = chatRepo,
            readLocalPreferences = { currentLocalPrefs },
            applyRemotePreferences = { doc -> currentLocalPrefs = doc },
            onConversationUpdatedFromCloud = {},
            isNetworkAvailable = { true }
        )

        try {
            coordinator.start()
            // User changed a language locally before signing in on a fresh/restarted emulator
            coordinator.onPreferencesChanged()

            auth.emitUser(CloudAuthUser("uid_fresh_device", "Bismarck", "b@example.com"))
            awaitCondition { coordinator.accountState.value.isSignedIn && coordinator.accountState.value.isSyncing }

            store.savedFlow.value = RemoteSyncSnapshot(emptyList(), isFromCache = false)
            store.dictFlow.value = RemoteSyncSnapshot(emptyList(), isFromCache = false)
            store.convFlow.value = RemoteSyncSnapshot(emptyList(), isFromCache = false)
            store.prefsFlow.value = RemoteSyncSnapshot(remotePrefs, isFromCache = false)

            awaitCondition { !coordinator.accountState.value.isSyncing }

            // Cloud preferences must win over pre-login local state when last_synced_at is absent
            assertEquals("fr", currentLocalPrefs.textTarget)
            assertEquals("MALE", currentLocalPrefs.voiceGender)
            assertEquals(0, store.upsertedPreferences.size)
            assertNotNull(coordinator.accountState.value.lastSyncedAtMs)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `google auth manager distinguishes user cancellation from oauth configuration cancellation`() {
        val manager = GoogleAuthManager(app)

        val userDismissed = manager.classifySignInFailure(
            GetCredentialCancellationException("activity is cancelled by the user.")
        )
        assertEquals(GoogleSignInOutcome.Cancelled, userDismissed)

        val configRejected = manager.classifySignInFailure(
            GetCredentialCancellationException("10: Developer console is not set up correctly")
        )
        assertTrue(configRejected is GoogleSignInOutcome.Error)
        assertTrue((configRejected as GoogleSignInOutcome.Error).message.contains("Developer console"))

        val providerError = manager.classifySignInFailure(
            GetCredentialProviderConfigurationException("provider not configured")
        )
        assertTrue(providerError is GoogleSignInOutcome.Error)
        assertTrue((providerError as GoogleSignInOutcome.Error).message.contains("provider not configured"))
    }

    @Test
    fun `hamburger drawer shows auth error indicator when sign-in fails before login`() {
        composeTestRule.setContent {
            VozVivaTheme {
                HamburgerDrawerSheet(
                    isVoiceModeActive = true,
                    isChatModeActive = false,
                    onOpenAiChatbot = {},
                    onSelectVoiceMode = {},
                    onSelectChatMode = {},
                    onOpenHistory = {},
                    onOpenSettings = {},
                    onCloseDrawer = {},
                    accountSync = AccountSyncUiState(
                        isSignedIn = false,
                        authErrorMessage = "Falha OAuth SHA-1"
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("drawer_account_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("Falha no login — toque para tentar").assertIsDisplayed()
    }

    private suspend fun awaitCondition(timeoutMs: Long = 3_000L, condition: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!condition()) {
                kotlinx.coroutines.delay(20L)
            }
        }
    }

    private class FakeCloudAuthGateway : CloudAuthGateway {
        private val userState = MutableStateFlow<CloudAuthUser?>(null)

        fun emitUser(user: CloudAuthUser?) {
            userState.value = user
        }

        override fun getCurrentCloudUser(): CloudAuthUser? = userState.value
        override fun observeCloudAuthState(): Flow<CloudAuthUser?> = userState
        override suspend fun attemptSilentCloudAutoSignIn(): CloudAuthUser? = userState.value
        override suspend fun signInWithGoogleCloud(activityContext: Context): CloudSignInResult =
            userState.value?.let { CloudSignInResult.Success(it) } ?: CloudSignInResult.Cancelled

        override suspend fun signOutCloud(beforeSignOutCleanup: suspend () -> Unit) {
            beforeSignOutCleanup()
            userState.value = null
        }

        override suspend fun deleteCurrentCloudAccount(
            activityContext: Context?,
            beforeAuthDelete: suspend (uid: String) -> Unit
        ): AccountDeleteOutcome {
            val uid = userState.value?.uid ?: return AccountDeleteOutcome.Error("Not signed in")
            beforeAuthDelete(uid)
            userState.value = null
            return AccountDeleteOutcome.Success
        }
    }

    private class FakeCloudSyncStore : CloudSyncStore {
        val savedFlow = MutableStateFlow<RemoteSyncSnapshot<List<SavedTranslationDoc>>?>(null)
        val dictFlow = MutableStateFlow<RemoteSyncSnapshot<List<DictionaryPhraseDoc>>?>(null)
        val convFlow = MutableStateFlow<RemoteSyncSnapshot<List<ChatbotConversationDoc>>?>(null)
        val prefsFlow = MutableStateFlow<RemoteSyncSnapshot<UserPreferencesDoc?>?>(null)

        var profileCalls = 0
        var profileError: Throwable? = null
        var dictUpsertError: Throwable? = null
        val upsertedSaved = mutableMapOf<String, SavedTranslationDoc>()
        val upsertedDict = mutableMapOf<String, DictionaryPhraseDoc>()
        val upsertedPreferences = mutableListOf<UserPreferencesDoc>()

        override suspend fun ensureUserProfile(uid: String, displayName: String?, email: String?): Result<Unit> {
            profileCalls++
            return profileError?.let { Result.failure(it) } ?: Result.success(Unit)
        }

        override fun observeSavedTranslations(uid: String): Flow<RemoteSyncSnapshot<List<SavedTranslationDoc>>> =
            savedFlow.filterNotNull()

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
            upsertedSaved[docId] = SavedTranslationDoc(
                id = docId,
                originalText = originalText,
                translatedText = translatedText,
                pronunciation = pronunciation,
                sourceLanguage = sourceLanguage,
                targetLanguage = targetLanguage,
                detectedLanguage = detectedLanguage,
                clientCreatedAtMs = clientCreatedAtMs
            )
            return Result.success(Unit)
        }

        override suspend fun deleteSavedTranslation(uid: String, docId: String): Result<Unit> =
            Result.success(Unit)

        override fun observeDictionaryPhrases(uid: String): Flow<RemoteSyncSnapshot<List<DictionaryPhraseDoc>>> =
            dictFlow.filterNotNull()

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
            dictUpsertError?.let { return Result.failure(it) }
            upsertedDict[docId] = DictionaryPhraseDoc(
                id = docId,
                originalText = originalText,
                translatedText = translatedText,
                pronunciation = pronunciation,
                sourceLanguage = sourceLanguage,
                targetLanguage = targetLanguage,
                clientCreatedAtMs = clientCreatedAtMs
            )
            return Result.success(Unit)
        }

        override suspend fun deleteDictionaryPhrase(uid: String, docId: String): Result<Unit> =
            Result.success(Unit)

        override fun observeConversations(uid: String): Flow<RemoteSyncSnapshot<List<ChatbotConversationDoc>>> =
            convFlow.filterNotNull()

        override suspend fun getMessagesOnce(uid: String, convSyncId: String): Result<List<ChatbotMessageDoc>> =
            Result.success(emptyList())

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
        ): Result<Unit> = Result.success(Unit)

        override suspend fun updateConversationMeta(
            uid: String,
            convSyncId: String,
            title: String,
            pinned: Boolean,
            clientUpdatedAtMs: Long
        ): Result<Unit> = Result.success(Unit)

        override suspend fun deleteMessagesAfterOrder(
            uid: String,
            convSyncId: String,
            afterOrderIndex: Long
        ): Result<Unit> = Result.success(Unit)

        override suspend fun deleteConversationAndMessages(uid: String, convSyncId: String): Result<Unit> =
            Result.success(Unit)

        override fun observePreferences(uid: String): Flow<RemoteSyncSnapshot<UserPreferencesDoc?>> =
            prefsFlow.filterNotNull()

        override suspend fun upsertPreferences(uid: String, prefsDoc: UserPreferencesDoc): Result<Unit> {
            upsertedPreferences.add(prefsDoc)
            return Result.success(Unit)
        }

        override suspend fun deleteAllUserData(uid: String): Result<Unit> = Result.success(Unit)
    }
}
