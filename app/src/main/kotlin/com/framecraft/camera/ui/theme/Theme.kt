package com.framecraft.camera.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val FrameCraftDarkScheme = darkColorScheme(
    primary = ExoticSky,
    onPrimary = ObsidianBlack,
    primaryContainer = ExoticSkyContainer,
    onPrimaryContainer = TextPrimary,
    secondary = ExoticOrchid,
    onSecondary = ObsidianBlack,
    secondaryContainer = ExoticOrchidContainer,
    onSecondaryContainer = TextPrimary,
    tertiary = ExoticViolet,
    onTertiary = TextPrimary,
    tertiaryContainer = ExoticVioletContainer,
    onTertiaryContainer = TextPrimary,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = DarkChrome,
    onSurface = TextPrimary,
    surfaceVariant = GlassSurface,
    onSurfaceVariant = TextSecondary,
    outline = GlassBorder,
    error = DangerCoral,
)

@Composable
fun FrameCraftTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FrameCraftDarkScheme,
        typography = FrameCraftTypography,
        content = content,
    )
}
