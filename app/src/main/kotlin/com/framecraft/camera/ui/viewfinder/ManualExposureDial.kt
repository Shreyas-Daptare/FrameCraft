package com.framecraft.camera.ui.viewfinder

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framecraft.camera.ui.theme.DarkChrome
import com.framecraft.camera.ui.theme.ExoticOrchid
import com.framecraft.camera.ui.theme.ExoticSky
import com.framecraft.camera.ui.theme.ExoticSkyContainer
import com.framecraft.camera.ui.theme.GlassBorder
import com.framecraft.camera.ui.theme.JetBrainsMonoFont
import com.framecraft.camera.ui.theme.TextPrimary
import com.framecraft.camera.ui.theme.TextSecondary
import com.framecraft.camera.ui.theme.TextTertiary
import com.framecraft.core.camera.ManualCameraCapabilities
import com.framecraft.core.camera.ManualExposureMath
import com.framecraft.core.camera.ManualExposureSettings
import kotlin.math.roundToInt

private enum class ExposureDialMode(val label: String, val accessibleName: String) {
    EV("EV", "Exposure compensation"),
    SHUTTER("SS", "Shutter speed"),
    ISO("ISO", "ISO sensitivity"),
    WHITE_BALANCE("WB", "White balance"),
    FOCUS("MF", "Manual focus"),
}

@Composable
fun ManualExposureDial(
    capabilities: ManualCameraCapabilities,
    settings: ManualExposureSettings,
    onSettingsChange: (ManualExposureSettings) -> Unit,
    onResetAuto: () -> Unit,
    modifier: Modifier = Modifier,
    liveApertureFNumber: Float? = capabilities.apertureFNumber,
) {
    val modes = buildList {
        add(ExposureDialMode.EV)
        if (capabilities.hasManualSensor && capabilities.exposureTimeRangeNs != null) {
            add(ExposureDialMode.SHUTTER)
        }
        if (capabilities.hasManualSensor && capabilities.isoRange != null) {
            add(ExposureDialMode.ISO)
        }
        if (capabilities.hasManualWhiteBalance) add(ExposureDialMode.WHITE_BALANCE)
        if (capabilities.hasManualFocus && capabilities.minFocusDistanceDiopters > 0f) {
            add(ExposureDialMode.FOCUS)
        }
    }

    var selectedMode by remember(modes) { mutableIntStateOf(0) }
    val mode = modes[selectedMode.coerceIn(modes.indices)]
    val evStops = remember(capabilities.evRange) { capabilities.evRange.toList() }
    val shutterStops = remember(capabilities.exposureTimeRangeNs) {
        capabilities.exposureTimeRangeNs?.let(ManualExposureMath::availableShutterStops).orEmpty()
    }
    val isoStops = remember(capabilities.isoRange) {
        capabilities.isoRange?.let(ManualExposureMath::availableIsoStops).orEmpty()
    }
    val kelvinStops = remember { ManualExposureMath.standardKelvinStops }
    val focusStops = remember(capabilities.minFocusDistanceDiopters) {
        ManualExposureMath.focusStops(capabilities.minFocusDistanceDiopters)
    }
    val stops = when (mode) {
        ExposureDialMode.EV -> evStops
        ExposureDialMode.SHUTTER -> shutterStops
        ExposureDialMode.ISO -> isoStops
        ExposureDialMode.WHITE_BALANCE -> kelvinStops
        ExposureDialMode.FOCUS -> focusStops
    }

    val currentIndex = when (mode) {
        ExposureDialMode.EV -> evStops.indexOf(settings.evIndex).coerceAtLeast(0)
        ExposureDialMode.SHUTTER -> settings.shutterNs?.let { shutterStops.indexOf(it) }?.takeIf { it >= 0 }
            ?: (shutterStops.size / 2)
        ExposureDialMode.ISO -> settings.iso?.let { isoStops.indexOf(it) }?.takeIf { it >= 0 }
            ?: isoStops.indexOf(400).takeIf { it >= 0 } ?: 0
        ExposureDialMode.WHITE_BALANCE -> settings.whiteBalanceKelvin?.let { kelvinStops.indexOf(it) }?.takeIf { it >= 0 }
            ?: kelvinStops.indexOf(5500).takeIf { it >= 0 } ?: (kelvinStops.size / 2)
        ExposureDialMode.FOCUS -> settings.focusDistance?.let { focusStops.indexOf(it) }?.takeIf { it >= 0 } ?: 0
    }.coerceIn(0, (stops.size - 1).coerceAtLeast(0))

    val isOverridden = when (mode) {
        ExposureDialMode.EV -> settings.evIndex != 0
        ExposureDialMode.SHUTTER -> settings.shutterNs != null
        ExposureDialMode.ISO -> settings.iso != null
        ExposureDialMode.WHITE_BALANCE -> settings.whiteBalanceKelvin != null
        ExposureDialMode.FOCUS -> settings.focusDistance != null
    }
    val readout = when (mode) {
        ExposureDialMode.EV -> ManualExposureMath.formatEv(settings.evIndex, capabilities.evStep)
        ExposureDialMode.SHUTTER -> settings.shutterNs?.let(ManualExposureMath::formatShutter) ?: "AUTO"
        ExposureDialMode.ISO -> settings.iso?.let(ManualExposureMath::formatIso) ?: "AUTO"
        ExposureDialMode.WHITE_BALANCE -> settings.whiteBalanceKelvin?.let(ManualExposureMath::formatKelvin) ?: "AUTO"
        ExposureDialMode.FOCUS -> settings.focusDistance?.let(ManualExposureMath::formatFocus) ?: "AUTO"
    }
    val apertureLabel = liveApertureFNumber?.takeIf { it > 0f }?.let(ManualExposureMath::formatAperture).orEmpty()

    val haptics = LocalHapticFeedback.current
    val latestMode by rememberUpdatedState(mode)
    val latestStops by rememberUpdatedState(stops)
    val latestSettings by rememberUpdatedState(settings)
    val latestOnSettingsChange by rememberUpdatedState(onSettingsChange)
    val latestSelectedIndex by rememberUpdatedState(currentIndex)

    // Smooth sub-stop visual drag offset (in px fraction of one tick spacing)
    var dragFraction by remember(mode, stops) { mutableFloatStateOf(0f) }

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    // Compact bottom-strip tick-ruler layout (~84dp portrait / ~70dp landscape) so viewfinder stays open
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.92f))
            .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = if (isLandscape) 5.dp else 7.dp),
        verticalArrangement = Arrangement.spacedBy(if (isLandscape) 2.dp else 4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            modes.forEachIndexed { index, tabMode ->
                val tabEnabled = tabMode != ExposureDialMode.EV ||
                    capabilities.evRange.last > capabilities.evRange.first
                val isSelected = index == selectedMode
                val overridden = when (tabMode) {
                    ExposureDialMode.EV -> settings.evIndex != 0
                    ExposureDialMode.SHUTTER -> settings.shutterNs != null
                    ExposureDialMode.ISO -> settings.iso != null
                    ExposureDialMode.WHITE_BALANCE -> settings.whiteBalanceKelvin != null
                    ExposureDialMode.FOCUS -> settings.focusDistance != null
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (isSelected) ExoticSkyContainer else Color.Transparent)
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                            contentDescription = tabMode.accessibleName
                            stateDescription = if (overridden) "Manual" else "Auto"
                        }
                        .clickable(enabled = tabEnabled) { selectedMode = index }
                        .padding(horizontal = 8.dp, vertical = if (isLandscape) 3.dp else 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = tabMode.label,
                        color = if (!tabEnabled) TextSecondary.copy(alpha = 0.4f)
                        else if (isSelected) ExoticSky else TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        letterSpacing = 0.3.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                    if (overridden) {
                        Box(
                            Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(ExoticOrchid),
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            if (apertureLabel.isNotEmpty()) {
                Text(
                    text = apertureLabel,
                    modifier = Modifier
                        .padding(end = 5.dp)
                        .semantics { contentDescription = "Lens aperture $apertureLabel" },
                    color = TextTertiary,
                    fontFamily = JetBrainsMonoFont,
                    fontSize = 9.5.sp,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (settings.isAllAuto) ExoticOrchid.copy(alpha = 0.18f) else DarkChrome)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Reset manual exposure to auto"
                        stateDescription = if (settings.isAllAuto) "Auto active" else "Manual active"
                    }
                    .clickable(onClick = onResetAuto)
                    .padding(horizontal = 8.dp, vertical = if (isLandscape) 3.dp else 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "AUTO",
                    color = if (settings.isAllAuto) ExoticOrchid else TextSecondary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.45.sp,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        // Inline tick-ruler strip with centered readout chip & MF endpoint labels
        val visualTickSpacing = 11.dp
        val dragStepDistance = 22.5.dp // ~2.5x gentler than previous 9dp for crisp, controlled adjustments

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isLandscape) 38.dp else 44.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxWidth().height(if (isLandscape) 24.dp else 28.dp).align(Alignment.BottomCenter)) {
                val spacingPx = visualTickSpacing.toPx()
                val centerX = size.width / 2f
                val bottomY = size.height - 2.dp.toPx()
                val ticksEitherSide = (size.width / spacingPx / 2f).roundToInt() + 2
                val fracPx = -dragFraction * spacingPx
                for (offset in -ticksEitherSide..ticksEitherSide) {
                    val stopIndex = currentIndex + offset
                    if (stopIndex !in stops.indices) continue
                    val x = centerX + offset * spacingPx + fracPx
                    if (x < -4f || x > size.width + 4f) continue
                    val major = stopIndex % 4 == 0
                    val tickHeight = if (offset == 0) 14.dp.toPx() else if (major) 10.dp.toPx() else 5.5.dp.toPx()
                    val distFrac = (kotlin.math.abs(x - centerX) / (size.width * 0.48f)).coerceIn(0f, 1f)
                    val edgeFade = 1f - distFrac * distFrac
                    val baseColor = when {
                        offset == 0 -> if (isOverridden) ExoticOrchid else ExoticSky
                        major -> TextSecondary.copy(alpha = 0.8f)
                        else -> TextSecondary.copy(alpha = 0.42f)
                    }
                    drawLine(
                        color = baseColor.copy(alpha = baseColor.alpha * edgeFade),
                        start = Offset(x, bottomY - tickHeight),
                        end = Offset(x, bottomY),
                        strokeWidth = if (offset == 0) 1.8.dp.toPx() else if (major) 1.3.dp.toPx() else 1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }

            // MF endpoint labels (∞ on left, nearest meters on right)
            if (mode == ExposureDialMode.FOCUS && capabilities.minFocusDistanceDiopters > 0f) {
                val nearestLabel = ManualExposureMath.formatFocus(capabilities.minFocusDistanceDiopters)
                Text(
                    text = "∞",
                    color = TextSecondary.copy(alpha = 0.72f),
                    fontFamily = JetBrainsMonoFont,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 2.dp, top = 4.dp)
                        .semantics { contentDescription = "Infinity focus" },
                )
                Text(
                    text = nearestLabel,
                    color = TextSecondary.copy(alpha = 0.72f),
                    fontFamily = JetBrainsMonoFont,
                    fontSize = 9.5.sp,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 2.dp, top = 4.dp)
                        .semantics { contentDescription = "Nearest focus $nearestLabel" },
                )
            }

            // Crisp centered readout + tiny indicator triangle above ruler center
            Column(
                modifier = Modifier.align(Alignment.TopCenter),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = readout,
                    color = if (isOverridden) ExoticSky else TextPrimary,
                    fontFamily = JetBrainsMonoFont,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
                Canvas(Modifier.size(width = 8.dp, height = 5.dp)) {
                    val color = if (isOverridden) ExoticOrchid else ExoticSky
                    val triangle = Path().apply {
                        moveTo(size.width / 2f, size.height)
                        lineTo(0f, 0f)
                        lineTo(size.width, 0f)
                        close()
                    }
                    drawPath(triangle, color.copy(alpha = 0.92f))
                }
            }

            // Interactive scrub gesture surface (gentler 22.5dp/stop with smooth sub-stop motion)
            Box(
                Modifier
                    .matchParentSize()
                    .semantics {
                        contentDescription = "${mode.accessibleName} dial"
                        stateDescription = readout
                    }
                    .pointerInput(mode, stops) {
                        var dragIndex = currentIndex
                        var dragRemainder = 0f
                        val stepPx = dragStepDistance.toPx()
                        detectHorizontalDragGestures(
                            onDragStart = {
                                dragIndex = latestSelectedIndex
                                dragRemainder = 0f
                                dragFraction = 0f
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                if (latestStops.isEmpty()) return@detectHorizontalDragGestures
                                dragRemainder -= dragAmount
                                val stopDelta = (dragRemainder / stepPx).toInt()
                                if (stopDelta != 0) {
                                    dragRemainder -= stopDelta * stepPx
                                    val nextIndex = (dragIndex + stopDelta).coerceIn(latestStops.indices)
                                    if (nextIndex != dragIndex) {
                                        dragIndex = nextIndex
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestOnSettingsChange(
                                            latestSettings.withSelectedStop(latestMode, latestStops[nextIndex]),
                                        )
                                    } else {
                                        dragRemainder = 0f
                                    }
                                }
                                dragFraction = (dragRemainder / stepPx).coerceIn(-0.6f, 0.6f)
                            },
                            onDragEnd = { dragFraction = 0f },
                            onDragCancel = { dragFraction = 0f },
                        )
                    }
                    .pointerInput(mode, stops) {
                        val tapSpacingPx = visualTickSpacing.toPx()
                        detectTapGestures { point ->
                            if (latestStops.isEmpty()) return@detectTapGestures
                            val tappedIndex = (
                                latestSelectedIndex +
                                    ((point.x - size.width / 2f) / tapSpacingPx).roundToInt()
                            ).coerceIn(latestStops.indices)
                            if (tappedIndex != latestSelectedIndex) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                latestOnSettingsChange(
                                    latestSettings.withSelectedStop(latestMode, latestStops[tappedIndex]),
                                )
                            }
                        }
                    },
            )
        }
    }
}

private fun ManualExposureSettings.withSelectedStop(
    mode: ExposureDialMode,
    value: Any,
): ManualExposureSettings = when (mode) {
    ExposureDialMode.EV -> copy(evIndex = value as Int)
    ExposureDialMode.SHUTTER -> copy(shutterNs = value as Long)
    ExposureDialMode.ISO -> copy(iso = value as Int)
    ExposureDialMode.WHITE_BALANCE -> copy(whiteBalanceKelvin = value as Int)
    ExposureDialMode.FOCUS -> copy(focusDistance = value as Float)
}
