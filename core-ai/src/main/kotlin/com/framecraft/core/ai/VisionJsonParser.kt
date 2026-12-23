package com.framecraft.core.ai

import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

/**
 * Defensive JSON extraction, ranking, and bounding-box invariant validator.
 * Handles markdown code fences, inverted coordinates, aspect-ratio alignment,
 * and tiny/full-frame degenerate boxes.
 */
object VisionJsonParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val fenceRegex = Regex("^```(?:json)?\\s*|\\s*```$", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
    private val objRegex = Regex("\\{[\\s\\S]*\\}")

    fun parseAndValidate(
        rawText: String,
        minAreaFraction: Float = 0.02f,
        maxAreaFraction: Float = 0.94f,
    ): List<CompositionCrop> {
        val stripped = fenceRegex.replace(rawText.trim(), "").trim()
        val candidateJson = runCatching {
            if (stripped.startsWith("{")) stripped else objRegex.find(stripped)?.value ?: stripped
        }.getOrDefault(stripped)

        val response = runCatching {
            json.decodeFromString(CompositionResponse.serializer(), candidateJson)
        }.getOrNull() ?: return emptyList()

        return response.crops.mapNotNull { crop ->
            if (crop.box2d.size != 4) return@mapNotNull null
            val ymin = crop.box2d[0].coerceIn(0, 1000)
            val xmin = crop.box2d[1].coerceIn(0, 1000)
            val ymax = crop.box2d[2].coerceIn(0, 1000)
            val xmax = crop.box2d[3].coerceIn(0, 1000)
            if (ymin >= ymax || xmin >= xmax) return@mapNotNull null
            val area = ((ymax - ymin) * (xmax - xmin)) / 1_000_000f
            if (area < minAreaFraction || area > maxAreaFraction) return@mapNotNull null
            crop.copy(
                box2d = listOf(ymin, xmin, ymax, xmax),
                tip = crop.tip.trim().take(80),
                why = crop.why.trim().take(120),
            )
        }.sortedWith(
            compareByDescending<CompositionCrop> { it.score }
                .thenByDescending { it.confidence },
        )
    }

    /**
     * Adjusts a normalized 0..1000 [box2d] (`[ymin, xmin, ymax, xmax]`) into an exact
     * square in normalized coordinates. Because the input image sent to the VLM is
     * pre-cropped to the active viewfinder aspect ratio, equal normalized width and height
     * yields a crop matching the exact viewfinder aspect ratio in pixel space.
     */
    fun snapBoxToViewfinderAspect(box2d: List<Int>): List<Int> {
        if (box2d.size != 4) return box2d
        val ymin = box2d[0].coerceIn(0, 1000)
        val xmin = box2d[1].coerceIn(0, 1000)
        val ymax = box2d[2].coerceIn(0, 1000)
        val xmax = box2d[3].coerceIn(0, 1000)
        val w = (xmax - xmin).coerceAtLeast(1)
        val h = (ymax - ymin).coerceAtLeast(1)
        // Use geometric mean so neither dimension expands wildly nor collapses
        val side = kotlin.math.sqrt(w.toDouble() * h.toDouble()).roundToInt().coerceIn(180, 920)
        val cx = (xmin + xmax) * 0.5f
        val cy = (ymin + ymax) * 0.5f
        val half = side * 0.5f
        val left = (cx - half).roundToInt().coerceIn(0, 1000 - side)
        val top = (cy - half).roundToInt().coerceIn(0, 1000 - side)
        return listOf(top, left, top + side, left + side)
    }
}
