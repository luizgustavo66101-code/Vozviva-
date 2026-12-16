package com.example.data.vision

import android.graphics.Rect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class NormalizedTextRegion(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val area: Float get() = width * height
}

object LensOverlayGeometry {

    /**
     * Maps a bounding box from ML Kit's upright (post-rotation) buffer space into normalized
     * [0f..1f] coordinates matching a PreviewView with [PreviewView.ScaleType.FILL_CENTER].
     */
    fun mapImageRectToNormalizedViewRect(
        boundingBox: Rect,
        imageWidth: Int,
        imageHeight: Int,
        rotationDegrees: Int,
        viewWidth: Int,
        viewHeight: Int,
        isFrontCamera: Boolean = false
    ): NormalizedTextRegion? {
        if (imageWidth <= 0 || imageHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) {
            return null
        }

        val normalizedRot = ((rotationDegrees % 360) + 360) % 360
        val uprightWidth = if (normalizedRot == 90 || normalizedRot == 270) imageHeight.toFloat() else imageWidth.toFloat()
        val uprightHeight = if (normalizedRot == 90 || normalizedRot == 270) imageWidth.toFloat() else imageHeight.toFloat()

        val vw = viewWidth.toFloat()
        val vh = viewHeight.toFloat()
        val scale = max(vw / uprightWidth, vh / uprightHeight)
        val scaledWidth = uprightWidth * scale
        val scaledHeight = uprightHeight * scale
        val offsetX = (vw - scaledWidth) / 2f
        val offsetY = (vh - scaledHeight) / 2f

        val rawLeft = boundingBox.left * scale + offsetX
        val rawRight = boundingBox.right * scale + offsetX
        val rawTop = boundingBox.top * scale + offsetY
        val rawBottom = boundingBox.bottom * scale + offsetY

        val viewLeft = if (isFrontCamera) vw - rawRight else rawLeft
        val viewRight = if (isFrontCamera) vw - rawLeft else rawRight

        val normLeft = (viewLeft / vw).coerceIn(0f, 1f)
        val normTop = (rawTop / vh).coerceIn(0f, 1f)
        val normRight = (viewRight / vw).coerceIn(0f, 1f)
        val normBottom = (rawBottom / vh).coerceIn(0f, 1f)

        if (normRight - normLeft < 0.01f || normBottom - normTop < 0.01f) {
            return null
        }

        return NormalizedTextRegion(
            text = "",
            left = normLeft,
            top = normTop,
            right = normRight,
            bottom = normBottom
        )
    }

    /**
     * Removes tiny/symbol OCR noise, merges overlapping or closely stacked text blocks into clean
     * readable highlights, and caps density to avoid visual clutter on the live viewfinder.
     */
    fun filterAndClusterRegions(
        regions: List<NormalizedTextRegion>,
        maxRegions: Int = 6
    ): List<NormalizedTextRegion> {
        val cleaned = regions.mapNotNull { region ->
            val normalizedText = region.text.replace(Regex("\\s+"), " ").trim()
            if (normalizedText.isEmpty() || normalizedText.none { it.isLetterOrDigit() }) {
                return@mapNotNull null
            }
            if ((region.width < 0.035f && region.height < 0.022f) || region.area < 0.0005f) {
                return@mapNotNull null
            }
            region.copy(text = normalizedText)
        }
        if (cleaned.size <= 1) return cleaned

        val clusters = cleaned.sortedWith(
            compareBy<NormalizedTextRegion> { it.top }.thenBy { it.left }
        ).toMutableList()

        var mergedAny = true
        var guard = 0
        while (mergedAny && guard < 24) {
            mergedAny = false
            guard++
            var i = 0
            while (i < clusters.size) {
                var j = i + 1
                while (j < clusters.size) {
                    val a = clusters[i]
                    val b = clusters[j]
                    if (shouldClusterRegions(a, b)) {
                        clusters[i] = mergeRegions(a, b)
                        clusters.removeAt(j)
                        mergedAny = true
                    } else {
                        j++
                    }
                }
                i++
            }
        }

        return clusters
            .sortedWith(compareByDescending<NormalizedTextRegion> { it.area }.thenBy { it.top })
            .take(maxRegions.coerceAtLeast(1))
            .sortedWith(compareBy<NormalizedTextRegion> { it.top }.thenBy { it.left })
    }

    /**
     * Smooths micro-jitter between consecutive live camera OCR frames.
     */
    fun stabilizeRegions(
        previous: List<NormalizedTextRegion>,
        incoming: List<NormalizedTextRegion>
    ): List<NormalizedTextRegion> {
        if (previous.isEmpty() || incoming.isEmpty()) return incoming
        return incoming.map { current ->
            val bestPrev = previous.maxByOrNull { intersectionOverUnion(it, current) }
            if (bestPrev != null && intersectionOverUnion(bestPrev, current) >= 0.45f) {
                val maxEdgeDelta = maxOf(
                    abs(bestPrev.left - current.left),
                    abs(bestPrev.top - current.top),
                    abs(bestPrev.right - current.right),
                    abs(bestPrev.bottom - current.bottom)
                )
                if (maxEdgeDelta < 0.01f) {
                    bestPrev.copy(text = current.text)
                } else {
                    current.copy(
                        left = lerpFloat(bestPrev.left, current.left, 0.45f),
                        top = lerpFloat(bestPrev.top, current.top, 0.45f),
                        right = lerpFloat(bestPrev.right, current.right, 0.45f),
                        bottom = lerpFloat(bestPrev.bottom, current.bottom, 0.45f)
                    )
                }
            } else {
                current
            }
        }
    }

    private fun shouldClusterRegions(a: NormalizedTextRegion, b: NormalizedTextRegion): Boolean {
        val interW = (min(a.right, b.right) - max(a.left, b.left)).coerceAtLeast(0f)
        val interH = (min(a.bottom, b.bottom) - max(a.top, b.top)).coerceAtLeast(0f)
        val interArea = interW * interH
        val minArea = min(a.area, b.area).coerceAtLeast(1e-6f)
        if (interArea / minArea >= 0.25f || intersectionOverUnion(a, b) >= 0.12f) {
            return true
        }

        val minH = min(a.height, b.height).coerceAtLeast(0.001f)
        val maxH = max(a.height, b.height).coerceAtLeast(0.001f)
        val sameRow = interH >= minH * 0.50f &&
            horizontalGap(a, b) <= 0.032f &&
            (maxH / minH) <= 1.85f
        if (sameRow) return true

        val minW = min(a.width, b.width).coerceAtLeast(0.001f)
        val stackedParagraph = interW >= minW * 0.42f &&
            verticalGap(a, b) <= 0.022f &&
            (maxH / minH) <= 1.75f
        return stackedParagraph
    }

    private fun mergeRegions(a: NormalizedTextRegion, b: NormalizedTextRegion): NormalizedTextRegion {
        val (first, second) = if (
            abs(a.top - b.top) <= min(a.height, b.height) * 0.45f
        ) {
            if (a.left <= b.left) a to b else b to a
        } else {
            if (a.top <= b.top) a to b else b to a
        }
        val combinedText = listOf(first.text, second.text)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" ")
        return NormalizedTextRegion(
            text = combinedText,
            left = min(a.left, b.left),
            top = min(a.top, b.top),
            right = max(a.right, b.right),
            bottom = max(a.bottom, b.bottom)
        )
    }

    private fun horizontalGap(a: NormalizedTextRegion, b: NormalizedTextRegion): Float {
        return max(0f, max(a.left, b.left) - min(a.right, b.right))
    }

    private fun verticalGap(a: NormalizedTextRegion, b: NormalizedTextRegion): Float {
        return max(0f, max(a.top, b.top) - min(a.bottom, b.bottom))
    }

    private fun intersectionOverUnion(a: NormalizedTextRegion, b: NormalizedTextRegion): Float {
        val interW = (min(a.right, b.right) - max(a.left, b.left)).coerceAtLeast(0f)
        val interH = (min(a.bottom, b.bottom) - max(a.top, b.top)).coerceAtLeast(0f)
        val interArea = interW * interH
        if (interArea <= 0f) return 0f
        val union = (a.area + b.area - interArea).coerceAtLeast(1e-6f)
        return interArea / union
    }

    private fun lerpFloat(start: Float, end: Float, fraction: Float): Float {
        return start + (end - start) * fraction
    }

    fun buildPreviewSnippet(texts: List<String>, maxChars: Int = 46): String {
        val joined = texts
            .asSequence()
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(" • ")
        if (joined.isBlank()) return ""
        return if (joined.length <= maxChars) joined else "${joined.take(maxChars - 1)}…"
    }
}
