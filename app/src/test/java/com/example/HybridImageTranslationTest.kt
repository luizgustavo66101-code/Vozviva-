package com.example

import android.Manifest
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.FirebaseMultimodalImageTranslator
import com.example.data.ai.ImageTranslationRequest
import com.example.data.ai.ImageTranslationResult
import com.example.data.local.AppDatabase
import com.example.data.local.HistoryAppearancePreferences
import com.example.data.local.LongTextConfirmationPreferences
import com.example.data.local.TranslationNaturalizationPreferences
import com.example.data.mlkit.MlKitTextRecognizerManager
import com.example.data.mlkit.OcrBlockGeometry
import com.example.data.mlkit.OcrLineGeometry
import com.example.data.model.ChatInputOrigin
import com.example.data.model.TranslationMode
import com.example.data.vision.ImagePreparationHelper
import com.example.data.vision.LensOverlayGeometry
import com.example.data.vision.NormalizedTextRegion
import com.example.ui.MainScreen
import com.example.ui.TranslationViewModel
import com.example.ui.components.LensCameraOverlay
import com.example.ui.theme.VozVivaTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class HybridImageTranslationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var viewModelStore: ViewModelStore
    private lateinit var viewModel: TranslationViewModel

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(app).grantPermissions(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA
        )
        runBlocking {
            HistoryAppearancePreferences(app).clear()
            LongTextConfirmationPreferences(app).clear()
            TranslationNaturalizationPreferences(app).clear()
            val db = AppDatabase.getInstance(app)
            db.translationDao().clearAll()
            db.customDictionaryDao().clearAll()
        }
        viewModelStore = ViewModelStore()
        viewModel = ViewModelProvider(
            viewModelStore,
            ViewModelProvider.AndroidViewModelFactory(app)
        )[TranslationViewModel::class.java]
        viewModel.isNetworkAvailable = { true }
        viewModel.refreshNetworkConnectivity()
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        runBlocking {
            HistoryAppearancePreferences(app).clear()
            LongTextConfirmationPreferences(app).clear()
            TranslationNaturalizationPreferences(app).clear()
            val db = AppDatabase.getInstance(app)
            db.translationDao().clearAll()
            db.customDictionaryDao().clearAll()
        }
    }

    private fun awaitCondition(timeoutMs: Long = 3_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            Thread.sleep(25L)
            ShadowLooper.idleMainLooper(25L, TimeUnit.MILLISECONDS)
        }
        ShadowLooper.idleMainLooper(25L, TimeUnit.MILLISECONDS)
    }

    @Test
    fun `plus menu shows Camera and Gallery options and Camera opens embedded Lens overlay`() {
        viewModel.setMode(TranslationMode.TEXT)
        composeTestRule.setContent {
            VozVivaTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("btn_composer_plus_menu").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("menu_item_camera").assertIsDisplayed()
        composeTestRule.onNodeWithText("Câmera").assertIsDisplayed()
        composeTestRule.onNodeWithTag("menu_item_gallery").assertIsDisplayed()
        composeTestRule.onNodeWithText("Galeria").assertIsDisplayed()

        // Tapping Camera opens the embedded Lens overlay
        composeTestRule.onNodeWithTag("menu_item_camera").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("lens_camera_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_camera_close").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_camera_capture").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_camera_open_gallery").assertIsDisplayed()

        // Closing returns to Chat view
        composeTestRule.onNodeWithTag("btn_camera_close").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("lens_camera_overlay").assertDoesNotExist()
        composeTestRule.onNodeWithTag("text_translation_view").assertIsDisplayed()
    }

    @Test
    fun `hybrid gallery image flow runs offline OCR then multimodal AI refinement and fills chat fields`() {
        val testBitmap = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
        val capturedRequests = mutableListOf<ImageTranslationRequest>()

        viewModel.imageUriDecoderOverride = { testBitmap }
        viewModel.imageOcrOverride = { Result.success("No parking any time") }
        viewModel.textTranslatorOverride = { text, _, _ ->
            Result.success("Literal: $text")
        }
        viewModel.multimodalImageTranslatorOverride = { request ->
            capturedRequests += request
            Result.success(
                ImageTranslationResult(
                    extractedText = "NO PARKING ANY TIME",
                    translatedText = "Proibido estacionar em qualquer horário"
                )
            )
        }
        viewModel.selectSourceLanguage("en-US")
        viewModel.selectTargetLanguage("pt-BR")
        viewModel.setMode(TranslationMode.TEXT)

        viewModel.translateImageFromUri(Uri.parse("content://media/external/images/media/101"))

        awaitCondition {
            !viewModel.uiState.value.textTranslation.isProcessingImage &&
                viewModel.uiState.value.textTranslation.translatedText == "Proibido estacionar em qualquer horário"
        }

        val state = viewModel.uiState.value.textTranslation
        assertEquals("NO PARKING ANY TIME", state.sourceText)
        assertEquals("NO PARKING ANY TIME", state.lastOriginalText)
        assertEquals("Proibido estacionar em qualquer horário", state.translatedText)
        assertEquals(ChatInputOrigin.IMAGE_OCR, state.lastInputOrigin)
        assertFalse(state.isTranslating)
        assertFalse(state.isNaturalizing)
        assertNull(state.errorMessage)
        assertEquals(1, capturedRequests.size)
        assertEquals("No parking any time", capturedRequests.first().ocrDraftText)
        assertEquals("Literal: No parking any time", capturedRequests.first().ocrDraftLiteralTranslation)
        assertTrue(capturedRequests.first().naturalizeOutput)
    }

    @Test
    fun `offline camera capture uses Latin OCR and local ML Kit translation without calling cloud AI`() {
        val testBitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        var aiCalls = 0
        viewModel.isNetworkAvailable = { false }
        viewModel.refreshNetworkConnectivity()
        viewModel.imageOcrOverride = { Result.success("Exit only") }
        viewModel.textTranslatorOverride = { text, _, _ ->
            Result.success("Somente saída ($text)")
        }
        viewModel.multimodalImageTranslatorOverride = {
            aiCalls++
            Result.success(ImageTranslationResult("Exit only", "Should not run offline"))
        }

        viewModel.translateCapturedBitmap(testBitmap)

        awaitCondition {
            !viewModel.uiState.value.textTranslation.isProcessingImage &&
                viewModel.uiState.value.textTranslation.translatedText == "Somente saída (Exit only)"
        }

        val state = viewModel.uiState.value.textTranslation
        assertEquals(0, aiCalls)
        assertEquals("Exit only", state.sourceText)
        assertEquals("Somente saída (Exit only)", state.translatedText)
        assertNull(state.errorMessage)
    }

    @Test
    fun `online non-Latin image succeeds via multimodal AI even when Latin OCR finds nothing`() {
        val testBitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        viewModel.imageOcrOverride = { Result.success("") }
        viewModel.multimodalImageTranslatorOverride = {
            Result.success(
                ImageTranslationResult(
                    extractedText = "本日のランチ",
                    translatedText = "Almoço de hoje"
                )
            )
        }
        viewModel.selectSourceLanguage("ja")
        viewModel.selectTargetLanguage("pt-BR")

        viewModel.translateCapturedBitmap(testBitmap)

        awaitCondition {
            !viewModel.uiState.value.textTranslation.isProcessingImage &&
                viewModel.uiState.value.textTranslation.translatedText == "Almoço de hoje"
        }

        val state = viewModel.uiState.value.textTranslation
        assertEquals("本日のランチ", state.sourceText)
        assertEquals("Almoço de hoje", state.translatedText)
        assertNull(state.errorMessage)
    }

    @Test
    fun `multimodal AI failure preserves Stage 1 OCR and ML Kit translation cleanly`() {
        val testBitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        viewModel.imageOcrOverride = { Result.success("Fresh coffee") }
        viewModel.textTranslatorOverride = { _, _, _ -> Result.success("Café fresco") }
        viewModel.multimodalImageTranslatorOverride = {
            Result.failure(IllegalStateException("Network timeout"))
        }

        viewModel.translateCapturedBitmap(testBitmap)

        awaitCondition {
            !viewModel.uiState.value.textTranslation.isProcessingImage
        }

        val state = viewModel.uiState.value.textTranslation
        assertEquals("Fresh coffee", state.sourceText)
        assertEquals("Café fresco", state.translatedText)
        assertNull(state.errorMessage)
        assertTrue(viewModel.uiState.value.fallbackNotice?.isNotBlank() == true)
    }

    @Test
    fun `offline capture with no Latin text shows clear non-Latin offline guidance`() {
        val testBitmap = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888)
        viewModel.isNetworkAvailable = { false }
        viewModel.refreshNetworkConnectivity()
        viewModel.imageOcrOverride = { Result.success("") }

        viewModel.translateCapturedBitmap(testBitmap)

        awaitCondition {
            !viewModel.uiState.value.textTranslation.isProcessingImage
        }

        val state = viewModel.uiState.value.textTranslation
        assertTrue(state.errorMessage?.contains("internet", ignoreCase = true) == true)
    }

    @Test
    fun `image helpers and multimodal prompt builder respect bounds, normalization, and regional context`() {
        assertEquals(2, ImagePreparationHelper.calculateInSampleSize(4000, 3000, 1920))
        assertEquals(1, ImagePreparationHelper.calculateInSampleSize(1280, 720, 1920))

        val oversized = Bitmap.createBitmap(3000, 1500, Bitmap.Config.ARGB_8888)
        val scaled = ImagePreparationHelper.normalizeCapturedBitmap(oversized, rotationDegrees = 90, maxDimensionPx = 1000)
        assertTrue(scaled.width <= 1000 && scaled.height <= 1000)

        assertEquals("Linha 1\nLinha 2", MlKitTextRecognizerManager.normalizeRecognizedText("  Linha 1  \n\n  Linha 2 "))

        val prompt = FirebaseMultimodalImageTranslator.buildPrompt(
            ImageTranslationRequest(
                bitmap = scaled,
                ocrDraftText = "Happy Hour",
                sourceLanguageCode = "en-US",
                sourceLanguageName = "Inglês",
                sourceLanguageNativeName = "English (US)",
                sourceCountryName = "Estados Unidos",
                targetLanguageCode = "pt-BR",
                targetLanguageName = "Português",
                targetLanguageNativeName = "Português (Brasil)",
                targetCountryName = "Brasil",
                naturalizeOutput = true
            )
        )
        assertTrue(prompt.contains("Português (Brasil)"))
        assertTrue(prompt.contains("ocrDraftHint"))
        assertTrue(prompt.contains("Happy Hour"))
    }

    @Test
    fun `lens overlay geometry maps rotated FILL_CENTER rects and front-camera mirroring accurately`() {
        // 640x480 rotated 90 degrees -> upright 480x640 onto 1080x2400 PreviewView
        // scale = max(1080/480=2.25, 2400/640=3.75) = 3.75; scaledWidth = 1800; offsetX = (1080 - 1800)/2 = -360
        val mapped = LensOverlayGeometry.mapImageRectToNormalizedViewRect(
            boundingBox = Rect(120, 160, 360, 320),
            imageWidth = 640,
            imageHeight = 480,
            rotationDegrees = 90,
            viewWidth = 1080,
            viewHeight = 2400,
            isFrontCamera = false
        )
        assertNotNull(mapped)
        // rawLeft = 120 * 3.75 - 360 = 90 -> 90/1080 = 0.08333
        // rawRight = 360 * 3.75 - 360 = 990 -> 990/1080 = 0.91667
        // rawTop = 160 * 3.75 = 600 -> 600/2400 = 0.25
        // rawBottom = 320 * 3.75 = 1200 -> 1200/2400 = 0.50
        assertEquals(90f / 1080f, mapped!!.left, 0.002f)
        assertEquals(990f / 1080f, mapped.right, 0.002f)
        assertEquals(0.25f, mapped.top, 0.002f)
        assertEquals(0.50f, mapped.bottom, 0.002f)

        // Asymmetric rect verifies front-camera X mirroring
        val backAsymmetric = LensOverlayGeometry.mapImageRectToNormalizedViewRect(
            boundingBox = Rect(120, 160, 240, 320),
            imageWidth = 640,
            imageHeight = 480,
            rotationDegrees = 90,
            viewWidth = 1080,
            viewHeight = 2400,
            isFrontCamera = false
        )!!
        val frontAsymmetric = LensOverlayGeometry.mapImageRectToNormalizedViewRect(
            boundingBox = Rect(120, 160, 240, 320),
            imageWidth = 640,
            imageHeight = 480,
            rotationDegrees = 90,
            viewWidth = 1080,
            viewHeight = 2400,
            isFrontCamera = true
        )!!
        assertEquals(1f - backAsymmetric.right, frontAsymmetric.left, 0.002f)
        assertEquals(1f - backAsymmetric.left, frontAsymmetric.right, 0.002f)

        // Completely cropped / tiny rect returns null
        assertNull(
            LensOverlayGeometry.mapImageRectToNormalizedViewRect(
                boundingBox = Rect(0, 0, 10, 10),
                imageWidth = 640,
                imageHeight = 480,
                rotationDegrees = 90,
                viewWidth = 1080,
                viewHeight = 2400,
                isFrontCamera = false
            )
        )

        assertEquals(
            "EXIT ONLY • NO PARKING",
            LensOverlayGeometry.buildPreviewSnippet(listOf("  EXIT   ONLY ", "", "NO\nPARKING"))
        )
    }

    @Test
    fun `lens camera overlay renders real-time text highlight boxes and detected-text pill before capture`() {
        val detectedRegions = listOf(
            NormalizedTextRegion(
                text = "EXIT ONLY",
                left = 0.22f,
                top = 0.34f,
                right = 0.68f,
                bottom = 0.42f
            ),
            NormalizedTextRegion(
                text = "OPEN 24 HOURS",
                left = 0.24f,
                top = 0.48f,
                right = 0.74f,
                bottom = 0.56f
            )
        )

        composeTestRule.setContent {
            VozVivaTheme {
                LensCameraOverlay(
                    sourceLanguageCode = "en-US",
                    targetLanguageCode = "pt-BR",
                    onImageCaptured = {},
                    onOpenGallery = {},
                    onDismiss = {},
                    previewDetectedRegionsOverride = detectedRegions
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("lens_camera_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithTag("lens_live_text_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithTag("lens_detected_text_pill").assertIsDisplayed()
        composeTestRule.onNodeWithText("Texto detectado • Toque para traduzir").assertIsDisplayed()
        composeTestRule.onNodeWithText("EXIT ONLY • OPEN 24 HOURS").assertIsDisplayed()
    }

    @Test
    fun `tall screenshot target dimension preserves width while standard photos stay capped at 1920`() {
        assertEquals(
            ImagePreparationHelper.DEFAULT_MAX_DIMENSION_PX,
            ImagePreparationHelper.resolveVisionMaxDimensionPx(4000, 3000)
        )
        assertEquals(
            ImagePreparationHelper.MAX_TALL_SCREENSHOT_DIMENSION_PX,
            ImagePreparationHelper.resolveVisionMaxDimensionPx(1080, 4800)
        )

        val tempFile = java.io.File(app.cacheDir, "test_gallery_tall.png")
        try {
            val tallBitmap = Bitmap.createBitmap(400, 1200, Bitmap.Config.ARGB_8888)
            tempFile.outputStream().use { out ->
                tallBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val decoded = ImagePreparationHelper.decodeAndNormalizeUri(app, Uri.fromFile(tempFile))
            assertNotNull(decoded)
            assertEquals(400, decoded!!.width)
            assertEquals(1200, decoded.height)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun `auto detect translates OCR text using detected language and discards image results from history`() {
        val testBitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        var capturedSourceArg: String? = null
        viewModel.languageDetectorOverride = { _, _ -> "fr" }
        viewModel.imageOcrOverride = { Result.success("Sortie de secours") }
        viewModel.textTranslatorOverride = { _, sourceLang, _ ->
            capturedSourceArg = sourceLang
            Result.success("Saída de emergência")
        }
        viewModel.multimodalImageTranslatorOverride = {
            Result.success(
                ImageTranslationResult(
                    extractedText = "Sortie de secours",
                    translatedText = "Saída de emergência"
                )
            )
        }
        viewModel.selectSourceLanguage("auto")
        viewModel.selectTargetLanguage("pt-BR")

        viewModel.translateCapturedBitmap(testBitmap)

        awaitCondition {
            !viewModel.uiState.value.textTranslation.isProcessingImage &&
                viewModel.uiState.value.textTranslation.translatedText == "Saída de emergência"
        }

        assertEquals("fr-FR", capturedSourceArg)
        assertEquals("fr-FR", viewModel.uiState.value.textTranslation.detectedSourceLanguage)
        assertTrue(viewModel.uiState.value.history.isEmpty())
    }

    @Test
    fun `failed image decode restores prior typed draft instead of wiping user text`() {
        viewModel.textTranslatorOverride = { _, _, _ -> Result.success("Olá") }
        viewModel.onSourceTextChanged("Hello", ChatInputOrigin.TYPED)
        awaitCondition {
            viewModel.uiState.value.textTranslation.translatedText == "Olá"
        }

        viewModel.imageUriDecoderOverride = { null }
        viewModel.translateImageFromUri(Uri.parse("content://media/external/images/media/999"))

        awaitCondition {
            !viewModel.uiState.value.textTranslation.isProcessingImage &&
                viewModel.uiState.value.textTranslation.errorMessage != null
        }

        val state = viewModel.uiState.value.textTranslation
        assertEquals("Hello", state.sourceText)
        assertEquals("Olá", state.translatedText)
        assertTrue(state.errorMessage?.contains("imagem", ignoreCase = true) == true)
        assertTrue(viewModel.uiState.value.history.isEmpty())
    }

    @Test
    fun `ocr reconstruction joins wrapped phrases without artificial newlines and prepares all caps for offline translation`() {
        val stackedPhraseBlocks = listOf(
            OcrBlockGeometry(
                text = "CALMA",
                boundingBox = Rect(100, 100, 320, 150),
                lines = listOf(OcrLineGeometry("CALMA", 100, 100, 320, 150))
            ),
            OcrBlockGeometry(
                text = "PROTAGONISTA",
                boundingBox = Rect(90, 162, 360, 212),
                lines = listOf(OcrLineGeometry("PROTAGONISTA", 90, 162, 360, 212))
            ),
            OcrBlockGeometry(
                text = "Tudo sob controle.",
                boundingBox = Rect(90, 340, 390, 390),
                lines = listOf(OcrLineGeometry("Tudo sob controle.", 90, 340, 390, 390))
            )
        )

        val reconstructed = MlKitTextRecognizerManager.reconstructReadingOrderText(stackedPhraseBlocks)
        assertEquals("CALMA PROTAGONISTA\nTudo sob controle.", reconstructed)
        assertEquals(
            "Calma protagonista\nTudo sob controle.",
            MlKitTextRecognizerManager.prepareTextForOfflineTranslation(reconstructed)
        )
    }

    @Test
    fun `lens geometry filters noise, clusters adjacent regions, caps count, and smooths micro jitter`() {
        val raw = listOf(
            NormalizedTextRegion(".", 0.10f, 0.10f, 0.11f, 0.11f),
            NormalizedTextRegion("CALMA", 0.20f, 0.30f, 0.45f, 0.36f),
            NormalizedTextRegion("PROTAGONISTA", 0.20f, 0.37f, 0.52f, 0.43f),
            NormalizedTextRegion("EXIT", 0.15f, 0.65f, 0.32f, 0.72f),
            NormalizedTextRegion("ONLY", 0.33f, 0.65f, 0.50f, 0.72f)
        )

        val clustered = LensOverlayGeometry.filterAndClusterRegions(raw)
        assertEquals(2, clustered.size)
        assertEquals("CALMA PROTAGONISTA", clustered[0].text)
        assertEquals("EXIT ONLY", clustered[1].text)

        val jittered = listOf(
            clustered[0].copy(left = clustered[0].left + 0.004f, top = clustered[0].top - 0.003f),
            clustered[1]
        )
        val stabilized = LensOverlayGeometry.stabilizeRegions(previous = clustered, incoming = jittered)
        assertEquals(clustered[0].left, stabilized[0].left, 0.0001f)
        assertEquals(clustered[0].top, stabilized[0].top, 0.0001f)
    }
}
