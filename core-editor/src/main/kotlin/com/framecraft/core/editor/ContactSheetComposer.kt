package com.framecraft.core.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * One frame slot of a contact sheet. [left] and [top] place the image box inside
 * the sheet; the strip of [ContactSheetLayoutCalculator.LABEL_ROW_HEIGHT] pixels
 * directly beneath it holds [label].
 */
data class ContactSheetCell(
    val index: Int,
    val label: String,
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
    val isHero: Boolean,
)

/** Pixel geometry of a whole contact sheet. */
data class ContactSheetLayout(
    val width: Int,
    val height: Int,
    val headerHeight: Int,
    val footerHeight: Int,
    val cells: List<ContactSheetCell>,
)

/**
 * Pure-JVM geometry for [ContactSheetComposer], so it can be unit-tested without
 * Android. The sheet is the frame grid plus `outerPad` on all four sides, with a
 * `headerHeight` band above the grid and a `footerHeight` band below it. Each row
 * is `cellHeight` tall plus a [LABEL_ROW_HEIGHT] strip for its labels.
 */
object ContactSheetLayoutCalculator {
    /** Most frames a contact sheet holds. */
    const val MAX_ITEMS = 9

    /** Glyph printed before every frame number, as on the negative frame style. */
    const val LABEL_MARKER = "▸"

    /** Height of the strip under every cell that holds its label. */
    const val LABEL_ROW_HEIGHT = 56

    /**
     * Lays out [itemCount] frames in [columns] columns. The frame count is clamped
     * to `1..[MAX_ITEMS]` and the column count to `1..frame count`, so no empty
     * column is ever reserved. Negative gaps, padding and band heights count as
     * zero and cells are at least 1 pixel. A [heroIndex] outside the frame range
     * marks no cell.
     */
    fun compute(
        itemCount: Int,
        columns: Int = 3,
        cellWidth: Int = 420,
        cellHeight: Int = 560,
        heroIndex: Int? = null,
        gap: Int = 28,
        outerPad: Int = 56,
        headerHeight: Int = 110,
        footerHeight: Int = 96,
    ): ContactSheetLayout {
        val count = itemCount.coerceIn(1, MAX_ITEMS)
        val columnCount = columns.coerceIn(1, count)
        val cellW = cellWidth.coerceAtLeast(1)
        val cellH = cellHeight.coerceAtLeast(1)
        val spacing = gap.coerceAtLeast(0)
        val pad = outerPad.coerceAtLeast(0)
        val header = headerHeight.coerceAtLeast(0)
        val footer = footerHeight.coerceAtLeast(0)
        val rowPitch = cellH + LABEL_ROW_HEIGHT + spacing

        val cells = List(count) { index ->
            ContactSheetCell(
                index = index,
                label = "$LABEL_MARKER ${(index + 1).toString().padStart(2, '0')}",
                left = pad + (index % columnCount) * (cellW + spacing),
                top = pad + header + (index / columnCount) * rowPitch,
                width = cellW,
                height = cellH,
                isHero = index == heroIndex,
            )
        }
        val rowCount = (count + columnCount - 1) / columnCount
        return ContactSheetLayout(
            width = pad * 2 + columnCount * cellW + (columnCount - 1) * spacing,
            height = pad * 2 + header + footer + rowCount * rowPitch - spacing,
            headerHeight = header,
            footerHeight = footer,
            cells = cells,
        )
    }
}

/**
 * Composites up to [ContactSheetLayoutCalculator.MAX_ITEMS] frames into a dark
 * film-strip contact sheet. The source bitmaps are only read: they are never
 * changed or recycled.
 */
object ContactSheetComposer {
    private const val SHEET_BACKGROUND = "#0A0A0E"
    private const val SPROCKET_HOLE = "#1C1C22"
    private const val SKY_BLUE = "#67A7E5"
    private const val ORCHID_PINK = "#F773FF"
    private const val MUTED_GRAY = "#9898A6"
    private const val PRIMARY_TEXT = "#F5F5F7"

    /**
     * Renders [bitmaps] as numbered frames under a [filmLabel] header, ending with
     * a footer that carries today's date and the frame count. The frame at
     * [heroIndex] gets an Orchid Pink label and ring. Monospaced type carries the
     * header, frame numbers and frame count; serif type carries the date.
     */
    fun compose(
        bitmaps: List<Bitmap>,
        filmLabel: String = "FRAMECRAFT 400",
        heroIndex: Int? = null,
        monoTypeface: Typeface? = null,
        serifTypeface: Typeface? = null,
    ): Bitmap {
        require(bitmaps.isNotEmpty()) { "A contact sheet needs at least one frame" }
        val frames = bitmaps.take(ContactSheetLayoutCalculator.MAX_ITEMS)
        val layout = ContactSheetLayoutCalculator.compute(frames.size, heroIndex = heroIndex)
        val pad = layout.cells.first().left
        val mono = monoTypeface ?: Typeface.MONOSPACE
        val sheet = Bitmap.createBitmap(layout.width, layout.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)

        canvas.drawColor(Color.parseColor(SHEET_BACKGROUND))
        drawSprockets(canvas, layout, pad)
        drawHeader(canvas, layout, filmLabel, mono, pad)
        layout.cells.zip(frames).forEach { (cell, frame) -> drawFrame(canvas, frame, cell) }
        drawLabels(canvas, layout, mono)
        drawHeroRing(canvas, layout)
        drawFooter(canvas, layout, pad, frames.size, mono, serifTypeface ?: Typeface.SERIF)
        return sheet
    }

    /** Rounded perforations down both margins, centered in the `pad` strip. */
    private fun drawSprockets(canvas: Canvas, layout: ContactSheetLayout, pad: Int) {
        val holeWidth = pad * 0.32f
        if (holeWidth < 2f) return
        val holeHeight = holeWidth * 1.45f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(SPROCKET_HOLE) }
        val span = layout.height - holeHeight
        val count = (span / (holeHeight * 2.4f)).roundToInt() + 1
        val step = if (count > 1) span / (count - 1) else 0f
        val centers = floatArrayOf(pad / 2f, layout.width - pad / 2f)
        val hole = RectF()
        for (i in 0 until count) {
            val top = holeHeight / 2f + i * step
            for (centerX in centers) {
                hole.set(centerX - holeWidth / 2f, top, centerX + holeWidth / 2f, top + holeHeight)
                canvas.drawRoundRect(hole, holeWidth * 0.3f, holeWidth * 0.3f, paint)
            }
        }
    }

    private fun drawHeader(canvas: Canvas, layout: ContactSheetLayout, filmLabel: String, mono: Typeface, pad: Int) {
        val label = filmLabel.trim().ifBlank { "FRAMECRAFT 400" }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(SKY_BLUE)
            textSize = layout.headerHeight * 0.34f
            typeface = mono
            letterSpacing = 0.2f
        }
        drawTextCenteredAt(canvas, label, pad.toFloat(), pad + layout.headerHeight / 2f, paint)
    }

    /** Draws [frame] center-cropped into [cell], with rounded corners. */
    private fun drawFrame(canvas: Canvas, frame: Bitmap, cell: ContactSheetCell) {
        val box = RectF(
            cell.left.toFloat(),
            cell.top.toFloat(),
            (cell.left + cell.width).toFloat(),
            (cell.top + cell.height).toFloat(),
        )
        val radius = minOf(cell.width, cell.height) * 0.045f
        val corners = Path().apply { addRoundRect(box, radius, radius, Path.Direction.CW) }
        val scaled = downscale(frame, cell.width, cell.height)
        canvas.save()
        canvas.clipPath(corners)
        canvas.drawBitmap(scaled, centerCropRect(scaled, cell.width, cell.height), box, Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.restore()
        if (scaled !== frame) scaled.recycle()
    }

    private fun drawLabels(canvas: Canvas, layout: ContactSheetLayout, mono: Typeface) {
        val muted = labelPaint(MUTED_GRAY, mono)
        val hero = labelPaint(ORCHID_PINK, mono)
        for (cell in layout.cells) {
            val centerY = cell.top + cell.height + ContactSheetLayoutCalculator.LABEL_ROW_HEIGHT / 2f
            drawTextCenteredAt(canvas, cell.label, cell.left.toFloat(), centerY, if (cell.isHero) hero else muted)
        }
    }

    /** Grease-pencil style hero marker: crisp Orchid Pink rounded border + small corner badge (never obstructs subject). */
    private fun drawHeroRing(canvas: Canvas, layout: ContactSheetLayout) {
        val hero = layout.cells.firstOrNull { it.isHero } ?: return
        val stroke = minOf(hero.width, hero.height) * 0.012f
        val radius = minOf(hero.width, hero.height) * 0.045f
        val borderRect = RectF(
            hero.left.toFloat() - stroke * 0.5f,
            hero.top.toFloat() - stroke * 0.5f,
            (hero.left + hero.width).toFloat() + stroke * 0.5f,
            (hero.top + hero.height).toFloat() + stroke * 0.5f,
        )
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(ORCHID_PINK)
            style = Paint.Style.STROKE
            strokeWidth = stroke
        }
        canvas.drawRoundRect(borderRect, radius + stroke * 0.5f, radius + stroke * 0.5f, borderPaint)

        // Small grease-pencil circle accent around the frame number in the label row
        val cy = hero.top + hero.height + ContactSheetLayoutCalculator.LABEL_ROW_HEIGHT / 2f
        val labelLoop = RectF(
            hero.left - 8f,
            cy - 20f,
            hero.left + 98f,
            cy + 20f,
        )
        val loopPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(ORCHID_PINK)
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawOval(labelLoop, loopPaint)
    }

    private fun drawFooter(
        canvas: Canvas,
        layout: ContactSheetLayout,
        pad: Int,
        frameCount: Int,
        mono: Typeface,
        serif: Typeface,
    ) {
        val centerY = layout.height - pad - layout.footerHeight / 2f
        val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(PRIMARY_TEXT)
            textSize = layout.footerHeight * 0.32f
            typeface = serif
        }
        val countPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(MUTED_GRAY)
            textSize = layout.footerHeight * 0.29f
            typeface = mono
            textAlign = Paint.Align.RIGHT
        }
        val date = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val count = if (frameCount == 1) "1 FRAME" else "$frameCount FRAMES"
        drawTextCenteredAt(canvas, date, pad.toFloat(), centerY, datePaint)
        drawTextCenteredAt(canvas, count, (layout.width - pad).toFloat(), centerY, countPaint)
    }

    private fun labelPaint(colorHex: String, mono: Typeface) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(colorHex)
        textSize = ContactSheetLayoutCalculator.LABEL_ROW_HEIGHT * 0.55f
        typeface = mono
        letterSpacing = 0.12f
    }

    /** Draws [text] with its line box vertically centered on [centerY]. */
    private fun drawTextCenteredAt(canvas: Canvas, text: String, x: Float, centerY: Float, paint: Paint) {
        val metrics = paint.fontMetrics
        canvas.drawText(text, x, centerY - (metrics.ascent + metrics.descent) / 2f, paint)
    }

    /** Largest centered rectangle of [source] that has the destination's aspect ratio. */
    private fun centerCropRect(source: Bitmap, dstW: Int, dstH: Int): Rect {
        val fitWidth = source.width.toLong() * dstH <= source.height.toLong() * dstW
        val cropW = (if (fitWidth) source.width.toLong() else source.height.toLong() * dstW / dstH).toInt()
        val cropH = (if (fitWidth) source.width.toLong() * dstH / dstW else source.height.toLong()).toInt()
        val left = (source.width - cropW) / 2
        val top = (source.height - cropH) / 2
        return Rect(left, top, left + cropW, top + cropH)
    }

    /**
     * Halves [source] until it is under twice the destination size, so the final
     * bilinear draw shrinks by less than 2x and fine detail does not alias.
     */
    private fun downscale(source: Bitmap, dstW: Int, dstH: Int): Bitmap {
        var current = source
        while (current.width / 2 >= dstW && current.height / 2 >= dstH) {
            val half = Bitmap.createScaledBitmap(current, current.width / 2, current.height / 2, true)
            if (current !== source) current.recycle()
            current = half
        }
        return current
    }
}
