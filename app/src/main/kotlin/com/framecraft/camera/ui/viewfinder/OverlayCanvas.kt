package com.framecraft.camera.ui.viewfinder

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.unit.dp
import com.framecraft.camera.ui.theme.ExoticOrchid
import com.framecraft.camera.ui.theme.ExoticSky
import com.framecraft.camera.ui.theme.LockEmerald
import com.framecraft.core.camera.NormalizedRect
import com.framecraft.core.camera.TrackingState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private enum class OverlayDragMode { NONE, DRAW_NEW, MOVE_LOCKED, RESIZE_LOCKED }

/**
 * Lightweight standalone rule-of-thirds grid rendered UNDER Pose Guide overlays and
 * bottom control cards (Manual Exposure Dial / Pose opacity bar) for clean z-order.
 */
@Composable
fun RuleOfThirdsGridCanvas(
    showGrid: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!showGrid) return
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val gridColor = Color.White.copy(alpha = 0.22f)
        val stroke = 0.8.dp.toPx()
        drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), stroke)
        drawLine(gridColor, Offset(2f * w / 3f, 0f), Offset(2f * w / 3f, h), stroke)
        drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), stroke)
        drawLine(gridColor, Offset(0f, 2f * h / 3f), Offset(w, 2f * h / 3f), stroke)
    }
}

/**
 * High-refresh Compose Canvas overlay (draw-phase reads = zero recomposition churn at 144 Hz!).
 * Handles:
 * - Reactive tilting horizon level bar (white -> Sky Blue when level; hides cleanly behind
 *   "Finding frame..." shimmer pill and active lock crosshair)
 * - Outer dim scrim isolating the locked/drawn composition box
 * - Rounded Exotic Sky / Emerald frame with outer glow & crisp corner brackets
 * - Bottom-right drag handle while sizing AND subtle resize handle once locked
 * - Post-lock single-finger drag to reposition, handle drag to resize, double-tap to reset
 * - Two-finger pinch-to-zoom without fighting box drawing
 * - Reliable single-tap-to-focus with animated Sky Blue focus reticle
 */
@Composable
fun ViewfinderOverlayCanvas(
    trackingState: TrackingState,
    rollDegreesProvider: () -> Float,
    onDrawStart: (NormalizedRect) -> Unit,
    onDrawUpdate: (NormalizedRect) -> Unit,
    onDrawCommit: (NormalizedRect) -> Unit,
    onLockedBoxAdjust: (NormalizedRect, Boolean) -> Unit,
    onLockedBoxCommit: (NormalizedRect, Boolean) -> Unit,
    onDoubleTapReset: () -> Unit,
    onTapToFocus: (Offset) -> Unit,
    onPinchZoom: (Float) -> Unit,
    focusReticlePos: Offset?,
    focusReticleProgress: Float,
    modifier: Modifier = Modifier,
    levelThresholdDeg: Float = 1.2f,
) {
    val latestTrackingState by rememberUpdatedState(trackingState)
    val latestOnStart by rememberUpdatedState(onDrawStart)
    val latestOnUpdate by rememberUpdatedState(onDrawUpdate)
    val latestOnCommit by rememberUpdatedState(onDrawCommit)
    val latestOnLockedAdjust by rememberUpdatedState(onLockedBoxAdjust)
    val latestOnLockedCommit by rememberUpdatedState(onLockedBoxCommit)
    val latestOnDoubleTapReset by rememberUpdatedState(onDoubleTapReset)
    val latestOnTapToFocus by rememberUpdatedState(onTapToFocus)
    val latestOnPinchZoom by rememberUpdatedState(onPinchZoom)
    val latestRollProvider by rememberUpdatedState(rollDegreesProvider)

    val gestureScope = rememberCoroutineScope()
    var currentDraft by remember { mutableStateOf<NormalizedRect?>(null) }
    var lastTapTimeMs by remember { mutableStateOf(0L) }
    var lastTapPos by remember { mutableStateOf(Offset.Zero) }
    var pendingFocusJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                    val handleHitRadiusPx = 30.dp.toPx()
                    val doubleTapSlopPx = 44.dp.toPx()
                    val minBoxSide = 0.08f

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downPos = down.position
                        val downTime = down.uptimeMillis
                        val touchSlop = viewConfiguration.touchSlop
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)

                        val initialLockRect: NormalizedRect? = when (val st = latestTrackingState) {
                            is TrackingState.TrackedLock -> st.projectedRect
                            is TrackingState.AlignedReady -> st.projectedRect
                            else -> null
                        }

                        var dragMode = OverlayDragMode.NONE
                        var dragging = false
                        var pinched = false
                        var activeAdjustedRect: NormalizedRect? = null

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }

                            // Multi-touch pinch-to-zoom takes priority over single-finger drawing/dragging
                            if (pressed.size >= 2) {
                                if (!pinched) {
                                    pinched = true
                                    pendingFocusJob?.cancel()
                                    if (dragMode == OverlayDragMode.DRAW_NEW) {
                                        currentDraft = null
                                        activeAdjustedRect = null
                                        latestOnCommit(NormalizedRect(0f, 0f, 0f, 0f))
                                    } else if (dragMode == OverlayDragMode.MOVE_LOCKED || dragMode == OverlayDragMode.RESIZE_LOCKED) {
                                        val prev = activeAdjustedRect ?: initialLockRect
                                        if (prev != null) {
                                            latestOnLockedCommit(prev, dragMode == OverlayDragMode.RESIZE_LOCKED)
                                        }
                                        activeAdjustedRect = null
                                    }
                                    dragMode = OverlayDragMode.NONE
                                }
                                val zoomChange = event.calculateZoom()
                                if (abs(zoomChange - 1f) > 0.002f) {
                                    latestOnPinchZoom(zoomChange)
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                                continue
                            }

                            if (pressed.isEmpty()) {
                                // All fingers lifted
                                when {
                                    pinched -> Unit
                                    dragging && dragMode == OverlayDragMode.DRAW_NEW -> {
                                        val committed = currentDraft
                                        currentDraft = null
                                        if (committed != null) latestOnCommit(committed)
                                    }
                                    dragging && (dragMode == OverlayDragMode.MOVE_LOCKED || dragMode == OverlayDragMode.RESIZE_LOCKED) -> {
                                        val committed = activeAdjustedRect
                                        activeAdjustedRect = null
                                        if (committed != null) {
                                            latestOnLockedCommit(committed, dragMode == OverlayDragMode.RESIZE_LOCKED)
                                        }
                                    }
                                    !dragging -> {
                                        // Clean single tap (no drag, no pinch)
                                        val isLocked = initialLockRect != null
                                        val tapTimeout = viewConfiguration.doubleTapTimeoutMillis
                                        val isDoubleTap = isLocked &&
                                            (downTime - lastTapTimeMs) <= tapTimeout &&
                                            hypot(downPos.x - lastTapPos.x, downPos.y - lastTapPos.y) <= doubleTapSlopPx
                                        if (isDoubleTap) {
                                            pendingFocusJob?.cancel()
                                            lastTapTimeMs = 0L
                                            latestOnDoubleTapReset()
                                        } else {
                                            lastTapTimeMs = downTime
                                            lastTapPos = downPos
                                            if (isLocked) {
                                                pendingFocusJob?.cancel()
                                                pendingFocusJob = gestureScope.launch {
                                                    delay(tapTimeout)
                                                    latestOnTapToFocus(downPos)
                                                }
                                            } else {
                                                latestOnTapToFocus(downPos)
                                            }
                                        }
                                    }
                                }
                                break
                            }

                            if (pinched) {
                                event.changes.forEach { it.consume() }
                                continue
                            }

                            val change = pressed.first()
                            val p = change.position
                            val dist = hypot(p.x - downPos.x, p.y - downPos.y)

                            if (!dragging && dist > touchSlop) {
                                dragging = true
                                pendingFocusJob?.cancel()
                                if (initialLockRect != null) {
                                    val bx = initialLockRect.left * w
                                    val by = initialLockRect.top * h
                                    val br = initialLockRect.right * w
                                    val bb = initialLockRect.bottom * h
                                    val nearHandle = hypot(downPos.x - br, downPos.y - bb) <= handleHitRadiusPx
                                    val insideBox = downPos.x in bx..br && downPos.y in by..bb
                                    dragMode = when {
                                        nearHandle -> OverlayDragMode.RESIZE_LOCKED
                                        insideBox -> OverlayDragMode.MOVE_LOCKED
                                        else -> OverlayDragMode.DRAW_NEW
                                    }
                                } else {
                                    dragMode = OverlayDragMode.DRAW_NEW
                                }
                                if (dragMode == OverlayDragMode.DRAW_NEW) {
                                    val r = NormalizedRect(
                                        left = (downPos.x / w).coerceIn(0f, 1f),
                                        top = (downPos.y / h).coerceIn(0f, 1f),
                                        right = (downPos.x / w + 0.02f).coerceIn(0f, 1f),
                                        bottom = (downPos.y / h + 0.02f).coerceIn(0f, 1f),
                                    )
                                    currentDraft = r
                                    latestOnStart(r)
                                }
                            }

                            if (dragging) {
                                change.consume()
                                when (dragMode) {
                                    OverlayDragMode.DRAW_NEW -> {
                                        val l = (min(downPos.x, p.x) / w).coerceIn(0f, 1f)
                                        val t = (min(downPos.y, p.y) / h).coerceIn(0f, 1f)
                                        val r = (max(downPos.x, p.x) / w).coerceIn(l + 0.02f, 1f)
                                        val b = (max(downPos.y, p.y) / h).coerceIn(t + 0.02f, 1f)
                                        val rect = NormalizedRect(l, t, r, b)
                                        currentDraft = rect
                                        latestOnUpdate(rect)
                                    }
                                    OverlayDragMode.MOVE_LOCKED -> {
                                        val base = initialLockRect ?: continue
                                        val dx = (p.x - downPos.x) / w
                                        val dy = (p.y - downPos.y) / h
                                        val bw = base.width
                                        val bh = base.height
                                        val nl = (base.left + dx).coerceIn(0f, (1f - bw).coerceAtLeast(0f))
                                        val nt = (base.top + dy).coerceIn(0f, (1f - bh).coerceAtLeast(0f))
                                        val moved = NormalizedRect(nl, nt, (nl + bw).coerceAtMost(1f), (nt + bh).coerceAtMost(1f))
                                        activeAdjustedRect = moved
                                        latestOnLockedAdjust(moved, false)
                                    }
                                    OverlayDragMode.RESIZE_LOCKED -> {
                                        val base = initialLockRect ?: continue
                                        val dx = (p.x - downPos.x) / w
                                        val dy = (p.y - downPos.y) / h
                                        val nr = (base.right + dx).coerceIn((base.left + minBoxSide).coerceAtMost(1f), 1f)
                                        val nb = (base.bottom + dy).coerceIn((base.top + minBoxSide).coerceAtMost(1f), 1f)
                                        val resized = NormalizedRect(base.left, base.top, nr, nb)
                                        activeAdjustedRect = resized
                                        latestOnLockedAdjust(resized, true)
                                    }
                                    OverlayDragMode.NONE -> Unit
                                }
                            }
                        }
                    }
                },
        ) {
            val w = size.width
            val h = size.height

            val activeRect: NormalizedRect? = when (trackingState) {
                is TrackingState.DrawingManual -> currentDraft ?: trackingState.draftRect
                is TrackingState.TrackedLock -> trackingState.projectedRect
                is TrackingState.AlignedReady -> trackingState.projectedRect
                else -> currentDraft
            }
            val isScanning = trackingState is TrackingState.ScanningAI
            val isDrawing = trackingState is TrackingState.DrawingManual || currentDraft != null
            val hasLockCrosshair = activeRect != null && !isDrawing

            // 1. Reactive center horizon level bar (draw-phase read from StateFlow!)
            //    Hidden behind "Finding frame..." shimmer pill and active lock '+' crosshair.
            if (!isScanning && !hasLockCrosshair) {
                val rollDegrees = latestRollProvider()
                val isLevel = abs(rollDegrees) <= levelThresholdDeg
                val levelColor = if (isLevel) ExoticSky else Color.White.copy(alpha = 0.72f)
                val refDim = min(w, h)
                val barHalf = min(w * 0.14f, refDim * 0.18f)
                val barStroke = if (isLevel) 2.2.dp.toPx() else 1.4.dp.toPx()
                val displayRoll = if (isLevel) 0f else rollDegrees.coerceIn(-25f, 25f)
                val tickOff = barHalf + min(w * 0.05f, refDim * 0.06f)
                val tickColor = if (isLevel) ExoticSky.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.48f)
                drawLine(tickColor, Offset(w * 0.5f - tickOff, h * 0.5f), Offset(w * 0.5f - tickOff - 8.dp.toPx(), h * 0.5f), 1.4.dp.toPx(), StrokeCap.Round)
                drawLine(tickColor, Offset(w * 0.5f + tickOff, h * 0.5f), Offset(w * 0.5f + tickOff + 8.dp.toPx(), h * 0.5f), 1.4.dp.toPx(), StrokeCap.Round)
                rotate(degrees = displayRoll, pivot = Offset(w * 0.5f, h * 0.5f)) {
                    drawLine(
                        color = levelColor,
                        start = Offset(w * 0.5f - barHalf, h * 0.5f),
                        end = Offset(w * 0.5f + barHalf, h * 0.5f),
                        strokeWidth = barStroke,
                        cap = StrokeCap.Round,
                    )
                }
            }

            // 2. Target box + scrim + corner brackets + resize handle + guide line + crosshair
            if (activeRect != null) {
                val isAligned = trackingState is TrackingState.AlignedReady
                val boxColor = if (isAligned) LockEmerald else ExoticSky
                val glowColor = when {
                    isAligned -> LockEmerald.copy(alpha = 0.32f)
                    isDrawing -> ExoticOrchid.copy(alpha = 0.34f)
                    else -> ExoticSky.copy(alpha = 0.30f)
                }
                val boxLeft = activeRect.left * w
                val boxTop = activeRect.top * h
                val boxW = activeRect.width * w
                val boxH = activeRect.height * h
                val cornerRad = 14.dp.toPx()
                val corner = CornerRadius(cornerRad, cornerRad)

                // Subtle darkroom scrim outside the chosen composition box
                val cutout = Path().apply {
                    addRoundRect(
                        RoundRect(
                            rect = Rect(boxLeft, boxTop, boxLeft + boxW, boxTop + boxH),
                            cornerRadius = corner,
                        ),
                    )
                }
                clipPath(cutout, clipOp = ClipOp.Difference) {
                    drawRect(Color.Black.copy(alpha = if (isDrawing) 0.28f else 0.18f))
                }

                // Soft outer glow
                drawRoundRect(
                    color = glowColor,
                    topLeft = Offset(boxLeft - 2.dp.toPx(), boxTop - 2.dp.toPx()),
                    size = Size(boxW + 4.dp.toPx(), boxH + 4.dp.toPx()),
                    cornerRadius = corner,
                    style = Stroke(width = 6.dp.toPx()),
                )
                // Crisp primary rounded border
                drawRoundRect(
                    color = boxColor,
                    topLeft = Offset(boxLeft, boxTop),
                    size = Size(boxW, boxH),
                    cornerRadius = corner,
                    style = Stroke(width = 2.4.dp.toPx()),
                )

                // Crisp corner framing brackets
                val brkLen = min(20.dp.toPx(), min(boxW, boxH) * 0.28f)
                val brkStroke = 3.2.dp.toPx()
                val brkColor = if (isAligned) LockEmerald else Color.White
                // Top-left
                drawLine(brkColor, Offset(boxLeft, boxTop + cornerRad * 0.6f), Offset(boxLeft, boxTop + brkLen), brkStroke, StrokeCap.Round)
                drawLine(brkColor, Offset(boxLeft + cornerRad * 0.6f, boxTop), Offset(boxLeft + brkLen, boxTop), brkStroke, StrokeCap.Round)
                // Top-right
                drawLine(brkColor, Offset(boxLeft + boxW - cornerRad * 0.6f, boxTop), Offset(boxLeft + boxW - brkLen, boxTop), brkStroke, StrokeCap.Round)
                drawLine(brkColor, Offset(boxLeft + boxW, boxTop + cornerRad * 0.6f), Offset(boxLeft + boxW, boxTop + brkLen), brkStroke, StrokeCap.Round)
                // Bottom-left
                drawLine(brkColor, Offset(boxLeft, boxTop + boxH - cornerRad * 0.6f), Offset(boxLeft, boxTop + boxH - brkLen), brkStroke, StrokeCap.Round)
                drawLine(brkColor, Offset(boxLeft + cornerRad * 0.6f, boxTop + boxH), Offset(boxLeft + brkLen, boxTop + boxH), brkStroke, StrokeCap.Round)
                // Bottom-right bracket + subtle resize handle
                val handleCenter = Offset(boxLeft + boxW, boxTop + boxH)
                if (isDrawing) {
                    drawCircle(color = Color.Black.copy(alpha = 0.65f), radius = 10.dp.toPx(), center = handleCenter)
                    drawCircle(color = ExoticOrchid, radius = 6.5.dp.toPx(), center = handleCenter)
                } else {
                    drawLine(brkColor, Offset(boxLeft + boxW, boxTop + boxH - cornerRad * 0.6f), Offset(boxLeft + boxW, boxTop + boxH - brkLen), brkStroke, StrokeCap.Round)
                    drawLine(brkColor, Offset(boxLeft + boxW - cornerRad * 0.6f, boxTop + boxH), Offset(boxLeft + boxW - brkLen, boxTop + boxH), brkStroke, StrokeCap.Round)
                    // Subtle post-lock resize pill dot
                    drawCircle(color = Color.Black.copy(alpha = 0.55f), radius = 7.dp.toPx(), center = handleCenter)
                    drawCircle(color = boxColor, radius = 4.dp.toPx(), center = handleCenter)
                }

                // Target center dot + center '+' aim crosshair + dashed connecting guide line
                val center = Offset(w * 0.5f, h * 0.5f)
                val targetCenter = Offset(activeRect.centerX * w, activeRect.centerY * h)

                if (!isDrawing) {
                    val padEdge = 16.dp.toPx()
                    val clampedTarget = Offset(
                        targetCenter.x.coerceIn(padEdge, w - padEdge),
                        targetCenter.y.coerceIn(padEdge, h - padEdge),
                    )
                    val targetOffScreen = clampedTarget != targetCenter
                    drawCircle(
                        color = if (targetOffScreen) ExoticOrchid else boxColor,
                        radius = if (targetOffScreen) 5.5.dp.toPx() else 4.dp.toPx(),
                        center = clampedTarget,
                    )
                    if (!isAligned) {
                        drawLine(
                            color = (if (targetOffScreen) ExoticOrchid else boxColor).copy(alpha = 0.92f),
                            start = center,
                            end = clampedTarget,
                            strokeWidth = 2.4.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 12f), 0f),
                        )
                    }
                }

                val crossHalf = 10.dp.toPx()
                val crossColor = if (isAligned) LockEmerald else boxColor
                drawLine(crossColor, Offset(center.x - crossHalf, center.y), Offset(center.x + crossHalf, center.y), 2.4.dp.toPx(), StrokeCap.Round)
                drawLine(crossColor, Offset(center.x, center.y - crossHalf), Offset(center.x, center.y + crossHalf), 2.4.dp.toPx(), StrokeCap.Round)
            }

            // 3. Crisp animated Sky Blue tap-to-focus reticle
            if (focusReticlePos != null && focusReticleProgress in 0f..0.999f) {
                val p = focusReticleProgress
                val scale = if (p < 0.25f) 1.24f - 0.96f * p else 1.0f
                val alpha = when {
                    p < 0.15f -> 0.5f + (p / 0.15f) * 0.5f
                    p < 0.65f -> 1.0f
                    else -> ((1f - p) / 0.35f).coerceIn(0f, 1f)
                }
                val boxSize = 58.dp.toPx() * scale
                val half = boxSize * 0.5f
                val topLeft = Offset(focusReticlePos.x - half, focusReticlePos.y - half)
                val color = ExoticSky.copy(alpha = alpha)
                val strokeW = 1.6.dp.toPx()
                drawRoundRect(
                    color = color,
                    topLeft = topLeft,
                    size = Size(boxSize, boxSize),
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                    style = Stroke(width = strokeW),
                )
                val tick = 6.dp.toPx()
                drawLine(color, Offset(focusReticlePos.x, topLeft.y), Offset(focusReticlePos.x, topLeft.y + tick), strokeW)
                drawLine(color, Offset(focusReticlePos.x, topLeft.y + boxSize - tick), Offset(focusReticlePos.x, topLeft.y + boxSize), strokeW)
                drawLine(color, Offset(topLeft.x, focusReticlePos.y), Offset(topLeft.x + tick, focusReticlePos.y), strokeW)
                drawLine(color, Offset(topLeft.x + boxSize - tick, focusReticlePos.y), Offset(topLeft.x + boxSize, focusReticlePos.y), strokeW)
            }
        }
}
