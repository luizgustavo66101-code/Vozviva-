package com.example.ui.components

import android.graphics.Bitmap
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.mlkit.MlKitTextRecognizerManager
import com.example.data.model.AvailableLanguages
import com.example.data.vision.ImagePreparationHelper
import com.example.data.vision.LensOverlayGeometry
import com.example.data.vision.NormalizedTextRegion
import com.example.ui.theme.AppleBlue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "LensCameraOverlay"
private const val LIVE_OCR_INTERVAL_MS = 220L
private const val EMPTY_FRAME_HOLD_LIMIT = 2
private val LensHighlightCyan = Color(0xFF5AC8FA)

@Composable
fun LensCameraOverlay(
    sourceLanguageCode: String,
    targetLanguageCode: String,
    onImageCaptured: (Bitmap) -> Unit,
    onOpenGallery: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    previewDetectedRegionsOverride: List<NormalizedTextRegion> = emptyList()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    BackHandler { onDismiss() }

    val sourceLang = remember(sourceLanguageCode) { AvailableLanguages.find(sourceLanguageCode) }
    val targetLang = remember(targetLanguageCode) { AvailableLanguages.find(targetLanguageCode) }

    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var activeCameraIsFront by remember { mutableStateOf(false) }
    var isFlashEnabled by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var previewWidthPx by remember { mutableIntStateOf(0) }
    var previewHeightPx by remember { mutableIntStateOf(0) }
    var liveDetectedRegions by remember { mutableStateOf<List<NormalizedTextRegion>>(emptyList()) }
    var livePreviewSnippet by remember { mutableStateOf("") }

    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val captureExecutor = remember { Executors.newSingleThreadExecutor() }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val liveTextRecognizer = remember { MlKitTextRecognizerManager() }

    DisposableEffect(Unit) {
        onDispose {
            captureExecutor.shutdown()
            analysisExecutor.shutdown()
            liveTextRecognizer.close()
        }
    }

    LaunchedEffect(isFlashEnabled, boundCamera) {
        val camera = boundCamera ?: return@LaunchedEffect
        if (camera.cameraInfo.hasFlashUnit()) {
            camera.cameraControl.enableTorch(isFlashEnabled)
        }
        imageCapture?.flashMode = if (isFlashEnabled) {
            ImageCapture.FLASH_MODE_ON
        } else {
            ImageCapture.FLASH_MODE_OFF
        }
    }

    DisposableEffect(lifecycleOwner, lensFacing) {
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        var activeProvider: ProcessCameraProvider? = null
        var activeImageAnalysis: ImageAnalysis? = null
        var disposed = false
        val isAnalyzingFrame = AtomicBoolean(false)
        val lastAnalysisAtMs = AtomicLong(0L)
        var consecutiveEmptyFrames = 0

        liveDetectedRegions = emptyList()
        livePreviewSnippet = ""

        cameraProviderFuture.addListener(
            {
                if (disposed) return@addListener
                try {
                    val provider = cameraProviderFuture.get()
                    activeProvider = provider
                    val desiredSelector = CameraSelector.Builder()
                        .requireLensFacing(lensFacing)
                        .build()
                    val resolvedSelector = when {
                        provider.hasCamera(desiredSelector) -> desiredSelector
                        provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                        provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                        else -> null
                    }
                    if (resolvedSelector == null) {
                        cameraError = context.getString(R.string.camera_lens_unavailable_desc)
                        return@addListener
                    }

                    val isFrontCamera = resolvedSelector == CameraSelector.DEFAULT_FRONT_CAMERA ||
                        (resolvedSelector != CameraSelector.DEFAULT_BACK_CAMERA &&
                            lensFacing == CameraSelector.LENS_FACING_FRONT)
                    activeCameraIsFront = isFrontCamera

                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .setFlashMode(if (isFlashEnabled) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF)
                        .build()

                    val imageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { analysis ->
                            analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                if (disposed || isCapturing) {
                                    imageProxy.close()
                                    return@setAnalyzer
                                }
                                val nowMs = System.currentTimeMillis()
                                val elapsed = nowMs - lastAnalysisAtMs.get()
                                if (elapsed < LIVE_OCR_INTERVAL_MS || !isAnalyzingFrame.compareAndSet(false, true)) {
                                    imageProxy.close()
                                    return@setAnalyzer
                                }
                                val viewW = previewWidthPx
                                val viewH = previewHeightPx
                                if (viewW <= 0 || viewH <= 0) {
                                    isAnalyzingFrame.set(false)
                                    imageProxy.close()
                                    return@setAnalyzer
                                }
                                lastAnalysisAtMs.set(nowMs)
                                try {
                                    liveTextRecognizer.analyzeImageProxy(imageProxy) { frame ->
                                        isAnalyzingFrame.set(false)
                                        val mappedRegions = frame.blocks.mapNotNull { block ->
                                            LensOverlayGeometry.mapImageRectToNormalizedViewRect(
                                                boundingBox = block.boundingBox,
                                                imageWidth = frame.imageWidth,
                                                imageHeight = frame.imageHeight,
                                                rotationDegrees = frame.rotationDegrees,
                                                viewWidth = viewW,
                                                viewHeight = viewH,
                                                isFrontCamera = isFrontCamera
                                            )?.copy(text = block.text)
                                        }
                                        val clustered = LensOverlayGeometry.filterAndClusterRegions(mappedRegions)
                                        mainExecutor.execute {
                                            if (disposed) return@execute
                                            if (clustered.isEmpty()) {
                                                consecutiveEmptyFrames++
                                                if (consecutiveEmptyFrames >= EMPTY_FRAME_HOLD_LIMIT) {
                                                    liveDetectedRegions = emptyList()
                                                    livePreviewSnippet = ""
                                                }
                                            } else {
                                                consecutiveEmptyFrames = 0
                                                val stabilized = LensOverlayGeometry.stabilizeRegions(
                                                    previous = liveDetectedRegions,
                                                    incoming = clustered
                                                )
                                                liveDetectedRegions = stabilized
                                                livePreviewSnippet = LensOverlayGeometry.buildPreviewSnippet(
                                                    stabilized.map { it.text }
                                                )
                                            }
                                        }
                                    }
                                } catch (t: Throwable) {
                                    isAnalyzingFrame.set(false)
                                    Log.w(TAG, "Analyzer scheduling error", t)
                                }
                            }
                        }
                    activeImageAnalysis = imageAnalysis

                    provider.unbindAll()
                    val camera = try {
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            resolvedSelector,
                            preview,
                            capture,
                            imageAnalysis
                        )
                    } catch (comboError: IllegalArgumentException) {
                        Log.w(TAG, "3-use-case binding unsupported; falling back to Preview + ImageCapture", comboError)
                        imageAnalysis.clearAnalyzer()
                        activeImageAnalysis = null
                        provider.unbindAll()
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            resolvedSelector,
                            preview,
                            capture
                        )
                    }
                    boundCamera = camera
                    imageCapture = capture
                    cameraError = null
                } catch (t: Throwable) {
                    Log.e(TAG, "Failed to initialize CameraX preview", t)
                    cameraError = t.localizedMessage ?: context.getString(R.string.camera_lens_unavailable_desc)
                }
            },
            mainExecutor
        )

        onDispose {
            disposed = true
            liveDetectedRegions = emptyList()
            livePreviewSnippet = ""
            try {
                activeImageAnalysis?.clearAnalyzer()
                boundCamera?.cameraControl?.enableTorch(false)
                activeProvider?.unbindAll()
            } catch (_: Throwable) {
            }
            activeImageAnalysis = null
            boundCamera = null
            imageCapture = null
        }
    }

    val displayedRegions = if (previewDetectedRegionsOverride.isNotEmpty()) {
        previewDetectedRegionsOverride
    } else {
        liveDetectedRegions
    }
    val displayedSnippet = remember(displayedRegions, livePreviewSnippet) {
        if (previewDetectedRegionsOverride.isNotEmpty()) {
            LensOverlayGeometry.buildPreviewSnippet(previewDetectedRegionsOverride.map { it.text })
        } else {
            livePreviewSnippet
        }
    }

    val triggerCapture: () -> Unit = {
        val capture = imageCapture
        if (capture != null && !isCapturing && cameraError == null) {
            isCapturing = true
            capture.takePicture(
                captureExecutor,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        coroutineScope.launch {
                            try {
                                val normalizedBitmap = try {
                                    withContext(Dispatchers.Default) {
                                        ImagePreparationHelper.decodeAndNormalizeImageProxy(
                                            image = image,
                                            isMirrored = activeCameraIsFront
                                        )
                                    }
                                } finally {
                                    image.close()
                                }
                                onImageCaptured(normalizedBitmap)
                            } catch (t: Throwable) {
                                Log.e(TAG, "Failed to process captured camera frame", t)
                                cameraError = t.localizedMessage
                            } finally {
                                isCapturing = false
                            }
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        Log.e(TAG, "Camera capture failed", exception)
                        coroutineScope.launch(Dispatchers.Main) {
                            isCapturing = false
                            cameraError = exception.localizedMessage
                        }
                    }
                }
            )
        }
    }

    Surface(
        color = Color.Black,
        modifier = modifier
            .fillMaxSize()
            .testTag("lens_camera_overlay")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (cameraError == null || previewDetectedRegionsOverride.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { size ->
                            previewWidthPx = size.width
                            previewHeightPx = size.height
                        }
                ) {
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (displayedRegions.isNotEmpty()) {
                        LiveTextHighlightOverlay(
                            regions = displayedRegions,
                            onTapRegion = triggerCapture,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("lens_live_text_overlay")
                        )
                    }

                    // Lens-style corner framing reticle that illuminates when text is detected
                    LensFramingReticle(
                        isTextDetected = displayedRegions.isNotEmpty(),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth(0.78f)
                            .aspectRatio(1.15f)
                    )
                }
            } else {
                // Graceful fallback when camera hardware is unavailable
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 32.dp)
                        .testTag("camera_unavailable_fallback"),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = AppleBlue.copy(alpha = 0.16f),
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoCamera,
                                contentDescription = null,
                                tint = AppleBlue,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.camera_lens_unavailable_title),
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        ),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = cameraError ?: stringResource(R.string.camera_lens_unavailable_desc),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = Color.White.copy(alpha = 0.72f)
                        ),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = onOpenGallery,
                        colors = ButtonDefaults.buttonColors(containerColor = AppleBlue),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("btn_camera_unavailable_gallery")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = stringResource(R.string.camera_lens_use_gallery))
                    }
                }
            }

            // Top overlay controls with safe status bar / camera cutout insets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.38f))
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_camera_close")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.camera_lens_close_desc),
                        tint = Color.White
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.62f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "${sourceLang.flagEmoji} ${sourceLang.baseCode.uppercase()}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = AppleBlue,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${targetLang.flagEmoji} ${targetLang.baseCode.uppercase()}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }

                IconButton(
                    onClick = { isFlashEnabled = !isFlashEnabled },
                    enabled = boundCamera?.cameraInfo?.hasFlashUnit() == true,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_camera_flash")
                ) {
                    Icon(
                        imageVector = if (isFlashEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                        contentDescription = stringResource(
                            if (isFlashEnabled) R.string.camera_lens_flash_on_desc else R.string.camera_lens_flash_off_desc
                        ),
                        tint = if (isFlashEnabled) AppleBlue else Color.White.copy(alpha = 0.9f)
                    )
                }
            }

            // Bottom Lens control deck with safe navigation bar insets
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.48f))
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (cameraError == null || previewDetectedRegionsOverride.isNotEmpty()) {
                    if (displayedRegions.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFF0A2540).copy(alpha = 0.88f),
                            border = BorderStroke(1.dp, LensHighlightCyan.copy(alpha = 0.72f)),
                            modifier = Modifier
                                .padding(bottom = 14.dp)
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(
                                    enabled = !isCapturing && imageCapture != null,
                                    role = Role.Button,
                                    onClick = triggerCapture
                                )
                                .testTag("lens_detected_text_pill")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(LensHighlightCyan)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(
                                    modifier = Modifier.widthIn(max = 260.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.camera_lens_text_detected_badge),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = LensHighlightCyan,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (displayedSnippet.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = displayedSnippet,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = Color.White.copy(alpha = 0.92f),
                                                fontSize = 12.sp
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.Black.copy(alpha = 0.55f),
                            modifier = Modifier.padding(bottom = 16.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.camera_lens_hint),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = Color.White.copy(alpha = 0.9f),
                                    fontSize = 12.5.sp
                                ),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Quick Gallery switch
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onOpenGallery)
                            .testTag("btn_camera_open_gallery")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoLibrary,
                                contentDescription = stringResource(R.string.camera_lens_gallery_desc),
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Lens Shutter Capture Button
                    val captureLabel = stringResource(R.string.camera_lens_capture_desc)
                    Surface(
                        shape = CircleShape,
                        color = Color.Transparent,
                        border = BorderStroke(
                            width = 3.dp,
                            color = if (displayedRegions.isNotEmpty()) LensHighlightCyan else Color.White
                        ),
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .semantics { contentDescription = captureLabel }
                            .clickable(
                                enabled = !isCapturing && imageCapture != null && cameraError == null,
                                role = Role.Button,
                                onClick = triggerCapture
                            )
                            .testTag("btn_camera_capture")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(6.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isCapturing) AppleBlue else Color.White,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                if (isCapturing) {
                                    Box(contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Switch Front / Back Camera
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .clickable(
                                enabled = cameraError == null,
                                role = Role.Button
                            ) {
                                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                    CameraSelector.LENS_FACING_FRONT
                                } else {
                                    CameraSelector.LENS_FACING_BACK
                                }
                            }
                            .testTag("btn_camera_flip")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.FlipCameraAndroid,
                                contentDescription = stringResource(R.string.camera_lens_flip_desc),
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveTextHighlightOverlay(
    regions: List<NormalizedTextRegion>,
    onTapRegion: () -> Unit,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier.pointerInput(regions, onTapRegion) {
            detectTapGestures { offset ->
                if (size.width <= 0 || size.height <= 0) return@detectTapGestures
                val nx = offset.x / size.width.toFloat()
                val ny = offset.y / size.height.toFloat()
                val hitPadding = 0.02f
                val hit = regions.any { r ->
                    nx in (r.left - hitPadding)..(r.right + hitPadding) &&
                        ny in (r.top - hitPadding)..(r.bottom + hitPadding)
                }
                if (hit) {
                    onTapRegion()
                }
            }
        }
    ) {
        val pad = 5.dp.toPx()
        val radius = 10.dp.toPx()
        val borderStrokeWidth = 1.35.dp.toPx()

        regions.forEach { region ->
            val left = (region.left * size.width - pad).coerceIn(0f, size.width)
            val top = (region.top * size.height - pad).coerceIn(0f, size.height)
            val right = (region.right * size.width + pad).coerceIn(0f, size.width)
            val bottom = (region.bottom * size.height + pad).coerceIn(0f, size.height)
            val rectWidth = right - left
            val rectHeight = bottom - top

            if (rectWidth > 8f && rectHeight > 8f) {
                val topLeft = Offset(left, top)
                val rectSize = Size(rectWidth, rectHeight)
                val cornerRadius = CornerRadius(radius, radius)

                drawRoundRect(
                    color = AppleBlue.copy(alpha = 0.14f),
                    topLeft = topLeft,
                    size = rectSize,
                    cornerRadius = cornerRadius
                )
                drawRoundRect(
                    color = LensHighlightCyan.copy(alpha = 0.78f),
                    topLeft = topLeft,
                    size = rectSize,
                    cornerRadius = cornerRadius,
                    style = Stroke(width = borderStrokeWidth)
                )
            }
        }
    }
}

@Composable
private fun LensFramingReticle(
    isTextDetected: Boolean,
    modifier: Modifier = Modifier
) {
    val reticleColor by animateColorAsState(
        targetValue = if (isTextDetected) {
            LensHighlightCyan.copy(alpha = 0.24f)
        } else {
            Color.White.copy(alpha = 0.72f)
        },
        animationSpec = tween(durationMillis = 260),
        label = "reticleColor"
    )

    Canvas(modifier = modifier) {
        val cornerLen = 26.dp.toPx().coerceAtMost(size.minDimension * 0.20f)
        val stroke = 2.75.dp.toPx()
        val w = size.width
        val h = size.height

        // Top-left
        drawLine(reticleColor, Offset(0f, cornerLen), Offset(0f, 0f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(reticleColor, Offset(0f, 0f), Offset(cornerLen, 0f), strokeWidth = stroke, cap = StrokeCap.Round)

        // Top-right
        drawLine(reticleColor, Offset(w - cornerLen, 0f), Offset(w, 0f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(reticleColor, Offset(w, 0f), Offset(w, cornerLen), strokeWidth = stroke, cap = StrokeCap.Round)

        // Bottom-left
        drawLine(reticleColor, Offset(0f, h - cornerLen), Offset(0f, h), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(reticleColor, Offset(0f, h), Offset(cornerLen, h), strokeWidth = stroke, cap = StrokeCap.Round)

        // Bottom-right
        drawLine(reticleColor, Offset(w - cornerLen, h), Offset(w, h), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(reticleColor, Offset(w, h), Offset(w, h - cornerLen), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}
