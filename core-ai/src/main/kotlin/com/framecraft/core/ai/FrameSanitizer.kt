package com.framecraft.core.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * Privacy-preserving frame sanitizer:
 * 1. Two-pass inSampleSize decode to avoid OOM on 12–108 MP sensors.
 * 2. Matrix rotation + aspect-preserving resize (default 1024px long edge).
 * 3. Fresh Bitmap.compress(JPEG, quality) which inherently strips 100% of EXIF, GPS,
 *    timestamps, and device maker notes before anything leaves the phone.
 */
object FrameSanitizer {
    fun sanitizeBitmap(
        source: Bitmap,
        rotationDegrees: Int = 0,
        maxLongEdgePx: Int = 1024,
        jpegQuality: Int = 80,
    ): ByteArray {
        val longEdge = max(source.width, source.height).coerceAtLeast(1)
        val scale = if (longEdge > maxLongEdgePx) maxLongEdgePx.toFloat() / longEdge else 1f
        val matrix = Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            if (rotationDegrees % 360 != 0) postRotate(rotationDegrees.toFloat())
        }
        val transformed = if (scale < 1f || rotationDegrees % 360 != 0) {
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } else {
            source
        }
        return try {
            ByteArrayOutputStream().use { out ->
                transformed.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(50, 92), out)
                out.toByteArray()
            }
        } finally {
            if (transformed !== source) transformed.recycle()
        }
    }

    fun sanitizeJpegBytes(
        rawBytes: ByteArray,
        rotationDegrees: Int = 0,
        maxLongEdgePx: Int = 1024,
        jpegQuality: Int = 80,
    ): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxLongEdgePx)
        }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
            ?: throw IllegalArgumentException("Could not decode camera frame bytes")
        return try {
            sanitizeBitmap(decoded, rotationDegrees, maxLongEdgePx, jpegQuality)
        } finally {
            decoded.recycle()
        }
    }

    fun calculateInSampleSize(width: Int, height: Int, reqLongEdge: Int): Int {
        var sample = 1
        val longEdge = max(width, height)
        if (longEdge <= reqLongEdge) return 1
        while (longEdge / (sample * 2) >= reqLongEdge) {
            sample *= 2
        }
        return sample
    }
}
