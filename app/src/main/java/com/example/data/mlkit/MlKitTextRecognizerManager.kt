package com.example.data.mlkit

import android.graphics.Bitmap
import android.graphics.Rect
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class DetectedTextBlock(
    val text: String,
    val boundingBox: Rect
)

data class LiveTextFrameResult(
    val blocks: List<DetectedTextBlock>,
    val fullText: String,
    val imageWidth: Int,
    val imageHeight: Int,
    val rotationDegrees: Int
)

class MlKitTextRecognizerManager {

    companion object {
        private const val TAG = "MlKitTextRecognizer"

        internal fun normalizeRecognizedText(rawText: String): String {
            return rawText
                .lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
                .trim()
        }
    }

    private var recognizer: TextRecognizer? = null

    private fun getOrCreateRecognizer(): TextRecognizer? {
        recognizer?.let { return it }
        return synchronized(this) {
            recognizer?.let { return@synchronized it }
            try {
                TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).also {
                    recognizer = it
                }
            } catch (t: Throwable) {
                Log.w(TAG, "ML Kit TextRecognizer unavailable in this environment: ${t.message}")
                null
            }
        }
    }

    suspend fun recognizeText(bitmap: Bitmap): Result<String> {
        return try {
            val client = getOrCreateRecognizer()
                ?: return Result.failure(IllegalStateException("Leitor OCR offline não disponível no dispositivo"))
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            val rawText = suspendCancellableCoroutine<String> { continuation ->
                client.process(inputImage)
                    .addOnSuccessListener { visionText ->
                        if (continuation.isActive) {
                            continuation.resume(visionText.text.orEmpty())
                        }
                    }
                    .addOnFailureListener { exception ->
                        if (continuation.isActive) {
                            continuation.resumeWithException(exception)
                        }
                    }
            }
            Result.success(normalizeRecognizedText(rawText))
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Offline OCR recognition failed", t)
            Result.failure(t)
        }
    }

    @OptIn(ExperimentalGetImage::class)
    fun analyzeImageProxy(
        imageProxy: ImageProxy,
        onResult: (LiveTextFrameResult) -> Unit
    ) {
        val mediaImage = imageProxy.image
        val client = getOrCreateRecognizer()
        if (mediaImage == null || client == null) {
            imageProxy.close()
            return
        }

        val width = imageProxy.width
        val height = imageProxy.height
        val rotation = imageProxy.imageInfo.rotationDegrees
        val inputImage = InputImage.fromMediaImage(mediaImage, rotation)

        client.process(inputImage)
            .addOnSuccessListener { visionText ->
                val detectedBlocks = visionText.textBlocks.mapNotNull { block ->
                    val box = block.boundingBox ?: return@mapNotNull null
                    val clean = block.text.trim()
                    if (clean.isEmpty()) return@mapNotNull null
                    DetectedTextBlock(text = clean, boundingBox = Rect(box))
                }
                onResult(
                    LiveTextFrameResult(
                        blocks = detectedBlocks,
                        fullText = normalizeRecognizedText(visionText.text.orEmpty()),
                        imageWidth = width,
                        imageHeight = height,
                        rotationDegrees = rotation
                    )
                )
            }
            .addOnFailureListener { err ->
                Log.d(TAG, "Live camera frame OCR skipped: ${err.message}")
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    fun close() {
        synchronized(this) {
            try {
                recognizer?.close()
            } catch (e: Exception) {
                Log.w(TAG, "Error closing ML Kit TextRecognizer", e)
            } finally {
                recognizer = null
            }
        }
    }
}
