package com.framecraft.camera.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Obsidian darkroom chrome surfaces
val ObsidianBlack = Color(0xFF000000)
val DarkChrome = Color(0xFF0D0D12)
val GlassSurface = Color(0xFF16161D)
val GlassPill = Color(0xCC1C1C24)
val GlassBorder = Color(0x1FFFFFFF)
val ElevatedCard = Color(0xFF1A1A23)
val SheetSurface = Color(0xFF13131A)

// Text hierarchy
val TextPrimary = Color(0xFFF5F5F7)
val TextSecondary = Color(0xFF9898A6)
val TextTertiary = Color(0xFF636370)

// FrameCraft "EXOTIC" accent palette
val ExoticViolet = Color(0xFF6A00B4)      // RGB(106, 0, 180)
val ExoticIndigo = Color(0xFF3405D1)      // RGB(52, 5, 209)
val ExoticOrchid = Color(0xFFF773FF)      // RGB(247, 115, 255)
val ExoticSky = Color(0xFF67A7E5)         // RGB(103, 167, 225)

// Soft tinted variants (glass pills & glows)
val ExoticSkyContainer = Color(0x3367A7E5)
val ExoticOrchidContainer = Color(0x2EF773FF)
val ExoticVioletContainer = Color(0x386A00B4)

// Semantic photography accents
val LockEmerald = Color(0xFF34D399)       // Aligned / green '+' crosshair
val QuartzOrange = Color(0xFFFF5A36)      // Optional retro 7-seg date stamp
val DangerCoral = Color(0xFFFF6B6B)

// Reusable Exotic gradients for ✦ AI Scan button, FrameAI card, active pills
val ExoticAuraBrush = Brush.linearGradient(
    colors = listOf(ExoticIndigo, ExoticViolet, ExoticOrchid, ExoticSky),
)

val ExoticScanBrush = Brush.linearGradient(
    colors = listOf(ExoticViolet, ExoticIndigo, ExoticSky),
)

val ExoticBadgeBrush = Brush.horizontalGradient(
    colors = listOf(ExoticViolet, ExoticOrchid),
)
