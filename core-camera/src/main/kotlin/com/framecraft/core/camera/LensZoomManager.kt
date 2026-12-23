package com.framecraft.core.camera

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class ZoomPill(
    val ratio: Float,
    val label: String,
    val isActive: Boolean,
    val isMorphed: Boolean = false,
)

/**
 * Generates adaptive hardware zoom pills from CameraX ZoomState rather than hardcoding
 * lens buttons — handles single-lens 108 MP sensors (e.g., Infinix GT 20 Pro -> 1x/2x/3x)
 * as well as ultrawide/telephoto flagships (.5x/1x/2x/5x), and morphs the nearest pill
 * when auto-zooming into a drawn or AI-suggested composition box.
 */
object LensZoomManager {
    fun buildBaseStops(
        minZoom: Float,
        maxZoom: Float,
        isFrontCamera: Boolean,
        hasUltrawide: Boolean = minZoom <= 0.65f,
    ): List<Float> {
        if (isFrontCamera) return listOf(1.0f)
        val stops = mutableListOf<Float>()
        if (hasUltrawide && minZoom <= 0.65f) {
            stops += (minZoom * 10f).roundToInt() / 10f
        }
        stops += 1.0f
        if (maxZoom >= 2.0f) stops += 2.0f
        if (hasUltrawide) {
            if (maxZoom >= 4.0f) stops += 4.0f
            if (maxZoom >= 8.0f) stops += 8.0f
            else if (maxZoom >= 5.0f && 4.0f !in stops) stops += 5.0f
            else if (maxZoom >= 3.0f && maxZoom < 4.0f) stops += 3.0f
        } else {
            // Single/main high-res sensor (e.g. Infinix GT 20 Pro 108 MP HM6): lossless crop stops
            if (maxZoom >= 3.0f) stops += 3.0f
            if (maxZoom >= 5.0f) stops += 5.0f
        }
        return stops.distinct().sorted()
    }

    fun buildPills(
        minZoom: Float,
        maxZoom: Float,
        currentZoom: Float,
        isFrontCamera: Boolean,
        lockedTargetZoom: Float? = null,
    ): List<ZoomPill> {
        val baseStops = buildBaseStops(minZoom, maxZoom, isFrontCamera)
        val displayZoom = (lockedTargetZoom ?: currentZoom).coerceIn(minZoom, maxZoom)

        // Find closest stop to highlight / morph during auto-zoom
        val closestIdx = baseStops.indices.minByOrNull { abs(baseStops[it] - displayZoom) } ?: 0
        return baseStops.mapIndexed { idx, stop ->
            val isTarget = idx == closestIdx
            val morphed = isTarget && lockedTargetZoom != null && abs(stop - displayZoom) > 0.25f
            val shownRatio = if (morphed) displayZoom else stop
            ZoomPill(
                ratio = shownRatio,
                label = formatStop(shownRatio, forceDecimal = morphed),
                isActive = isTarget,
                isMorphed = morphed,
            )
        }
    }

    /** Suggests target zoom ratio from a normalized bounding box width/height relative to viewfinder. */
    fun recommendedZoomForBox(
        box: NormalizedRect,
        currentZoom: Float,
        minZoom: Float,
        maxZoom: Float,
    ): Float {
        val dominantSpan = maxOf(box.width, box.height).coerceIn(0.08f, 1.0f)
        // Target filling ~82% of viewfinder nicely while preserving breathing room
        val scale = (0.82f / dominantSpan).coerceIn(1.0f, 8.0f)
        return (currentZoom * scale).coerceIn(minZoom, maxZoom)
    }

    fun formatStop(ratio: Float, forceDecimal: Boolean = false): String {
        val rounded = (ratio * 10f).roundToInt() / 10f
        return when {
            rounded < 1.0f -> "${rounded.toString().removePrefix("0")}x"
            !forceDecimal && abs(rounded - rounded.roundToInt()) < 0.05f -> "${rounded.roundToInt()}x"
            else -> "${String.format(Locale.US, "%.1f", rounded)}x"
        }
    }
}
