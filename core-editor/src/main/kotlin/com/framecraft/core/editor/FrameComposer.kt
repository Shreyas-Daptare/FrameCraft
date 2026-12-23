package com.framecraft.core.editor

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Random
import kotlin.math.roundToInt

data class PhotoExifSpecs(
    val make: String = "",
    val model: String = "",
    val focalLengthMm: String = "",
    val aperture: String = "",
    val shutter: String = "",
    val iso: String = "",
    val dateStamp: String = "",
) {
    fun summaryLine(): String = listOfNotNull(
        focalLengthMm.takeIf { it.isNotBlank() },
        aperture.takeIf { it.isNotBlank() },
        shutter.takeIf { it.isNotBlank() },
        iso.takeIf { it.isNotBlank() },
    ).joinToString("   ")

    companion object {
        fun read(input: InputStream): PhotoExifSpecs = runCatching {
            val exif = ExifInterface(input)
            val make = exif.getAttribute(ExifInterface.TAG_MAKE).orEmpty().trim()
            val model = exif.getAttribute(ExifInterface.TAG_MODEL).orEmpty().trim()
            val f35 = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM)
            val flRaw = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, -1.0)
            val focal = when {
                !f35.isNullOrBlank() && f35 != "0" -> "${f35}mm"
                flRaw > 0 -> "${flRaw.roundToInt()}mm"
                else -> ""
            }
            val fNum = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, -1.0)
            val aperture = if (fNum > 0) "f/${"%.2g".format(fNum)}" else ""
            val expSec = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, -1.0)
            val shutter = when {
                expSec <= 0 -> ""
                expSec < 1.0 -> "1/${(1.0 / expSec).roundToInt()}s"
                else -> "${"%.1f".format(expSec)}s"
            }
            val isoRaw = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
            val iso = if (!isoRaw.isNullOrBlank()) "ISO $isoRaw" else ""
            val dateStr = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                ?.take(10)?.replace(':', '-')
                ?: SimpleDateFormat("''yy MM dd", Locale.US).format(Date())
            val formattedStamp = runCatching {
                val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateStr)
                if (parsed != null) SimpleDateFormat("''yy MM dd", Locale.US).format(parsed) else dateStr
            }.getOrDefault(dateStr)
            PhotoExifSpecs(make, model, focal, aperture, shutter, iso, formattedStamp)
        }.getOrDefault(
            PhotoExifSpecs(dateStamp = SimpleDateFormat("''yy MM dd", Locale.US).format(Date())),
        )
    }
}

internal data class FrameLayoutMetrics(
    val outWidth: Int,
    val outHeight: Int,
    val sidePad: Int,
    val topPad: Int,
    val bottomPad: Int,
    val minDim: Int,
    val specsTitleSize: Float,
    val specsSubSize: Float,
    val negativeHoleWidth: Float,
    val negativeHoleHeight: Float,
    val negativeHoleCount: Int,
    val negativeHoleStep: Float,
    val negativeMarkTextSize: Float,
    val quartzDigitHeight: Float,
    val quartzMargin: Float,
)

/**
 * Composites optional retro LED date stamp and museum-style frame borders
 * (Plain, White, Paper, Black, Negative, and Specs EXIF mat).
 */
object FrameComposer {
    internal fun computeMetrics(width: Int, height: Int, style: FrameStyle): FrameLayoutMetrics {
        val minDim = minOf(width, height).coerceAtLeast(1)
        val sidePad = if (style == FrameStyle.PLAIN) {
            0
        } else {
            (minDim * when (style) {
                FrameStyle.NEGATIVE -> 0.042f
                FrameStyle.SPECS -> 0.052f
                else -> 0.045f
            }).roundToInt()
        }
        val topPad = when (style) {
            FrameStyle.PLAIN -> 0
            FrameStyle.NEGATIVE -> (minDim * 0.095f).roundToInt()
            else -> sidePad
        }
        val bottomPad = when (style) {
            FrameStyle.PLAIN -> 0
            FrameStyle.SPECS -> (minDim * 0.145f).roundToInt()
            FrameStyle.NEGATIVE -> (minDim * 0.095f).roundToInt()
            else -> sidePad
        }
        val outW = width + sidePad * 2
        val outH = height + topPad + bottomPad

        val holeH = (topPad * 0.36f).coerceAtLeast(6f)
        val holeW = holeH * 0.72f
        val pitch = holeW * 2.1f
        val usableW = (outW - sidePad * 2).toFloat().coerceAtLeast(holeW)
        val maxFitCount = (usableW / (holeW * 1.25f)).toInt().coerceAtLeast(1)
        val rawCount = (usableW / pitch).toInt().coerceAtLeast(4)
        val holeCount = rawCount.coerceAtMost(maxFitCount)
        val holeStep = if (holeCount > 1) (usableW - holeW) / (holeCount - 1) else 0f

        val digitH = (minDim * 0.042f).coerceAtLeast(20f)
        val quartzMargin = (minDim * 0.06f).coerceAtLeast(12f)

        return FrameLayoutMetrics(
            outWidth = outW,
            outHeight = outH,
            sidePad = sidePad,
            topPad = topPad,
            bottomPad = bottomPad,
            minDim = minDim,
            specsTitleSize = (minDim * 0.032f).coerceAtLeast(16f),
            specsSubSize = (minDim * 0.022f).coerceAtLeast(12f),
            negativeHoleWidth = holeW,
            negativeHoleHeight = holeH,
            negativeHoleCount = holeCount,
            negativeHoleStep = holeStep,
            negativeMarkTextSize = (minDim * 0.021f).coerceAtLeast(10f),
            quartzDigitHeight = digitH,
            quartzMargin = quartzMargin,
        )
    }

    fun compose(
        edited: Bitmap,
        recipe: EditRecipe,
        specs: PhotoExifSpecs,
        serifTypeface: Typeface? = null,
        monoTypeface: Typeface? = null,
    ): Bitmap {
        var working = edited
        if (recipe.showDateStamp) {
            val stamped = edited.copy(Bitmap.Config.ARGB_8888, true)
            drawQuartzDateStamp(stamped, recipe.dateStampText.ifBlank { specs.dateStamp }, monoTypeface)
            working = stamped
        }

        if (recipe.frameStyle == FrameStyle.PLAIN) return working

        val w = working.width
        val h = working.height
        val metrics = computeMetrics(w, h, recipe.frameStyle)
        val minDim = metrics.minDim
        val sidePad = metrics.sidePad
        val topPad = metrics.topPad
        val extraBottom = metrics.bottomPad
        val outW = metrics.outWidth
        val outH = metrics.outHeight
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        val bgColor = when (recipe.frameStyle) {
            FrameStyle.WHITE, FrameStyle.SPECS -> Color.parseColor("#FAF9F6")
            FrameStyle.PAPER -> Color.parseColor("#EFE9DD")
            FrameStyle.BLACK -> Color.parseColor("#0D0D10")
            FrameStyle.NEGATIVE -> Color.parseColor("#1A1A20")
            FrameStyle.PLAIN -> Color.TRANSPARENT
        }
        canvas.drawColor(bgColor)

        if (recipe.frameStyle == FrameStyle.PAPER) {
            drawPaperTextureAndInnerMat(canvas, outW, outH, sidePad, topPad, w, h)
        }

        val photoRect = Rect(sidePad, topPad, sidePad + w, topPad + h)
        canvas.drawBitmap(working, null, photoRect, Paint(Paint.FILTER_BITMAP_FLAG))

        when (recipe.frameStyle) {
            FrameStyle.SPECS -> {
                val centerX = outW * 0.5f
                val maxTextWidth = (outW - sidePad * 2) * 0.94f
                val deviceLabel = listOf(specs.model.ifBlank { "Android Camera" }, specs.make)
                    .filter { it.isNotBlank() }.joinToString(" · ")
                val titleText = "Shot on $deviceLabel"
                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#18181B")
                    textSize = metrics.specsTitleSize
                    textAlign = Paint.Align.CENTER
                    typeface = serifTypeface ?: Typeface.SERIF
                }
                fitTextSize(titlePaint, titleText, maxTextWidth, minSize = 10f)

                val subText = specs.summaryLine().ifBlank { "FrameCraft" }
                val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#6B7280")
                    textSize = metrics.specsSubSize
                    textAlign = Paint.Align.CENTER
                    letterSpacing = 0.08f
                    typeface = monoTypeface ?: Typeface.MONOSPACE
                }
                fitTextSize(subPaint, subText, maxTextWidth, minSize = 8f)

                val lineGap = subPaint.textSize * 0.72f
                val titleFm = titlePaint.fontMetrics
                val subFm = subPaint.fontMetrics
                val titleCapH = -titleFm.ascent * 0.78f
                val subCapH = -subFm.ascent * 0.78f
                val blockH = titleCapH + lineGap + subCapH
                val titleBaseline = topPad + h + (extraBottom - blockH) * 0.5f + titleCapH
                val subBaseline = titleBaseline + lineGap + subCapH

                canvas.drawText(titleText, centerX, titleBaseline, titlePaint)
                canvas.drawText(subText, centerX, subBaseline, subPaint)
            }
            FrameStyle.NEGATIVE -> {
                drawNegativeStripDetails(canvas, outW, outH, metrics, h, monoTypeface)
            }
            FrameStyle.PAPER -> {
                // Crisp subtle recessed mat hairline around the photo
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(120, 178, 166, 148)
                    style = Paint.Style.STROKE
                    strokeWidth = (minDim * 0.0022f).coerceAtLeast(1f)
                }
                canvas.drawRect(
                    sidePad - borderPaint.strokeWidth * 0.5f,
                    topPad - borderPaint.strokeWidth * 0.5f,
                    sidePad + w + borderPaint.strokeWidth * 0.5f,
                    topPad + h + borderPaint.strokeWidth * 0.5f,
                    borderPaint,
                )
            }
            else -> Unit
        }
        if (working !== edited) working.recycle()
        return out
    }

    private fun drawPaperTextureAndInnerMat(
        canvas: Canvas,
        outW: Int,
        outH: Int,
        sidePad: Int,
        topPad: Int,
        photoW: Int,
        photoH: Int,
    ) {
        val rng = Random(42L)
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val minDim = minOf(outW, outH).toFloat()
        val speckleRadius = (minDim * 0.0016f).coerceAtLeast(0.8f)
        // Subtle cotton-rag warm flecks (only visible in margins so fast & authentic)
        for (i in 0 until 750) {
            val x = rng.nextFloat() * outW
            val y = rng.nextFloat() * outH
            if (x > sidePad && x < sidePad + photoW && y > topPad && y < topPad + photoH) continue
            val darker = rng.nextBoolean()
            dotPaint.color = if (darker) {
                Color.argb(14 + rng.nextInt(18), 162, 148, 128)
            } else {
                Color.argb(18 + rng.nextInt(22), 255, 252, 245)
            }
            canvas.drawCircle(x, y, speckleRadius * (0.6f + rng.nextFloat() * 1.1f), dotPaint)
        }
        // Subtle warm paper fibers
        val fiberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = (minDim * 0.0009f).coerceAtLeast(0.7f)
            strokeCap = Paint.Cap.ROUND
        }
        for (i in 0 until 120) {
            val x = rng.nextFloat() * outW
            val y = rng.nextFloat() * outH
            if (x > sidePad && x < sidePad + photoW && y > topPad && y < topPad + photoH) continue
            val len = minDim * (0.008f + rng.nextFloat() * 0.016f)
            val ang = rng.nextFloat() * Math.PI.toFloat() * 2f
            fiberPaint.color = Color.argb(16 + rng.nextInt(18), 174, 160, 140)
            canvas.drawLine(
                x, y,
                x + kotlin.math.cos(ang) * len,
                y + kotlin.math.sin(ang) * len,
                fiberPaint,
            )
        }
        // Soft deckled inner mat edge glow/shadow around photo recess
        val deckleOuter = RectF(
            sidePad - minDim * 0.006f,
            topPad - minDim * 0.006f,
            sidePad + photoW + minDim * 0.006f,
            topPad + photoH + minDim * 0.006f,
        )
        val decklePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(45, 200, 188, 168)
            style = Paint.Style.STROKE
            strokeWidth = (minDim * 0.0045f).coerceAtLeast(2f)
        }
        canvas.drawRect(deckleOuter, decklePaint)
        val bevelHighlight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(110, 255, 252, 244)
            style = Paint.Style.STROKE
            strokeWidth = (minDim * 0.0018f).coerceAtLeast(1f)
        }
        canvas.drawRect(
            sidePad - minDim * 0.009f,
            topPad - minDim * 0.009f,
            sidePad + photoW + minDim * 0.009f,
            topPad + photoH + minDim * 0.009f,
            bevelHighlight,
        )
    }

    private fun fitTextSize(paint: Paint, text: String, maxWidth: Float, minSize: Float) {
        if (maxWidth <= 0f || text.isEmpty()) return
        val measured = paint.measureText(text)
        if (measured > maxWidth) {
            paint.textSize = (paint.textSize * (maxWidth / measured)).coerceAtLeast(minSize)
        }
    }

    private fun drawNegativeStripDetails(
        canvas: Canvas,
        outW: Int,
        outH: Int,
        metrics: FrameLayoutMetrics,
        photoH: Int,
        monoTypeface: Typeface?,
    ) {
        val sidePad = metrics.sidePad
        val topPad = metrics.topPad
        val bottomPad = metrics.bottomPad
        val minDim = metrics.minDim

        // Subtle hairline border separating photo from lifted charcoal strip
        val frameLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2A2A34")
            style = Paint.Style.STROKE
            strokeWidth = (minDim * 0.002f).coerceAtLeast(1f)
        }
        canvas.drawRect(
            sidePad.toFloat(),
            topPad.toFloat(),
            (outW - sidePad).toFloat(),
            (topPad + photoH).toFloat(),
            frameLine,
        )

        // Crisp top & bottom sprocket holes
        val holeH = metrics.negativeHoleHeight
        val holeW = metrics.negativeHoleWidth
        val holeRadius = holeW * 0.22f
        val count = metrics.negativeHoleCount
        val step = metrics.negativeHoleStep

        val holeFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#070709")
            style = Paint.Style.FILL
        }
        val holeEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2D2D38")
            style = Paint.Style.STROKE
            strokeWidth = (minDim * 0.0018f).coerceAtLeast(1f)
        }
        val topHoleY = topPad * 0.30f - holeH * 0.5f
        val botHoleY = outH - bottomPad * 0.30f - holeH * 0.5f
        val rect = RectF()
        for (i in 0 until count) {
            val left = sidePad + i * step
            rect.set(left, topHoleY, left + holeW, topHoleY + holeH)
            canvas.drawRoundRect(rect, holeRadius, holeRadius, holeFill)
            canvas.drawRoundRect(rect, holeRadius, holeRadius, holeEdge)
            rect.set(left, botHoleY, left + holeW, botHoleY + holeH)
            canvas.drawRoundRect(rect, holeRadius, holeRadius, holeFill)
            canvas.drawRoundRect(rect, holeRadius, holeRadius, holeEdge)
        }

        // Clean edge markings inside the inner margin bands (away from sprockets)
        val markPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#67A7E5")
            textSize = metrics.negativeMarkTextSize
            typeface = monoTypeface ?: Typeface.MONOSPACE
            letterSpacing = 0.14f
        }
        val usableW = (outW - sidePad * 2).toFloat()
        fitTextSize(markPaint, "FRAMECRAFT 400", usableW * 0.72f, minSize = 8f)
        val fm = markPaint.fontMetrics
        val topTextY = topPad * 0.76f - (fm.ascent + fm.descent) * 0.5f
        val botTextY = (topPad + photoH + bottomPad * 0.28f) - (fm.ascent + fm.descent) * 0.5f

        markPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("FRAMECRAFT 400", sidePad.toFloat(), topTextY, markPaint)
        markPaint.color = Color.parseColor("#9898A6")
        canvas.drawText("ISO 400", sidePad.toFloat(), botTextY, markPaint)

        markPaint.textAlign = Paint.Align.RIGHT
        markPaint.color = Color.parseColor("#67A7E5")
        canvas.drawText("▸ 01", (outW - sidePad).toFloat(), botTextY, markPaint)
    }

    /**
     * Draws an authentic retro vector 7-segment LED date stamp in amber-orange (#FF5A36)
     * with soft multi-layer bloom glow (no third-party font required).
     */
    private fun drawQuartzDateStamp(bitmap: Bitmap, text: String, monoTypeface: Typeface?) {
        if (text.isBlank()) return
        val canvas = Canvas(bitmap)
        val metrics = computeMetrics(bitmap.width, bitmap.height, FrameStyle.PLAIN)
        val digitH = metrics.quartzDigitHeight
        val digitW = digitH * 0.52f
        val thickness = (digitH * 0.135f).coerceAtLeast(2.4f)
        val spacing = digitH * 0.22f
        val slant = 0.12f

        fun charAdvance(ch: Char): Float = when (ch) {
            ' ' -> digitW * 0.62f
            '\'' -> digitW * 0.34f
            '.', ':' -> digitW * 0.30f
            else -> digitW
        }

        val totalW = text.map { charAdvance(it) }.sum() + spacing * (text.length - 1).coerceAtLeast(0)
        val rightEdge = bitmap.width - metrics.quartzMargin
        val bottomEdge = bitmap.height - metrics.quartzMargin
        val topY = bottomEdge - digitH
        var cursorX = rightEdge - totalW

        val outerGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(65, 255, 90, 54)
            style = Paint.Style.FILL_AND_STROKE
            strokeWidth = thickness * 1.45f
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        val innerGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(135, 255, 90, 54)
            style = Paint.Style.FILL_AND_STROKE
            strokeWidth = thickness * 0.58f
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        val core = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF5A36")
            style = Paint.Style.FILL
        }
        val hotCore = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(165, 255, 214, 184)
            style = Paint.Style.FILL
        }

        val segPath = Path()
        for (ch in text) {
            val adv = charAdvance(ch)
            when {
                ch == ' ' -> Unit
                ch == '\'' -> {
                    buildSlantedRect(segPath, cursorX + adv * 0.32f, topY, thickness * 0.95f, digitH * 0.28f, slant, topY, digitH)
                    drawLedPath(canvas, segPath, outerGlow, innerGlow, core, hotCore)
                }
                ch == '-' -> {
                    buildHorizontalSegment(segPath, cursorX, topY + digitH * 0.5f, adv, thickness, slant, topY, digitH)
                    drawLedPath(canvas, segPath, outerGlow, innerGlow, core, hotCore)
                }
                ch == '.' -> {
                    val r = thickness * 0.58f
                    val cx = cursorX + adv * 0.5f
                    val cy = bottomEdge - r * 0.9f
                    segPath.reset()
                    segPath.addCircle(cx, cy, r, Path.Direction.CW)
                    drawLedPath(canvas, segPath, outerGlow, innerGlow, core, hotCore)
                }
                ch == ':' -> {
                    val r = thickness * 0.54f
                    val cxTop = cursorX + adv * 0.5f + slant * digitH * 0.65f
                    val cxBot = cursorX + adv * 0.5f + slant * digitH * 0.28f
                    segPath.reset()
                    segPath.addCircle(cxTop, topY + digitH * 0.32f, r, Path.Direction.CW)
                    segPath.addCircle(cxBot, topY + digitH * 0.70f, r, Path.Direction.CW)
                    drawLedPath(canvas, segPath, outerGlow, innerGlow, core, hotCore)
                }
                ch == '/' -> {
                    segPath.reset()
                    val half = thickness * 0.48f
                    val xTop = cursorX + adv * 0.85f + slant * digitH
                    val xBot = cursorX + adv * 0.15f
                    segPath.moveTo(xTop - half, topY)
                    segPath.lineTo(xTop + half, topY)
                    segPath.lineTo(xBot + half, bottomEdge)
                    segPath.lineTo(xBot - half, bottomEdge)
                    segPath.close()
                    drawLedPath(canvas, segPath, outerGlow, innerGlow, core, hotCore)
                }
                else -> {
                    val mask = sevenSegmentMask(ch)
                    if (mask != null) {
                        drawSevenSegDigit(canvas, segPath, cursorX, topY, digitW, digitH, thickness, slant, mask, outerGlow, innerGlow, core, hotCore)
                    } else {
                        val fallback = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.parseColor("#FF5A36")
                            textSize = digitH * 0.92f
                            typeface = Typeface.create(monoTypeface ?: Typeface.MONOSPACE, Typeface.BOLD)
                            setShadowLayer(thickness * 1.4f, 0f, 0f, Color.argb(145, 255, 90, 54))
                        }
                        canvas.drawText(ch.toString(), cursorX, bottomEdge, fallback)
                    }
                }
            }
            cursorX += adv + spacing
        }
    }

    private fun drawLedPath(
        canvas: Canvas,
        path: Path,
        outerGlow: Paint,
        innerGlow: Paint,
        core: Paint,
        hotCore: Paint,
    ) {
        canvas.drawPath(path, outerGlow)
        canvas.drawPath(path, innerGlow)
        canvas.drawPath(path, core)
        canvas.drawPath(path, hotCore)
    }

    /**
     * Bit order: 0=A(top), 1=B(top-right), 2=C(bot-right), 3=D(bot), 4=E(bot-left), 5=F(top-left), 6=G(mid).
     */
    private fun sevenSegmentMask(ch: Char): Int? = when (ch.uppercaseChar()) {
        '0' -> 0b0111111
        '1' -> 0b0000110
        '2' -> 0b1011011
        '3' -> 0b1001111
        '4' -> 0b1100110
        '5' -> 0b1101101
        '6' -> 0b1111101
        '7' -> 0b0000111
        '8' -> 0b1111111
        '9' -> 0b1101111
        'A' -> 0b1110111
        'B' -> 0b1111100
        'C' -> 0b0111001
        'D' -> 0b1011110
        'E' -> 0b1111001
        'F' -> 0b1110001
        else -> null
    }

    private fun drawSevenSegDigit(
        canvas: Canvas,
        path: Path,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        t: Float,
        slant: Float,
        mask: Int,
        outerGlow: Paint,
        innerGlow: Paint,
        core: Paint,
        hotCore: Paint,
    ) {
        val gap = t * 0.24f
        val halfH = h * 0.5f
        val combined = Path()

        fun addH(cy: Float) {
            buildHorizontalSegment(path, x + gap, cy, w - gap * 2f, t, slant, y, h)
            combined.addPath(path)
        }
        fun addV(vx: Float, vyTop: Float, segH: Float) {
            buildVerticalSegment(path, vx, vyTop + gap, segH - gap * 2f, t, slant, y, h)
            combined.addPath(path)
        }

        if ((mask and (1 shl 0)) != 0) addH(y + t * 0.5f)                 // A
        if ((mask and (1 shl 1)) != 0) addV(x + w - t * 0.5f, y, halfH)    // B
        if ((mask and (1 shl 2)) != 0) addV(x + w - t * 0.5f, y + halfH, halfH) // C
        if ((mask and (1 shl 3)) != 0) addH(y + h - t * 0.5f)             // D
        if ((mask and (1 shl 4)) != 0) addV(x + t * 0.5f, y + halfH, halfH) // E
        if ((mask and (1 shl 5)) != 0) addV(x + t * 0.5f, y, halfH)        // F
        if ((mask and (1 shl 6)) != 0) addH(y + halfH)                     // G

        drawLedPath(canvas, combined, outerGlow, innerGlow, core, hotCore)
    }

    private fun shearX(px: Float, py: Float, slant: Float, topY: Float, totalH: Float): Float =
        px + ((topY + totalH - py) * slant)

    private fun buildSlantedRect(
        path: Path,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        slant: Float,
        refTopY: Float,
        refH: Float,
    ) {
        path.reset()
        path.moveTo(shearX(x, y, slant, refTopY, refH), y)
        path.lineTo(shearX(x + w, y, slant, refTopY, refH), y)
        path.lineTo(shearX(x + w, y + h, slant, refTopY, refH), y + h)
        path.lineTo(shearX(x, y + h, slant, refTopY, refH), y + h)
        path.close()
    }

    private fun buildHorizontalSegment(
        path: Path,
        left: Float,
        centerY: Float,
        len: Float,
        t: Float,
        slant: Float,
        refTopY: Float,
        refH: Float,
    ) {
        val half = t * 0.48f
        val tip = (half * 0.85f).coerceAtMost(len * 0.28f)
        val r = left + len
        path.reset()
        path.moveTo(shearX(left, centerY, slant, refTopY, refH), centerY)
        path.lineTo(shearX(left + tip, centerY - half, slant, refTopY, refH), centerY - half)
        path.lineTo(shearX(r - tip, centerY - half, slant, refTopY, refH), centerY - half)
        path.lineTo(shearX(r, centerY, slant, refTopY, refH), centerY)
        path.lineTo(shearX(r - tip, centerY + half, slant, refTopY, refH), centerY + half)
        path.lineTo(shearX(left + tip, centerY + half, slant, refTopY, refH), centerY + half)
        path.close()
    }

    private fun buildVerticalSegment(
        path: Path,
        centerX: Float,
        top: Float,
        len: Float,
        t: Float,
        slant: Float,
        refTopY: Float,
        refH: Float,
    ) {
        val half = t * 0.48f
        val tip = (half * 0.85f).coerceAtMost(len * 0.28f)
        val b = top + len
        path.reset()
        path.moveTo(shearX(centerX, top, slant, refTopY, refH), top)
        path.lineTo(shearX(centerX + half, top + tip, slant, refTopY, refH), top + tip)
        path.lineTo(shearX(centerX + half, b - tip, slant, refTopY, refH), b - tip)
        path.lineTo(shearX(centerX, b, slant, refTopY, refH), b)
        path.lineTo(shearX(centerX - half, b - tip, slant, refTopY, refH), b - tip)
        path.lineTo(shearX(centerX - half, top + tip, slant, refTopY, refH), top + tip)
        path.close()
    }
}

object MediaStoreExporter {
    fun saveJpegToGallery(
        context: Context,
        bitmap: Bitmap,
        displayName: String = "FRAMECRAFT_${System.currentTimeMillis()}.jpg",
        quality: Int = 94,
    ): Result<Uri> = runCatching {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/FrameCraft")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("MediaStore returned null URI")
        resolver.openOutputStream(uri)?.use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)) {
                throw IllegalStateException("JPEG compression returned false")
            }
        } ?: throw IllegalStateException("Could not open MediaStore output stream")

        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        uri
    }

    /**
     * Overwrites an app-owned MediaStore JPEG in-place for non-destructive re-edits.
     * Falls back to inserting a new Gallery item if the URI is no longer writable.
     */
    fun updateOrSaveJpeg(
        context: Context,
        targetUri: Uri?,
        bitmap: Bitmap,
        quality: Int = 94,
    ): Result<Uri> {
        if (targetUri != null) {
            val updated = runCatching {
                context.contentResolver.openOutputStream(targetUri, "wt")?.use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)) {
                        throw IllegalStateException("JPEG compression returned false")
                    }
                } ?: throw IllegalStateException("Could not open MediaStore output stream")
                targetUri
            }
            if (updated.isSuccess) return updated
        }
        return saveJpegToGallery(context, bitmap, quality = quality)
    }
}
