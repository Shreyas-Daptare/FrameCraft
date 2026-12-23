package com.framecraft.camera.ui.viewfinder

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framecraft.camera.ui.theme.DarkChrome
import com.framecraft.camera.ui.theme.ElevatedCard
import com.framecraft.camera.ui.theme.ExoticOrchid
import com.framecraft.camera.ui.theme.ExoticSky
import com.framecraft.camera.ui.theme.GlassBorder
import com.framecraft.camera.ui.theme.GlassPill
import com.framecraft.camera.ui.theme.GlassSurface
import com.framecraft.camera.ui.theme.InterFont
import com.framecraft.camera.ui.theme.JetBrainsMonoFont
import com.framecraft.camera.ui.theme.NewsreaderFont
import com.framecraft.camera.ui.theme.ObsidianBlack
import com.framecraft.camera.ui.theme.TextPrimary
import com.framecraft.camera.ui.theme.TextSecondary
import com.framecraft.camera.ui.theme.TextTertiary
import kotlin.math.abs
import kotlin.math.roundToInt

private const val ART_W = 100f
private const val ART_H = 120f

enum class PoseCategory(val label: String) {
    SOLO("Solo"),
    COUPLES("Couples"),
    FRIENDS("Friends"),
}

enum class PoseAction(val label: String) {
    STANDING("Standing"),
    SITTING("Sitting"),
    WALKING("Walking"),
    CLOSE_UP("Close-ups"),
}

data class PoseTemplate(
    val id: String,
    val title: String,
    val category: PoseCategory,
    val tip: String,
    val action: PoseAction = PoseAction.STANDING,
)

object PoseCatalog {
    val poses = listOf(
        // ─── Solo (6) ────────────────────────────────────────────────────────
        PoseTemplate(
            id = "solo_three_quarter",
            title = "Quarter Turn",
            category = PoseCategory.SOLO,
            tip = "Angle shoulders, shift back heel",
            action = PoseAction.STANDING,
        ),
        PoseTemplate(
            id = "solo_over_shoulder",
            title = "Look Back",
            category = PoseCategory.SOLO,
            tip = "Turn torso, glance into light",
            action = PoseAction.STANDING,
        ),
        PoseTemplate(
            id = "solo_seated_lean",
            title = "Forward Lean",
            category = PoseCategory.SOLO,
            tip = "Rest forearms lightly on knees",
            action = PoseAction.SITTING,
        ),
        PoseTemplate(
            id = "solo_cross_leg_seat",
            title = "Easy Perch",
            category = PoseCategory.SOLO,
            tip = "Cross ankle, lengthen spine",
            action = PoseAction.SITTING,
        ),
        PoseTemplate(
            id = "solo_stride_pause",
            title = "Mid-Stride",
            category = PoseCategory.SOLO,
            tip = "Lead with heel, let arms swing",
            action = PoseAction.WALKING,
        ),
        PoseTemplate(
            id = "solo_chin_rest",
            title = "Soft Portrait",
            category = PoseCategory.SOLO,
            tip = "Tilt crown, graze jaw gently",
            action = PoseAction.CLOSE_UP,
        ),

        // ─── Couples (6) ─────────────────────────────────────────────────────
        PoseTemplate(
            id = "couple_walking",
            title = "In Step",
            category = PoseCategory.COUPLES,
            tip = "Match stride, glance across",
            action = PoseAction.WALKING,
        ),
        PoseTemplate(
            id = "couple_shoulder_rest",
            title = "Lean In",
            category = PoseCategory.COUPLES,
            tip = "Drop shoulders, soft chin tilt",
            action = PoseAction.STANDING,
        ),
        PoseTemplate(
            id = "couple_mirror_frame",
            title = "Twin Frame",
            category = PoseCategory.COUPLES,
            tip = "Level both eyes across center",
            action = PoseAction.CLOSE_UP,
        ),
        PoseTemplate(
            id = "couple_bench_chat",
            title = "Bench Drift",
            category = PoseCategory.COUPLES,
            tip = "Angle knees inward on bench",
            action = PoseAction.SITTING,
        ),
        PoseTemplate(
            id = "couple_lead_away",
            title = "Follow Lead",
            category = PoseCategory.COUPLES,
            tip = "Half-turn back, trail one hand",
            action = PoseAction.WALKING,
        ),
        PoseTemplate(
            id = "couple_brow_close",
            title = "Quiet Close",
            category = PoseCategory.COUPLES,
            tip = "Brows near center upper third",
            action = PoseAction.CLOSE_UP,
        ),

        // ─── Friends (6) ─────────────────────────────────────────────────────
        PoseTemplate(
            id = "friends_triangle",
            title = "Peak Trio",
            category = PoseCategory.FRIENDS,
            tip = "Raise center, anchor both flanks",
            action = PoseAction.STANDING,
        ),
        PoseTemplate(
            id = "friends_huddle",
            title = "Tight Laugh",
            category = PoseCategory.FRIENDS,
            tip = "Cluster crowns close to center",
            action = PoseAction.CLOSE_UP,
        ),
        PoseTemplate(
            id = "friends_steps",
            title = "Tiered Row",
            category = PoseCategory.FRIENDS,
            tip = "High, mid, low on staggered steps",
            action = PoseAction.SITTING,
        ),
        PoseTemplate(
            id = "friends_stride_line",
            title = "Crosswalk",
            category = PoseCategory.FRIENDS,
            tip = "Offset strides across the frame",
            action = PoseAction.WALKING,
        ),
        PoseTemplate(
            id = "friends_bench_lean",
            title = "Low Bench",
            category = PoseCategory.FRIENDS,
            tip = "Center upright, flanks relaxed",
            action = PoseAction.SITTING,
        ),
        PoseTemplate(
            id = "friends_casual_lean",
            title = "Lean Trio",
            category = PoseCategory.FRIENDS,
            tip = "Angle outer shoulders inward",
            action = PoseAction.STANDING,
        ),
    )
}

@Composable
fun PoseSilhouetteCanvas(
    pose: PoseTemplate,
    tint: Color,
    modifier: Modifier = Modifier,
    mirrored: Boolean = false,
) {
    Canvas(modifier = modifier.clipToBounds()) {
        val art = buildPoseArtwork(pose.id)
        val scale = minOf(size.width / ART_W, size.height / ART_H)
        val originX = (size.width - ART_W * scale) * 0.5f
        val originY = (size.height - ART_H * scale) * 0.5f
        val baseStrokePx = (scale * 1.48f).coerceIn(1.2.dp.toPx(), 2.8.dp.toPx())

        withTransform({
            if (mirrored) {
                scale(scaleX = -1f, scaleY = 1f, pivot = Offset(size.width * 0.5f, size.height * 0.5f))
            }
        }) {
            drawPoseProps(art.props, tint, originX, originY, scale, baseStrokePx)
            art.figures.forEach { figure ->
                drawEditorialFigure(figure, tint, originX, originY, scale, baseStrokePx)
            }
        }
    }
}

/**
 * Self-contained interactive pose overlay supporting pinch-to-scale, drag-to-reposition
 * (when [isAdjustMode] is active so single-finger box drawing on the viewfinder is never hijacked),
 * and horizontal flip ([mirrored]).
 */
@Composable
fun PoseGuideOverlay(
    poseTemplate: PoseTemplate?,
    poseBitmap: Bitmap?,
    opacity: Float,
    modifier: Modifier = Modifier,
    mirrored: Boolean = false,
    scale: Float = 1f,
    offset: Offset = Offset.Zero,
    isAdjustMode: Boolean = false,
    onTransformChange: ((scale: Float, offset: Offset) -> Unit)? = null,
    onResetTransform: (() -> Unit)? = null,
) {
    if (poseTemplate == null && poseBitmap == null) return

    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var internalScale by remember(poseTemplate?.id, poseBitmap) { mutableFloatStateOf(scale) }
    var internalOffset by remember(poseTemplate?.id, poseBitmap) { mutableStateOf(offset) }

    LaunchedEffect(scale, offset, onTransformChange) {
        if (onTransformChange != null) {
            internalScale = scale
            internalOffset = offset
        }
    }

    val currentScale by androidx.compose.runtime.rememberUpdatedState(scale)
    val currentOffset by androidx.compose.runtime.rememberUpdatedState(offset)
    val currentOnTransformChange by androidx.compose.runtime.rememberUpdatedState(onTransformChange)
    val currentOnResetTransform by androidx.compose.runtime.rememberUpdatedState(onResetTransform)

    val interactiveModifier = if (isAdjustMode) {
        Modifier
            .pointerInput(poseTemplate?.id, poseBitmap, containerSize) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val baseScale = if (currentOnTransformChange != null) currentScale else internalScale
                    val baseOffset = if (currentOnTransformChange != null) currentOffset else internalOffset
                    val nextScale = (baseScale * zoom).coerceIn(0.45f, 2.6f)
                    val maxDx = containerSize.width * 0.45f
                    val maxDy = containerSize.height * 0.45f
                    val nextOffset = Offset(
                        x = (baseOffset.x + pan.x).coerceIn(-maxDx, maxDx),
                        y = (baseOffset.y + pan.y).coerceIn(-maxDy, maxDy),
                    )
                    val callback = currentOnTransformChange
                    if (callback != null) {
                        callback(nextScale, nextOffset)
                    } else {
                        internalScale = nextScale
                        internalOffset = nextOffset
                    }
                }
            }
            .pointerInput(poseTemplate?.id, poseBitmap) {
                detectTapGestures(
                    onDoubleTap = {
                        val resetCb = currentOnResetTransform
                        val transformCb = currentOnTransformChange
                        if (resetCb != null) {
                            resetCb()
                        } else if (transformCb != null) {
                            transformCb(1f, Offset.Zero)
                        } else {
                            internalScale = 1f
                            internalOffset = Offset.Zero
                        }
                    },
                )
            }
    } else {
        Modifier
    }

    val effectiveScale = if (onTransformChange != null) scale else internalScale
    val effectiveOffset = if (onTransformChange != null) offset else internalOffset

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { containerSize = it }
            .then(interactiveModifier),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = (if (mirrored) -1f else 1f) * effectiveScale
                    scaleY = effectiveScale
                    translationX = effectiveOffset.x
                    translationY = effectiveOffset.y
                }
                .alpha(opacity.coerceIn(0.08f, 0.92f)),
            contentAlignment = Alignment.Center,
        ) {
            if (poseBitmap != null) {
                Image(
                    bitmap = poseBitmap.asImageBitmap(),
                    contentDescription = "Pose reference overlay",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (poseTemplate != null) {
                PoseSilhouetteCanvas(
                    pose = poseTemplate,
                    tint = Color.White,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 24.dp, end = 24.dp, top = 40.dp, bottom = 92.dp),
                )
            }
        }

        if (isAdjustMode) {
            val dash = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp)
                    .drawBehind {
                        drawRoundRect(
                            color = ExoticSky.copy(alpha = 0.72f),
                            cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                            style = Stroke(width = 1.25.dp.toPx(), pathEffect = dash),
                        )
                    },
            ) {
                Text(
                    text = "Pinch & drag pose · Double-tap to reset",
                    fontFamily = InterFont,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                        .clip(CircleShape)
                        .background(ObsidianBlack.copy(alpha = 0.68f))
                        .border(1.dp, ExoticSky.copy(alpha = 0.45f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }
    }
}

/**
 * Slim glass pose control strip with Move/Adjust toggle, horizontal Mirror toggle,
 * compact custom opacity slider, optional Reset, and Clear button.
 */
@Composable
fun PoseOverlayControlBar(
    title: String,
    opacity: Float,
    onOpacityChange: (Float) -> Unit,
    mirrored: Boolean,
    onToggleMirror: () -> Unit,
    isAdjustMode: Boolean,
    onToggleAdjustMode: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    isTransformed: Boolean = false,
    onResetTransform: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xC20D0D12))
            .border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title.uppercase(),
                fontFamily = JetBrainsMonoFont,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.7.sp,
                color = ExoticOrchid,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OverlayActionPill(
                    label = if (isAdjustMode) "Done" else "Move",
                    icon = Icons.Rounded.OpenWith,
                    active = isAdjustMode,
                    accent = ExoticSky,
                    onClick = onToggleAdjustMode,
                )
                OverlayActionPill(
                    label = "Mirror",
                    icon = Icons.Rounded.Flip,
                    active = mirrored,
                    accent = ExoticOrchid,
                    onClick = onToggleMirror,
                )
                if (isTransformed && onResetTransform != null) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(GlassPill)
                            .border(1.dp, GlassBorder, CircleShape)
                            .clickable(onClick = onResetTransform),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = "Reset pose transform",
                            tint = TextSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(GlassPill)
                        .border(1.dp, GlassBorder, CircleShape)
                        .clickable(onClick = onClear),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear pose overlay",
                        tint = TextSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Opacity,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(14.dp),
            )
            FrameCraftGlassSlider(
                value = opacity,
                onValueChange = onOpacityChange,
                valueRange = 0.12f..0.85f,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${(opacity.coerceIn(0f, 1f) * 100f).roundToInt()}%",
                fontFamily = JetBrainsMonoFont,
                fontSize = 10.sp,
                color = TextSecondary,
                textAlign = TextAlign.End,
                modifier = Modifier.width(30.dp),
            )
        }
    }
}

@Composable
private fun OverlayActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(26.dp)
            .clip(CircleShape)
            .background(if (active) accent.copy(alpha = 0.22f) else GlassPill)
            .border(
                width = 1.dp,
                color = if (active) accent.copy(alpha = 0.78f) else GlassBorder,
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) accent else TextSecondary,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = label,
            fontFamily = InterFont,
            fontSize = 10.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = if (active) TextPrimary else TextSecondary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Slim hairline glass slider matching FrameCraft's dark obsidian aesthetic
 * (hairline track, Sky→Orchid active gradient, crisp glowing thumb).
 */
@Composable
fun FrameCraftGlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    label: String = "Pose overlay opacity",
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val clamped = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val fraction = ((clamped - valueRange.start) / span).coerceIn(0f, 1f)
    var trackWidthPx by remember { mutableFloatStateOf(1f) }

    fun updateAt(xPx: Float) {
        val f = (xPx / trackWidthPx).coerceIn(0f, 1f)
        onValueChange(valueRange.start + f * span)
    }

    Box(
        modifier = modifier
            .height(24.dp)
            .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1).toFloat() }
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(clamped, valueRange)
            }
            .pointerInput(valueRange) {
                detectTapGestures { offset -> updateAt(offset.x) }
            }
            .pointerInput(valueRange) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    updateAt(change.position.x)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cy = size.height * 0.5f
            val pad = 7.dp.toPx()
            val usableW = (size.width - pad * 2f).coerceAtLeast(1f)
            val thumbX = pad + usableW * fraction
            val trackH = 2.5.dp.toPx()

            drawLine(
                color = Color.White.copy(alpha = 0.20f),
                start = Offset(pad, cy),
                end = Offset(pad + usableW, cy),
                strokeWidth = trackH,
                cap = StrokeCap.Round,
            )
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(ExoticSky, ExoticOrchid),
                    startX = pad,
                    endX = pad + usableW,
                ),
                start = Offset(pad, cy),
                end = Offset(thumbX, cy),
                strokeWidth = trackH,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = ExoticOrchid.copy(alpha = 0.26f),
                radius = 9.dp.toPx(),
                center = Offset(thumbX, cy),
            )
            drawCircle(
                color = ObsidianBlack,
                radius = 6.dp.toPx(),
                center = Offset(thumbX, cy),
            )
            drawCircle(
                color = TextPrimary,
                radius = 4.6.dp.toPx(),
                center = Offset(thumbX, cy),
            )
            drawCircle(
                color = ExoticOrchid,
                radius = 2.dp.toPx(),
                center = Offset(thumbX, cy),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PoseGuideSheet(
    activePoseId: String?,
    onSelectPose: (PoseTemplate) -> Unit,
    onCopyFromGallery: () -> Unit,
    onClearPose: () -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedCategory by remember { mutableStateOf(PoseCategory.SOLO) }
    var selectedAction by remember { mutableStateOf<PoseAction?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val maxGridHeight = if (isLandscape) {
        (configuration.screenHeightDp * 0.65f).dp.coerceIn(180.dp, 360.dp)
    } else {
        (configuration.screenHeightDp * 0.56f).dp.coerceIn(240.dp, 460.dp)
    }
    val cutoutHorizontal = WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal).asPaddingValues()

    val filteredPoses = remember(selectedCategory, selectedAction) {
        PoseCatalog.poses.filter { pose ->
            pose.category == selectedCategory && (selectedAction == null || pose.action == selectedAction)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = if (isLandscape) 860.dp else BottomSheetDefaults.SheetMaxWidth,
        containerColor = DarkChrome,
        contentColor = TextPrimary,
        dragHandle = {
            Spacer(
                Modifier
                    .padding(top = if (isLandscape) 8.dp else 12.dp, bottom = if (isLandscape) 4.dp else 8.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(GlassBorder),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(cutoutHorizontal)
                .padding(horizontal = 16.dp)
                .padding(bottom = if (isLandscape) 8.dp else 12.dp),
        ) {
            if (isLandscape) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = "Pose guide",
                            fontFamily = NewsreaderFont,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary,
                            maxLines = 1,
                        )
                        Text(
                            text = "${filteredPoses.size} poses",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .width(248.dp)
                            .clip(CircleShape)
                            .background(GlassSurface)
                            .border(1.dp, GlassBorder, CircleShape)
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        PoseCategory.entries.forEach { category ->
                            val selected = category == selectedCategory
                            Text(
                                text = category.label,
                                fontFamily = InterFont,
                                color = if (selected) TextPrimary else TextSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(if (selected) ExoticSky.copy(alpha = 0.20f) else Color.Transparent)
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) ExoticSky.copy(alpha = 0.72f) else Color.Transparent,
                                        shape = CircleShape,
                                    )
                                    .clickable { selectedCategory = category }
                                    .padding(vertical = 5.dp),
                            )
                        }
                    }

                    if (activePoseId != null) {
                        Text(
                            text = "Clear",
                            fontFamily = InterFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ExoticOrchid,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(ExoticOrchid.copy(alpha = 0.14f))
                                .border(1.dp, ExoticOrchid.copy(alpha = 0.45f), CircleShape)
                                .clickable(onClick = onClearPose)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pose guide",
                            fontFamily = NewsreaderFont,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary,
                        )
                        Text(
                            text = "Editorial framing silhouettes · ${filteredPoses.size} poses",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    if (activePoseId != null) {
                        Text(
                            text = "Clear",
                            fontFamily = InterFont,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ExoticOrchid,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(ExoticOrchid.copy(alpha = 0.14f))
                                .border(1.dp, ExoticOrchid.copy(alpha = 0.45f), CircleShape)
                                .clickable(onClick = onClearPose)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Primary Category Segmented Tabs: Solo | Couples | Friends
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(GlassSurface)
                        .border(1.dp, GlassBorder, CircleShape)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PoseCategory.entries.forEach { category ->
                        val selected = category == selectedCategory
                        Text(
                            text = category.label,
                            fontFamily = InterFont,
                            color = if (selected) TextPrimary else TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(if (selected) ExoticSky.copy(alpha = 0.20f) else Color.Transparent)
                                .border(
                                    width = 1.dp,
                                    color = if (selected) ExoticSky.copy(alpha = 0.72f) else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable { selectedCategory = category }
                                .padding(vertical = 8.dp),
                        )
                    }
                }
            }

            // Secondary Action-Tag Chips: All | Standing | Sitting | Walking | Close-ups
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(top = if (isLandscape) 7.dp else 10.dp, bottom = if (isLandscape) 8.dp else 12.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                ActionFilterChip(
                    label = "All",
                    selected = selectedAction == null,
                    compact = isLandscape,
                    onClick = { selectedAction = null },
                )
                PoseAction.entries.forEach { action ->
                    ActionFilterChip(
                        label = action.label,
                        selected = selectedAction == action,
                        compact = isLandscape,
                        onClick = { selectedAction = action },
                    )
                }
            }

            // Scrollable grid (5 cols in landscape, 3 cols in portrait) with "Copy a Photo" as Tile 1
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (isLandscape) 5 else 3),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxGridHeight),
                horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 8.dp else 9.dp),
                verticalArrangement = Arrangement.spacedBy(if (isLandscape) 8.dp else 9.dp),
                contentPadding = PaddingValues(bottom = if (isLandscape) 10.dp else 16.dp),
            ) {
                item(key = "copy_a_photo_tile") {
                    CopyPhotoGridTile(
                        aspectRatio = if (isLandscape) 0.78f else 0.68f,
                        onClick = onCopyFromGallery,
                    )
                }

                items(
                    items = filteredPoses,
                    key = { it.id },
                ) { pose ->
                    PoseGridTile(
                        pose = pose,
                        selected = pose.id == activePoseId,
                        aspectRatio = if (isLandscape) 0.78f else 0.68f,
                        onClick = { onSelectPose(pose) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionFilterChip(
    label: String,
    selected: Boolean,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        fontFamily = InterFont,
        fontSize = 11.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        color = if (selected) TextPrimary else TextSecondary,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) ExoticOrchid.copy(alpha = 0.16f) else GlassPill)
            .border(
                width = 1.dp,
                color = if (selected) ExoticOrchid.copy(alpha = 0.65f) else GlassBorder,
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = if (compact) 5.dp else 7.dp),
    )
}

@Composable
private fun CopyPhotoGridTile(
    aspectRatio: Float = 0.68f,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val dash = remember { PathEffect.dashPathEffect(floatArrayOf(11f, 7f), 0f) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .clip(shape)
            .background(GlassSurface.copy(alpha = 0.9f))
            .drawBehind {
                drawRoundRect(
                    color = ExoticSky.copy(alpha = 0.48f),
                    cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx()),
                    style = Stroke(width = 1.25.dp.toPx(), pathEffect = dash),
                )
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(ExoticSky.copy(alpha = 0.14f))
                .border(1.dp, ExoticSky.copy(alpha = 0.36f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.AddPhotoAlternate,
                contentDescription = "Copy a Photo",
                tint = ExoticSky,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Copy a\nPhoto",
            fontFamily = InterFont,
            color = TextPrimary,
            fontSize = 11.5.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
        Text(
            text = "Import ref",
            fontFamily = InterFont,
            color = TextSecondary,
            fontSize = 9.sp,
            lineHeight = 11.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun PoseGridTile(
    pose: PoseTemplate,
    selected: Boolean,
    aspectRatio: Float = 0.68f,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val accent = if (selected) ExoticOrchid else ExoticSky
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .clip(shape)
            .background(if (selected) ElevatedCard else GlassSurface)
            .border(
                width = if (selected) 1.4.dp else 1.dp,
                color = if (selected) ExoticOrchid.copy(alpha = 0.85f) else GlassBorder,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PoseSilhouetteCanvas(
            pose = pose,
            tint = accent,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        )
        Text(
            text = pose.title,
            fontFamily = InterFont,
            color = TextPrimary,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 5.dp),
        )
        Text(
            text = pose.action.label,
            fontFamily = JetBrainsMonoFont,
            color = if (selected) ExoticOrchid.copy(alpha = 0.9f) else TextTertiary,
            fontSize = 8.5.sp,
            letterSpacing = 0.3.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

// ─── Editorial Vector Silhouette Engine ──────────────────────────────────────

private data class LimbCurve(
    val start: Offset,
    val joint: Offset,
    val end: Offset,
    val widthUnits: Float = 2.2f,
    val isFront: Boolean = true,
    val handRadius: Float = 1.6f,
    val footTip: Offset? = null,
)

private data class EditorialFigure(
    val headCenter: Offset,
    val headRx: Float,
    val headRy: Float,
    val headTiltDeg: Float = 0f,
    val headLookX: Float = 0f,
    val neckWidth: Float = 2.4f,
    val leftShoulder: Offset,
    val rightShoulder: Offset,
    val leftWaist: Offset,
    val rightWaist: Offset,
    val leftHip: Offset,
    val rightHip: Offset,
    val torsoCenterBias: Float = 0f,
    val isCroppedBottom: Boolean = false,
    val leftArm: LimbCurve? = null,
    val rightArm: LimbCurve? = null,
    val leftLeg: LimbCurve? = null,
    val rightLeg: LimbCurve? = null,
    val fillAlpha: Float = 0.10f,
    val strokeScale: Float = 1f,
)

private sealed interface PoseProp {
    data class Bench(val x1: Float, val x2: Float, val y: Float, val legDrop: Float = 28f) : PoseProp
    data class Step(val x1: Float, val x2: Float, val y: Float, val drop: Float = 14f) : PoseProp
    data class Ground(val x1: Float, val x2: Float, val y: Float) : PoseProp
    data object PortraitTicks : PoseProp
}

private data class PoseArtwork(
    val figures: List<EditorialFigure>,
    val props: List<PoseProp> = emptyList(),
)

private fun DrawScope.drawPoseProps(
    props: List<PoseProp>,
    tint: Color,
    originX: Float,
    originY: Float,
    scale: Float,
    baseStrokePx: Float,
) {
    fun pt(x: Float, y: Float) = Offset(originX + x * scale, originY + y * scale)
    val hairline = (baseStrokePx * 0.52f).coerceAtLeast(0.8.dp.toPx())
    val dash = PathEffect.dashPathEffect(floatArrayOf(scale * 3.5f, scale * 2.8f), 0f)

    props.forEach { prop ->
        when (prop) {
            is PoseProp.Bench -> {
                drawLine(tint.copy(alpha = 0.30f), pt(prop.x1, prop.y), pt(prop.x2, prop.y), hairline, StrokeCap.Round)
                drawLine(tint.copy(alpha = 0.18f), pt(prop.x1 + 5f, prop.y), pt(prop.x1 + 5f, prop.y + prop.legDrop), hairline, StrokeCap.Round)
                drawLine(tint.copy(alpha = 0.18f), pt(prop.x2 - 5f, prop.y), pt(prop.x2 - 5f, prop.y + prop.legDrop), hairline, StrokeCap.Round)
            }
            is PoseProp.Step -> {
                val p = Path().apply {
                    val a = pt(prop.x1, prop.y)
                    val b = pt(prop.x2, prop.y)
                    val c = pt(prop.x2, prop.y + prop.drop)
                    moveTo(a.x, a.y)
                    lineTo(b.x, b.y)
                    lineTo(c.x, c.y)
                }
                drawPath(p, tint.copy(alpha = 0.28f), style = Stroke(hairline, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            is PoseProp.Ground -> {
                drawLine(
                    color = tint.copy(alpha = 0.20f),
                    start = pt(prop.x1, prop.y),
                    end = pt(prop.x2, prop.y),
                    strokeWidth = hairline,
                    cap = StrokeCap.Round,
                    pathEffect = dash,
                )
            }
            PoseProp.PortraitTicks -> {
                val c = tint.copy(alpha = 0.24f)
                val len = 6f
                // Top-left & top-right minimal framing corner ticks
                drawLine(c, pt(9f, 16f), pt(9f + len, 16f), hairline, StrokeCap.Round)
                drawLine(c, pt(9f, 16f), pt(9f, 16f + len), hairline, StrokeCap.Round)
                drawLine(c, pt(91f, 16f), pt(91f - len, 16f), hairline, StrokeCap.Round)
                drawLine(c, pt(91f, 16f), pt(91f, 16f + len), hairline, StrokeCap.Round)
            }
        }
    }
}

private fun DrawScope.drawEditorialFigure(
    f: EditorialFigure,
    tint: Color,
    originX: Float,
    originY: Float,
    scale: Float,
    baseStrokePx: Float,
) {
    fun pt(p: Offset) = Offset(originX + p.x * scale, originY + p.y * scale)
    fun pt(x: Float, y: Float) = Offset(originX + x * scale, originY + y * scale)

    val strokeW = (baseStrokePx * f.strokeScale).coerceAtLeast(1.1.dp.toPx())
    val crispStroke = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val detailStroke = Stroke(width = strokeW * 0.55f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val backTint = tint.copy(alpha = tint.alpha * 0.72f)

    fun drawLimb(limb: LimbCurve, isLeg: Boolean) {
        val start = pt(limb.start)
        val joint = pt(limb.joint)
        val end = pt(limb.end)
        val c = if (limb.isFront) tint else backTint
        val ribbonAlpha = if (limb.isFront) f.fillAlpha * 0.9f else f.fillAlpha * 0.5f

        val path = Path().apply {
            moveTo(start.x, start.y)
            // Control point biased slightly beyond joint to keep elbows/knees organic and flowing
            val ctrlX = joint.x + (joint.x - (start.x + end.x) * 0.5f) * 0.35f
            val ctrlY = joint.y + (joint.y - (start.y + end.y) * 0.5f) * 0.35f
            quadraticTo(ctrlX, ctrlY, end.x, end.y)
        }
        drawPath(
            path = path,
            color = c.copy(alpha = ribbonAlpha),
            style = Stroke(width = (limb.widthUnits * scale).coerceAtLeast(strokeW * 1.9f), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawPath(path = path, color = c, style = crispStroke)

        if (isLeg && limb.footTip != null) {
            val tip = pt(limb.footTip)
            drawLine(c, end, tip, strokeWidth = strokeW, cap = StrokeCap.Round)
        } else if (!isLeg && limb.handRadius > 0f) {
            val r = (limb.handRadius * 0.85f * scale).coerceAtLeast(strokeW * 0.55f)
            drawCircle(c.copy(alpha = f.fillAlpha * 2.1f), radius = r, center = end)
            drawCircle(c.copy(alpha = c.alpha * 0.85f), radius = r, center = end, style = detailStroke)
        }
    }

    // 1. Back limbs first for clean layered depth
    f.leftLeg?.takeIf { !it.isFront }?.let { drawLimb(it, isLeg = true) }
    f.rightLeg?.takeIf { !it.isFront }?.let { drawLimb(it, isLeg = true) }
    f.leftArm?.takeIf { !it.isFront }?.let { drawLimb(it, isLeg = false) }
    f.rightArm?.takeIf { !it.isFront }?.let { drawLimb(it, isLeg = false) }

    // 2. Smooth organic torso + flowing neck/trapezius silhouette (no boxy corners)
    val ls = pt(f.leftShoulder)
    val rs = pt(f.rightShoulder)
    val lw = pt(f.leftWaist)
    val rw = pt(f.rightWaist)
    val lh = pt(f.leftHip)
    val rh = pt(f.rightHip)
    val shoulderMid = Offset((ls.x + rs.x) * 0.5f, (ls.y + rs.y) * 0.5f)
    val neckBaseY = shoulderMid.y - (f.neckWidth * 0.65f * scale)
    val neckLeftX = shoulderMid.x - f.neckWidth * 1.05f * scale
    val neckRightX = shoulderMid.x + f.neckWidth * 1.05f * scale
    val neckTop = pt(
        f.headCenter.x,
        f.headCenter.y + f.headRy * 0.78f,
    )
    val neckTopLeftX = neckTop.x - f.neckWidth * 0.76f * scale
    val neckTopRightX = neckTop.x + f.neckWidth * 0.76f * scale

    val lhSoft = Offset(lh.x + 0.6f * scale, lh.y)
    val rhSoft = Offset(rh.x - 0.6f * scale, rh.y)
    val lsSoft = Offset(ls.x + 0.9f * scale, ls.y + 0.9f * scale)
    val rsSoft = Offset(rs.x - 0.9f * scale, rs.y + 0.9f * scale)

    val torsoFill = Path().apply {
        moveTo(neckTopLeftX, neckTop.y)
        quadraticTo(
            (neckLeftX + neckTopLeftX) * 0.5f + 0.4f * scale,
            (neckBaseY + neckTop.y) * 0.52f,
            neckLeftX,
            neckBaseY,
        )
        cubicTo(
            neckLeftX - (neckLeftX - lsSoft.x) * 0.28f,
            neckBaseY + (lsSoft.y - neckBaseY) * 0.55f,
            lsSoft.x + (neckLeftX - lsSoft.x) * 0.30f,
            lsSoft.y - (lsSoft.y - neckBaseY) * 0.14f,
            lsSoft.x,
            lsSoft.y,
        )
        cubicTo(
            lsSoft.x - 0.6f * scale,
            (lsSoft.y + lw.y) * 0.46f,
            lw.x - 0.3f * scale,
            (lsSoft.y + lw.y) * 0.72f,
            lw.x,
            lw.y,
        )
        cubicTo(
            lw.x + 0.3f * scale,
            (lw.y + lhSoft.y) * 0.38f,
            lhSoft.x - 0.5f * scale,
            (lw.y + lhSoft.y) * 0.68f,
            lhSoft.x,
            lhSoft.y,
        )
        if (!f.isCroppedBottom) {
            cubicTo(
                lhSoft.x + (rhSoft.x - lhSoft.x) * 0.22f,
                lhSoft.y + 2.6f * scale,
                rhSoft.x - (rhSoft.x - lhSoft.x) * 0.22f,
                rhSoft.y + 2.6f * scale,
                rhSoft.x,
                rhSoft.y,
            )
        } else {
            lineTo(rhSoft.x, rhSoft.y)
        }
        cubicTo(
            rhSoft.x + 0.5f * scale,
            (rw.y + rhSoft.y) * 0.68f,
            rw.x - 0.3f * scale,
            (rw.y + rhSoft.y) * 0.38f,
            rw.x,
            rw.y,
        )
        cubicTo(
            rw.x + 0.3f * scale,
            (rsSoft.y + rw.y) * 0.72f,
            rsSoft.x + 0.6f * scale,
            (rsSoft.y + rw.y) * 0.46f,
            rsSoft.x,
            rsSoft.y,
        )
        cubicTo(
            rsSoft.x - (rsSoft.x - neckRightX) * 0.30f,
            rsSoft.y - (rsSoft.y - neckBaseY) * 0.14f,
            neckRightX + (rsSoft.x - neckRightX) * 0.28f,
            neckBaseY + (rsSoft.y - neckBaseY) * 0.55f,
            neckRightX,
            neckBaseY,
        )
        quadraticTo(
            (neckRightX + neckTopRightX) * 0.5f - 0.4f * scale,
            (neckBaseY + neckTop.y) * 0.52f,
            neckTopRightX,
            neckTop.y,
        )
        close()
    }
    drawPath(torsoFill, tint.copy(alpha = f.fillAlpha))

    // Continuous outer neck + shoulder + torso contour (seamless flowing lines, open bottom on close-ups)
    val leftContour = Path().apply {
        moveTo(neckTopLeftX, neckTop.y)
        quadraticTo(
            (neckLeftX + neckTopLeftX) * 0.5f + 0.4f * scale,
            (neckBaseY + neckTop.y) * 0.52f,
            neckLeftX,
            neckBaseY,
        )
        cubicTo(
            neckLeftX - (neckLeftX - lsSoft.x) * 0.28f,
            neckBaseY + (lsSoft.y - neckBaseY) * 0.55f,
            lsSoft.x + (neckLeftX - lsSoft.x) * 0.30f,
            lsSoft.y - (lsSoft.y - neckBaseY) * 0.14f,
            lsSoft.x,
            lsSoft.y,
        )
        cubicTo(
            lsSoft.x - 0.6f * scale,
            (lsSoft.y + lw.y) * 0.46f,
            lw.x - 0.3f * scale,
            (lsSoft.y + lw.y) * 0.72f,
            lw.x,
            lw.y,
        )
        cubicTo(
            lw.x + 0.3f * scale,
            (lw.y + lhSoft.y) * 0.38f,
            lhSoft.x - 0.5f * scale,
            (lw.y + lhSoft.y) * 0.68f,
            lhSoft.x,
            lhSoft.y,
        )
    }
    val rightContour = Path().apply {
        moveTo(neckTopRightX, neckTop.y)
        quadraticTo(
            (neckRightX + neckTopRightX) * 0.5f - 0.4f * scale,
            (neckBaseY + neckTop.y) * 0.52f,
            neckRightX,
            neckBaseY,
        )
        cubicTo(
            neckRightX + (rsSoft.x - neckRightX) * 0.28f,
            neckBaseY + (rsSoft.y - neckBaseY) * 0.55f,
            rsSoft.x - (rsSoft.x - neckRightX) * 0.30f,
            rsSoft.y - (rsSoft.y - neckBaseY) * 0.14f,
            rsSoft.x,
            rsSoft.y,
        )
        cubicTo(
            rsSoft.x + 0.6f * scale,
            (rsSoft.y + rw.y) * 0.46f,
            rw.x + 0.3f * scale,
            (rsSoft.y + rw.y) * 0.72f,
            rw.x,
            rw.y,
        )
        cubicTo(
            rw.x - 0.3f * scale,
            (rw.y + rhSoft.y) * 0.38f,
            rhSoft.x + 0.5f * scale,
            (rw.y + rhSoft.y) * 0.68f,
            rhSoft.x,
            rhSoft.y,
        )
    }
    drawPath(leftContour, tint, style = crispStroke)
    drawPath(rightContour, tint, style = crispStroke)
    if (!f.isCroppedBottom) {
        val pelvis = Path().apply {
            moveTo(lhSoft.x, lhSoft.y)
            cubicTo(
                lhSoft.x + (rhSoft.x - lhSoft.x) * 0.22f,
                lhSoft.y + 2.6f * scale,
                rhSoft.x - (rhSoft.x - lhSoft.x) * 0.22f,
                rhSoft.y + 2.6f * scale,
                rhSoft.x,
                rhSoft.y,
            )
        }
        drawPath(pelvis, tint, style = crispStroke)
    } else {
        // Soft delicate collarbone dip on close-ups
        val collar = Path().apply {
            moveTo(neckLeftX - (neckLeftX - lsSoft.x) * 0.18f, neckBaseY + 2.5f * scale)
            quadraticTo(shoulderMid.x, neckBaseY + 5.0f * scale, neckRightX + (rsSoft.x - neckRightX) * 0.18f, neckBaseY + 2.2f * scale)
        }
        drawPath(collar, tint.copy(alpha = 0.28f), style = detailStroke)
    }

    // Subtle editorial torso orientation line (reads 3/4 turn instantly)
    if (abs(f.torsoCenterBias) > 0.05f || f.isCroppedBottom) {
        val midTop = Offset(shoulderMid.x + f.torsoCenterBias * 5.2f * scale, neckBaseY + 2.2f * scale)
        val midWaist = Offset((lw.x + rw.x) * 0.5f + f.torsoCenterBias * 6.0f * scale, (lw.y + rw.y) * 0.5f)
        val midBot = Offset((lhSoft.x + rhSoft.x) * 0.5f + f.torsoCenterBias * 4.4f * scale, (lhSoft.y + rhSoft.y) * 0.5f - 2.5f * scale)
        val centerLine = Path().apply {
            moveTo(midTop.x, midTop.y)
            quadraticTo(midWaist.x, midWaist.y, midBot.x, midBot.y)
        }
        drawPath(centerLine, tint.copy(alpha = 0.24f), style = detailStroke)
    }

    // 3. Soft balanced editorial oval head with subtle directional look curve
    val hc = pt(f.headCenter)
    val rx = f.headRx * scale
    val ry = f.headRy * scale
    withTransform({
        rotate(degrees = f.headTiltDeg, pivot = hc)
    }) {
        val headPath = Path().apply {
            moveTo(hc.x, hc.y - ry)
            cubicTo(hc.x + rx * 0.96f, hc.y - ry, hc.x + rx * 1.02f, hc.y - ry * 0.22f, hc.x + rx * 0.96f, hc.y + ry * 0.22f)
            cubicTo(hc.x + rx * 0.88f, hc.y + ry * 0.72f, hc.x + rx * 0.50f, hc.y + ry, hc.x, hc.y + ry)
            cubicTo(hc.x - rx * 0.50f, hc.y + ry, hc.x - rx * 0.88f, hc.y + ry * 0.72f, hc.x - rx * 0.96f, hc.y + ry * 0.22f)
            cubicTo(hc.x - rx * 1.02f, hc.y - ry * 0.22f, hc.x - rx * 0.96f, hc.y - ry, hc.x, hc.y - ry)
            close()
        }
        drawPath(headPath, tint.copy(alpha = f.fillAlpha * 1.35f))
        drawPath(headPath, tint, style = crispStroke)

        // Minimalist face-direction meridian (no eyes/mouth — clean gender-neutral editorial cue)
        if (abs(f.headLookX) > 0.05f) {
            val shift = f.headLookX.coerceIn(-0.75f, 0.75f) * rx
            val browY = hc.y - ry * 0.08f
            val axis = Path().apply {
                moveTo(hc.x + shift * 0.65f, hc.y - ry * 0.68f)
                quadraticTo(hc.x + shift * 1.08f, browY, hc.x + shift * 0.72f, hc.y + ry * 0.72f)
            }
            drawPath(axis, tint.copy(alpha = 0.26f), style = detailStroke)
            val eyeLine = Path().apply {
                val ex = hc.x + shift * 0.86f
                moveTo(ex - rx * 0.36f, browY)
                quadraticTo(ex, browY + ry * 0.06f, ex + rx * 0.36f, browY)
            }
            drawPath(eyeLine, tint.copy(alpha = 0.22f), style = detailStroke)
        }
    }

    // 4. Foreground limbs last so arms overlapping torsos/shoulders read sharply
    f.leftLeg?.takeIf { it.isFront }?.let { drawLimb(it, isLeg = true) }
    f.rightLeg?.takeIf { it.isFront }?.let { drawLimb(it, isLeg = true) }
    f.leftArm?.takeIf { it.isFront }?.let { drawLimb(it, isLeg = false) }
    f.rightArm?.takeIf { it.isFront }?.let { drawLimb(it, isLeg = false) }
}

private fun buildPoseArtwork(poseId: String): PoseArtwork = when (poseId) {
    // ─── SOLO ────────────────────────────────────────────────────────────────
    "solo_three_quarter" -> PoseArtwork(
        props = listOf(PoseProp.Ground(24f, 76f, 111f)),
        figures = listOf(
            EditorialFigure(
                headCenter = Offset(49f, 17f), headRx = 5.3f, headRy = 6.7f, headTiltDeg = -4f, headLookX = 0.38f,
                leftShoulder = Offset(38f, 30f), rightShoulder = Offset(60f, 32f),
                leftWaist = Offset(42f, 46f), rightWaist = Offset(57f, 46.5f),
                leftHip = Offset(39f, 58f), rightHip = Offset(60f, 57f),
                torsoCenterBias = 0.28f,
                leftArm = LimbCurve(Offset(38f, 30f), Offset(29f, 46f), Offset(40f, 55f), isFront = true),
                rightArm = LimbCurve(Offset(60f, 32f), Offset(65f, 49f), Offset(62f, 65f), isFront = false),
                leftLeg = LimbCurve(Offset(43f, 58f), Offset(44f, 83f), Offset(44f, 108f), widthUnits = 3.0f, footTip = Offset(49f, 109.5f)),
                rightLeg = LimbCurve(Offset(56f, 57f), Offset(62f, 81f), Offset(59f, 106f), widthUnits = 2.9f, isFront = false, footTip = Offset(64f, 108f)),
            ),
        ),
    )

    "solo_over_shoulder" -> PoseArtwork(
        props = listOf(PoseProp.Ground(24f, 76f, 111f)),
        figures = listOf(
            EditorialFigure(
                headCenter = Offset(54f, 17f), headRx = 5.2f, headRy = 6.6f, headTiltDeg = 7f, headLookX = 0.56f,
                leftShoulder = Offset(38f, 32f), rightShoulder = Offset(61f, 29.5f),
                leftWaist = Offset(41f, 47f), rightWaist = Offset(57f, 46f),
                leftHip = Offset(39f, 59f), rightHip = Offset(59f, 58f),
                torsoCenterBias = -0.35f,
                leftArm = LimbCurve(Offset(38f, 32f), Offset(32f, 49f), Offset(35f, 65f), isFront = false),
                rightArm = LimbCurve(Offset(61f, 29.5f), Offset(69f, 45f), Offset(60f, 57f), isFront = true),
                leftLeg = LimbCurve(Offset(42f, 59f), Offset(40f, 84f), Offset(38f, 108f), widthUnits = 3.0f, isFront = false, footTip = Offset(34f, 109.5f)),
                rightLeg = LimbCurve(Offset(56f, 58f), Offset(60f, 82f), Offset(63f, 108f), widthUnits = 3.0f, footTip = Offset(68f, 109.5f)),
            ),
        ),
    )

    "solo_seated_lean" -> PoseArtwork(
        props = listOf(PoseProp.Bench(24f, 62f, 73f, legDrop = 36f), PoseProp.Ground(22f, 80f, 110f)),
        figures = listOf(
            EditorialFigure(
                headCenter = Offset(56f, 21f), headRx = 5.4f, headRy = 6.8f, headTiltDeg = 10f, headLookX = 0.45f,
                leftShoulder = Offset(41f, 35f), rightShoulder = Offset(62f, 37f),
                leftWaist = Offset(38f, 50f), rightWaist = Offset(55f, 52f),
                leftHip = Offset(32f, 65f), rightHip = Offset(51f, 66f),
                torsoCenterBias = 0.36f,
                leftArm = LimbCurve(Offset(41f, 35f), Offset(56f, 64f), Offset(67f, 64f), isFront = false),
                rightArm = LimbCurve(Offset(62f, 37f), Offset(67f, 66f), Offset(71f, 61f), isFront = true),
                leftLeg = LimbCurve(Offset(35f, 65f), Offset(60f, 70f), Offset(57f, 106f), widthUnits = 3.1f, isFront = false, footTip = Offset(63f, 108f)),
                rightLeg = LimbCurve(Offset(48f, 66f), Offset(68f, 72f), Offset(68f, 107f), widthUnits = 3.1f, footTip = Offset(74f, 108.5f)),
            ),
        ),
    )

    "solo_cross_leg_seat" -> PoseArtwork(
        props = listOf(PoseProp.Bench(18f, 78f, 72f, legDrop = 36f), PoseProp.Ground(18f, 82f, 110f)),
        figures = listOf(
            EditorialFigure(
                headCenter = Offset(49f, 19f), headRx = 5.3f, headRy = 6.7f, headTiltDeg = -3f, headLookX = 0.28f,
                leftShoulder = Offset(37f, 32.5f), rightShoulder = Offset(59f, 31.5f),
                leftWaist = Offset(40f, 48.5f), rightWaist = Offset(55f, 48f),
                leftHip = Offset(37f, 63f), rightHip = Offset(58f, 63f),
                torsoCenterBias = 0.22f,
                leftArm = LimbCurve(Offset(37f, 32.5f), Offset(28f, 52f), Offset(26f, 71f), isFront = false),
                rightArm = LimbCurve(Offset(59f, 31.5f), Offset(65f, 50f), Offset(50f, 65f), isFront = true),
                leftLeg = LimbCurve(Offset(40f, 63f), Offset(41f, 79f), Offset(39f, 107f), widthUnits = 3.0f, isFront = false, footTip = Offset(44f, 108.5f)),
                rightLeg = LimbCurve(Offset(54f, 63f), Offset(47f, 74f), Offset(66f, 99f), widthUnits = 3.0f, isFront = true, footTip = Offset(71f, 101f)),
            ),
        ),
    )

    "solo_stride_pause" -> PoseArtwork(
        props = listOf(PoseProp.Ground(14f, 86f, 111f)),
        figures = listOf(
            EditorialFigure(
                headCenter = Offset(51f, 16f), headRx = 5.2f, headRy = 6.6f, headTiltDeg = 4f, headLookX = 0.48f,
                leftShoulder = Offset(40f, 29f), rightShoulder = Offset(60f, 31f),
                leftWaist = Offset(42f, 45f), rightWaist = Offset(56f, 46f),
                leftHip = Offset(40f, 58f), rightHip = Offset(58f, 58f),
                torsoCenterBias = 0.34f,
                leftArm = LimbCurve(Offset(40f, 29f), Offset(29f, 44f), Offset(21f, 57f), isFront = false),
                rightArm = LimbCurve(Offset(60f, 31f), Offset(70f, 44f), Offset(76f, 55f), isFront = true),
                leftLeg = LimbCurve(Offset(42f, 58f), Offset(35f, 82f), Offset(24f, 104f), widthUnits = 3.0f, isFront = false, footTip = Offset(20f, 108f)),
                rightLeg = LimbCurve(Offset(55f, 58f), Offset(62f, 82f), Offset(71f, 108f), widthUnits = 3.0f, isFront = true, footTip = Offset(76f, 108.5f)),
            ),
        ),
    )

    "solo_chin_rest" -> PoseArtwork(
        props = listOf(PoseProp.PortraitTicks),
        figures = listOf(
            EditorialFigure(
                headCenter = Offset(50f, 39f), headRx = 13.0f, headRy = 16.2f, headTiltDeg = -7f, headLookX = 0.28f,
                neckWidth = 5.4f,
                leftShoulder = Offset(16f, 79f), rightShoulder = Offset(83f, 74f),
                leftWaist = Offset(18f, 97f), rightWaist = Offset(82f, 96f),
                leftHip = Offset(19f, 114f), rightHip = Offset(81f, 114f),
                torsoCenterBias = 0.16f,
                isCroppedBottom = true,
                rightArm = LimbCurve(Offset(71f, 114f), Offset(76f, 90f), Offset(60f, 50f), widthUnits = 4.2f, isFront = true, handRadius = 2.9f),
                fillAlpha = 0.11f,
                strokeScale = 1.05f,
            ),
        ),
    )

    // ─── COUPLES ─────────────────────────────────────────────────────────────
    "couple_walking" -> PoseArtwork(
        props = listOf(PoseProp.Ground(10f, 90f, 111f)),
        figures = listOf(
            EditorialFigure(
                headCenter = Offset(34f, 18f), headRx = 4.6f, headRy = 5.8f, headTiltDeg = 4f, headLookX = 0.42f,
                neckWidth = 2.1f,
                leftShoulder = Offset(24f, 31f), rightShoulder = Offset(43f, 32f),
                leftWaist = Offset(27f, 46f), rightWaist = Offset(40f, 46.5f),
                leftHip = Offset(25f, 59f), rightHip = Offset(43f, 59f),
                torsoCenterBias = 0.24f,
                leftArm = LimbCurve(Offset(24f, 31f), Offset(16f, 46f), Offset(14f, 61f), widthUnits = 2.0f, isFront = false),
                rightArm = LimbCurve(Offset(43f, 32f), Offset(47f, 47f), Offset(50f, 57f), widthUnits = 2.0f, isFront = true, handRadius = 1.3f),
                leftLeg = LimbCurve(Offset(28f, 59f), Offset(22f, 83f), Offset(16f, 107f), widthUnits = 2.6f, isFront = false, footTip = Offset(12f, 108.5f)),
                rightLeg = LimbCurve(Offset(40f, 59f), Offset(43f, 82f), Offset(41f, 108f), widthUnits = 2.6f, isFront = true, footTip = Offset(46f, 109f)),
                strokeScale = 0.96f,
            ),
            EditorialFigure(
                headCenter = Offset(67f, 20f), headRx = 4.6f, headRy = 5.8f, headTiltDeg = -5f, headLookX = -0.38f,
                neckWidth = 2.1f,
                leftShoulder = Offset(58f, 34f), rightShoulder = Offset(77f, 32.5f),
                leftWaist = Offset(61f, 49f), rightWaist = Offset(74f, 48.5f),
                leftHip = Offset(58f, 61f), rightHip = Offset(76f, 61f),
                torsoCenterBias = -0.24f,
                leftArm = LimbCurve(Offset(58f, 34f), Offset(53f, 49f), Offset(50f, 57f), widthUnits = 2.0f, isFront = true, handRadius = 1.3f),
                rightArm = LimbCurve(Offset(77f, 32.5f), Offset(85f, 48f), Offset(86f, 62f), widthUnits = 2.0f, isFront = false),
                leftLeg = LimbCurve(Offset(61f, 61f), Offset(58f, 84f), Offset(59f, 108f), widthUnits = 2.6f, isFront = true, footTip = Offset(54f, 109f)),
                rightLeg = LimbCurve(Offset(73f, 61f), Offset(79f, 83f), Offset(84f, 107f), widthUnits = 2.6f, isFront = false, footTip = Offset(88f, 108.5f)),
                strokeScale = 0.96f,
            ),
        ),
    )

    "couple_shoulder_rest" -> PoseArtwork(
        props = listOf(PoseProp.Ground(18f, 82f, 111f)),
        figures = listOf(
            // Taller figure (slightly behind-right)
            EditorialFigure(
                headCenter = Offset(58f, 16f), headRx = 4.7f, headRy = 5.9f, headTiltDeg = -3f, headLookX = -0.18f,
                neckWidth = 2.1f,
                leftShoulder = Offset(48f, 29f), rightShoulder = Offset(69f, 30f),
                leftWaist = Offset(51f, 45f), rightWaist = Offset(66f, 45f),
                leftHip = Offset(49f, 59f), rightHip = Offset(68f, 59f),
                leftArm = LimbCurve(Offset(48f, 29f), Offset(43f, 45f), Offset(39f, 58f), widthUnits = 2.0f, isFront = false),
                rightArm = LimbCurve(Offset(69f, 30f), Offset(75f, 48f), Offset(72f, 64f), widthUnits = 2.0f, isFront = false),
                leftLeg = LimbCurve(Offset(52f, 59f), Offset(53f, 84f), Offset(54f, 108f), widthUnits = 2.6f, isFront = false, footTip = Offset(50f, 109.5f)),
                rightLeg = LimbCurve(Offset(65f, 59f), Offset(66f, 84f), Offset(67f, 108f), widthUnits = 2.6f, isFront = false, footTip = Offset(72f, 109.5f)),
                fillAlpha = 0.08f,
                strokeScale = 0.94f,
            ),
            // Shorter partner leaning softly inward toward right shoulder
            EditorialFigure(
                headCenter = Offset(43f, 23f), headRx = 4.6f, headRy = 5.8f, headTiltDeg = 14f, headLookX = 0.25f,
                neckWidth = 2.0f,
                leftShoulder = Offset(30f, 37f), rightShoulder = Offset(49f, 36f),
                leftWaist = Offset(34f, 51f), rightWaist = Offset(48f, 51f),
                leftHip = Offset(33f, 62f), rightHip = Offset(51f, 62f),
                torsoCenterBias = 0.26f,
                leftArm = LimbCurve(Offset(30f, 37f), Offset(24f, 54f), Offset(28f, 67f), widthUnits = 2.0f, isFront = true),
                rightArm = LimbCurve(Offset(49f, 36f), Offset(53f, 50f), Offset(60f, 55f), widthUnits = 2.0f, isFront = true, handRadius = 1.35f),
                leftLeg = LimbCurve(Offset(36f, 62f), Offset(35f, 84f), Offset(33f, 108f), widthUnits = 2.6f, isFront = true, footTip = Offset(29f, 109.5f)),
                rightLeg = LimbCurve(Offset(47f, 62f), Offset(49f, 84f), Offset(48f, 108f), widthUnits = 2.6f, isFront = true, footTip = Offset(52f, 109.5f)),
                fillAlpha = 0.12f,
                strokeScale = 0.98f,
            ),
        ),
    )

    "couple_mirror_frame" -> PoseArtwork(
        props = listOf(PoseProp.PortraitTicks),
        figures = listOf(
            EditorialFigure(
                headCenter = Offset(31f, 40f), headRx = 9.4f, headRy = 11.8f, headTiltDeg = 3f, headLookX = 0.24f,
                neckWidth = 3.8f,
                leftShoulder = Offset(7f, 76f), rightShoulder = Offset(49f, 78f),
                leftWaist = Offset(9f, 96f), rightWaist = Offset(49f, 96f),
                leftHip = Offset(10f, 114f), rightHip = Offset(50f, 114f),
                torsoCenterBias = 0.18f,
                isCroppedBottom = true,
                fillAlpha = 0.10f,
                strokeScale = 0.98f,
            ),
            EditorialFigure(
                headCenter = Offset(69f, 40f), headRx = 9.4f, headRy = 11.8f, headTiltDeg = -3f, headLookX = -0.24f,
                neckWidth = 3.8f,
                leftShoulder = Offset(51f, 78f), rightShoulder = Offset(93f, 76f),
                leftWaist = Offset(51f, 96f), rightWaist = Offset(91f, 96f),
                leftHip = Offset(50f, 114f), rightHip = Offset(90f, 114f),
                torsoCenterBias = -0.18f,
                isCroppedBottom = true,
                fillAlpha = 0.10f,
                strokeScale = 0.98f,
            ),
        ),
    )

    "couple_bench_chat" -> PoseArtwork(
        props = listOf(PoseProp.Bench(10f, 90f, 75f, legDrop = 33f), PoseProp.Ground(10f, 90f, 110f)),
        figures = listOf(
            EditorialFigure(
                headCenter = Offset(32f, 22f), headRx = 4.6f, headRy = 5.8f, headTiltDeg = 6f, headLookX = 0.45f,
                neckWidth = 2.0f,
                leftShoulder = Offset(20f, 36f), rightShoulder = Offset(39f, 37f),
                leftWaist = Offset(22f, 52f), rightWaist = Offset(36f, 52f),
                leftHip = Offset(19f, 67f), rightHip = Offset(36f, 67f),
                torsoCenterBias = 0.30f,
                leftArm = LimbCurve(Offset(20f, 36f), Offset(16f, 54f), Offset(22f, 72f), widthUnits = 2.0f, isFront = false),
                rightArm = LimbCurve(Offset(39f, 37f), Offset(45f, 54f), Offset(41f, 68f), widthUnits = 2.0f, isFront = true),
                leftLeg = LimbCurve(Offset(22f, 67f), Offset(39f, 73f), Offset(36f, 107f), widthUnits = 2.6f, isFront = false, footTip = Offset(41f, 108.5f)),
                rightLeg = LimbCurve(Offset(33f, 67f), Offset(47f, 74f), Offset(44f, 107f), widthUnits = 2.6f, isFront = true, footTip = Offset(49f, 108.5f)),
                strokeScale = 0.94f,
            ),
            EditorialFigure(
                headCenter = Offset(68f, 24f), headRx = 4.6f, headRy = 5.8f, headTiltDeg = -7f, headLookX = -0.45f,
                neckWidth = 2.0f,
                leftShoulder = Offset(61f, 39f), rightShoulder = Offset(80f, 37f),
                leftWaist = Offset(64f, 53f), rightWaist = Offset(78f, 53f),
                leftHip = Offset(64f, 67f), rightHip = Offset(81f, 67f),
                torsoCenterBias = -0.30f,
                leftArm = LimbCurve(Offset(61f, 39f), Offset(54f, 54f), Offset(59f, 68f), widthUnits = 2.0f, isFront = true),
                rightArm = LimbCurve(Offset(80f, 37f), Offset(84f, 55f), Offset(78f, 72f), widthUnits = 2.0f, isFront = false),
                leftLeg = LimbCurve(Offset(67f, 67f), Offset(53f, 74f), Offset(56f, 107f), widthUnits = 2.6f, isFront = true, footTip = Offset(51f, 108.5f)),
                rightLeg = LimbCurve(Offset(77f, 67f), Offset(61f, 73f), Offset(64f, 107f), widthUnits = 2.6f, isFront = false, footTip = Offset(59f, 108.5f)),
                strokeScale = 0.94f,
            ),
        ),
    )

    "couple_lead_away" -> PoseArtwork(
        props = listOf(PoseProp.Ground(10f, 90f, 111f)),
        figures = listOf(
            // Trailing partner stepping forward
            EditorialFigure(
                headCenter = Offset(70f, 22f), headRx = 4.4f, headRy = 5.5f, headTiltDeg = -4f, headLookX = -0.45f,
                neckWidth = 1.9f,
                leftShoulder = Offset(60f, 35f), rightShoulder = Offset(78f, 36f),
                leftWaist = Offset(63f, 49f), rightWaist = Offset(75f, 49f),
                leftHip = Offset(61f, 61f), rightHip = Offset(77f, 61f),
                torsoCenterBias = -0.25f,
                leftArm = LimbCurve(Offset(60f, 35f), Offset(52f, 48f), Offset(47f, 55f), widthUnits = 1.9f, isFront = true, handRadius = 1.2f),
                rightArm = LimbCurve(Offset(78f, 36f), Offset(86f, 50f), Offset(88f, 63f), widthUnits = 1.9f, isFront = false),
                leftLeg = LimbCurve(Offset(64f, 61f), Offset(59f, 83f), Offset(56f, 107f), widthUnits = 2.4f, isFront = true, footTip = Offset(52f, 108.5f)),
                rightLeg = LimbCurve(Offset(74f, 61f), Offset(79f, 83f), Offset(85f, 105f), widthUnits = 2.4f, isFront = false, footTip = Offset(89f, 107.5f)),
                fillAlpha = 0.08f,
                strokeScale = 0.90f,
            ),
            // Leading partner half-turned glancing back
            EditorialFigure(
                headCenter = Offset(31f, 17f), headRx = 4.9f, headRy = 6.2f, headTiltDeg = 8f, headLookX = 0.56f,
                neckWidth = 2.2f,
                leftShoulder = Offset(19f, 30f), rightShoulder = Offset(40f, 31.5f),
                leftWaist = Offset(23f, 45f), rightWaist = Offset(37f, 46f),
                leftHip = Offset(21f, 59f), rightHip = Offset(40f, 59f),
                torsoCenterBias = -0.28f,
                leftArm = LimbCurve(Offset(19f, 30f), Offset(13f, 47f), Offset(16f, 61f), widthUnits = 2.1f, isFront = false),
                rightArm = LimbCurve(Offset(40f, 31.5f), Offset(43f, 47f), Offset(47f, 55f), widthUnits = 2.1f, isFront = true, handRadius = 1.3f),
                leftLeg = LimbCurve(Offset(24f, 59f), Offset(20f, 82f), Offset(14f, 106f), widthUnits = 2.8f, isFront = false, footTip = Offset(10f, 108f)),
                rightLeg = LimbCurve(Offset(37f, 59f), Offset(41f, 83f), Offset(42f, 108f), widthUnits = 2.8f, isFront = true, footTip = Offset(47f, 109.5f)),
                fillAlpha = 0.12f,
                strokeScale = 0.99f,
            ),
        ),
    )

    "couple_brow_close" -> PoseArtwork(
        props = listOf(PoseProp.PortraitTicks),
        figures = listOf(
            EditorialFigure(
                headCenter = Offset(36f, 37f), headRx = 10.6f, headRy = 13.4f, headTiltDeg = 12f, headLookX = 0.42f,
                neckWidth = 4.2f,
                leftShoulder = Offset(6f, 75f), rightShoulder = Offset(52f, 81f),
                leftWaist = Offset(8f, 97f), rightWaist = Offset(50f, 97f),
                leftHip = Offset(9f, 114f), rightHip = Offset(50f, 114f),
                torsoCenterBias = 0.25f,
                isCroppedBottom = true,
                fillAlpha = 0.10f,
                strokeScale = 1.0f,
            ),
            EditorialFigure(
                headCenter = Offset(64f, 39f), headRx = 10.6f, headRy = 13.4f, headTiltDeg = -13f, headLookX = -0.42f,
                neckWidth = 4.2f,
                leftShoulder = Offset(48f, 81f), rightShoulder = Offset(94f, 75f),
                leftWaist = Offset(50f, 97f), rightWaist = Offset(92f, 97f),
                leftHip = Offset(50f, 114f), rightHip = Offset(91f, 114f),
                torsoCenterBias = -0.25f,
                isCroppedBottom = true,
                fillAlpha = 0.12f,
                strokeScale = 1.0f,
            ),
        ),
    )

    // ─── FRIENDS ─────────────────────────────────────────────────────────────
    "friends_triangle" -> PoseArtwork(
        props = listOf(PoseProp.Ground(8f, 92f, 111f)),
        figures = listOf(
            // Center elevated anchor
            EditorialFigure(
                headCenter = Offset(50f, 14f), headRx = 4.3f, headRy = 5.4f,
                neckWidth = 1.8f,
                leftShoulder = Offset(40f, 26f), rightShoulder = Offset(60f, 26f),
                leftWaist = Offset(43f, 41f), rightWaist = Offset(57f, 41f),
                leftHip = Offset(41f, 55f), rightHip = Offset(59f, 55f),
                leftArm = LimbCurve(Offset(40f, 26f), Offset(35f, 42f), Offset(38f, 54f), widthUnits = 1.8f, isFront = false),
                rightArm = LimbCurve(Offset(60f, 26f), Offset(65f, 42f), Offset(62f, 54f), widthUnits = 1.8f, isFront = false),
                leftLeg = LimbCurve(Offset(44f, 55f), Offset(44f, 82f), Offset(44f, 108f), widthUnits = 2.3f, isFront = false, footTip = Offset(40f, 109f)),
                rightLeg = LimbCurve(Offset(56f, 55f), Offset(56f, 82f), Offset(56f, 108f), widthUnits = 2.3f, isFront = false, footTip = Offset(60f, 109f)),
                fillAlpha = 0.08f,
                strokeScale = 0.88f,
            ),
            // Left flank
            EditorialFigure(
                headCenter = Offset(23f, 26f), headRx = 4.3f, headRy = 5.4f, headTiltDeg = 4f, headLookX = 0.25f,
                neckWidth = 1.8f,
                leftShoulder = Offset(13f, 38f), rightShoulder = Offset(33f, 39f),
                leftWaist = Offset(16f, 52f), rightWaist = Offset(30f, 52f),
                leftHip = Offset(14f, 65f), rightHip = Offset(32f, 65f),
                torsoCenterBias = 0.18f,
                leftArm = LimbCurve(Offset(13f, 38f), Offset(8f, 53f), Offset(16f, 63f), widthUnits = 1.8f, isFront = true),
                rightArm = LimbCurve(Offset(33f, 39f), Offset(36f, 54f), Offset(33f, 67f), widthUnits = 1.8f, isFront = true),
                leftLeg = LimbCurve(Offset(17f, 65f), Offset(17f, 87f), Offset(16f, 108f), widthUnits = 2.3f, isFront = true, footTip = Offset(12f, 109f)),
                rightLeg = LimbCurve(Offset(28f, 65f), Offset(29f, 87f), Offset(29f, 108f), widthUnits = 2.3f, isFront = true, footTip = Offset(33f, 109f)),
                fillAlpha = 0.12f,
                strokeScale = 0.92f,
            ),
            // Right flank
            EditorialFigure(
                headCenter = Offset(77f, 26f), headRx = 4.3f, headRy = 5.4f, headTiltDeg = -4f, headLookX = -0.25f,
                neckWidth = 1.8f,
                leftShoulder = Offset(67f, 39f), rightShoulder = Offset(87f, 38f),
                leftWaist = Offset(70f, 52f), rightWaist = Offset(84f, 52f),
                leftHip = Offset(68f, 65f), rightHip = Offset(86f, 65f),
                torsoCenterBias = -0.18f,
                leftArm = LimbCurve(Offset(67f, 39f), Offset(64f, 54f), Offset(67f, 67f), widthUnits = 1.8f, isFront = true),
                rightArm = LimbCurve(Offset(87f, 38f), Offset(92f, 53f), Offset(84f, 63f), widthUnits = 1.8f, isFront = true),
                leftLeg = LimbCurve(Offset(72f, 65f), Offset(71f, 87f), Offset(71f, 108f), widthUnits = 2.3f, isFront = true, footTip = Offset(67f, 109f)),
                rightLeg = LimbCurve(Offset(83f, 65f), Offset(83f, 87f), Offset(84f, 108f), widthUnits = 2.3f, isFront = true, footTip = Offset(88f, 109f)),
                fillAlpha = 0.12f,
                strokeScale = 0.92f,
            ),
        ),
    )

    "friends_huddle" -> PoseArtwork(
        props = listOf(PoseProp.PortraitTicks),
        figures = listOf(
            // Center back smiling slightly higher
            EditorialFigure(
                headCenter = Offset(50f, 31f), headRx = 8.4f, headRy = 10.6f, headTiltDeg = 0f,
                neckWidth = 3.2f,
                leftShoulder = Offset(30f, 61f), rightShoulder = Offset(70f, 61f),
                leftWaist = Offset(32f, 88f), rightWaist = Offset(68f, 88f),
                leftHip = Offset(34f, 114f), rightHip = Offset(66f, 114f),
                isCroppedBottom = true,
                fillAlpha = 0.08f,
                strokeScale = 0.90f,
            ),
            // Left leaning in
            EditorialFigure(
                headCenter = Offset(24f, 43f), headRx = 8.3f, headRy = 10.4f, headTiltDeg = 12f, headLookX = 0.25f,
                neckWidth = 3.2f,
                leftShoulder = Offset(6f, 76f), rightShoulder = Offset(40f, 72f),
                leftWaist = Offset(8f, 95f), rightWaist = Offset(41f, 95f),
                leftHip = Offset(9f, 114f), rightHip = Offset(42f, 114f),
                torsoCenterBias = 0.22f,
                isCroppedBottom = true,
                fillAlpha = 0.12f,
                strokeScale = 0.95f,
            ),
            // Right leaning in
            EditorialFigure(
                headCenter = Offset(76f, 43f), headRx = 8.3f, headRy = 10.4f, headTiltDeg = -12f, headLookX = -0.25f,
                neckWidth = 3.2f,
                leftShoulder = Offset(60f, 72f), rightShoulder = Offset(94f, 76f),
                leftWaist = Offset(59f, 95f), rightWaist = Offset(92f, 95f),
                leftHip = Offset(58f, 114f), rightHip = Offset(91f, 114f),
                torsoCenterBias = -0.22f,
                isCroppedBottom = true,
                fillAlpha = 0.12f,
                strokeScale = 0.95f,
            ),
        ),
    )

    "friends_steps" -> PoseArtwork(
        props = listOf(
            PoseProp.Step(6f, 34f, 60f, drop = 14f),
            PoseProp.Step(34f, 64f, 74f, drop = 14f),
            PoseProp.Step(64f, 94f, 88f, drop = 14f),
        ),
        figures = listOf(
            // High step
            EditorialFigure(
                headCenter = Offset(20f, 16f), headRx = 3.9f, headRy = 4.9f, headTiltDeg = 3f, headLookX = 0.30f,
                neckWidth = 1.6f,
                leftShoulder = Offset(11f, 27f), rightShoulder = Offset(29f, 27f),
                leftWaist = Offset(14f, 40f), rightWaist = Offset(26f, 40f),
                leftHip = Offset(12f, 54f), rightHip = Offset(28f, 54f),
                leftArm = LimbCurve(Offset(11f, 27f), Offset(9f, 44f), Offset(14f, 56f), widthUnits = 1.6f, isFront = false),
                rightArm = LimbCurve(Offset(29f, 27f), Offset(32f, 44f), Offset(27f, 55f), widthUnits = 1.6f, isFront = true),
                leftLeg = LimbCurve(Offset(15f, 54f), Offset(24f, 60f), Offset(20f, 82f), widthUnits = 2.1f, isFront = false, footTip = Offset(24f, 83.5f)),
                rightLeg = LimbCurve(Offset(24f, 54f), Offset(31f, 61f), Offset(29f, 83f), widthUnits = 2.1f, isFront = true, footTip = Offset(33f, 84.5f)),
                strokeScale = 0.86f,
            ),
            // Mid step
            EditorialFigure(
                headCenter = Offset(49f, 29f), headRx = 3.9f, headRy = 4.9f, headTiltDeg = -2f, headLookX = 0.15f,
                neckWidth = 1.6f,
                leftShoulder = Offset(40f, 40f), rightShoulder = Offset(58f, 40f),
                leftWaist = Offset(43f, 54f), rightWaist = Offset(55f, 54f),
                leftHip = Offset(41f, 68f), rightHip = Offset(57f, 68f),
                leftArm = LimbCurve(Offset(40f, 40f), Offset(36f, 56f), Offset(43f, 68f), widthUnits = 1.6f, isFront = true),
                rightArm = LimbCurve(Offset(58f, 40f), Offset(62f, 56f), Offset(56f, 69f), widthUnits = 1.6f, isFront = true),
                leftLeg = LimbCurve(Offset(45f, 68f), Offset(49f, 75f), Offset(46f, 97f), widthUnits = 2.1f, isFront = false, footTip = Offset(50f, 98.5f)),
                rightLeg = LimbCurve(Offset(53f, 68f), Offset(58f, 76f), Offset(57f, 98f), widthUnits = 2.1f, isFront = true, footTip = Offset(61f, 99.5f)),
                strokeScale = 0.88f,
            ),
            // Low step
            EditorialFigure(
                headCenter = Offset(78f, 43f), headRx = 3.9f, headRy = 4.9f, headTiltDeg = -6f, headLookX = -0.30f,
                neckWidth = 1.6f,
                leftShoulder = Offset(69f, 54f), rightShoulder = Offset(87f, 54f),
                leftWaist = Offset(72f, 68f), rightWaist = Offset(84f, 68f),
                leftHip = Offset(70f, 81f), rightHip = Offset(86f, 81f),
                leftArm = LimbCurve(Offset(69f, 54f), Offset(66f, 69f), Offset(74f, 81f), widthUnits = 1.6f, isFront = true),
                rightArm = LimbCurve(Offset(87f, 54f), Offset(91f, 70f), Offset(86f, 83f), widthUnits = 1.6f, isFront = false),
                leftLeg = LimbCurve(Offset(74f, 81f), Offset(70f, 89f), Offset(72f, 108f), widthUnits = 2.1f, isFront = true, footTip = Offset(68f, 109.5f)),
                rightLeg = LimbCurve(Offset(83f, 81f), Offset(81f, 89f), Offset(84f, 108f), widthUnits = 2.1f, isFront = false, footTip = Offset(80f, 109.5f)),
                strokeScale = 0.90f,
            ),
        ),
    )

    "friends_stride_line" -> PoseArtwork(
        props = listOf(PoseProp.Ground(6f, 94f, 111f)),
        figures = listOf(
            // Back left walking
            EditorialFigure(
                headCenter = Offset(22f, 22f), headRx = 4.0f, headRy = 5.0f, headTiltDeg = 3f, headLookX = 0.42f,
                neckWidth = 1.7f,
                leftShoulder = Offset(13f, 34f), rightShoulder = Offset(30f, 35f),
                leftWaist = Offset(15f, 47f), rightWaist = Offset(27f, 47f),
                leftHip = Offset(14f, 60f), rightHip = Offset(29f, 60f),
                torsoCenterBias = 0.25f,
                leftArm = LimbCurve(Offset(13f, 34f), Offset(7f, 48f), Offset(6f, 59f), widthUnits = 1.7f, isFront = false),
                rightArm = LimbCurve(Offset(30f, 35f), Offset(35f, 47f), Offset(37f, 57f), widthUnits = 1.7f, isFront = false),
                leftLeg = LimbCurve(Offset(17f, 60f), Offset(12f, 82f), Offset(8f, 105f), widthUnits = 2.2f, isFront = false, footTip = Offset(5f, 107f)),
                rightLeg = LimbCurve(Offset(26f, 60f), Offset(30f, 82f), Offset(33f, 108f), widthUnits = 2.2f, isFront = false, footTip = Offset(37f, 109f)),
                fillAlpha = 0.08f,
                strokeScale = 0.84f,
            ),
            // Center mid walking
            EditorialFigure(
                headCenter = Offset(50f, 18f), headRx = 4.2f, headRy = 5.3f, headTiltDeg = 2f, headLookX = 0.35f,
                neckWidth = 1.8f,
                leftShoulder = Offset(40f, 30f), rightShoulder = Offset(59f, 31f),
                leftWaist = Offset(43f, 44f), rightWaist = Offset(56f, 44f),
                leftHip = Offset(41f, 58f), rightHip = Offset(58f, 58f),
                torsoCenterBias = 0.25f,
                leftArm = LimbCurve(Offset(40f, 30f), Offset(33f, 44f), Offset(30f, 57f), widthUnits = 1.8f, isFront = false),
                rightArm = LimbCurve(Offset(59f, 31f), Offset(65f, 44f), Offset(67f, 55f), widthUnits = 1.8f, isFront = true),
                leftLeg = LimbCurve(Offset(44f, 58f), Offset(39f, 82f), Offset(35f, 106f), widthUnits = 2.4f, isFront = false, footTip = Offset(31f, 108f)),
                rightLeg = LimbCurve(Offset(55f, 58f), Offset(59f, 82f), Offset(63f, 108f), widthUnits = 2.4f, isFront = true, footTip = Offset(67f, 109f)),
                fillAlpha = 0.11f,
                strokeScale = 0.90f,
            ),
            // Foreground right striding
            EditorialFigure(
                headCenter = Offset(78f, 20f), headRx = 4.4f, headRy = 5.5f, headTiltDeg = -2f, headLookX = 0.28f,
                neckWidth = 1.9f,
                leftShoulder = Offset(68f, 32f), rightShoulder = Offset(87f, 33f),
                leftWaist = Offset(71f, 46f), rightWaist = Offset(84f, 46f),
                leftHip = Offset(69f, 60f), rightHip = Offset(86f, 60f),
                torsoCenterBias = 0.20f,
                leftArm = LimbCurve(Offset(68f, 32f), Offset(62f, 46f), Offset(60f, 59f), widthUnits = 1.9f, isFront = true),
                rightArm = LimbCurve(Offset(87f, 33f), Offset(93f, 46f), Offset(94f, 58f), widthUnits = 1.9f, isFront = true),
                leftLeg = LimbCurve(Offset(72f, 60f), Offset(68f, 83f), Offset(65f, 107f), widthUnits = 2.5f, isFront = false, footTip = Offset(62f, 108.5f)),
                rightLeg = LimbCurve(Offset(83f, 60f), Offset(86f, 83f), Offset(89f, 108f), widthUnits = 2.5f, isFront = true, footTip = Offset(93f, 109f)),
                fillAlpha = 0.13f,
                strokeScale = 0.94f,
            ),
        ),
    )

    "friends_bench_lean" -> PoseArtwork(
        props = listOf(PoseProp.Bench(6f, 94f, 75f, legDrop = 33f), PoseProp.Ground(6f, 94f, 110f)),
        figures = listOf(
            // Left seated leaning inward
            EditorialFigure(
                headCenter = Offset(23f, 27f), headRx = 4.0f, headRy = 5.0f, headTiltDeg = 9f, headLookX = 0.35f,
                neckWidth = 1.7f,
                leftShoulder = Offset(12f, 40f), rightShoulder = Offset(30f, 39f),
                leftWaist = Offset(15f, 54f), rightWaist = Offset(28f, 54f),
                leftHip = Offset(13f, 68f), rightHip = Offset(30f, 68f),
                torsoCenterBias = 0.24f,
                leftArm = LimbCurve(Offset(12f, 40f), Offset(9f, 58f), Offset(13f, 73f), widthUnits = 1.7f, isFront = false),
                rightArm = LimbCurve(Offset(30f, 39f), Offset(35f, 54f), Offset(30f, 67f), widthUnits = 1.7f, isFront = true),
                leftLeg = LimbCurve(Offset(16f, 68f), Offset(22f, 76f), Offset(18f, 107f), widthUnits = 2.2f, isFront = false, footTip = Offset(22f, 108.5f)),
                rightLeg = LimbCurve(Offset(26f, 68f), Offset(32f, 77f), Offset(28f, 107f), widthUnits = 2.2f, isFront = true, footTip = Offset(32f, 108.5f)),
                strokeScale = 0.88f,
            ),
            // Center upright
            EditorialFigure(
                headCenter = Offset(50f, 24f), headRx = 4.1f, headRy = 5.2f,
                neckWidth = 1.7f,
                leftShoulder = Offset(40f, 37f), rightShoulder = Offset(60f, 37f),
                leftWaist = Offset(43f, 52f), rightWaist = Offset(57f, 52f),
                leftHip = Offset(41f, 67f), rightHip = Offset(59f, 67f),
                leftArm = LimbCurve(Offset(40f, 37f), Offset(36f, 54f), Offset(44f, 67f), widthUnits = 1.7f, isFront = true),
                rightArm = LimbCurve(Offset(60f, 37f), Offset(64f, 54f), Offset(56f, 67f), widthUnits = 1.7f, isFront = true),
                leftLeg = LimbCurve(Offset(44f, 67f), Offset(44f, 77f), Offset(43f, 107f), widthUnits = 2.3f, isFront = true, footTip = Offset(39f, 108.5f)),
                rightLeg = LimbCurve(Offset(56f, 67f), Offset(56f, 77f), Offset(57f, 107f), widthUnits = 2.3f, isFront = true, footTip = Offset(61f, 108.5f)),
                fillAlpha = 0.12f,
                strokeScale = 0.90f,
            ),
            // Right leaning slightly outward/relaxed
            EditorialFigure(
                headCenter = Offset(77f, 28f), headRx = 4.0f, headRy = 5.0f, headTiltDeg = -8f, headLookX = -0.35f,
                neckWidth = 1.7f,
                leftShoulder = Offset(69f, 40f), rightShoulder = Offset(88f, 41f),
                leftWaist = Offset(71f, 54f), rightWaist = Offset(85f, 54f),
                leftHip = Offset(70f, 68f), rightHip = Offset(87f, 68f),
                torsoCenterBias = -0.24f,
                leftArm = LimbCurve(Offset(69f, 40f), Offset(65f, 55f), Offset(71f, 67f), widthUnits = 1.7f, isFront = true),
                rightArm = LimbCurve(Offset(88f, 41f), Offset(91f, 59f), Offset(86f, 73f), widthUnits = 1.7f, isFront = false),
                leftLeg = LimbCurve(Offset(73f, 68f), Offset(68f, 77f), Offset(71f, 107f), widthUnits = 2.2f, isFront = true, footTip = Offset(67f, 108.5f)),
                rightLeg = LimbCurve(Offset(83f, 68f), Offset(78f, 76f), Offset(81f, 107f), widthUnits = 2.2f, isFront = false, footTip = Offset(77f, 108.5f)),
                strokeScale = 0.88f,
            ),
        ),
    )

    "friends_casual_lean" -> PoseArtwork(
        props = listOf(PoseProp.Ground(8f, 92f, 111f)),
        figures = listOf(
            // Left tilted slightly right
            EditorialFigure(
                headCenter = Offset(25f, 22f), headRx = 4.2f, headRy = 5.3f, headTiltDeg = 6f, headLookX = 0.25f,
                neckWidth = 1.8f,
                leftShoulder = Offset(13f, 35f), rightShoulder = Offset(33f, 34f),
                leftWaist = Offset(17f, 49f), rightWaist = Offset(31f, 49f),
                leftHip = Offset(15f, 62f), rightHip = Offset(33f, 62f),
                torsoCenterBias = 0.22f,
                leftArm = LimbCurve(Offset(13f, 35f), Offset(8f, 50f), Offset(16f, 61f), widthUnits = 1.8f, isFront = true),
                rightArm = LimbCurve(Offset(33f, 34f), Offset(37f, 48f), Offset(43f, 53f), widthUnits = 1.8f, isFront = false),
                leftLeg = LimbCurve(Offset(18f, 62f), Offset(16f, 85f), Offset(14f, 108f), widthUnits = 2.3f, isFront = true, footTip = Offset(10f, 109.5f)),
                rightLeg = LimbCurve(Offset(29f, 62f), Offset(30f, 85f), Offset(30f, 108f), widthUnits = 2.3f, isFront = true, footTip = Offset(34f, 109.5f)),
                strokeScale = 0.90f,
            ),
            // Center upright anchor
            EditorialFigure(
                headCenter = Offset(50f, 18f), headRx = 4.3f, headRy = 5.4f,
                neckWidth = 1.8f,
                leftShoulder = Offset(40f, 31f), rightShoulder = Offset(60f, 31f),
                leftWaist = Offset(43f, 46f), rightWaist = Offset(57f, 46f),
                leftHip = Offset(41f, 59f), rightHip = Offset(59f, 59f),
                leftArm = LimbCurve(Offset(40f, 31f), Offset(36f, 47f), Offset(38f, 62f), widthUnits = 1.8f, isFront = true),
                rightArm = LimbCurve(Offset(60f, 31f), Offset(64f, 47f), Offset(62f, 62f), widthUnits = 1.8f, isFront = true),
                leftLeg = LimbCurve(Offset(44f, 59f), Offset(44f, 84f), Offset(44f, 108f), widthUnits = 2.4f, isFront = true, footTip = Offset(40f, 109.5f)),
                rightLeg = LimbCurve(Offset(56f, 59f), Offset(56f, 84f), Offset(56f, 108f), widthUnits = 2.4f, isFront = true, footTip = Offset(60f, 109.5f)),
                fillAlpha = 0.13f,
                strokeScale = 0.94f,
            ),
            // Right tilted slightly left
            EditorialFigure(
                headCenter = Offset(75f, 22f), headRx = 4.2f, headRy = 5.3f, headTiltDeg = -6f, headLookX = -0.25f,
                neckWidth = 1.8f,
                leftShoulder = Offset(67f, 34f), rightShoulder = Offset(87f, 35f),
                leftWaist = Offset(69f, 49f), rightWaist = Offset(83f, 49f),
                leftHip = Offset(67f, 62f), rightHip = Offset(85f, 62f),
                torsoCenterBias = -0.22f,
                leftArm = LimbCurve(Offset(67f, 34f), Offset(63f, 48f), Offset(57f, 53f), widthUnits = 1.8f, isFront = false),
                rightArm = LimbCurve(Offset(87f, 35f), Offset(92f, 50f), Offset(84f, 61f), widthUnits = 1.8f, isFront = true),
                leftLeg = LimbCurve(Offset(71f, 62f), Offset(70f, 85f), Offset(70f, 108f), widthUnits = 2.3f, isFront = true, footTip = Offset(66f, 109.5f)),
                rightLeg = LimbCurve(Offset(82f, 62f), Offset(84f, 85f), Offset(86f, 108f), widthUnits = 2.3f, isFront = true, footTip = Offset(90f, 109.5f)),
                strokeScale = 0.90f,
            ),
        ),
    )

    else -> PoseArtwork(emptyList())
}
