package com.example.data.mlkit

import android.graphics.Bitmap
import android.graphics.Rect
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.min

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

internal data class OcrLineGeometry(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
)

internal data class OcrBlockGeometry(
    val text: String,
    val boundingBox: Rect,
    val lines: List<OcrLineGeometry> = emptyList()
)

class MlKitTextRecognizerManager {

    companion object {
        private const val TAG = "MlKitTextRecognizer"
        private val LIST_PREFIX_REGEX = Regex("^(?:[•\\-*—]|\\d+[.)])\\s+.*")

        internal fun normalizeRecognizedText(rawText: String): String {
            return rawText
                .lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
                .trim()
        }

        internal fun reconstructFromVisionText(visionText: Text): String {
            val blockGeometries = visionText.textBlocks.mapNotNull { block ->
                val box = block.boundingBox ?: return@mapNotNull null
                val cleanBlockText = block.text.trim()
                if (cleanBlockText.isEmpty()) return@mapNotNull null
                val lineGeos = block.lines.mapNotNull { line ->
                    val lineBox = line.boundingBox
                    val cleanLine = line.text.replace(Regex("\\s+"), " ").trim()
                    if (cleanLine.isEmpty() || isNoiseLine(cleanLine)) {
                        null
                    } else {
                        OcrLineGeometry(
                            text = cleanLine,
                            left = lineBox?.left ?: box.left,
                            top = lineBox?.top ?: box.top,
                            right = lineBox?.right ?: box.right,
                            bottom = lineBox?.bottom ?: box.bottom
                        )
                    }
                }
                OcrBlockGeometry(
                    text = cleanBlockText,
                    boundingBox = Rect(box),
                    lines = lineGeos
                )
            }
            if (blockGeometries.isEmpty()) {
                return normalizeRecognizedText(visionText.text.orEmpty())
            }
            return reconstructReadingOrderText(blockGeometries)
        }

        internal fun reconstructReadingOrderText(blocks: List<OcrBlockGeometry>): String {
            val usable = blocks.filter { block ->
                val text = block.text.trim()
                text.isNotEmpty() && text.any { it.isLetterOrDigit() }
            }
            if (usable.isEmpty()) return ""

            val ordered = sortBlocksInReadingOrder(usable)
            val reconstructedBlocks = ordered.mapNotNull { block ->
                val text = reconstructSingleBlockText(block)
                if (text.isBlank()) null else block to text
            }
            if (reconstructedBlocks.isEmpty()) return ""

            val result = StringBuilder(reconstructedBlocks.first().second)
            for (i in 1 until reconstructedBlocks.size) {
                val (prevBlock, prevText) = reconstructedBlocks[i - 1]
                val (currBlock, currText) = reconstructedBlocks[i]
                val joinWithSpace = shouldJoinBlocksWithSpace(
                    prevBox = prevBlock.boundingBox,
                    prevText = prevText,
                    currBox = currBlock.boundingBox,
                    currText = currText,
                    prevLineCount = prevBlock.lines.size.coerceAtLeast(1),
                    currLineCount = currBlock.lines.size.coerceAtLeast(1)
                )
                result.append(if (joinWithSpace) " " else "\n")
                result.append(currText)
            }
            return result.toString().trim()
        }

        internal fun prepareTextForOfflineTranslation(ocrText: String): String {
            if (ocrText.isBlank()) return ocrText
            val locale = Locale.getDefault()
            return ocrText
                .lines()
                .joinToString("\n") { rawLine ->
                    val line = rawLine.trim()
                    if (line.isEmpty()) return@joinToString ""
                    val letters = line.filter { it.isLetter() }
                    val isAllCapsMultiChar = letters.length >= 4 && letters.all { it.isUpperCase() }
                    if (!isAllCapsMultiChar) {
                        line
                    } else {
                        val lower = line.lowercase(locale)
                        val firstLetterIdx = lower.indexOfFirst { it.isLetter() }
                        if (firstLetterIdx < 0) {
                            lower
                        } else {
                            buildString(lower.length) {
                                append(lower, 0, firstLetterIdx)
                                append(lower[firstLetterIdx].uppercaseChar())
                                append(lower, firstLetterIdx + 1, lower.length)
                            }
                        }
                    }
                }
                .trim()
        }

        private fun isNoiseLine(line: String): Boolean {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return true
            return trimmed.length == 1 && !trimmed[0].isLetterOrDigit()
        }

        private fun endsWithTerminalPunctuation(text: String): Boolean {
            val trimmed = text.trimEnd()
            if (trimmed.isEmpty()) return false
            return trimmed.last() in charArrayOf('.', '!', '?', ':', ';', '…')
        }

        private fun reconstructSingleBlockText(block: OcrBlockGeometry): String {
            val lines = if (block.lines.isNotEmpty()) {
                block.lines
            } else {
                block.text
                    .lines()
                    .map { it.replace(Regex("\\s+"), " ").trim() }
                    .filter { it.isNotEmpty() && !isNoiseLine(it) }
                    .mapIndexed { idx, line ->
                        OcrLineGeometry(
                            text = line,
                            left = block.boundingBox.left,
                            top = block.boundingBox.top + idx * 24,
                            right = block.boundingBox.right,
                            bottom = block.boundingBox.top + (idx + 1) * 24
                        )
                    }
            }
            if (lines.isEmpty()) return ""

            val sb = StringBuilder(lines.first().text)
            for (i in 1 until lines.size) {
                val prev = lines[i - 1]
                val curr = lines[i]
                val prevText = prev.text
                val currText = curr.text

                val isHyphenWrap = prevText.length >= 2 &&
                    prevText.last() == '-' &&
                    prevText[prevText.lastIndex - 1].isLetter() &&
                    currText.firstOrNull()?.isLowerCase() == true

                if (isHyphenWrap) {
                    sb.deleteCharAt(sb.length - 1)
                    sb.append(currText)
                    continue
                }

                val prevH = (prev.bottom - prev.top).coerceAtLeast(1)
                val currH = (curr.bottom - curr.top).coerceAtLeast(1)
                val maxH = max(prevH, currH)
                val verticalGap = curr.top - prev.bottom
                val similarScale = maxH.toFloat() / min(prevH, currH).toFloat() <= 1.55f
                val looksLikeParagraphWrap = !endsWithTerminalPunctuation(prevText) &&
                    !LIST_PREFIX_REGEX.matches(currText) &&
                    similarScale &&
                    verticalGap <= maxH * 1.45f

                sb.append(if (looksLikeParagraphWrap) " " else "\n")
                sb.append(currText)
            }
            return sb.toString().trim()
        }

        private fun sortBlocksInReadingOrder(blocks: List<OcrBlockGeometry>): List<OcrBlockGeometry> {
            if (blocks.size <= 1) return blocks
            val sortedByTop = blocks.sortedWith(
                compareBy<OcrBlockGeometry> { it.boundingBox.top }.thenBy { it.boundingBox.left }
            )
            val rows = mutableListOf<MutableList<OcrBlockGeometry>>()
            for (block in sortedByTop) {
                val box = block.boundingBox
                val matchingRow = rows.lastOrNull()?.takeIf { currentRow ->
                    val rowTop = currentRow.minOf { it.boundingBox.top }
                    val rowBottom = currentRow.maxOf { it.boundingBox.bottom }
                    val rowHeight = (rowBottom - rowTop).coerceAtLeast(1)
                    val blockHeight = (box.bottom - box.top).coerceAtLeast(1)
                    val overlapY = min(rowBottom, box.bottom) - max(rowTop, box.top)
                    overlapY >= min(rowHeight, blockHeight) * 0.45f
                }
                if (matchingRow != null) {
                    matchingRow.add(block)
                } else {
                    rows.add(mutableListOf(block))
                }
            }
            return rows.flatMap { row -> row.sortedBy { it.boundingBox.left } }
        }

        private fun shouldJoinBlocksWithSpace(
            prevBox: Rect,
            prevText: String,
            currBox: Rect,
            currText: String,
            prevLineCount: Int,
            currLineCount: Int
        ): Boolean {
            if (endsWithTerminalPunctuation(prevText) || LIST_PREFIX_REGEX.matches(currText)) {
                return false
            }
            val prevAvgLineH = ((prevBox.bottom - prevBox.top).toFloat() / prevLineCount).coerceAtLeast(1f)
            val currAvgLineH = ((currBox.bottom - currBox.top).toFloat() / currLineCount).coerceAtLeast(1f)
            val maxLineH = max(prevAvgLineH, currAvgLineH)
            val minLineH = min(prevAvgLineH, currAvgLineH)
            if (maxLineH / minLineH > 1.5f) return false

            val verticalOverlap = min(prevBox.bottom, currBox.bottom) - max(prevBox.top, currBox.top)
            val horizontalGap = currBox.left - prevBox.right
            val sameRow = verticalOverlap >= min(prevBox.height(), currBox.height()) * 0.45f &&
                horizontalGap >= -maxLineH * 0.5f &&
                horizontalGap <= maxLineH * 2.5f
            if (sameRow) return true

            // Stacked headline or speech-bubble blocks split vertically into two boxes
            val verticalGap = currBox.top - prevBox.bottom
            val horizontalOverlap = min(prevBox.right, currBox.right) - max(prevBox.left, currBox.left)
            val minWidth = min(prevBox.width(), currBox.width()).coerceAtLeast(1)
            return verticalGap >= -maxLineH * 0.4f &&
                verticalGap <= maxLineH * 1.15f &&
                horizontalOverlap >= minWidth * 0.25f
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
            val reconstructed = suspendCancellableCoroutine<String> { continuation ->
                client.process(inputImage)
                    .addOnSuccessListener { visionText ->
                        if (continuation.isActive) {
                            continuation.resume(reconstructFromVisionText(visionText))
                        }
                    }
                    .addOnFailureListener { exception ->
                        if (continuation.isActive) {
                            continuation.resumeWithException(exception)
                        }
                    }
            }
            Result.success(reconstructed)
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
                val blockGeometries = visionText.textBlocks.mapNotNull { block ->
                    val box = block.boundingBox ?: return@mapNotNull null
                    val clean = block.text.trim()
                    if (clean.isEmpty() || clean.none { it.isLetterOrDigit() }) return@mapNotNull null
                    val lineGeos = block.lines.mapNotNull { line ->
                        val lBox = line.boundingBox
                        val lText = line.text.replace(Regex("\\s+"), " ").trim()
                        if (lText.isEmpty() || isNoiseLine(lText)) null
                        else OcrLineGeometry(
                            text = lText,
                            left = lBox?.left ?: box.left,
                            top = lBox?.top ?: box.top,
                            right = lBox?.right ?: box.right,
                            bottom = lBox?.bottom ?: box.bottom
                        )
                    }
                    OcrBlockGeometry(
                        text = clean,
                        boundingBox = Rect(box),
                        lines = lineGeos
                    )
                }
                val detectedBlocks = sortBlocksInReadingOrder(blockGeometries).mapNotNull { geo ->
                    val cleanBlock = reconstructSingleBlockText(geo)
                    if (cleanBlock.isBlank()) null else DetectedTextBlock(text = cleanBlock, boundingBox = geo.boundingBox)
                }
                val fullText = reconstructReadingOrderText(blockGeometries)
                onResult(
                    LiveTextFrameResult(
                        blocks = detectedBlocks,
                        fullText = fullText,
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
