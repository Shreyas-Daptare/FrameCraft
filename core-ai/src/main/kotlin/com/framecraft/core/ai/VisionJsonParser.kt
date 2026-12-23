package com.framecraft.core.ai

import kotlinx.serialization.json.Json

/**
 * Defensive JSON extraction & bounding-box invariant validator.
 * Handles markdown code fences, inverted coordinates, and tiny/hallucinated boxes.
 */
object VisionJsonParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val fenceRegex = Regex("^```(?:json)?\\s*|\\s*```$", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
    private val objRegex = Regex("\\{[\\s\\S]*\\}")

    fun parseAndValidate(rawText: String, minAreaFraction: Float = 0.02f, maxAreaFraction: Float = 0.94f): List<CompositionCrop> {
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
            )
        }
    }
}
