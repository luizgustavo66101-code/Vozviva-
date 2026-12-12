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
import com.example.data.cloud.UserPreferencesDoc
import com.example.data.local.AppDatabase
import com.example.data.local.ChatbotConversationEntity
import com.example.data.local.ChatbotMessageEntity
import com.example.data.local.CustomDictionaryEntity
import com.example.data.local.ExportableConversation
import com.example.data.local.HistoryAppearancePreferences
import com.example.data.local.LongTextConfirmationPreferences
import com.example.data.local.TranslationNaturalizationPreferences
import com.example.data.local.UserDataExportBuilder
import com.example.data.local.VoicePreferences
import com.example.data.model.TranslationItem
import com.example.ui.TranslationViewModel
import com.example.ui.components.SimpleSettingsBottomSheet
import com.example.ui.components.settings.LegalDocumentTab
import com.example.ui.components.settings.LegalDocumentsSheet
import com.example.ui.components.settings.SettingsAccountSection
import com.example.ui.theme.VozVivaTheme
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class ComplianceAndAccountDeleteTest {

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
    fun `user data export builder produces structured LGPD json without secrets`() {
        val jsonText = UserDataExportBuilder.buildExportJson(
            preferences = UserPreferencesDoc(
                voiceSource = "pt-BR",
                voiceTarget = "en-US",
                voiceGender = "FEMALE",
                speechRate = 1.0,
                speechPitch = 1.0
            ),
            translations = listOf(
                TranslationItem(
                    id = "1",
                    databaseId = 1L,
                    originalText = "Bom dia",
                    translatedText = "Good morning",
                    pronunciation = "gud mór-nin",
                    sourceLanguage = "pt-BR",
                    targetLanguage = "en-US",
                    detectedLanguage = "Português → Inglês",
                    timestamp = 1_700_000_000_000L,
                    isSaved = true
                )
            ),
            dictionaryPhrases = listOf(
                CustomDictionaryEntity(
                    id = 2L,
                    originalText = "Obrigado",
                    translatedText = "Thank you",
                    pronunciation = "thénk iú",
                    sourceLanguage = "pt-BR",
                    targetLanguage = "en-US",
                    createdAt = 1_700_000_001_000L
                )
            ),
            conversations = listOf(
                ExportableConversation(
                    conversation = ChatbotConversationEntity(
                        id = 10L,
                        title = "Dúvidas de viagem",
                        createdAt = 1_700_000_002_000L,
                        updatedAt = 1_700_000_005_000L,
                        isPinned = true
                    ),
                    messages = listOf(
                        ChatbotMessageEntity(
                            id = "m2",
                            conversationId = 10L,
                            role = "ASSISTANT",
                            text = "You can say 'Excuse me'.",
                            orderIndex = 1L,
                            createdAt = 1_700_000_004_000L
                        ),
                        ChatbotMessageEntity(
                            id = "m1",
                            conversationId = 10L,
                            role = "USER",
                            text = "Como pedir licença?",
                            orderIndex = 0L,
                            createdAt = 1_700_000_003_000L
                        )
                    )
                )
            ),
            exportedAtMs = 1_700_000_100_000L
        )

        val root = JSONObject(jsonText)
        assertEquals("VozViva", root.getString("app"))
        assertFalse(root.has("apiKey"))
        assertEquals(1, root.getJSONArray("translations").length())
        assertEquals(1, root.getJSONArray("dictionaryPhrases").length())

        val convs = root.getJSONArray("chatbotConversations")
        assertEquals(1, convs.length())
        val msgs = convs.getJSONObject(0).getJSONArray("messages")
        assertEquals(2, msgs.length())
        assertEquals("USER", msgs.getJSONObject(0).getString("role"))
        assertEquals("ASSISTANT", msgs.getJSONObject(1).getString("role"))
    }

    @Test
    fun `signed in account section exposes delete account action behind explicit confirmation`() {
        var deleteConfirmed = false

        composeTestRule.setContent {
            VozVivaTheme {
                SettingsAccountSection(
                    accountState = AccountSyncUiState(
                        isSignedIn = true,
                        userId = "uid_test",
                        displayName = "Usuário Teste",
                        email = "teste@vozviva.app"
                    ),
                    onSignInClick = {},
                    onSyncNowClick = {},
                    onSignOutClick = {},
                    onDismissError = {},
                    onDeleteAccountClick = { deleteConfirmed = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("btn_account_delete").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("account_delete_dialog").assertIsDisplayed()

        // Cancel preserves account
        composeTestRule.onNodeWithTag("btn_account_delete_cancel").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("account_delete_dialog").assertDoesNotExist()
        assertFalse(deleteConfirmed)

        // Confirm invokes permanent deletion
        composeTestRule.onNodeWithTag("btn_account_delete").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("btn_account_delete_confirm").performClick()
        composeTestRule.waitForIdle()
        assertTrue(deleteConfirmed)
    }

    @Test
    fun `signed out account section shows LGPD and ECA Digital disclosure`() {
        composeTestRule.setContent {
            VozVivaTheme {
                SettingsAccountSection(
                    accountState = AccountSyncUiState(isSignedIn = false),
                    onSignInClick = {},
                    onSyncNowClick = {},
                    onSignOutClick = {},
                    onDismissError = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("account_legal_disclosure").assertIsDisplayed()
    }

    @Test
    fun `legal documents sheet displays LGPD, ECA Digital, and switches to Terms of Use`() {
        var dismissed = false
        composeTestRule.setContent {
            VozVivaTheme {
                LegalDocumentsSheet(
                    initialTab = LegalDocumentTab.PRIVACY_LGPD,
                    onDismiss = { dismissed = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("legal_documents_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("legal_eca_digital_card")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("5. ECA Digital e Proteção de Menores").assertIsDisplayed()

        composeTestRule.onNodeWithTag("legal_tab_terms").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("1. Aceitação e Objetivo").assertIsDisplayed()
        composeTestRule.onNodeWithText("2. Limitações de Tradução e IA").assertIsDisplayed()

        composeTestRule.onNodeWithTag("legal_sheet_close").performClick()
        assertTrue(dismissed)
    }

    @Test
    fun `settings bottom sheet opens privacy policy, terms of use, and shows export option`() {
        composeTestRule.setContent {
            VozVivaTheme {
                SimpleSettingsBottomSheet(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_export_data_row")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule.onNodeWithTag("settings_privacy_policy_row")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("legal_documents_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithText("1. Controlador e Finalidade").assertIsDisplayed()
        composeTestRule.onNodeWithTag("legal_sheet_close").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_terms_row")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("legal_documents_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithText("1. Aceitação e Objetivo").assertIsDisplayed()
    }
}
