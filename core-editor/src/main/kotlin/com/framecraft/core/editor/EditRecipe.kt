package com.framecraft.core.editor

import kotlinx.serialization.Serializable

enum class FrameStyle(val label: String) {
    PLAIN("Plain"),
    WHITE("White"),
    PAPER("Paper"),
    BLACK("Black"),
    NEGATIVE("Negative"),
    SPECS("Specs"),
}

@Serializable
data class FilmLookPreset(
    val id: String,
    val displayName: String,
    val exposure: Float = 0f,
    val contrast: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val fade: Float = 0f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val saturation: Float = 0f,
    val grain: Float = 0f,
    val halation: Float = 0f,
    val vignette: Float = 0f,
    val lightLeak: Float = 0f,
    val monochrome: Boolean = false,
)

/**
 * 10 original, clean-room starter film look presets authored in-repo
 * (no copied proprietary LUTs or film-stock brand names).
 */
object FilmLookCatalog {
    val all: List<FilmLookPreset> = listOf(
        FilmLookPreset("original", "Original"),
        FilmLookPreset(
            id = "amber_dusk",
            displayName = "Dusk",
            exposure = -0.1f, contrast = 0.22f, highlights = -0.15f, shadows = 0.12f,
            fade = 0.08f, temperature = 0.22f, saturation = -0.05f, grain = 0.22f, halation = 0.18f, vignette = 0.18f,
        ),
        FilmLookPreset(
            id = "honey_glow",
            displayName = "Honey",
            exposure = 0.08f, contrast = 0.08f, highlights = -0.10f, shadows = 0.18f,
            fade = 0.12f, temperature = 0.30f, tint = 0.06f, saturation = 0.08f, grain = 0.16f, halation = 0.20f,
        ),
        FilmLookPreset(
            id = "misty_pine",
            displayName = "Pine",
            exposure = -0.05f, contrast = 0.14f, highlights = -0.18f, shadows = 0.08f,
            fade = 0.14f, temperature = -0.14f, tint = 0.10f, saturation = -0.18f, grain = 0.24f, vignette = 0.15f,
        ),
        FilmLookPreset(
            id = "subway_cool",
            displayName = "Subway",
            exposure = -0.08f, contrast = 0.28f, highlights = -0.12f, shadows = -0.08f,
            temperature = -0.24f, tint = -0.06f, saturation = -0.10f, grain = 0.28f, halation = 0.26f, vignette = 0.22f,
        ),
        FilmLookPreset(
            id = "archival",
            displayName = "Archival",
            exposure = 0.02f, contrast = 0.10f, fade = 0.22f, temperature = 0.25f,
            saturation = -0.22f, grain = 0.30f, lightLeak = 0.42f, vignette = 0.25f,
        ),
        FilmLookPreset(
            id = "studio_bw",
            displayName = "Studio BW",
            contrast = 0.35f, highlights = 0.08f, shadows = -0.12f,
            grain = 0.32f, vignette = 0.24f, monochrome = true,
        ),
        FilmLookPreset(
            id = "rain_fog",
            displayName = "Rain Fog",
            exposure = 0.05f, contrast = -0.08f, highlights = -0.22f, shadows = 0.22f,
            fade = 0.20f, temperature = -0.18f, saturation = -0.26f, grain = 0.20f,
        ),
        FilmLookPreset(
            id = "harbor",
            displayName = "Harbor",
            contrast = 0.18f, highlights = -0.10f, shadows = 0.06f,
            temperature = -0.12f, saturation = -0.12f, grain = 0.18f, vignette = 0.16f,
        ),
        FilmLookPreset(
            id = "clean_matte",
            displayName = "Clean",
            exposure = 0.06f, contrast = 0.06f, highlights = -0.06f, shadows = 0.10f,
            fade = 0.06f, saturation = 0.04f,
        ),
    )

    fun byId(id: String): FilmLookPreset = all.firstOrNull { it.id == id } ?: all.first()
}

@Serializable
data class EditRecipe(
    val lookId: String = "original",
    val lookIntensity: Float = 1.0f,
    val customLutPath: String? = null,
    // Adjust — Light
    val exposure: Float = 0f,     // -1f..1f
    val contrast: Float = 0f,     // -1f..1f
    val highlights: Float = 0f,   // -1f..1f
    val shadows: Float = 0f,      // -1f..1f
    val whites: Float = 0f,       // -1f..1f
    val blacks: Float = 0f,       // -1f..1f
    val fade: Float = 0f,         // 0f..1f
    val temperature: Float = 0f,  // -1f..1f
    val tint: Float = 0f,         // -1f..1f
    val saturation: Float = 0f,   // -1f..1f
    // Effects
    val grain: Float = 0f,        // 0f..1f
    val halation: Float = 0f,     // 0f..1f
    val glow: Float = 0f,         // 0f..1f
    val lightLeak: Float = 0f,    // 0f..1f
    val vignette: Float = 0f,     // 0f..1f
    val scratches: Float = 0f,    // 0f..1f
    val dust: Float = 0f,         // 0f..1f
    // Frames
    val frameStyle: FrameStyle = FrameStyle.PLAIN,
    val showDateStamp: Boolean = false,
    val dateStampText: String = "",
    val monochrome: Boolean = false,
) {
    val hasAdjustEdits: Boolean
        get() = exposure != 0f || contrast != 0f || highlights != 0f || shadows != 0f ||
            whites != 0f || blacks != 0f || fade != 0f || temperature != 0f || tint != 0f || saturation != 0f

    val hasEffectEdits: Boolean
        get() = grain > 0f || halation > 0f || glow > 0f || lightLeak > 0f || vignette > 0f ||
            scratches > 0f || dust > 0f

    val hasFrameEdits: Boolean
        get() = frameStyle != FrameStyle.PLAIN || showDateStamp

    fun withLookPreset(preset: FilmLookPreset): EditRecipe = copy(
        lookId = preset.id,
        lookIntensity = 1.0f,
        exposure = preset.exposure,
        contrast = preset.contrast,
        highlights = preset.highlights,
        shadows = preset.shadows,
        fade = preset.fade,
        temperature = preset.temperature,
        tint = preset.tint,
        saturation = preset.saturation,
        grain = preset.grain,
        halation = preset.halation,
        vignette = preset.vignette,
        lightLeak = preset.lightLeak,
        monochrome = preset.monochrome,
    )
}
