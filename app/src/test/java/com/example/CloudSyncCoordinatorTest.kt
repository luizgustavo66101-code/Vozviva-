package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.cloud.AccountSyncUiState
import com.example.data.cloud.SyncIdUtils
import com.example.data.local.AppDatabase
import com.example.data.local.HistoryAppearancePreferences
import com.example.data.local.LongTextConfirmationPreferences
import com.example.data.local.TranslationNaturalizationPreferences
import com.example.data.local.VoicePreferences
import com.example.ui.TranslationViewModel
import com.example.ui.components.HamburgerDrawerSheet
import com.example.ui.components.SimpleSettingsBottomSheet
import com.example.ui.components.settings.SettingsAccountSection
import com.example.ui.theme.VozVivaTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
            val db = AppDatabase.getInstance(app)
            db.translationDao().clearAll()
            db.customDictionaryDao().clearAll()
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
            val db = AppDatabase.getInstance(app)
            db.translationDao().clearAll()
            db.customDictionaryDao().clearAll()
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
}
