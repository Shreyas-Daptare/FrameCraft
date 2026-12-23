package com.framecraft.camera.ui.viewfinder

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.TotalCaptureResult
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.media.MediaActionSound
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.view.Display
import android.view.Surface
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.ZoomState
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.viewfinder.compose.MutableCoordinateTransformer
import androidx.camera.viewfinder.core.ImplementationMode
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.GridOff
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.RawOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.framecraft.camera.AppPreferences
import com.framecraft.camera.ui.theme.DarkChrome
import com.framecraft.camera.ui.theme.ElevatedCard
import com.framecraft.camera.ui.theme.ExoticAuraBrush
import com.framecraft.camera.ui.theme.ExoticOrchid
import com.framecraft.camera.ui.theme.ExoticScanBrush
import com.framecraft.camera.ui.theme.ExoticSky
import com.framecraft.camera.ui.theme.ExoticSkyContainer
import com.framecraft.camera.ui.theme.GlassBorder
import com.framecraft.camera.ui.theme.GlassPill
import com.framecraft.camera.ui.theme.JetBrainsMonoFont
import com.framecraft.camera.ui.theme.LockEmerald
import com.framecraft.camera.ui.theme.ObsidianBlack
import com.framecraft.camera.ui.theme.TextPrimary
import com.framecraft.camera.ui.theme.TextSecondary
import com.framecraft.core.ai.CompositionCrop
import com.framecraft.core.ai.CredentialVault
import com.framecraft.core.ai.FrameSanitizer
import com.framecraft.core.ai.ProviderCatalog
import com.framecraft.core.ai.ProviderErrorKind
import com.framecraft.core.ai.ProviderException
import com.framecraft.core.ai.ProviderFactory
import com.framecraft.core.ai.VisionJsonParser
import com.framecraft.core.camera.AutoExposureReadout
import com.framecraft.core.camera.CameraIntrinsics
import com.framecraft.core.camera.HomographyEngine
import com.framecraft.core.camera.ImuTracker
import com.framecraft.core.camera.LensZoomManager
import com.framecraft.core.camera.LockSource
import com.framecraft.core.camera.ManualCameraCapabilities
import com.framecraft.core.camera.ManualExposureController
import com.framecraft.core.camera.ManualExposureMath
import com.framecraft.core.camera.ManualExposureSettings
import com.framecraft.core.camera.NormalizedRect
import com.framecraft.core.camera.Quaternion
import com.framecraft.core.camera.RectOneEuroFilter
import com.framecraft.core.camera.TrackingState
import com.framecraft.core.camera.TrackingStateMachine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

private val PORTRAIT_ASPECT_OPTIONS = listOf("3:4" to 0.75f, "4:5" to 0.8f, "1:1" to 1.0f, "9:16" to 0.5625f)
private val LANDSCAPE_ASPECT_OPTIONS = listOf("4:3" to 1.3333f, "5:4" to 1.25f, "1:1" to 1.0f, "16:9" to 1.7778f)
private const val MIN_BOX_AREA = 0.02f

private fun readDisplayRotation(context: Context): Int {
    val display = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) context.display else null
    }.getOrNull() ?: (context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager)
        ?.getDisplay(Display.DEFAULT_DISPLAY)
    return display?.rotation ?: Surface.ROTATION_0
}

private fun surfaceRotationToDegrees(rotation: Int): Int = when (rotation) {
    Surface.ROTATION_90 -> 90
    Surface.ROTATION_180 -> 180
    Surface.ROTATION_270 -> 270
    else -> 0
}

private enum class FlashSetting(val contentDesc: String) {
    OFF("Flash off"),
    AUTO("Flash auto"),
    ON("Flash on"),
    TORCH("Torch on"),
}

private data class AiOnboardingPrompt(
    val title: String,
    val message: String,
    val primaryLabel: String,
    val retryScan: Boolean = false,
    val secondaryLabel: String = "Shoot Offline",
)

private fun isInternetAvailable(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

@OptIn(ExperimentalCamera2Interop::class)
@Composable
fun ViewfinderScreen(
    vault: CredentialVault,
    lastThumbnail: Bitmap?,
    aspectIndex: Int,
    onAspectIndexChange: (Int) -> Unit,
    onCapturedFile: (File, Boolean, Float) -> Unit,
    onOpenAiProviders: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLibrary: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val uiPrefs = remember { AppPreferences.prefs(context) }
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    val vaultState by vault.state.collectAsState(initial = null)

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> hasCameraPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    // Camera state
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val aspectOptions = if (isLandscape) LANDSCAPE_ASPECT_OPTIONS else PORTRAIT_ASPECT_OPTIONS
    val safeAspectIndex = aspectIndex.coerceIn(0, aspectOptions.lastIndex)
    val activeAspectOption = aspectOptions[safeAspectIndex]
    val latestAspectFloat by rememberUpdatedState(activeAspectOption.second)

    var displayRotation by remember { mutableIntStateOf(readDisplayRotation(context)) }
    val displayRotationDegrees = surfaceRotationToDegrees(displayRotation)
    val latestDisplayRotationDegrees by rememberUpdatedState(displayRotationDegrees)

    var surfaceRequest by remember { mutableStateOf<SurfaceRequest?>(null) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var previewRef by remember { mutableStateOf<Preview?>(null) }
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }
    var isFrontCamera by remember { mutableStateOf(false) }
    var lastBoundLensIsFront by remember { mutableStateOf<Boolean?>(null) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var flashSetting by remember { mutableStateOf(FlashSetting.OFF) }
    var rawEnabled by remember { mutableStateOf(uiPrefs.getBoolean(AppPreferences.KEY_RAW_ENABLED, false)) }
    var rawSupported by remember { mutableStateOf(false) }
    var rawProbedForLens by remember { mutableStateOf<Boolean?>(null) }
    var activeCaptureIsRawJpeg by remember { mutableStateOf(false) }
    var timerSeconds by remember { mutableIntStateOf(uiPrefs.getInt(AppPreferences.KEY_DEFAULT_TIMER, 0)) }
    var activeCountdown by remember { mutableIntStateOf(0) }
    var countdownJob by remember { mutableStateOf<Job?>(null) }
    var showManualDial by remember { mutableStateOf(false) }
    var showPoseControls by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showGrid by remember { mutableStateOf(uiPrefs.getBoolean(AppPreferences.KEY_SHOW_GRID, true)) }
    var shutterSoundEnabled by remember { mutableStateOf(uiPrefs.getBoolean(AppPreferences.KEY_SHUTTER_SOUND, true)) }
    var hapticsEnabled by remember { mutableStateOf(uiPrefs.getBoolean(AppPreferences.KEY_HAPTICS_ENABLED, true)) }

    // Re-sync camera prefs whenever returning from Settings
    DisposableEffect(lifecycleOwner, uiPrefs) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                showGrid = uiPrefs.getBoolean(AppPreferences.KEY_SHOW_GRID, true)
                shutterSoundEnabled = uiPrefs.getBoolean(AppPreferences.KEY_SHUTTER_SOUND, true)
                hapticsEnabled = uiPrefs.getBoolean(AppPreferences.KEY_HAPTICS_ENABLED, true)
                rawEnabled = uiPrefs.getBoolean(AppPreferences.KEY_RAW_ENABLED, false)
                timerSeconds = uiPrefs.getInt(AppPreferences.KEY_DEFAULT_TIMER, 0)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var manualCaps by remember { mutableStateOf(ManualCameraCapabilities()) }
    var manualSettings by remember { mutableStateOf(ManualExposureSettings()) }
    var lastAeReadout by remember { mutableStateOf(AutoExposureReadout()) }
    val lastAeUpdateMs = remember { AtomicLong(0L) }

    // AI onboarding modal state (FrameAI coming soon / missing BYOK key)
    var aiOnboardingPrompt by remember { mutableStateOf<AiOnboardingPrompt?>(null) }

    // Animations state
    var flipRotationTarget by remember { mutableFloatStateOf(0f) }
    val flipRotation by animateFloatAsState(
        targetValue = flipRotationTarget,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "cameraFlipRotation",
    )
    val shutterBlinkAlpha = remember { Animatable(0f) }
    val countdownPulseScale = remember { Animatable(1f) }
    val shutterInteraction = remember { MutableInteractionSource() }
    val shutterPressed by shutterInteraction.collectIsPressedAsState()
    val shutterScale by animateFloatAsState(
        targetValue = if (shutterPressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
        label = "shutterScale",
    )

    // Tap-to-focus reticle state
    var focusReticlePos by remember { mutableStateOf<Offset?>(null) }
    val focusReticleProgress = remember { Animatable(1f) }
    var focusAnimJob by remember { mutableStateOf<Job?>(null) }

    // Optional shutter click sound
    val actionSound = remember {
        runCatching {
            MediaActionSound().apply { load(MediaActionSound.SHUTTER_CLICK) }
        }.getOrNull()
    }

    // Zoom & real sensor optics state (for accurate IMU homography intrinsics)
    var minZoom by remember { mutableFloatStateOf(1f) }
    var maxZoom by remember { mutableFloatStateOf(5f) }
    var currentZoom by remember { mutableFloatStateOf(1f) }
    var sensorFocalMm by remember { mutableFloatStateOf(0f) }
    var sensorWidthMm by remember { mutableFloatStateOf(0f) }
    var sensorHeightMm by remember { mutableFloatStateOf(0f) }

    // Pose overlay ("Copy a pose" + built-in PoseGuideSheet silhouettes)
    var poseOverlayBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var activePoseTemplate by remember { mutableStateOf<PoseTemplate?>(null) }
    var showPoseSheet by remember { mutableStateOf(false) }
    var poseOverlayOpacity by remember { mutableFloatStateOf(0.42f) }
    var poseMirrored by remember { mutableStateOf(false) }
    var poseAdjustMode by remember { mutableStateOf(false) }
    var poseScale by remember { mutableFloatStateOf(1f) }
    var poseOffset by remember { mutableStateOf(Offset.Zero) }
    val posePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val bmp = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
                if (bmp != null) {
                    activePoseTemplate = null
                    poseOverlayBitmap = bmp
                    poseScale = 1f
                    poseOffset = Offset.Zero
                    poseMirrored = false
                    poseAdjustMode = false
                    showManualDial = false
                    showPoseControls = true
                }
            }
        }
    }

    // Tracking & AI scan state
    var trackingState by remember { mutableStateOf<TrackingState>(TrackingState.Idle) }
    var trackingSessionId by remember { mutableIntStateOf(0) }
    var isAdjustingLockedBox by remember { mutableStateOf(false) }
    var autoZoomApplied by remember { mutableStateOf(false) }
    var scanJob by remember { mutableStateOf<Job?>(null) }
    var lastScanError by remember { mutableStateOf<String?>(null) }
    var aiSuggestions by remember { mutableStateOf<List<CompositionCrop>>(emptyList()) }
    var aiSuggestionIndex by remember { mutableIntStateOf(0) }
    var lastScanOrientation by remember { mutableStateOf(Quaternion.IDENTITY) }
    var lastScanAspect by remember { mutableFloatStateOf(0.75f) }
    var lastScanRotationDeg by remember { mutableIntStateOf(0) }
    var lastScanZoom by remember { mutableFloatStateOf(1f) }
    var showRetakeFlash by remember { mutableStateOf(false) }
    var wasAligned by remember { mutableStateOf(false) }
    val rectFilter = remember { RectOneEuroFilter() }
    val coordinateTransformer = remember { MutableCoordinateTransformer() }
    val captureExecutor = remember { Executors.newSingleThreadExecutor() }

    val imuTracker = remember { ImuTracker(context) }
    val rollDegreesState = imuTracker.rollDegrees.collectAsStateWithLifecycle()

    DisposableEffect(context) {
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                val next = readDisplayRotation(context)
                if (next != displayRotation) displayRotation = next
            }
        }
        dm?.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        onDispose {
            dm?.unregisterDisplayListener(listener)
        }
    }

    LaunchedEffect(configuration.orientation, configuration.screenWidthDp, configuration.screenHeightDp) {
        val next = readDisplayRotation(context)
        if (next != displayRotation) displayRotation = next
    }

    LaunchedEffect(displayRotationDegrees, previewRef, imageCaptureRef) {
        imuTracker.setDisplayRotationDegrees(displayRotationDegrees)
        previewRef?.targetRotation = displayRotation
        imageCaptureRef?.targetRotation = displayRotation
    }

    var lastIsLandscape by remember { mutableStateOf(isLandscape) }
    LaunchedEffect(isLandscape) {
        if (lastIsLandscape != isLandscape) {
            lastIsLandscape = isLandscape
            isAdjustingLockedBox = false
            scanJob?.cancel()
            if (trackingState is TrackingState.TrackedLock ||
                trackingState is TrackingState.AlignedReady ||
                trackingState is TrackingState.DrawingManual ||
                trackingState is TrackingState.ScanningAI
            ) {
                trackingState = TrackingState.Idle
                wasAligned = false
            }
        }
    }

    DisposableEffect(Unit) {
        imuTracker.start()
        onDispose {
            imuTracker.stop()
            captureExecutor.shutdown()
            runCatching { actionSound?.release() }
        }
    }

    // 60-144 fps IMU homography projection loop (keyed on trackingSessionId so it restarts only on new anchor)
    LaunchedEffect(trackingSessionId) {
        val initial = trackingState
        val anchorRect: NormalizedRect
        var anchorQ: Quaternion
        val anchorZoom: Float
        val targetZoom: Float
        val label: String
        val source: LockSource
        if (initial is TrackingState.TrackedLock) {
            anchorRect = initial.anchorRect
            anchorQ = initial.anchorOrientation
            anchorZoom = initial.anchorZoom
            targetZoom = initial.targetZoom
            label = initial.label
            source = initial.source
        } else {
            return@LaunchedEffect
        }
        var anchoredToSensor = imuTracker.latestTimestampNanos != 0L
        autoZoomApplied = false
        while (true) {
            val ts = withFrameNanos { it }
            if (isAdjustingLockedBox) continue
            if (trackingState !is TrackingState.TrackedLock && trackingState !is TrackingState.AlignedReady) break
            if (!anchoredToSensor && imuTracker.latestTimestampNanos != 0L) {
                anchorQ = imuTracker.latestOrientation
                anchoredToSensor = true
            }
            val nowQ = imuTracker.latestOrientation
            val deg = anchorQ.angleDegreesTo(nowQ)
            if (deg > TrackingStateMachine.LOST_ANGLE_THRESHOLD_DEG) {
                trackingState = TrackingState.Idle
                break
            }
            val boxAspect = latestAspectFloat
            val virtW = 1000f
            val virtH = virtW / boxAspect
            val intrinsics = CameraIntrinsics.fromSensor(
                width = virtW,
                height = virtH,
                focalLengthMm = sensorFocalMm,
                sensorWidthMm = sensorWidthMm,
                sensorHeightMm = sensorHeightMm,
            )
            val hMat = HomographyEngine.computeHomography(
                intrinsics = intrinsics,
                fromOrientation = anchorQ,
                toOrientation = nowQ,
                fromZoom = anchorZoom.coerceAtLeast(0.5f),
                toZoom = currentZoom.coerceAtLeast(0.5f),
                isFrontCamera = isFrontCamera,
                displayRotationDegrees = latestDisplayRotationDegrees,
            )
            val projected = HomographyEngine.projectNormalizedRect(anchorRect, virtW, virtH, hMat)
                ?.let { rectFilter.filter(it, ts) }
            if (projected != null) {
                val centerAligned = TrackingStateMachine.isCenterAligned(projected)
                val zoomAligned = TrackingStateMachine.isZoomAligned(currentZoom, targetZoom, minZoom, maxZoom)
                // Fire auto-zoom once the user centers the target box (before requiring zoom-aligned lock)
                if (centerAligned && !autoZoomApplied && !zoomAligned) {
                    autoZoomApplied = true
                    cameraRef?.cameraControl?.setZoomRatio(targetZoom.coerceIn(minZoom, maxZoom))
                }
                val aligned = TrackingStateMachine.isAligned(projected, currentZoom, targetZoom, minZoom, maxZoom)
                val tip = TrackingStateMachine.computeDirectionalCue(
                    rect = projected,
                    targetZoom = targetZoom,
                    currentZoom = currentZoom,
                    minZoom = minZoom,
                    maxZoom = maxZoom,
                )
                if (aligned && !wasAligned) {
                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    wasAligned = true
                } else if (!aligned) {
                    wasAligned = false
                }
                trackingState = if (aligned) {
                    TrackingState.AlignedReady(
                        projectedRect = projected,
                        targetZoom = targetZoom,
                        label = label,
                        tip = "Locked on. Shoot.",
                        source = source,
                    )
                } else {
                    TrackingState.TrackedLock(
                        anchorRect = anchorRect,
                        projectedRect = projected,
                        anchorOrientation = anchorQ,
                        anchorZoom = anchorZoom,
                        targetZoom = targetZoom,
                        label = label,
                        tip = tip,
                        source = source,
                    )
                }
            }
        }
    }

    // Bind CameraX whenever lens / aspect / RAW changes (preserving manualSettings across aspect/RAW rebinds!)
    LaunchedEffect(hasCameraPermission, isFrontCamera, safeAspectIndex, rawEnabled) {
        if (!hasCameraPermission) return@LaunchedEffect
        val provider = ProcessCameraProvider.getInstance(context).get()
        val selector = if (isFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        val aspectStrategy = if (safeAspectIndex == 3) {
            AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
        } else {
            AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
        }
        val previewBuilder = Preview.Builder()
            .setTargetRotation(displayRotation)
            .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(aspectStrategy).build())

        // Capture live AE readout via Camera2Interop for true SS-priority / ISO-priority
        val aeCallback = object : CameraCaptureSession.CaptureCallback() {
            override fun onCaptureCompleted(
                session: CameraCaptureSession,
                request: CaptureRequest,
                result: TotalCaptureResult,
            ) {
                val now = SystemClock.elapsedRealtime()
                val prev = lastAeUpdateMs.get()
                if (now - prev < 150L || !lastAeUpdateMs.compareAndSet(prev, now)) return
                val expNs = result.get(TotalCaptureResult.SENSOR_EXPOSURE_TIME)
                val iso = result.get(TotalCaptureResult.SENSOR_SENSITIVITY)
                val aperture = result.get(TotalCaptureResult.LENS_APERTURE)
                if (expNs != null || iso != null || aperture != null) {
                    scope.launch {
                        val next = AutoExposureReadout(
                            exposureTimeNs = expNs ?: lastAeReadout.exposureTimeNs,
                            iso = iso ?: lastAeReadout.iso,
                            apertureFNumber = aperture ?: lastAeReadout.apertureFNumber,
                        )
                        if (next != lastAeReadout) lastAeReadout = next
                    }
                }
            }
        }
        Camera2Interop.Extender(previewBuilder).setSessionCaptureCallback(aeCallback)

        val preview = previewBuilder.build()
            .apply { setSurfaceProvider { req -> surfaceRequest = req } }
        previewRef = preview

        val targetFlashMode = when (flashSetting) {
            FlashSetting.AUTO -> ImageCapture.FLASH_MODE_AUTO
            FlashSetting.ON -> ImageCapture.FLASH_MODE_ON
            else -> ImageCapture.FLASH_MODE_OFF
        }
        val imgCapBuilder = ImageCapture.Builder()
            .setTargetRotation(displayRotation)
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setFlashMode(targetFlashMode)

        provider.unbindAll()
        val needsRawProbe = rawProbedForLens != isFrontCamera
        var usedRawJpeg = false
        val boundCam = if (needsRawProbe) {
            val probeCapture = imgCapBuilder.build()
            val cam = provider.bindToLifecycle(lifecycleOwner, selector, preview, probeCapture)
            val capInfo = ImageCapture.getImageCaptureCapabilities(cam.cameraInfo)
            val supportsRawJpeg = capInfo.supportedOutputFormats.contains(ImageCapture.OUTPUT_FORMAT_RAW_JPEG)
            rawSupported = supportsRawJpeg
            rawProbedForLens = isFrontCamera
            if (rawEnabled && supportsRawJpeg) {
                val finalCapture = imgCapBuilder.setOutputFormat(ImageCapture.OUTPUT_FORMAT_RAW_JPEG).build()
                provider.unbindAll()
                imageCaptureRef = finalCapture
                usedRawJpeg = true
                provider.bindToLifecycle(lifecycleOwner, selector, preview, finalCapture)
            } else {
                imageCaptureRef = probeCapture
                cam
            }
        } else {
            val finalCapture = imgCapBuilder.apply {
                if (rawEnabled && rawSupported) {
                    setOutputFormat(ImageCapture.OUTPUT_FORMAT_RAW_JPEG)
                    usedRawJpeg = true
                }
            }.build()
            imageCaptureRef = finalCapture
            provider.bindToLifecycle(lifecycleOwner, selector, preview, finalCapture)
        }
        activeCaptureIsRawJpeg = usedRawJpeg
        cameraRef = boundCam
        hasFlashUnit = boundCam.cameraInfo.hasFlashUnit()
        if (!hasFlashUnit && flashSetting != FlashSetting.OFF) {
            flashSetting = FlashSetting.OFF
        } else {
            boundCam.cameraControl.enableTorch(flashSetting == FlashSetting.TORCH)
        }

        runCatching {
            val chars = Camera2Interop.getCameraCharacteristics(boundCam.cameraInfo)
            val focals = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            val physSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
            sensorFocalMm = focals?.firstOrNull() ?: 0f
            sensorWidthMm = physSize?.width ?: 0f
            sensorHeightMm = physSize?.height ?: 0f
        }

        val lensChanged = lastBoundLensIsFront != null && lastBoundLensIsFront != isFrontCamera
        lastBoundLensIsFront = isFrontCamera
        val caps = runCatching { ManualExposureController.readCapabilities(boundCam.cameraInfo) }
            .getOrDefault(ManualCameraCapabilities())
        manualCaps = caps
        if (lensChanged) {
            manualSettings = ManualExposureSettings()
        } else if (!manualSettings.isAllAuto) {
            // Preserve & re-apply manual settings across aspect-ratio / RAW rebinds
            ManualExposureController.applySettings(boundCam.cameraControl, manualSettings, caps, lastAeReadout)
        }

        boundCam.cameraInfo.zoomState.observe(lifecycleOwner) { zs: ZoomState ->
            minZoom = zs.minZoomRatio
            maxZoom = zs.maxZoomRatio
            currentZoom = zs.zoomRatio
        }
    }

    LaunchedEffect(flashSetting, cameraRef) {
        imageCaptureRef?.flashMode = when (flashSetting) {
            FlashSetting.AUTO -> ImageCapture.FLASH_MODE_AUTO
            FlashSetting.ON -> ImageCapture.FLASH_MODE_ON
            else -> ImageCapture.FLASH_MODE_OFF
        }
        if (hasFlashUnit) {
            cameraRef?.cameraControl?.enableTorch(flashSetting == FlashSetting.TORCH)
        }
    }

    fun triggerShutterEffects() {
        if (shutterSoundEnabled && audioManager.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
            runCatching { actionSound?.play(MediaActionSound.SHUTTER_CLICK) }
        }
        scope.launch {
            shutterBlinkAlpha.snapTo(0.88f)
            shutterBlinkAlpha.animateTo(0f, tween(durationMillis = 120))
        }
    }

    fun finishCaptureNavigation(tempFile: File) {
        scope.launch {
            showRetakeFlash = true
            delay(180)
            showRetakeFlash = false
            trackingState = TrackingState.Idle
            onCapturedFile(tempFile, true, latestAspectFloat)
        }
    }

    fun triggerTapToFocus(offset: Offset, viewWidth: Float, viewHeight: Float) {
        val cam = cameraRef ?: return
        val factory = SurfaceOrientedMeteringPointFactory(viewWidth.coerceAtLeast(1f), viewHeight.coerceAtLeast(1f))
        val pt = factory.createPoint(offset.x, offset.y)
        cam.cameraControl.startFocusAndMetering(FocusMeteringAction.Builder(pt).build())
        focusReticlePos = offset
        focusAnimJob?.cancel()
        focusAnimJob = scope.launch {
            focusReticleProgress.snapTo(0f)
            focusReticleProgress.animateTo(1f, tween(durationMillis = 1050))
            focusReticlePos = null
        }
    }

    fun applyAiSuggestion(index: Int, crops: List<CompositionCrop> = aiSuggestions): Boolean {
        if (crops.isEmpty()) return false
        val safeIdx = ((index % crops.size) + crops.size) % crops.size
        val chosen = crops[safeIdx]
        val snappedBox = VisionJsonParser.snapBoxToViewfinderAspect(chosen.box2d)
        val rect = NormalizedRect.fromBox2d1000(snappedBox)
            ?: NormalizedRect.fromBox2d1000(chosen.box2d)
        if (rect == null || !rect.isValid(MIN_BOX_AREA)) return false
        val virtW = 1000f
        val virtH = virtW / lastScanAspect.coerceAtLeast(0.1f)
        val hCatch = HomographyEngine.computeHomography(
            intrinsics = CameraIntrinsics.fromSensor(virtW, virtH, sensorFocalMm, sensorWidthMm, sensorHeightMm),
            fromOrientation = lastScanOrientation,
            toOrientation = imuTracker.latestOrientation,
            fromZoom = lastScanZoom,
            toZoom = currentZoom,
            isFrontCamera = isFrontCamera,
            displayRotationDegrees = lastScanRotationDeg,
        )
        val projected = HomographyEngine.projectNormalizedRect(rect, virtW, virtH, hCatch) ?: rect
        val targetZoom = LensZoomManager.recommendedZoomForBox(rect, lastScanZoom, minZoom, maxZoom)
        aiSuggestionIndex = safeIdx
        rectFilter.reset()
        wasAligned = false
        val initialTip = chosen.tip.ifBlank {
            TrackingStateMachine.computeDirectionalCue(
                rect = projected,
                targetZoom = targetZoom,
                currentZoom = currentZoom,
                minZoom = minZoom,
                maxZoom = maxZoom,
            )
        }
        trackingState = TrackingState.TrackedLock(
            anchorRect = rect,
            projectedRect = projected,
            anchorOrientation = lastScanOrientation,
            anchorZoom = lastScanZoom,
            targetZoom = targetZoom,
            label = chosen.label,
            tip = initialTip,
            source = LockSource.CLOUD_AI,
        )
        trackingSessionId++
        if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        return true
    }

    fun triggerAiScan() {
        if (showRetakeFlash || trackingState is TrackingState.Capturing || countdownJob?.isActive == true) return
        val state = vaultState ?: return
        val descriptor = ProviderCatalog.byId(state.activeProviderId)
        val cred = state.credentials[descriptor.id]
        if (descriptor.isComingSoon) {
            aiOnboardingPrompt = AiOnboardingPrompt(
                title = "FrameAI Cloud is coming soon",
                message = "Keep shooting offline with drag-to-frame & pose guides, or connect your own BYOK vision key for instant AI framing.",
                primaryLabel = "Set up BYOK Key",
            )
            return
        }
        if (descriptor.requiresApiKey && cred?.apiKey.isNullOrBlank()) {
            aiOnboardingPrompt = AiOnboardingPrompt(
                title = "Connect a vision key for ✦ Scan",
                message = "Add your ${descriptor.displayName} API key in Settings — it stays encrypted on-device and frames are stripped of EXIF/GPS before upload.",
                primaryLabel = "Set up BYOK Key",
            )
            return
        }
        val today = LocalDate.now().toEpochDay()
        val scansUsedToday = if (state.lastScanEpochDay == today) state.scansToday else 0
        if (state.dailyScanLimit in 1 until 5000 && scansUsedToday >= state.dailyScanLimit) {
            lastScanError = "Daily AI limit reached (${state.dailyScanLimit}/day)"
            aiOnboardingPrompt = AiOnboardingPrompt(
                title = "Daily AI limit reached",
                message = "You've used ${state.dailyScanLimit} scans today. Adjust the cap in Settings or keep shooting offline with Drag-to-Frame.",
                primaryLabel = "Open Settings",
            )
            return
        }
        if (descriptor.requiresApiKey && !isInternetAvailable(context)) {
            lastScanError = "You're offline — turn on Wi-Fi or mobile data"
            aiOnboardingPrompt = AiOnboardingPrompt(
                title = "You're offline",
                message = "Turn on Wi-Fi or mobile data to use ✦ AI Scan. Offline Drag-to-Frame & Pose Guides still work right now.",
                primaryLabel = "Try Again",
                retryScan = true,
            )
            return
        }
        val capture = imageCaptureRef ?: return
        val scanOrientation = imuTracker.latestOrientation
        val scanAspectLabel = activeAspectOption.first
        val scanBoxAspect = activeAspectOption.second
        val scanRotationDeg = displayRotationDegrees
        val scanTs = System.nanoTime()
        aiSuggestions = emptyList()
        aiSuggestionIndex = 0
        trackingState = TrackingState.ScanningAI(scanTs, scanOrientation)
        lastScanError = null

        scanJob?.cancel()
        scanJob = scope.launch {
            capture.takePicture(
                captureExecutor,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        val rotation = image.imageInfo.rotationDegrees
                        val buffer = image.planes[0].buffer
                        val rawBytes = ByteArray(buffer.remaining()).also { buffer.get(it) }
                        image.close()

                        scope.launch {
                            val sanitized = runCatching {
                                FrameSanitizer.sanitizeJpegBytes(
                                    rawBytes = rawBytes,
                                    rotationDegrees = rotation,
                                    maxLongEdgePx = state.maxScanEdgePx,
                                    jpegQuality = state.jpegQuality,
                                    targetAspectRatio = scanBoxAspect,
                                    mirrorHorizontal = isFrontCamera,
                                )
                            }.getOrElse { err ->
                                trackingState = TrackingState.Idle
                                lastScanError = "Frame encode error: ${err.message}"
                                return@launch
                            }

                            val zoomStops = LensZoomManager.buildBaseStops(minZoom, maxZoom, isFrontCamera)
                                .map { LensZoomManager.formatStop(it) }
                            val provider = ProviderFactory.create(descriptor, cred)
                            val result = provider.scanScene(sanitized, scanAspectLabel, zoomStops)
                            result.onSuccess { res ->
                                vault.recordScanUsage(res.estimatedCostUsd, LocalDate.now().toEpochDay())
                                lastScanOrientation = scanOrientation
                                lastScanAspect = scanBoxAspect
                                lastScanRotationDeg = scanRotationDeg
                                lastScanZoom = currentZoom
                                val validCrops = res.crops.filter { c ->
                                    val r = NormalizedRect.fromBox2d1000(VisionJsonParser.snapBoxToViewfinderAspect(c.box2d))
                                        ?: NormalizedRect.fromBox2d1000(c.box2d)
                                    r != null && r.isValid(MIN_BOX_AREA)
                                }
                                if (validCrops.isEmpty() || !applyAiSuggestion(0, validCrops)) {
                                    aiSuggestions = emptyList()
                                    trackingState = TrackingState.Idle
                                    lastScanError = "Couldn't read framing box — try drawing your own!"
                                    return@onSuccess
                                }
                                aiSuggestions = validCrops
                            }.onFailure { err ->
                                trackingState = TrackingState.Idle
                                if (err is ProviderException) {
                                    lastScanError = err.error.title
                                    aiOnboardingPrompt = AiOnboardingPrompt(
                                        title = err.error.title,
                                        message = err.error.message,
                                        primaryLabel = when {
                                            err.error.kind == ProviderErrorKind.OFFLINE ||
                                                err.error.kind == ProviderErrorKind.TIMEOUT -> "Try Again"
                                            err.error.openSettingsSuggested -> "Open Settings"
                                            else -> "Try Again"
                                        },
                                        retryScan = !err.error.openSettingsSuggested ||
                                            err.error.kind == ProviderErrorKind.OFFLINE ||
                                            err.error.kind == ProviderErrorKind.TIMEOUT,
                                    )
                                } else {
                                    lastScanError = "AI Scan failed"
                                    aiOnboardingPrompt = AiOnboardingPrompt(
                                        title = "AI Scan unavailable",
                                        message = "Couldn't reach ${descriptor.displayName}. Check your connection or try Drag-to-Frame.",
                                        primaryLabel = "Try Again",
                                        retryScan = true,
                                    )
                                }
                            }
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        scope.launch {
                            trackingState = TrackingState.Idle
                            lastScanError = "Camera capture failed: ${exception.message}"
                        }
                    }
                },
            )
        }
    }

    fun executeCaptureNow() {
        val capture = imageCaptureRef ?: return
        trackingState = TrackingState.Capturing
        if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        triggerShutterEffects()
        val tempFile = File(context.cacheDir, "fc_cap_${System.currentTimeMillis()}.jpg")
        val jpegOpts = ImageCapture.OutputFileOptions.Builder(tempFile).build()

        if (activeCaptureIsRawJpeg && rawEnabled && rawSupported) {
            val dngValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "FC_${System.currentTimeMillis()}.dng")
                put(MediaStore.MediaColumns.MIME_TYPE, "image/x-adobe-dng")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/FrameCraft")
            }
            val rawOpts = ImageCapture.OutputFileOptions.Builder(
                context.contentResolver,
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                dngValues,
            ).build()
            val jpegDone = AtomicBoolean(false)
            val rawDone = AtomicBoolean(false)
            val fallbackStarted = AtomicBoolean(false)

            val runResult = runCatching {
                capture.takePicture(
                    rawOpts,
                    jpegOpts,
                    captureExecutor,
                    object : ImageCapture.OnImageSavedCallback {
                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                            when (outputFileResults.imageFormat) {
                                ImageFormat.RAW_SENSOR, ImageFormat.RAW_PRIVATE -> {
                                    if (rawDone.compareAndSet(false, true)) {
                                        scope.launch {
                                            Toast.makeText(context, "RAW (DNG) saved to Pictures/FrameCraft", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                                ImageFormat.JPEG -> {
                                    if (jpegDone.compareAndSet(false, true)) {
                                        finishCaptureNavigation(tempFile)
                                    }
                                }
                                else -> {
                                    val savedUri = outputFileResults.savedUri
                                    if (savedUri != null && savedUri.scheme == "content") {
                                        if (rawDone.compareAndSet(false, true)) {
                                            scope.launch {
                                                Toast.makeText(context, "RAW (DNG) saved to Pictures/FrameCraft", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    } else if (jpegDone.compareAndSet(false, true)) {
                                        finishCaptureNavigation(tempFile)
                                    }
                                }
                            }
                        }

                        override fun onError(exception: ImageCaptureException) {
                            if (!jpegDone.get() && fallbackStarted.compareAndSet(false, true)) {
                                scope.launch {
                                    rawEnabled = false
                                    trackingState = TrackingState.Idle
                                    Toast.makeText(
                                        context,
                                        "RAW+JPEG unavailable here — switched to JPEG",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                            }
                        }
                    },
                )
            }
            if (runResult.isFailure) {
                rawEnabled = false
                trackingState = TrackingState.Idle
                Toast.makeText(context, "RAW+JPEG failed — switched to JPEG", Toast.LENGTH_LONG).show()
            }
        } else {
            capture.takePicture(
                jpegOpts,
                captureExecutor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        finishCaptureNavigation(tempFile)
                    }

                    override fun onError(exception: ImageCaptureException) {
                        scope.launch {
                            trackingState = TrackingState.Idle
                            Toast.makeText(context, "Capture failed: ${exception.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                },
            )
        }
    }

    fun takePhoto() {
        // Re-tapping shutter while timer is active cancels the countdown
        if (countdownJob?.isActive == true) {
            countdownJob?.cancel()
            countdownJob = null
            activeCountdown = 0
            trackingState = TrackingState.Idle
            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            return
        }
        if (imageCaptureRef == null) return
        if (timerSeconds > 0) {
            countdownJob = scope.launch {
                for (sec in timerSeconds downTo 1) {
                    activeCountdown = sec
                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    countdownPulseScale.snapTo(1.24f)
                    countdownPulseScale.animateTo(0.94f, tween(durationMillis = 820, easing = FastOutSlowInEasing))
                    delay(180)
                }
                activeCountdown = 0
                countdownJob = null
                executeCaptureNow()
            }
        } else {
            executeCaptureNow()
        }
    }

    val activeZoomTarget = (trackingState as? TrackingState.TrackedLock)?.targetZoom
        ?: (trackingState as? TrackingState.AlignedReady)?.targetZoom
    val zoomPills = remember(minZoom, maxZoom, currentZoom, isFrontCamera, activeZoomTarget) {
        LensZoomManager.buildPills(minZoom, maxZoom, currentZoom, isFrontCamera, activeZoomTarget)
    }

    val hintText = when (val st = trackingState) {
        is TrackingState.Idle -> when {
            activeCountdown > 0 -> "Tap shutter to cancel timer"
            lastScanError != null -> lastScanError!!
            isFrontCamera -> "Selfie camera · tap to focus"
            else -> "Drag to frame or tap ✦ to scan"
        }
        is TrackingState.DrawingManual -> "Size the frame. It locks when you let go."
        is TrackingState.ScanningAI -> st.statusText
        is TrackingState.TrackedLock -> st.tip
        is TrackingState.AlignedReady -> "Locked on. Shoot."
        TrackingState.Capturing -> "Capturing…"
    }

    val pulseAlpha by rememberInfiniteTransition(label = "scanPulse").animateFloat(
        initialValue = 0.55f, targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "pulse",
    )

    val liveAperture = lastAeReadout.apertureFNumber ?: manualCaps.apertureFNumber
    val hasPoseActive = poseOverlayBitmap != null || activePoseTemplate != null
    val hasBottomOverlayBar = showManualDial || (showPoseControls && hasPoseActive)
    val isAligned = trackingState is TrackingState.AlignedReady
    val isSizingOrTracking = trackingState is TrackingState.DrawingManual ||
        trackingState is TrackingState.ScanningAI ||
        trackingState is TrackingState.TrackedLock

    val aspectButtonContent: @Composable () -> Unit = {
        if (isLandscape) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(GlassPill)
                    .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
                    .clickable { onAspectIndexChange((safeAspectIndex + 1) % aspectOptions.size) }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AspectRatioMiniIcon(ratio = activeAspectOption.second, modifier = Modifier.size(13.dp))
                    Text(
                        activeAspectOption.first,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = TextPrimary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                if (rawEnabled && rawSupported) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(ExoticSkyContainer)
                            .border(1.dp, ExoticSky.copy(alpha = 0.6f), RoundedCornerShape(5.dp))
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    ) {
                        Text(
                            "RAW",
                            fontFamily = JetBrainsMonoFont,
                            fontSize = 7.5.sp,
                            color = ExoticSky,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(GlassPill)
                    .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
                    .clickable { onAspectIndexChange((safeAspectIndex + 1) % aspectOptions.size) }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AspectRatioMiniIcon(ratio = activeAspectOption.second)
                Text(
                    activeAspectOption.first,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
                if (rawEnabled && rawSupported) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ExoticSkyContainer)
                            .border(1.dp, ExoticSky.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text(
                            "RAW",
                            fontFamily = JetBrainsMonoFont,
                            fontSize = 8.5.sp,
                            color = ExoticSky,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }

    val flashIconButton: @Composable () -> Unit = {
        if (hasFlashUnit) {
            val iconContent: @Composable () -> Unit = {
                Icon(
                    imageVector = when (flashSetting) {
                        FlashSetting.OFF -> Icons.Rounded.FlashOff
                        FlashSetting.AUTO -> Icons.Rounded.FlashAuto
                        FlashSetting.ON -> Icons.Rounded.FlashOn
                        FlashSetting.TORCH -> Icons.Rounded.FlashlightOn
                    },
                    contentDescription = flashSetting.contentDesc,
                    tint = when (flashSetting) {
                        FlashSetting.OFF -> TextPrimary
                        FlashSetting.AUTO -> ExoticOrchid
                        FlashSetting.ON, FlashSetting.TORCH -> ExoticSky
                    },
                    modifier = if (isLandscape) Modifier.size(22.dp) else Modifier,
                )
            }
            val onClick = {
                val values = FlashSetting.entries
                flashSetting = values[(flashSetting.ordinal + 1) % values.size]
            }
            if (isLandscape) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClick),
                    contentAlignment = Alignment.Center,
                ) {
                    iconContent()
                }
            } else {
                IconButton(onClick = onClick) {
                    iconContent()
                }
            }
        }
    }

    val manualIconButton: @Composable () -> Unit = {
        val onClick = {
            val next = !showManualDial
            showManualDial = next
            if (next) {
                showPoseControls = false
                poseAdjustMode = false
            }
        }
        Box {
            if (isLandscape) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Tune,
                        contentDescription = "Manual Controls",
                        tint = if (showManualDial || !manualSettings.isAllAuto) ExoticSky else TextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            } else {
                IconButton(onClick = onClick) {
                    Icon(
                        Icons.Rounded.Tune,
                        contentDescription = "Manual Controls",
                        tint = if (showManualDial || !manualSettings.isAllAuto) ExoticSky else TextPrimary,
                    )
                }
            }
            if (!manualSettings.isAllAuto) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(if (isLandscape) 6.dp else 10.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(ExoticOrchid),
                )
            }
        }
    }

    val overflowIconButton: @Composable () -> Unit = {
        Box {
            if (isLandscape) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable { showOverflowMenu = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.MoreHoriz,
                        contentDescription = "More options",
                        tint = TextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            } else {
                IconButton(onClick = { showOverflowMenu = true }) {
                    Icon(Icons.Rounded.MoreHoriz, contentDescription = "More options", tint = TextPrimary)
                }
            }
            DropdownMenu(
                expanded = showOverflowMenu,
                onDismissRequest = { showOverflowMenu = false },
                offset = DpOffset(x = 0.dp, y = 6.dp),
                shape = RoundedCornerShape(16.dp),
                containerColor = DarkChrome,
                border = BorderStroke(1.dp, GlassBorder),
            ) {
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = ExoticOrchid, modifier = Modifier.size(18.dp)) },
                    text = { Text("AI Providers", color = TextPrimary) },
                    onClick = { showOverflowMenu = false; onOpenAiProviders() },
                )
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null, tint = ExoticSky, modifier = Modifier.size(18.dp)) },
                    text = { Text("Settings", color = TextPrimary) },
                    onClick = { showOverflowMenu = false; onOpenSettings() },
                )
                HorizontalDivider(color = GlassBorder, modifier = Modifier.padding(vertical = 4.dp))
                DropdownMenuItem(
                    leadingIcon = {
                        Icon(
                            if (showGrid) Icons.Rounded.GridOff else Icons.Rounded.GridOn,
                            contentDescription = null,
                            tint = TextPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    text = { Text(if (showGrid) "Hide Rule-of-Thirds Grid" else "Show Rule-of-Thirds Grid", color = TextPrimary) },
                    onClick = {
                        val next = !showGrid
                        showGrid = next
                        uiPrefs.edit().putBoolean(AppPreferences.KEY_SHOW_GRID, next).apply()
                        showOverflowMenu = false
                    },
                )
                DropdownMenuItem(
                    leadingIcon = {
                        Icon(
                            if (shutterSoundEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                            contentDescription = null,
                            tint = if (shutterSoundEnabled) ExoticSky else TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    text = { Text(if (shutterSoundEnabled) "Shutter Sound: On" else "Shutter Sound: Off", color = TextPrimary) },
                    onClick = {
                        val next = !shutterSoundEnabled
                        shutterSoundEnabled = next
                        uiPrefs.edit().putBoolean(AppPreferences.KEY_SHUTTER_SOUND, next).apply()
                        showOverflowMenu = false
                    },
                )
                if (rawSupported) {
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.RawOn,
                                contentDescription = null,
                                tint = if (rawEnabled) ExoticSky else TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        text = { Text(if (rawEnabled) "Disable RAW+JPEG" else "Enable RAW+JPEG (DNG)", color = TextPrimary) },
                        onClick = {
                            val next = !rawEnabled
                            rawEnabled = next
                            uiPrefs.edit().putBoolean(AppPreferences.KEY_RAW_ENABLED, next).apply()
                            showOverflowMenu = false
                        },
                    )
                }
            }
        }
    }

    val timerControlButton: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .then(if (isLandscape) Modifier.height(36.dp) else Modifier)
                .clip(CircleShape)
                .background(if (timerSeconds > 0) ExoticSkyContainer else Color.Transparent)
                .clickable {
                    if (countdownJob?.isActive == true) {
                        countdownJob?.cancel()
                        countdownJob = null
                        activeCountdown = 0
                    }
                    timerSeconds = when (timerSeconds) { 0 -> 3; 3 -> 10; else -> 0 }
                }
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                Icons.Rounded.Timer,
                contentDescription = if (timerSeconds > 0) "Timer $timerSeconds seconds" else "Timer off",
                tint = if (timerSeconds > 0) ExoticSky else TextSecondary,
                modifier = Modifier.size(20.dp),
            )
            if (timerSeconds > 0) {
                Spacer(Modifier.width(3.dp))
                Text("${timerSeconds}s", style = MaterialTheme.typography.labelSmall, color = ExoticSky)
            }
        }
    }

    val poseGuideButton: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(if (isLandscape) 36.dp else 32.dp)
                .clip(CircleShape)
                .background(if (hasPoseActive) ExoticOrchid.copy(alpha = 0.25f) else Color.Transparent)
                .clickable {
                    if (hasPoseActive && !showPoseControls) {
                        showManualDial = false
                        showPoseControls = true
                    } else {
                        showPoseSheet = true
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.AccessibilityNew,
                contentDescription = "Pose Guide",
                tint = if (hasPoseActive) ExoticOrchid else TextSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }

    val libraryThumbButton: @Composable (Dp) -> Unit = { sizeDp ->
        Box(
            modifier = Modifier
                .size(sizeDp)
                .clip(RoundedCornerShape(12.dp))
                .background(GlassPill)
                .border(1.dp, GlassBorder, RoundedCornerShape(12.dp))
                .clickable { onOpenLibrary() },
            contentAlignment = Alignment.Center,
        ) {
            if (lastThumbnail != null) {
                Image(
                    lastThumbnail.asImageBitmap(),
                    contentDescription = "Open library, last photo preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(Icons.Rounded.CameraAlt, contentDescription = "Open library", tint = TextSecondary, modifier = Modifier.size(20.dp))
            }
        }
    }

    val shutterButton: @Composable (Dp) -> Unit = { sizeDp ->
        val shutterDesc = when {
            activeCountdown > 0 -> "Cancel timer countdown"
            isAligned -> "Locked on, take photo"
            else -> "Take photo"
        }
        Box(
            modifier = Modifier
                .size(sizeDp)
                .graphicsLayer {
                    scaleX = shutterScale
                    scaleY = shutterScale
                }
                .clip(CircleShape)
                .border(
                    width = 3.dp,
                    color = when {
                        activeCountdown > 0 -> ExoticOrchid
                        isAligned -> LockEmerald
                        else -> TextPrimary.copy(alpha = 0.9f)
                    },
                    shape = CircleShape,
                )
                .padding(5.dp)
                .clip(CircleShape)
                .background(
                    when {
                        activeCountdown > 0 -> ExoticOrchid
                        isAligned -> LockEmerald
                        else -> TextPrimary
                    },
                )
                .semantics {
                    role = Role.Button
                    contentDescription = shutterDesc
                }
                .clickable(
                    interactionSource = shutterInteraction,
                    indication = null,
                    enabled = hasCameraPermission && trackingState !is TrackingState.Capturing,
                ) {
                    takePhoto()
                },
        )
    }

    val actionScanButton: @Composable (Dp) -> Unit = { sizeDp ->
        val showResetIcon = isAligned || showRetakeFlash
        val isBusy = showRetakeFlash || trackingState is TrackingState.Capturing
        Box(
            modifier = Modifier
                .size(sizeDp)
                .clip(CircleShape)
                .then(
                    if (!isSizingOrTracking && !showResetIcon) Modifier.background(ExoticScanBrush)
                    else Modifier.background(GlassPill),
                )
                .border(
                    1.dp,
                    if (isAligned) LockEmerald.copy(alpha = 0.5f) else GlassBorder,
                    CircleShape,
                )
                .clickable(enabled = !isBusy) {
                    when {
                        isSizingOrTracking || isAligned -> {
                            isAdjustingLockedBox = false
                            scanJob?.cancel()
                            trackingState = TrackingState.Idle
                            lastScanError = null
                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        else -> triggerAiScan()
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            when {
                showResetIcon -> Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = if (isAligned) "Re-frame" else "Capturing",
                    tint = if (isAligned) LockEmerald else ExoticSky,
                    modifier = Modifier.size(24.dp),
                )
                isSizingOrTracking -> Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Cancel framing",
                    tint = TextPrimary,
                    modifier = Modifier.size(24.dp),
                )
                else -> Icon(
                    Icons.Rounded.AutoAwesome,
                    contentDescription = "AI Scan",
                    tint = TextPrimary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }

    val viewfinderStage: @Composable (Modifier) -> Unit = { stageModifier ->
        BoxWithConstraints(
            modifier = stageModifier.clipToBounds(),
            contentAlignment = Alignment.Center,
        ) {
            if (!hasCameraPermission) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = ExoticSky, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("Camera access needed", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "FrameCraft stays private — frames never leave your phone unless you tap ✦.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        colors = ButtonDefaults.buttonColors(containerColor = ExoticSky, contentColor = ObsidianBlack),
                    ) {
                        Text("Grant Camera Permission")
                    }
                }
            } else {
                val aspectFloat = activeAspectOption.second
                val fittedW: Dp
                val fittedH: Dp
                if (maxHeight * aspectFloat <= maxWidth) {
                    fittedH = maxHeight
                    fittedW = maxHeight * aspectFloat
                } else {
                    fittedW = maxWidth
                    fittedH = maxWidth / aspectFloat
                }
                BoxWithConstraints(
                    modifier = Modifier
                        .size(width = fittedW, height = fittedH)
                        .clip(RoundedCornerShape(18.dp))
                        .background(DarkChrome),
                ) {
                    val vfWidthPx = constraints.maxWidth.toFloat()
                    val vfHeightPx = constraints.maxHeight.toFloat()

                    // Layer 1: Camera preview
                    surfaceRequest?.let { req ->
                        CameraXViewfinder(
                            surfaceRequest = req,
                            implementationMode = ImplementationMode.EXTERNAL,
                            coordinateTransformer = coordinateTransformer,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    // Layer 2: 3x3 Rule-of-Thirds Grid (UNDER pose overlays & bottom control cards!)
                    RuleOfThirdsGridCanvas(showGrid = showGrid)

                    // Layer 3: Interactive Pose reference overlay (sits under overlay canvas normally;
                    // promotes above when Move/Adjust mode is active so drag/pinch moves the pose cleanly)
                    if (!poseAdjustMode) {
                        PoseGuideOverlay(
                            poseTemplate = activePoseTemplate,
                            poseBitmap = poseOverlayBitmap,
                            opacity = poseOverlayOpacity,
                            mirrored = poseMirrored,
                            scale = poseScale,
                            offset = poseOffset,
                            isAdjustMode = false,
                            onTransformChange = { s, o -> poseScale = s; poseOffset = o },
                            onResetTransform = { poseScale = 1f; poseOffset = Offset.Zero },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    // Layer 4: Draw-to-Zoom + IMU Homography + Horizon + Pinch + Focus Overlay
                    ViewfinderOverlayCanvas(
                        trackingState = trackingState,
                        rollDegreesProvider = { rollDegreesState.value },
                        onDrawStart = { r ->
                            isAdjustingLockedBox = false
                            aiSuggestions = emptyList()
                            trackingState = TrackingState.DrawingManual(r)
                        },
                        onDrawUpdate = { r -> trackingState = TrackingState.DrawingManual(r) },
                        onDrawCommit = { rect ->
                            if (rect.isValid(MIN_BOX_AREA)) {
                                val targetZoom = LensZoomManager.recommendedZoomForBox(rect, currentZoom, minZoom, maxZoom)
                                rectFilter.reset()
                                wasAligned = false
                                val cue = TrackingStateMachine.computeDirectionalCue(
                                    rect = rect,
                                    targetZoom = targetZoom,
                                    currentZoom = currentZoom,
                                    minZoom = minZoom,
                                    maxZoom = maxZoom,
                                )
                                trackingState = TrackingState.TrackedLock(
                                    anchorRect = rect,
                                    projectedRect = rect,
                                    anchorOrientation = imuTracker.latestOrientation,
                                    anchorZoom = currentZoom,
                                    targetZoom = targetZoom,
                                    label = "Custom Frame",
                                    tip = cue,
                                    source = LockSource.MANUAL_DRAW,
                                )
                                trackingSessionId++
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            } else {
                                trackingState = TrackingState.Idle
                            }
                        },
                        onLockedBoxAdjust = { rect, _ ->
                            isAdjustingLockedBox = true
                            val prev = trackingState
                            val targetZ = when (prev) {
                                is TrackingState.TrackedLock -> prev.targetZoom
                                is TrackingState.AlignedReady -> prev.targetZoom
                                else -> currentZoom
                            }
                            val label = when (prev) {
                                is TrackingState.TrackedLock -> prev.label
                                is TrackingState.AlignedReady -> prev.label
                                else -> "Custom Frame"
                            }
                            val source = when (prev) {
                                is TrackingState.TrackedLock -> prev.source
                                is TrackingState.AlignedReady -> prev.source
                                else -> LockSource.MANUAL_DRAW
                            }
                            trackingState = TrackingState.TrackedLock(
                                anchorRect = rect,
                                projectedRect = rect,
                                anchorOrientation = imuTracker.latestOrientation,
                                anchorZoom = currentZoom,
                                targetZoom = targetZ,
                                label = label,
                                tip = "Adjusting frame…",
                                source = source,
                            )
                        },
                        onLockedBoxCommit = { finalRect, isResize ->
                            isAdjustingLockedBox = false
                            val prev = trackingState
                            val prevTarget = when (prev) {
                                is TrackingState.TrackedLock -> prev.targetZoom
                                is TrackingState.AlignedReady -> prev.targetZoom
                                else -> currentZoom
                            }
                            val label = when (prev) {
                                is TrackingState.TrackedLock -> prev.label
                                is TrackingState.AlignedReady -> prev.label
                                else -> "Custom Frame"
                            }
                            val source = when (prev) {
                                is TrackingState.TrackedLock -> prev.source
                                is TrackingState.AlignedReady -> prev.source
                                else -> LockSource.MANUAL_DRAW
                            }
                            val nextTarget = if (isResize) {
                                LensZoomManager.recommendedZoomForBox(finalRect, currentZoom, minZoom, maxZoom)
                            } else {
                                prevTarget
                            }
                            rectFilter.reset()
                            wasAligned = false
                            trackingState = TrackingState.TrackedLock(
                                anchorRect = finalRect,
                                projectedRect = finalRect,
                                anchorOrientation = imuTracker.latestOrientation,
                                anchorZoom = currentZoom,
                                targetZoom = nextTarget,
                                label = label,
                                tip = TrackingStateMachine.computeDirectionalCue(
                                    rect = finalRect,
                                    targetZoom = nextTarget,
                                    currentZoom = currentZoom,
                                    minZoom = minZoom,
                                    maxZoom = maxZoom,
                                ),
                                source = source,
                            )
                            trackingSessionId++
                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                        onDoubleTapReset = {
                            isAdjustingLockedBox = false
                            aiSuggestions = emptyList()
                            scanJob?.cancel()
                            trackingState = TrackingState.Idle
                            lastScanError = null
                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                        onTapToFocus = { offset -> triggerTapToFocus(offset, vfWidthPx, vfHeightPx) },
                        onPinchZoom = { zoomFactor ->
                            val next = (currentZoom * zoomFactor).coerceIn(minZoom, maxZoom)
                            cameraRef?.cameraControl?.setZoomRatio(next)
                        },
                        focusReticlePos = focusReticlePos,
                        focusReticleProgress = focusReticleProgress.value,
                    )

                    if (poseAdjustMode) {
                        PoseGuideOverlay(
                            poseTemplate = activePoseTemplate,
                            poseBitmap = poseOverlayBitmap,
                            opacity = poseOverlayOpacity,
                            mirrored = poseMirrored,
                            scale = poseScale,
                            offset = poseOffset,
                            isAdjustMode = true,
                            onTransformChange = { s, o -> poseScale = s; poseOffset = o },
                            onResetTransform = { poseScale = 1f; poseOffset = Offset.Zero },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    // Layer 5: Subtle top-center exposure HUD (hidden while Manual panel is open to avoid duplicate EV 0.0)
                    if (!showManualDial) {
                        val apertureText = liveAperture?.takeIf { it > 0f }?.let(ManualExposureMath::formatAperture)
                        val exposureHudText = buildString {
                            val parts = mutableListOf<String>()
                            if (manualSettings.isAllAuto) {
                                parts += "AUTO"
                                lastAeReadout.exposureTimeNs?.let { parts += ManualExposureMath.formatShutter(it) }
                                lastAeReadout.iso?.let { parts += ManualExposureMath.formatIso(it) }
                            } else {
                                manualSettings.shutterNs?.let { parts += ManualExposureMath.formatShutter(it) }
                                manualSettings.iso?.let { parts += ManualExposureMath.formatIso(it) }
                                if (manualSettings.shutterNs == null && manualSettings.iso == null) {
                                    parts += ManualExposureMath.formatEv(manualSettings.evIndex, manualCaps.evStep)
                                }
                                manualSettings.whiteBalanceKelvin?.let { parts += ManualExposureMath.formatKelvin(it) }
                                manualSettings.focusDistance?.let { parts += ManualExposureMath.formatFocus(it) }
                            }
                            if (!apertureText.isNullOrEmpty()) parts += apertureText
                            append(parts.joinToString(" · "))
                        }
                        if (exposureHudText.isNotEmpty()) {
                            Text(
                                text = exposureHudText,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 12.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black.copy(alpha = 0.36f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }

                    // Layer 5b (Landscape): Floating right-edge vertical Zoom + Flip glass pill
                    if (isLandscape) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 10.dp, bottom = if (hasBottomOverlayBar) 68.dp else 0.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(Color.Black.copy(alpha = 0.50f))
                                .border(1.dp, GlassBorder, RoundedCornerShape(22.dp))
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            zoomPills.forEach { pill ->
                                Box(
                                    modifier = Modifier
                                        .size(width = if (pill.isMorphed) 40.dp else 34.dp, height = 28.dp)
                                        .clip(CircleShape)
                                        .background(if (pill.isActive) ExoticSkyContainer else Color.Transparent)
                                        .border(
                                            1.dp,
                                            if (pill.isActive) ExoticSky else Color.Transparent,
                                            CircleShape,
                                        )
                                        .clickable { cameraRef?.cameraControl?.setZoomRatio(pill.ratio) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = pill.label,
                                        fontFamily = JetBrainsMonoFont,
                                        fontSize = 10.sp,
                                        fontWeight = if (pill.isActive) FontWeight.Bold else FontWeight.Medium,
                                        color = if (pill.isActive) ExoticSky else TextSecondary,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .width(20.dp)
                                    .height(1.dp)
                                    .background(GlassBorder),
                            )
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(if (isFrontCamera) ExoticSkyContainer else Color.Transparent)
                                    .clickable {
                                        flipRotationTarget += 180f
                                        isFrontCamera = !isFrontCamera
                                        trackingState = TrackingState.Idle
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.Cameraswitch,
                                    contentDescription = if (isFrontCamera) "Switch to rear camera" else "Switch to front camera",
                                    tint = if (isFrontCamera) ExoticSky else TextPrimary,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .graphicsLayer { rotationZ = flipRotation },
                                )
                            }
                        }
                    }

                    // Layer 6: Mutually exclusive Manual Exposure Dial / Pose Opacity Bar
                    androidx.compose.animation.AnimatedVisibility(
                        visible = hasBottomOverlayBar,
                        enter = fadeIn(tween(160)),
                        exit = fadeOut(tween(120)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .then(if (isLandscape) Modifier.widthIn(max = 520.dp) else Modifier.fillMaxWidth())
                            .padding(8.dp),
                    ) {
                        if (showManualDial) {
                            ManualExposureDial(
                                capabilities = manualCaps,
                                settings = manualSettings,
                                liveApertureFNumber = liveAperture,
                                onSettingsChange = { next ->
                                    manualSettings = next
                                    cameraRef?.let { cam ->
                                        ManualExposureController.applySettings(cam.cameraControl, next, manualCaps, lastAeReadout)
                                    }
                                },
                                onResetAuto = {
                                    val auto = ManualExposureSettings()
                                    manualSettings = auto
                                    cameraRef?.let { cam ->
                                        ManualExposureController.applySettings(cam.cameraControl, auto, manualCaps, lastAeReadout)
                                    }
                                },
                            )
                        } else if (hasPoseActive) {
                            PoseOverlayControlBar(
                                title = activePoseTemplate?.title ?: "POSE OVERLAY",
                                opacity = poseOverlayOpacity,
                                onOpacityChange = { poseOverlayOpacity = it },
                                mirrored = poseMirrored,
                                onToggleMirror = { poseMirrored = !poseMirrored },
                                isAdjustMode = poseAdjustMode,
                                onToggleAdjustMode = { poseAdjustMode = !poseAdjustMode },
                                onClear = {
                                    poseOverlayBitmap = null
                                    activePoseTemplate = null
                                    poseAdjustMode = false
                                    poseMirrored = false
                                    poseScale = 1f
                                    poseOffset = Offset.Zero
                                    showPoseControls = false
                                },
                                isTransformed = poseScale != 1f || poseOffset != Offset.Zero,
                                onResetTransform = {
                                    poseScale = 1f
                                    poseOffset = Offset.Zero
                                },
                            )
                        }
                    }

                    // Layer 7: Active scan shimmer badge
                    if (trackingState is TrackingState.ScanningAI) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .alpha(pulseAlpha)
                                .clip(RoundedCornerShape(24.dp))
                                .background(ExoticAuraBrush)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = TextPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Finding frame…", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                        }
                    }

                    // Layer 8: Visible Timer Countdown Pulse (3 -> 2 -> 1)
                    if (activeCountdown > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .graphicsLayer {
                                    scaleX = countdownPulseScale.value
                                    scaleY = countdownPulseScale.value
                                }
                                .size(92.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.56f))
                                .border(2.dp, ExoticSky.copy(alpha = 0.85f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = activeCountdown.toString(),
                                fontFamily = JetBrainsMonoFont,
                                fontSize = 42.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                            )
                        }
                    }

                    // Layer 9: 120ms dark shutter blink
                    if (shutterBlinkAlpha.value > 0.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(ObsidianBlack.copy(alpha = shutterBlinkAlpha.value)),
                        )
                    }
                }
            }

            // Landscape coaching hint pill anchored on outer center stage so it stays unclipped on 1:1
            val showAiCycleChip = aiSuggestions.size > 1 && (
                (trackingState as? TrackingState.TrackedLock)?.source == LockSource.CLOUD_AI ||
                    (trackingState as? TrackingState.AlignedReady)?.source == LockSource.CLOUD_AI
                )
            if (isLandscape && hasCameraPermission && !hasBottomOverlayBar) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = hintText,
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.sp,
                        color = when (trackingState) {
                            is TrackingState.AlignedReady -> LockEmerald
                            is TrackingState.DrawingManual, is TrackingState.TrackedLock -> ExoticSky
                            else -> if (lastScanError != null) ExoticOrchid else TextSecondary
                        },
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.58f))
                            .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                    if (showAiCycleChip) {
                        Text(
                            text = "${aiSuggestionIndex + 1}/${aiSuggestions.size} ›",
                            style = MaterialTheme.typography.labelSmall,
                            color = ExoticSky,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.Black.copy(alpha = 0.68f))
                                .border(1.dp, ExoticSky.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                                .clickable { applyAiSuggestion(aiSuggestionIndex + 1) }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }

    if (isLandscape) {
        // ─── Pro Side-Rail Landscape Layout ──────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBlack)
                .displayCutoutPadding()
                .systemBarsPadding(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left Rail (~68dp): Aspect/RAW, Flash, Manual, Overflow, Timer, Pose
            Column(
                modifier = Modifier
                    .width(68.dp)
                    .fillMaxHeight()
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                aspectButtonContent()
                flashIconButton()
                manualIconButton()
                overflowIconButton()
                timerControlButton()
                poseGuideButton()
            }

            // Center: Maximized Live Viewfinder Preview
            viewfinderStage(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
            )

            // Right Thumb Rail (~104dp): ✦ Scan (top) · Shutter 72dp (center) · Library (bottom)
            Column(
                modifier = Modifier
                    .width(104.dp)
                    .fillMaxHeight()
                    .padding(vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                actionScanButton(48.dp)
                shutterButton(72.dp)
                libraryThumbButton(46.dp)
            }
        }
    } else {
        // ─── Portrait Layout (unchanged hardware-QA layout) ─────────────────
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBlack)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                aspectButtonContent()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    flashIconButton()
                    manualIconButton()
                    overflowIconButton()
                }
            }

            // Live Viewfinder Area
            viewfinderStage(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )

            // Bottom Controls (Zoom Pills + Hint + Timer/Pose + Shutter Bar)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianBlack)
                    .padding(top = 10.dp, bottom = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Adaptive Zoom Pills + Flip Camera (with 180° rotation animation)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    zoomPills.forEach { pill ->
                        Box(
                            modifier = Modifier
                                .size(width = if (pill.isMorphed) 50.dp else 40.dp, height = 34.dp)
                                .clip(CircleShape)
                                .background(if (pill.isActive) ExoticSkyContainer else GlassPill)
                                .border(1.dp, if (pill.isActive) ExoticSky else GlassBorder, CircleShape)
                                .clickable {
                                    cameraRef?.cameraControl?.setZoomRatio(pill.ratio)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = pill.label,
                                fontFamily = JetBrainsMonoFont,
                                fontSize = 11.sp,
                                fontWeight = if (pill.isActive) FontWeight.Bold else FontWeight.Medium,
                                color = if (pill.isActive) ExoticSky else TextSecondary,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (isFrontCamera) ExoticSkyContainer else GlassPill)
                            .border(1.dp, GlassBorder, CircleShape)
                            .clickable {
                                flipRotationTarget += 180f
                                isFrontCamera = !isFrontCamera
                                trackingState = TrackingState.Idle
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Cameraswitch,
                            contentDescription = if (isFrontCamera) "Switch to rear camera" else "Switch to front camera",
                            tint = if (isFrontCamera) ExoticSky else TextPrimary,
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer { rotationZ = flipRotation },
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Coaching Prompt Line (+ optional AI view switcher pill when multiple suggestions exist)
                val showPortraitAiCycle = aiSuggestions.size > 1 && (
                    (trackingState as? TrackingState.TrackedLock)?.source == LockSource.CLOUD_AI ||
                        (trackingState as? TrackingState.AlignedReady)?.source == LockSource.CLOUD_AI
                    )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) {
                    Text(
                        text = hintText,
                        style = MaterialTheme.typography.bodySmall,
                        color = when (trackingState) {
                            is TrackingState.AlignedReady -> LockEmerald
                            is TrackingState.DrawingManual, is TrackingState.TrackedLock -> ExoticSky
                            else -> if (lastScanError != null) ExoticOrchid else TextSecondary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (showPortraitAiCycle) {
                        Text(
                            text = "${aiSuggestionIndex + 1}/${aiSuggestions.size} Next ›",
                            style = MaterialTheme.typography.labelSmall,
                            color = ExoticSky,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(ExoticSkyContainer)
                                .border(1.dp, ExoticSky.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                .clickable { applyAiSuggestion(aiSuggestionIndex + 1) }
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Mini row: Timer & Pose Guide
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    timerControlButton()
                    poseGuideButton()
                }

                Spacer(Modifier.height(10.dp))

                // Primary Shutter Bar: Library Thumb | Shutter Ring | Morphing Action Circle (✦ -> × -> ↻)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    libraryThumbButton(50.dp)
                    shutterButton(76.dp)
                    actionScanButton(52.dp)
                }
            }
        }
    }

    // In-app AI onboarding / missing-key modal card
    aiOnboardingPrompt?.let { prompt ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.58f))
                .clickable { aiOnboardingPrompt = null }
                .then(if (isLandscape) Modifier.displayCutoutPadding().systemBarsPadding() else Modifier),
            contentAlignment = if (isLandscape) Alignment.Center else Alignment.BottomCenter,
        ) {
            Column(
                modifier = Modifier
                    .then(if (isLandscape) Modifier.widthIn(max = 480.dp) else Modifier.fillMaxWidth())
                    .padding(horizontal = 16.dp, vertical = if (isLandscape) 12.dp else 24.dp)
                    .then(if (isLandscape) Modifier else Modifier.navigationBarsPadding())
                    .clip(RoundedCornerShape(22.dp))
                    .background(ElevatedCard)
                    .border(1.dp, GlassBorder, RoundedCornerShape(22.dp))
                    .clickable(enabled = false) {}
                    .padding(if (isLandscape) 16.dp else 20.dp),
                verticalArrangement = Arrangement.spacedBy(if (isLandscape) 8.dp else 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(ExoticAuraBrush),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                    }
                    Text(prompt.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                }
                Text(prompt.message, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { aiOnboardingPrompt = null },
                        border = BorderStroke(1.dp, GlassBorder),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(prompt.secondaryLabel, color = TextPrimary, maxLines = 1, softWrap = false, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            aiOnboardingPrompt = null
                            if (prompt.retryScan) triggerAiScan() else onOpenAiProviders()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ExoticSky, contentColor = ObsidianBlack),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(prompt.primaryLabel, maxLines = 1, softWrap = false, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (showPoseSheet) {
        PoseGuideSheet(
            activePoseId = activePoseTemplate?.id,
            onSelectPose = { pose ->
                poseOverlayBitmap = null
                activePoseTemplate = pose
                poseScale = 1f
                poseOffset = Offset.Zero
                poseMirrored = false
                poseAdjustMode = false
                showManualDial = false
                showPoseControls = true
                showPoseSheet = false
            },
            onCopyFromGallery = {
                showPoseSheet = false
                posePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onClearPose = {
                poseOverlayBitmap = null
                activePoseTemplate = null
                poseAdjustMode = false
                poseMirrored = false
                poseScale = 1f
                poseOffset = Offset.Zero
                showPoseControls = false
                showPoseSheet = false
            },
            onDismiss = { showPoseSheet = false },
        )
    }
}

/**
 * Dynamic mini rounded-rectangle icon whose aspect proportions mirror the active viewfinder ratio
 * (3:4, 4:5, 1:1, or 9:16).
 */
@Composable
private fun AspectRatioMiniIcon(
    ratio: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(16.dp)) {
        val stroke = 1.5.dp.toPx()
        val maxDim = size.minDimension - stroke
        val w: Float
        val h: Float
        if (ratio >= 1f) {
            w = maxDim
            h = (maxDim / ratio).coerceAtLeast(6.dp.toPx())
        } else {
            h = maxDim
            w = (maxDim * ratio).coerceAtLeast(6.dp.toPx())
        }
        drawRoundRect(
            color = TextPrimary,
            topLeft = Offset((size.width - w) / 2f, (size.height - h) / 2f),
            size = Size(w, h),
            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
            style = Stroke(width = stroke),
        )
    }
}
