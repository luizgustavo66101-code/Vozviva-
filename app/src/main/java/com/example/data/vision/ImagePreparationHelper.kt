package com.example.data.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import kotlin.math.max
import kotlin.math.roundToInt

object ImagePreparationHelper {
    private const val TAG = "ImagePreparationHelper"
    const val DEFAULT_MAX_DIMENSION_PX = 1920

    fun decodeAndNormalizeUri(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int = DEFAULT_MAX_DIMENSION_PX
    ): Bitmap? {
        return try {
            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }

            if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
                return null
            }

            val sampleSize = calculateInSampleSize(
                width = boundsOptions.outWidth,
                height = boundsOptions.outHeight,
                maxDimensionPx = maxDimensionPx
            )

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return null

            val exifOrientation = readExifOrientation(context, uri)
            normalizeBitmapWithExif(decoded, exifOrientation, maxDimensionPx)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to decode image URI: $uri", t)
            null
        }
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
