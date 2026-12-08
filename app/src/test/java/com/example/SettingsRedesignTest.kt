package com.example

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.audio.TtsEngine
import com.example.audio.VoiceGender
import com.example.data.local.AppDatabase
import com.example.data.local.HistoryAppearancePreferences
import com.example.data.local.LongTextConfirmationPreferences
import com.example.data.local.TranslationNaturalizationPreferences
import com.example.data.local.VoicePreferences
import com.example.data.model.VoiceEngine
import com.example.ui.TranslationViewModel
import com.example.ui.components.SimpleSettingsBottomSheet
import com.example.ui.theme.VozVivaTheme
import kotlinx.coroutines.runBlocking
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
class SettingsRedesignTest {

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
    fun `redesigned settings preserves all controls and displays new About section`() {
        var dismissed = false
        composeTestRule.setContent {
            VozVivaTheme {
                SimpleSettingsBottomSheet(
                    viewModel = viewModel,
                    onDismiss = { dismissed = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Header + group 1 controls
        composeTestRule.onNodeWithTag("simple_settings_bottom_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_close_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_history_glass_switch")
            .assertIsOff()
            .performClick()
            .assertIsOn()
        assertTrue(viewModel.uiState.value.isHistoryGlassEnabled)

        // Long text limit section stays hidden until the switch is turned on
        composeTestRule.onNodeWithTag("settings_long_text_limit_section").assertDoesNotExist()

        composeTestRule.onNodeWithTag("settings_confirm_long_text_switch")
            .performScrollTo()
            .assertIsOff()
            .performClick()
            .assertIsOn()
        composeTestRule.waitForIdle()
        assertTrue(viewModel.uiState.value.isConfirmLongTextEnabled)

        composeTestRule.onNodeWithTag("settings_long_text_limit_section")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_long_text_preset_300")
            .performScrollTo()
            .performClick()
        assertEquals(300, viewModel.uiState.value.longTextCharLimit)

        composeTestRule.onNodeWithTag("settings_naturalize_translation_switch")
            .performScrollTo()
            .assertIsOn()
            .performClick()
            .assertIsOff()
        assertFalse(viewModel.uiState.value.isNaturalizeTranslationEnabled)

        // Group 2: Unified Voice & Playback controls
        composeTestRule.onNodeWithTag("settings_auto_speak_switch")
            .performScrollTo()
            .assertIsOff()
            .performClick()
            .assertIsOn()
        assertTrue(viewModel.uiState.value.autoSpeakVoiceTranslation)

        composeTestRule.onNodeWithTag("settings_voice_selection_card")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule.onNodeWithTag("voice_option_lucas")
            .performScrollTo()
            .performClick()
        assertEquals(TtsEngine.NATURAL_NEURAL, viewModel.uiState.value.ttsEngine)
        assertEquals(VoiceGender.MALE, viewModel.uiState.value.voiceGender)

        composeTestRule.onNodeWithTag("voice_option_system")
            .performScrollTo()
            .performClick()
        assertEquals(TtsEngine.SYSTEM_DEFAULT, viewModel.uiState.value.ttsEngine)
        assertEquals(VoiceGender.SYSTEM_DEFAULT, viewModel.uiState.value.voiceGender)

        composeTestRule.onNodeWithTag("voice_option_helena")
            .performScrollTo()
            .performClick()
        assertEquals(TtsEngine.NATURAL_NEURAL, viewModel.uiState.value.ttsEngine)
        assertEquals(VoiceGender.FEMALE, viewModel.uiState.value.voiceGender)

        composeTestRule.onNodeWithTag("voice_preview_helena").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_preview_lucas").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_preview_system").assertIsDisplayed()

        // Redundant / technical / debug / duplicate footer controls must not exist in Settings
        composeTestRule.onNodeWithText("Motor de Reconhecimento e Tradução").assertDoesNotExist()
        composeTestRule.onNodeWithText("Gemini Live API (Nuvem)").assertDoesNotExist()
        composeTestRule.onNodeWithText("Motor Tecnológico de Síntese").assertDoesNotExist()
        composeTestRule.onNodeWithTag("speech_rate_slider").assertDoesNotExist()
        composeTestRule.onNodeWithTag("speech_pitch_slider").assertDoesNotExist()
        composeTestRule.onNodeWithTag("test_voice_settings_btn").assertDoesNotExist()
        composeTestRule.onNodeWithTag("api_key_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_audio_pipeline_test_btn").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_done_button").assertDoesNotExist()

        // Group 3: Privacy summary dialog & destructive Clear Data confirmation
        composeTestRule.onNodeWithTag("settings_privacy_row")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_privacy_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_privacy_close").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_privacy_dialog").assertDoesNotExist()

        viewModel.onTextReceived("Registro temporário")
        viewModel.onTurnCompleted()
        assertTrue(viewModel.uiState.value.history.isNotEmpty())

        composeTestRule.onNodeWithTag("settings_clear_data_row")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_clear_data_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_clear_data_confirm").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_clear_data_dialog").assertDoesNotExist()
        assertTrue(viewModel.uiState.value.history.isEmpty())

        // Group 4: Clean About section with single Version badge and unified VozViva branding
        composeTestRule.onNodeWithTag("settings_about_card")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_about_version")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Aparelho + Nuvem • Salvos localmente").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Versão 1.0").assertCountEquals(1)

        // Institutional footer at the very end of Settings (no duplicate version)
        composeTestRule.onNodeWithTag("settings_institutional_footer")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("VOZVIVA • Speak Without Borders").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_institutional_version").assertDoesNotExist()
        composeTestRule.onNodeWithText("Desenvolvido por Luiz Gustavo Santos.").assertIsDisplayed()
        composeTestRule.onNodeWithText("© 2026 VozViva. Todos os direitos reservados.").assertIsDisplayed()

        // Header close button dismisses sheet
        composeTestRule.onNodeWithTag("settings_close_button").performClick()
        assertTrue(dismissed)
    }
}
