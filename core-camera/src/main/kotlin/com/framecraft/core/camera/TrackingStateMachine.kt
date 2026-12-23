package com.framecraft.core.camera

import kotlin.math.abs
import kotlin.math.hypot

sealed interface TrackingState {
    data object Idle : TrackingState

    data class DrawingManual(
        val draftRect: NormalizedRect,
    ) : TrackingState

    data class ScanningAI(
        val scanTimestampNanos: Long,
        val scanOrientation: Quaternion,
        val statusText: String = "Reading scene…",
    ) : TrackingState

    data class TrackedLock(
        val anchorRect: NormalizedRect,
        val projectedRect: NormalizedRect,
        val anchorOrientation: Quaternion,
        val anchorZoom: Float,
        val targetZoom: Float,
        val label: String,
        val tip: String,
        val source: LockSource,
    ) : TrackingState

    data class AlignedReady(
        val projectedRect: NormalizedRect,
        val targetZoom: Float,
        val label: String,
        val tip: String,
        val source: LockSource,
    ) : TrackingState

    data object Capturing : TrackingState
}

enum class LockSource { MANUAL_DRAW, CLOUD_AI, OFFLINE_POSE }

/**
 * Pure Kotlin state reducer for FrameCraft's viewfinder reticle and coaching cues.
 */
object TrackingStateMachine {
    const val ALIGN_CENTER_THRESHOLD = 0.055f      // ~5.5% of frame radius
    const val ALIGN_ZOOM_RELATIVE_TOLERANCE = 0.12f // ~12% relative zoom settle tolerance
    const val LOST_ANGLE_THRESHOLD_DEG = 48f       // prompt re-scan after large pan away

    fun isCenterAligned(rect: NormalizedRect): Boolean =
        hypot(rect.centerX - 0.5f, rect.centerY - 0.5f) <= ALIGN_CENTER_THRESHOLD

    fun isZoomAligned(
        currentZoom: Float,
        targetZoom: Float,
        minZoom: Float = 0.5f,
        maxZoom: Float = 8.0f,
    ): Boolean {
        val clampedTarget = targetZoom.coerceIn(minZoom, maxZoom)
        if (clampedTarget <= 0f || currentZoom <= 0f) return true
        return abs(currentZoom - clampedTarget) / clampedTarget <= ALIGN_ZOOM_RELATIVE_TOLERANCE
    }

    fun computeDirectionalCue(
        rect: NormalizedRect,
        targetZoom: Float = 1f,
        currentZoom: Float = targetZoom,
        minZoom: Float = 0.5f,
        maxZoom: Float = 8.0f,
    ): String {
        val dx = rect.centerX - 0.5f
        val dy = rect.centerY - 0.5f
        val dist = hypot(dx, dy)
        val clampedTarget = targetZoom.coerceIn(minZoom, maxZoom)
        val zoomAligned = isZoomAligned(currentZoom, clampedTarget, minZoom, maxZoom)
        if (dist <= ALIGN_CENTER_THRESHOLD && zoomAligned) {
            return "Locked on. Shoot."
        }
        return when {
            abs(dy) >= abs(dx) && dy < -ALIGN_CENTER_THRESHOLD -> "Tilt phone up"
            abs(dy) >= abs(dx) && dy > ALIGN_CENTER_THRESHOLD -> "Tilt phone down"
            dx < -ALIGN_CENTER_THRESHOLD -> "Pan left"
            dx > ALIGN_CENTER_THRESHOLD -> "Pan right"
            !zoomAligned && clampedTarget > currentZoom ->
                "Zoom in to ${LensZoomManager.formatStop(clampedTarget, forceDecimal = false)}"
            !zoomAligned && clampedTarget < currentZoom ->
                "Zoom out to ${LensZoomManager.formatStop(clampedTarget, forceDecimal = false)}"
            else -> "Hold steady"
        }
    }

    fun isAligned(
        rect: NormalizedRect,
        currentZoom: Float = 1f,
        targetZoom: Float = currentZoom,
        minZoom: Float = 0.5f,
        maxZoom: Float = 8.0f,
    ): Boolean =
        isCenterAligned(rect) && isZoomAligned(currentZoom, targetZoom, minZoom, maxZoom)
}
