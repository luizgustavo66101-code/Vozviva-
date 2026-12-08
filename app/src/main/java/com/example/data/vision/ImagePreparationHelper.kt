package com.example.data.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import androidx.camera.core.ImageProxy
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object ImagePreparationHelper {
    private const val TAG = "ImagePreparationHelper"
    const val DEFAULT_MAX_DIMENSION_PX = 1920
    const val MAX_TALL_SCREENSHOT_DIMENSION_PX = 4096
    private const val MAX_SINGLE_PASS_BYTES = 24 * 1024 * 1024

    fun decodeAndNormalizeUri(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int? = null
    ): Bitmap? {
        return try {
            val bufferedBytes = readStreamBytesWithLimit(context, uri, MAX_SINGLE_PASS_BYTES)
            if (bufferedBytes != null) {
                decodeAndNormalizeFromBytes(bufferedBytes, maxDimensionPx)
            } else {
                decodeAndNormalizeFromUriStreams(context, uri, maxDimensionPx)
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to decode image URI: $uri", t)
            null
        }
    }

    private fun decodeAndNormalizeFromBytes(
        bytes: ByteArray,
        requestedMaxDimensionPx: Int?
    ): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOptions)
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
            return null
        }

        val targetMaxDimensionPx = requestedMaxDimensionPx ?: resolveVisionMaxDimensionPx(
            width = boundsOptions.outWidth,
            height = boundsOptions.outHeight
        )
        val sampleSize = calculateInSampleSize(
            width = boundsOptions.outWidth,
            height = boundsOptions.outHeight,
            maxDimensionPx = targetMaxDimensionPx
        )
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions) ?: return null
        val exifOrientation = readExifOrientationFromBytes(bytes)
        val normalized = normalizeBitmapWithExif(decoded, exifOrientation, targetMaxDimensionPx)
        if (normalized !== decoded && !decoded.isRecycled) {
            decoded.recycle()
        }
        return normalized
    }

    private fun decodeAndNormalizeFromUriStreams(
        context: Context,
        uri: Uri,
        requestedMaxDimensionPx: Int?
    ): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        }
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
            return null
        }

        val targetMaxDimensionPx = requestedMaxDimensionPx ?: resolveVisionMaxDimensionPx(
            width = boundsOptions.outWidth,
            height = boundsOptions.outHeight
        )
        val sampleSize = calculateInSampleSize(
            width = boundsOptions.outWidth,
            height = boundsOptions.outHeight,
            maxDimensionPx = targetMaxDimensionPx
        )
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: return null

        val exifOrientation = readExifOrientation(context, uri)
        val normalized = normalizeBitmapWithExif(decoded, exifOrientation, targetMaxDimensionPx)
        if (normalized !== decoded && !decoded.isRecycled) {
            decoded.recycle()
        }
        return normalized
    }

    fun decodeAndNormalizeImageProxy(
        image: ImageProxy,
        isMirrored: Boolean = false,
        maxDimensionPx: Int = DEFAULT_MAX_DIMENSION_PX
    ): Bitmap {
        val rotation = image.imageInfo.rotationDegrees
        if (image.format == ImageFormat.JPEG && image.planes.isNotEmpty()) {
            try {
                val buffer = image.planes[0].buffer
                buffer.rewind()
                val bytes = ByteArray(buffer.remaining())
                buffer.get(bytes)

                val boundsOptions = BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOptions)
                if (boundsOptions.outWidth > 0 && boundsOptions.outHeight > 0) {
                    val sampleSize = calculateInSampleSize(
                        width = boundsOptions.outWidth,
                        height = boundsOptions.outHeight,
                        maxDimensionPx = maxDimensionPx
                    )
                    val decodeOptions = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
                    if (decoded != null) {
                        val normalized = normalizeCapturedBitmap(
                            bitmap = decoded,
                            rotationDegrees = rotation,
                            isMirrored = isMirrored,
                            maxDimensionPx = maxDimensionPx
                        )
                        if (normalized !== decoded && !decoded.isRecycled) {
                            decoded.recycle()
                        }
                        return normalized
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Falling back to ImageProxy.toBitmap() after JPEG subsample failure", t)
            }
        }

        val rawBitmap = image.toBitmap()
        val normalized = normalizeCapturedBitmap(
            bitmap = rawBitmap,
            rotationDegrees = rotation,
            isMirrored = isMirrored,
            maxDimensionPx = maxDimensionPx
        )
        if (normalized !== rawBitmap && !rawBitmap.isRecycled) {
            rawBitmap.recycle()
        }
        return normalized
    }

    fun normalizeCapturedBitmap(
        bitmap: Bitmap,
        rotationDegrees: Int,
        isMirrored: Boolean = false,
        maxDimensionPx: Int = DEFAULT_MAX_DIMENSION_PX
    ): Bitmap {
        val longestEdge = max(bitmap.width, bitmap.height)
        val scale = if (longestEdge > maxDimensionPx && longestEdge > 0) {
            maxDimensionPx.toFloat() / longestEdge.toFloat()
        } else {
            1f
        }

        val normalizedRot = ((rotationDegrees % 360) + 360) % 360
        if (normalizedRot == 0 && !isMirrored && scale >= 0.999f) {
            return bitmap
        }

        val matrix = Matrix().apply {
            if (isMirrored) {
                postScale(-1f, 1f)
            }
            if (normalizedRot != 0) {
                postRotate(normalizedRot.toFloat())
            }
            if (scale < 0.999f) {
                postScale(scale, scale)
            }
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    internal fun resolveVisionMaxDimensionPx(
        width: Int,
        height: Int,
        baseMaxDimensionPx: Int = DEFAULT_MAX_DIMENSION_PX
    ): Int {
        if (width <= 0 || height <= 0) return baseMaxDimensionPx
        val shortSide = min(width, height)
        val longSide = max(width, height)
        if (longSide <= baseMaxDimensionPx || longSide <= shortSide * 2) {
            return baseMaxDimensionPx
        }
        val proportionalTarget = (baseMaxDimensionPx.toFloat() * longSide.toFloat() / shortSide.toFloat()).roundToInt()
        return proportionalTarget.coerceIn(baseMaxDimensionPx, MAX_TALL_SCREENSHOT_DIMENSION_PX)
    }

    private fun readStreamBytesWithLimit(
        context: Context,
        uri: Uri,
        maxBytes: Int
    ): ByteArray? {
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = stream.read(buffer)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    return@use null
                }
                output.write(buffer, 0, read)
            }
            output.toByteArray()
        }
    }

    private fun readExifOrientationFromBytes(bytes: ByteArray): Int {
        return try {
            ByteArrayInputStream(bytes).use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Could not read EXIF orientation from image bytes: ${t.message}")
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun readExifOrientation(context: Context, uri: Uri): Int {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (t: Throwable) {
            Log.w(TAG, "Could not read EXIF orientation for $uri: ${t.message}")
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun normalizeBitmapWithExif(
        bitmap: Bitmap,
        exifOrientation: Int,
        maxDimensionPx: Int
    ): Bitmap {
        val rotation = when (exifOrientation) {
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_TRANSPOSE -> 90
            ExifInterface.ORIENTATION_ROTATE_180,
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> 180
            ExifInterface.ORIENTATION_ROTATE_270,
            ExifInterface.ORIENTATION_TRANSVERSE -> 270
            else -> 0
        }
        val mirrored = exifOrientation == ExifInterface.ORIENTATION_FLIP_HORIZONTAL ||
            exifOrientation == ExifInterface.ORIENTATION_FLIP_VERTICAL ||
            exifOrientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            exifOrientation == ExifInterface.ORIENTATION_TRANSVERSE

        return normalizeCapturedBitmap(
            bitmap = bitmap,
            rotationDegrees = rotation,
            isMirrored = mirrored,
            maxDimensionPx = maxDimensionPx
        )
    }

    internal fun calculateInSampleSize(width: Int, height: Int, maxDimensionPx: Int): Int {
        var inSampleSize = 1
        val maxSide = max(width, height)
        if (maxSide > maxDimensionPx) {
            val target = maxDimensionPx.toFloat()
            val ratio = (maxSide.toFloat() / target).roundToInt()
            while (inSampleSize * 2 <= ratio) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }
}
