package com.framecraft.core.editor

import android.graphics.Bitmap
import android.graphics.Color
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Pure Kotlin parser for standard `.cube` 3D LUT files.
 * Packs N x N x N LUT data into a 2D horizontal strip atlas (width = N*N, height = N)
 * so AGSL RuntimeShader (API 33+, which has no native sampler3D) can perform
 * manual trilinear interpolation.
 */
data class CubeLutData(
    val title: String,
    val size: Int,
    val rgbFlat: FloatArray, // length = size * size * size * 3
) {
    fun toStripAtlasBitmap(): Bitmap {
        val w = size * size
        val h = size
        val pixels = IntArray(w * h)
        var i = 0
        for (b in 0 until size) {
            for (g in 0 until size) {
                for (r in 0 until size) {
                    val rr = (rgbFlat[i++].coerceIn(0f, 1f) * 255f).roundToInt()
                    val gg = (rgbFlat[i++].coerceIn(0f, 1f) * 255f).roundToInt()
                    val bb = (rgbFlat[i++].coerceIn(0f, 1f) * 255f).roundToInt()
                    pixels[g * w + b * size + r] = Color.rgb(rr, gg, bb)
                }
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    override fun equals(other: Any?): Boolean =
        this === other || (other is CubeLutData && title == other.title && size == other.size && rgbFlat.contentEquals(other.rgbFlat))

    override fun hashCode(): Int = 31 * (31 * title.hashCode() + size) + rgbFlat.contentHashCode()
}

object CubeLutParser {
    fun parse(content: String): CubeLutData {
        var title = "Imported LUT"
        var size = 0
        val values = ArrayList<Float>(33 * 33 * 33 * 3)

        for (rawLine in content.lineSequence()) {
            val line = rawLine.substringBefore('#').trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("TITLE", ignoreCase = true) -> {
                    title = line.substringAfter(' ').trim().trim('"').ifEmpty { title }
                }
                line.startsWith("LUT_3D_SIZE", ignoreCase = true) -> {
                    size = line.substringAfter(' ').trim().toIntOrNull()
                        ?: throw IllegalArgumentException("Invalid LUT_3D_SIZE: $line")
                }
                line.startsWith("DOMAIN_MIN", ignoreCase = true) ||
                    line.startsWith("DOMAIN_MAX", ignoreCase = true) ||
                    line.startsWith("LUT_1D_SIZE", ignoreCase = true) -> continue
                else -> {
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size == 3) {
                        val r = parts[0].toFloatOrNull() ?: continue
                        val g = parts[1].toFloatOrNull() ?: continue
                        val b = parts[2].toFloatOrNull() ?: continue
                        values.add(r.coerceIn(0f, 1f))
                        values.add(g.coerceIn(0f, 1f))
                        values.add(b.coerceIn(0f, 1f))
                    }
                }
            }
        }

        if (size < 2) throw IllegalArgumentException("Missing or invalid LUT_3D_SIZE")
        val expected = size * size * size * 3
        if (values.size != expected) {
            throw IllegalArgumentException("Expected $expected LUT floats for size $size, got ${values.size}")
        }
        return CubeLutData(title, size, values.toFloatArray())
    }

    /**
     * Loads and parses a persisted `.cube` file from an absolute path.
     * Safely returns `null` for missing paths or legacy bare-title entries.
     */
    fun loadFromFile(path: String?): CubeLutData? {
        if (path.isNullOrBlank()) return null
        return runCatching {
            val file = File(path)
            if (file.isFile && file.canRead()) parse(file.readText()) else null
        }.getOrNull()
    }

    /**
     * Validates and parses [content] before persisting it under [lutsDir] as `<uuid>.cube`.
     * Throws on invalid `.cube` data without leaving orphan files behind.
     */
    fun saveAndParse(lutsDir: File, content: String): Pair<File, CubeLutData> {
        val lut = parse(content)
        lutsDir.mkdirs()
        val dest = File(lutsDir, "${UUID.randomUUID()}.cube")
        dest.writeText(content)
        return dest to lut
    }
}
