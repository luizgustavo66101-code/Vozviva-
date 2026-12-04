package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.example.data.model.LanguagePickerTarget
import com.example.ui.AiChatbotUiState
import com.example.ui.components.AiChatbotBottomSheet
import com.example.ui.components.LanguageSelectionScreen
import com.example.ui.theme.VozVivaTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class SafeAreaLayoutBoundsTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private fun installSimulatedEdgeToEdgeInsets(
        topStatusPx: Int = 96,
        horizontalCutoutPx: Int = 24,
        bottomNavPx: Int = 72
    ) {
        composeTestRule.runOnUiThread {
            val window = composeTestRule.activity.window
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val simulatedInsets = WindowInsetsCompat.Builder()
                .setInsets(
                    WindowInsetsCompat.Type.statusBars(),
                    Insets.of(0, topStatusPx, 0, 0)
                )
                .setInsets(
                    WindowInsetsCompat.Type.navigationBars(),
                    Insets.of(0, 0, 0, bottomNavPx)
                )
                .setInsets(
                    WindowInsetsCompat.Type.displayCutout(),
                    Insets.of(horizontalCutoutPx, topStatusPx, horizontalCutoutPx, 0)
                )
                .build()

            ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { _, _ ->
                simulatedInsets
            }
            val contentView = composeTestRule.activity.findViewById<android.view.ViewGroup>(android.R.id.content)
            fun dispatchRecursively(view: android.view.View) {
                ViewCompat.dispatchApplyWindowInsets(view, simulatedInsets)
                if (view is android.view.ViewGroup) {
                    for (i in 0 until view.childCount) {
                        dispatchRecursively(view.getChildAt(i))
                    }
                }
            }
            dispatchRecursively(contentView)
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun `language selection topBar and items stay strictly below top safe area and inside horizontal bounds`() {
        composeTestRule.setContent {
            VozVivaTheme {
                LanguageSelectionScreen(
                    target = LanguagePickerTarget.VOICE_SOURCE,
                    currentSelectedCode = "pt-BR",
                    downloadedModels = setOf("pt", "en"),
                    downloadingModels = emptySet(),
                    onSelectLanguage = {},
                    onDownloadModel = {},
                    onDeleteModel = {},
                    onNavigateBack = {}
                )
            }
        }
        installSimulatedEdgeToEdgeInsets(topStatusPx = 96, horizontalCutoutPx = 24)

        val density = composeTestRule.density
        val minTopDp = with(density) { 96.toDp() }
        val minHorizontalDp = with(density) { 24.toDp() }
        val maxRightDp = 411.dp - minHorizontalDp

        val backBounds = composeTestRule.onNodeWithTag("btn_back_language_selection")
            .assertIsDisplayed()
            .getBoundsInRoot()
        assertTrue(
            "Back button top (${backBounds.top}) must be >= status bar/cutout inset ($minTopDp)",
            backBounds.top >= minTopDp
        )
        assertTrue(
            "Back button left (${backBounds.left}) must respect horizontal inset ($minHorizontalDp)",
            backBounds.left >= minHorizontalDp
        )

        val searchBounds = composeTestRule.onNodeWithTag("input_language_search")
            .assertIsDisplayed()
            .getBoundsInRoot()
        assertTrue(
            "Search field left (${searchBounds.left}) must respect horizontal inset ($minHorizontalDp)",
            searchBounds.left >= minHorizontalDp
        )
        assertTrue(
            "Search field right (${searchBounds.right}) must stay inside horizontal bound ($maxRightDp)",
            searchBounds.right <= maxRightDp
        )

        val groupBounds = composeTestRule.onNodeWithTag("lang_group_pt")
            .assertIsDisplayed()
            .getBoundsInRoot()
        assertTrue(
            "Language group card right (${groupBounds.right}) must stay inside horizontal bound ($maxRightDp)",
            groupBounds.right <= maxRightDp
        )
    }

    @Test
    fun `chatbot header never crosses top safe area when expanded or dragged upward`() {
        composeTestRule.setContent {
            VozVivaTheme {
                AiChatbotBottomSheet(
                    state = AiChatbotUiState(isExpanded = false),
                    sourceLanguageCode = "pt-BR",
                    targetLanguageCode = "en-US",
                    onDraftChange = {},
                    onSendMessage = {},
                    onStopGeneration = {},
                    onRegenerateMessage = {},
                    onRetryLastMessage = {},
                    onToggleDictation = {},
                    onToggleSpeakMessage = { _, _, _ -> },
                    onStartNewConversation = {},
                    onSelectConversation = {},
                    onTogglePinConversation = {},
                    onRenameConversation = { _, _ -> },
                    onDeleteConversation = {},
                    onClearConversation = {},
                    onSetExpanded = {},
                    onDismissError = {},
                    onDismissAudioNotice = {},
                    onDismiss = {}
                )
            }
        }
        installSimulatedEdgeToEdgeInsets(topStatusPx = 96, horizontalCutoutPx = 24)

        val density = composeTestRule.density
        val minTopDp = with(density) { 96.toDp() } + 4.dp
        val minHorizontalDp = with(density) { 24.toDp() }
        val maxRightDp = 411.dp - minHorizontalDp

        // Drag the sheet far upward while isExpanded == false
        composeTestRule.onNodeWithTag("chatbot_header_bar").performTouchInput {
            down(center)
            moveBy(Offset(0f, -1500f))
        }
        composeTestRule.waitForIdle()

        val headerDuringDragBounds = composeTestRule.onNodeWithTag("chatbot_header_bar")
            .assertIsDisplayed()
            .getBoundsInRoot()
        assertTrue(
            "Chatbot header top during max upward drag (${headerDuringDragBounds.top}) must stay >= safe top ($minTopDp)",
            headerDuringDragBounds.top >= minTopDp
        )
        assertTrue(
            "Chatbot header horizontal bounds (${headerDuringDragBounds.left}..${headerDuringDragBounds.right}) must stay inside ($minHorizontalDp..$maxRightDp)",
            headerDuringDragBounds.left >= minHorizontalDp && headerDuringDragBounds.right <= maxRightDp
        )

        composeTestRule.onNodeWithTag("chatbot_header_bar").performTouchInput {
            up()
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun `chatbot header stays strictly below top safe area when expanded`() {
        composeTestRule.setContent {
            VozVivaTheme {
                AiChatbotBottomSheet(
                    state = AiChatbotUiState(isExpanded = true),
                    sourceLanguageCode = "pt-BR",
                    targetLanguageCode = "en-US",
                    onDraftChange = {},
                    onSendMessage = {},
                    onStopGeneration = {},
                    onRegenerateMessage = {},
                    onRetryLastMessage = {},
                    onToggleDictation = {},
                    onToggleSpeakMessage = { _, _, _ -> },
                    onStartNewConversation = {},
                    onSelectConversation = {},
                    onTogglePinConversation = {},
                    onRenameConversation = { _, _ -> },
                    onDeleteConversation = {},
                    onClearConversation = {},
                    onSetExpanded = {},
                    onDismissError = {},
                    onDismissAudioNotice = {},
                    onDismiss = {}
                )
            }
        }
        installSimulatedEdgeToEdgeInsets(topStatusPx = 96, horizontalCutoutPx = 24)

        val minTopDp = with(composeTestRule.density) { 96.toDp() } + 4.dp
        val headerBounds = composeTestRule.onNodeWithTag("chatbot_header_bar")
            .assertIsDisplayed()
            .getBoundsInRoot()
        assertTrue(
            "Expanded chatbot header top (${headerBounds.top}) must stay >= safe top ($minTopDp)",
            headerBounds.top >= minTopDp
        )
    }
}
