package com.example.data.vision

import android.graphics.Rect
import kotlin.math.max

data class NormalizedTextRegion(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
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

    fun buildPreviewSnippet(texts: List<String>, maxChars: Int = 46): String {
        val joined = texts
            .asSequence()
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" • ")
        if (joined.isBlank()) return ""
        return if (joined.length <= maxChars) joined else "${joined.take(maxChars - 1)}…"
    }
}
