package com.framecraft.core.camera

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.RggbChannelVector
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.camera2.interop.applyCamera2InteropAsync
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraInfo
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Dynamically queried manual sensor / focus / white-balance capabilities for the active lens.
 */
data class ManualCameraCapabilities(
    val hasManualSensor: Boolean = false,
    val exposureTimeRangeNs: LongRange? = null,
    val isoRange: IntRange? = null,
    val hasManualFocus: Boolean = false,
    val minFocusDistanceDiopters: Float = 0f,
    val hasManualWhiteBalance: Boolean = false,
    val apertureFNumber: Float? = null,
    val evRange: IntRange = 0..0,
    val evStep: Float = 1f / 3f,
) {
    val hasAnyManualControl: Boolean
        get() = hasManualSensor || hasManualFocus || hasManualWhiteBalance || (evRange.last > evRange.first)
}

/**
 * Latest live auto-exposure readout from Camera2 `CaptureCallback` (for true SS-priority / ISO-priority).
 */
data class AutoExposureReadout(
    val exposureTimeNs: Long? = null,
    val iso: Int? = null,
    val apertureFNumber: Float? = null,
)

/**
 * Current manual exposure & optical overrides (`null` = camera auto for that parameter).
 */
data class ManualExposureSettings(
    val evIndex: Int = 0,
    val shutterNs: Long? = null,
    val iso: Int? = null,
    val focusDistance: Float? = null,
    val whiteBalanceKelvin: Int? = null,
) {
    val isAllAuto: Boolean
        get() = evIndex == 0 && shutterNs == null && iso == null && focusDistance == null && whiteBalanceKelvin == null

    val hasManualOverride: Boolean
        get() = shutterNs != null || iso != null || focusDistance != null || whiteBalanceKelvin != null
}

/**
 * Pure-JVM math, stop tables, and display formatters for [ManualExposureController]
 * and the viewfinder `ManualExposureDial`.
 */
object ManualExposureMath {
    val standardShutterStopsNs: List<Long> = listOf(
        250_000L,       // 1/4000
        500_000L,       // 1/2000
        1_000_000L,     // 1/1000
        2_000_000L,     // 1/500
        4_000_000L,     // 1/250
        8_000_000L,     // 1/125
        16_666_667L,    // 1/60
        33_333_333L,    // 1/30
        66_666_667L,    // 1/15
        125_000_000L,   // 1/8
        250_000_000L,   // 1/4
        500_000_000L,   // 1/2
        1_000_000_000L, // 1"
    )

    val standardIsoStops: List<Int> = listOf(
        50, 64, 80, 100, 125, 160, 200, 250, 320, 400,
        500, 640, 800, 1000, 1250, 1600, 2000, 2500, 3200, 6400,
    )

    val standardKelvinStops: List<Int> = listOf(
        2800, 3200, 3800, 4400, 5000, 5500, 6000, 6500, 7500,
    )

    fun availableShutterStops(range: LongRange?): List<Long> {
        if (range == null || range.first > range.last) return emptyList()
        val filtered = standardShutterStopsNs.filter { it in range }
        return if (filtered.isNotEmpty()) filtered else listOf(range.first, range.last).distinct()
    }

    fun availableIsoStops(range: IntRange?): List<Int> {
        if (range == null || range.first > range.last) return emptyList()
        val filtered = standardIsoStops.filter { it in range }
        return if (filtered.isNotEmpty()) filtered else listOf(range.first, range.last).distinct()
    }

    fun focusStops(minFocusDistanceDiopters: Float, steps: Int = 11): List<Float> {
        if (minFocusDistanceDiopters <= 0f || steps < 2) return emptyList()
        return List(steps) { idx ->
            (minFocusDistanceDiopters * idx / (steps - 1)).let { (it * 100f).roundToInt() / 100f }
        }
    }

    fun formatShutter(ns: Long): String {
        val safe = ns.coerceAtLeast(1L)
        return if (safe >= 1_000_000_000L) {
            val sec = safe / 1_000_000_000.0
            if (abs(sec - sec.roundToInt()) < 0.05) "${sec.roundToInt()}\"" else "${String.format(Locale.US, "%.1f", sec)}\""
        } else {
            val denom = (1_000_000_000.0 / safe).roundToInt().coerceAtLeast(1)
            "1/$denom"
        }
    }

    fun formatIso(iso: Int): String = "ISO $iso"

    fun formatAperture(fNumber: Float): String =
        if (fNumber <= 0f) "" else String.format(Locale.US, "f/%.1f", fNumber)

    fun formatEv(evIndex: Int, evStep: Float): String {
        if (evIndex == 0) return "EV 0.0"
        val value = evIndex * evStep
        return "EV ${String.format(Locale.US, "%+.1f", value)}"
    }

    fun formatFocus(diopters: Float): String =
        if (diopters <= 0.05f) "∞" else "${String.format(Locale.US, "%.2f", 1f / diopters)}m"

    fun formatKelvin(kelvin: Int): String = "${kelvin}K"

    /**
     * Resolves effective (shutterNs, iso) for Camera2 `CONTROL_AE_MODE_OFF`.
     * Uses [lastAeReadout] for the non-overridden axis so changing only shutter gives true
     * shutter-priority and changing only ISO gives true ISO-priority; falls back only if null.
     */
    fun resolveManualExposure(
        settings: ManualExposureSettings,
        capabilities: ManualCameraCapabilities,
        lastAeReadout: AutoExposureReadout = AutoExposureReadout(),
        fallbackShutterNs: Long = 16_666_667L,
        fallbackIso: Int = 400,
    ): Pair<Long, Int> {
        val rawShutter = settings.shutterNs ?: lastAeReadout.exposureTimeNs ?: fallbackShutterNs
        val rawIso = settings.iso ?: lastAeReadout.iso ?: fallbackIso
        val shutter = capabilities.exposureTimeRangeNs?.let { rawShutter.coerceIn(it.first, it.last) } ?: rawShutter
        val iso = capabilities.isoRange?.let { rawIso.coerceIn(it.first, it.last) } ?: rawIso
        return shutter to iso
    }

    /**
     * Converts a correlated color temperature (`2000..10000 K`) into normalized Camera2
     * RGGB channel gains (`[r, gEven, gOdd, b]`) centered near daylight `5500 K`.
     */
    fun kelvinToRggbGains(kelvin: Int): FloatArray {
        val temp = kelvin.coerceIn(2000, 10000) / 100.0
        val rawR = if (temp <= 66.0) 1.0 else (329.698727446 * (temp - 60.0).pow(-0.1332047592) / 255.0)
        val rawG = if (temp <= 66.0) {
            (99.4708025861 * ln(temp) - 161.1195681661) / 255.0
        } else {
            (288.1221695283 * (temp - 60.0).pow(-0.0755148492)) / 255.0
        }
        val rawB = when {
            temp >= 66.0 -> 1.0
            temp <= 19.0 -> 0.0
            else -> (138.5177312231 * ln(temp - 10.0) - 305.0447927307) / 255.0
        }
        // Neutralize white balance direction (warm scenes need more red gain relative to blue)
        val safeR = rawR.coerceAtLeast(0.05)
        val safeG = rawG.coerceAtLeast(0.05)
        val safeB = rawB.coerceAtLeast(0.05)
        // Reference ~5500K RGB gives inverse multiplier mapping toward target warmth
        val refR = 1.0
        val refG = 0.928
        val refB = 0.859
        val gainR = ((safeG / safeR) * (refR / refG)).toFloat().coerceIn(0.5f, 3.0f)
        val gainB = ((safeG / safeB) * (refB / refG)).toFloat().coerceIn(0.5f, 3.0f)
        // Invert tint direction so lower K -> warmer (higher R), higher K -> cooler (higher B)
        val warmFactor = (5500f - kelvin.coerceIn(2000, 10000)) / 3000f
        val r = (1f + warmFactor * 0.48f * gainR).coerceIn(0.5f, 3.0f)
        val b = (1f - warmFactor * 0.42f * gainB).coerceIn(0.5f, 3.0f)
        return floatArrayOf(r, 1f, 1f, b)
    }
}

/**
 * Applies manual exposure, white-balance, and focus overrides via CameraX 1.7.0's
 * `Camera2Interop` V2 Kotlin DSL (`applyCamera2InteropAsync`).
 */
object ManualExposureController {
    @OptIn(ExperimentalCamera2Interop::class)
    fun readCapabilities(cameraInfo: CameraInfo): ManualCameraCapabilities {
        val chars = Camera2Interop.getCameraCharacteristics(cameraInfo)
        val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
        val hasManualSensor = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)

        val expRange = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
            ?.let { it.lower..it.upper }
        val isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
            ?.let { it.lower..it.upper }
        val minFocus = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
        val awbModes = chars.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES) ?: IntArray(0)
        val hasManualWb = awbModes.contains(CameraCharacteristics.CONTROL_AWB_MODE_OFF)
        val aperture = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)
            ?.firstOrNull()
            ?.takeIf { it > 0f }

        val es = cameraInfo.exposureState
        val evRange = es.exposureCompensationRange.lower..es.exposureCompensationRange.upper
        val evStep = es.exposureCompensationStep.toFloat().takeIf { it > 0f } ?: (1f / 3f)

        return ManualCameraCapabilities(
            hasManualSensor = hasManualSensor,
            exposureTimeRangeNs = expRange,
            isoRange = isoRange,
            hasManualFocus = minFocus > 0f,
            minFocusDistanceDiopters = minFocus,
            hasManualWhiteBalance = hasManualWb,
            apertureFNumber = aperture,
            evRange = evRange,
            evStep = evStep,
        )
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun applySettings(
        cameraControl: CameraControl,
        settings: ManualExposureSettings,
        capabilities: ManualCameraCapabilities,
        lastAeReadout: AutoExposureReadout = AutoExposureReadout(),
    ) {
        val manualExposureActive = capabilities.hasManualSensor && (settings.shutterNs != null || settings.iso != null)
        val manualFocusActive = capabilities.hasManualFocus && settings.focusDistance != null
        val manualWbActive = capabilities.hasManualWhiteBalance && settings.whiteBalanceKelvin != null

        cameraControl.applyCamera2InteropAsync {
            clearAllCaptureRequestOptions()
            if (manualExposureActive) {
                val (shutter, iso) = ManualExposureMath.resolveManualExposure(
                    settings = settings,
                    capabilities = capabilities,
                    lastAeReadout = lastAeReadout,
                )
                setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, shutter)
                setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, iso)
            }
            if (manualFocusActive) {
                val dist = settings.focusDistance.coerceIn(0f, capabilities.minFocusDistanceDiopters)
                setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, dist)
            }
            if (manualWbActive) {
                val gains = ManualExposureMath.kelvinToRggbGains(settings.whiteBalanceKelvin)
                setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
                setCaptureRequestOption(
                    CaptureRequest.COLOR_CORRECTION_MODE,
                    CaptureRequest.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX,
                )
                setCaptureRequestOption(
                    CaptureRequest.COLOR_CORRECTION_GAINS,
                    RggbChannelVector(gains[0], gains[1], gains[2], gains[3]),
                )
            }
        }

        if (!manualExposureActive && capabilities.evRange.last > capabilities.evRange.first) {
            cameraControl.setExposureCompensationIndex(
                settings.evIndex.coerceIn(capabilities.evRange.first, capabilities.evRange.last),
            )
        }
    }
}
