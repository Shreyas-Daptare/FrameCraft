package com.framecraft.core.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Privacy-preserving frame sanitizer:
 * 1. Two-pass inSampleSize decode to avoid OOM on 12–108 MP sensors.
 * 2. Matrix rotation + optional front-camera horizontal mirror.
 * 3. Optional center-crop to match the active viewfinder's visible aspect ratio
 *    (so VLM normalized 0..1000 coordinates align 1:1 with the preview).
 * 4. Aspect-preserving resize (default 1024px long edge).
 * 5. Fresh Bitmap.compress(JPEG, quality) which inherently strips 100% of EXIF, GPS,
 *    timestamps, and device maker notes before anything leaves the phone.
 */
object FrameSanitizer {
    /** Pure-JVM helper returning center-crop rect (left, top, width, height) matching [targetAspect]. */
    fun computeCenterCropRect(srcWidth: Int, srcHeight: Int, targetAspect: Float): IntArray {
        if (srcWidth <= 0 || srcHeight <= 0 || targetAspect <= 0f) return intArrayOf(0, 0, srcWidth, srcHeight)
        val srcAspect = srcWidth.toFloat() / srcHeight.toFloat()
        if (abs(srcAspect - targetAspect) < 0.01f) return intArrayOf(0, 0, srcWidth, srcHeight)
        return if (srcAspect > targetAspect) {
            val cropW = (srcHeight * targetAspect).roundToInt().coerceIn(1, srcWidth)
            intArrayOf((srcWidth - cropW) / 2, 0, cropW, srcHeight)
        } else {
            val cropH = (srcWidth / targetAspect).roundToInt().coerceIn(1, srcHeight)
            intArrayOf(0, (srcHeight - cropH) / 2, srcWidth, cropH)
        }
    }

    fun sanitizeBitmap(
        source: Bitmap,
        rotationDegrees: Int = 0,
        maxLongEdgePx: Int = 1024,
        jpegQuality: Int = 80,
        targetAspectRatio: Float? = null,
        mirrorHorizontal: Boolean = false,
    ): ByteArray {
        val rotNorm = ((rotationDegrees % 360) + 360) % 360
        val rotated = if (rotNorm != 0 || mirrorHorizontal) {
            val matrix = Matrix().apply {
                if (rotNorm != 0) postRotate(rotNorm.toFloat())
                if (mirrorHorizontal) postScale(-1f, 1f)
            }
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } else {
            source
        }

        val cropped = if (targetAspectRatio != null && targetAspectRatio > 0f) {
            val r = computeCenterCropRect(rotated.width, rotated.height, targetAspectRatio)
            if (r[2] != rotated.width || r[3] != rotated.height) {
                Bitmap.createBitmap(rotated, r[0], r[1], r[2], r[3])
            } else {
                rotated
            }
        } else {
            rotated
        }

        val longEdge = max(cropped.width, cropped.height).coerceAtLeast(1)
        val transformed = if (longEdge > maxLongEdgePx) {
            val scale = maxLongEdgePx.toFloat() / longEdge
            val dstW = (cropped.width * scale).roundToInt().coerceAtLeast(1)
            val dstH = (cropped.height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(cropped, dstW, dstH, true)
        } else {
            cropped
        }

        return try {
            ByteArrayOutputStream().use { out ->
                transformed.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(50, 92), out)
                out.toByteArray()
            }
        } finally {
            if (transformed !== cropped) transformed.recycle()
            if (cropped !== rotated) cropped.recycle()
            if (rotated !== source) rotated.recycle()
        }
    }

    fun sanitizeJpegBytes(
        rawBytes: ByteArray,
        rotationDegrees: Int = 0,
        maxLongEdgePx: Int = 1024,
        jpegQuality: Int = 80,
        targetAspectRatio: Float? = null,
        mirrorHorizontal: Boolean = false,
    ): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxLongEdgePx)
        }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
            ?: throw IllegalArgumentException("Could not decode camera frame bytes")
        return try {
            sanitizeBitmap(
                source = decoded,
                rotationDegrees = rotationDegrees,
                maxLongEdgePx = maxLongEdgePx,
                jpegQuality = jpegQuality,
                targetAspectRatio = targetAspectRatio,
                mirrorHorizontal = mirrorHorizontal,
            )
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
