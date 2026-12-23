package com.framecraft.camera.ui.editor

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import androidx.exifinterface.media.ExifInterface
import com.framecraft.camera.R
import com.framecraft.camera.ui.theme.DangerCoral
import com.framecraft.camera.ui.theme.DarkChrome
import com.framecraft.camera.ui.theme.ElevatedCard
import com.framecraft.camera.ui.theme.ExoticAuraBrush
import com.framecraft.camera.ui.theme.ExoticOrchid
import com.framecraft.camera.ui.theme.ExoticSky
import com.framecraft.camera.ui.theme.ExoticSkyContainer
import com.framecraft.camera.ui.theme.GlassBorder
import com.framecraft.camera.ui.theme.GlassPill
import com.framecraft.camera.ui.theme.ObsidianBlack
import com.framecraft.camera.ui.theme.QuartzOrange
import com.framecraft.camera.ui.theme.SheetSurface
import com.framecraft.camera.ui.theme.TextPrimary
import com.framecraft.camera.ui.theme.TextSecondary
import com.framecraft.core.editor.AgslFilmRenderer
import com.framecraft.core.editor.CubeLutData
import com.framecraft.core.editor.CubeLutParser
import com.framecraft.core.editor.EditRecipe
import com.framecraft.core.editor.EditRecipeRepository
import com.framecraft.core.editor.FilmLookCatalog
import com.framecraft.core.editor.FrameComposer
import com.framecraft.core.editor.FrameStyle
import com.framecraft.core.editor.MediaStoreExporter
import com.framecraft.core.editor.PhotoExifSpecs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val UI_PREFS_NAME = "framecraft_ui_prefs"
private const val PREF_LAST_FRAME_STYLE = "last_frame_style"
private const val MAX_EDITOR_DECODE_EDGE = 4096
private const val STALE_TEMP_AGE_MS = 2L * 60L * 60L * 1000L

private enum class DevelopTab(val label: String) {
    LOOKS("Looks"),
    ADJUST("Adjust"),
    EFFECTS("Effects"),
    FRAMES("Frames"),
}

@Composable
fun DevelopEditorScreen(
    sourceFile: File?,
    sourceUri: Uri?,
    existingOutputUri: Uri? = null,
    fromCameraCapture: Boolean,
    captureAspectRatio: Float? = null,
    initialRecipe: EditRecipe = EditRecipe(),
    hasStoredOriginal: Boolean = false,
    recipeRepository: EditRecipeRepository? = null,
    onDone: (Uri?) -> Unit,
    onCancelOrDelete: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val serifTypeface = remember { ResourcesCompat.getFont(context, R.font.newsreader_regular) }
    val monoTypeface = remember { ResourcesCompat.getFont(context, R.font.jetbrains_mono) }

    val effectiveInitialRecipe = remember(initialRecipe, fromCameraCapture, hasStoredOriginal, existingOutputUri) {
        if (fromCameraCapture && !hasStoredOriginal && existingOutputUri == null) {
            val savedName = context.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE)
                .getString(PREF_LAST_FRAME_STYLE, null)
            val savedStyle = savedName?.let { name -> FrameStyle.entries.firstOrNull { it.name == name } }
            if (savedStyle != null) initialRecipe.copy(frameStyle = savedStyle) else initialRecipe
        } else {
            initialRecipe
        }
    }

    var proxyBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var fullResBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var thumbSource by remember { mutableStateOf<Bitmap?>(null) }
    var exifSpecs by remember { mutableStateOf(PhotoExifSpecs()) }
    var customLut by remember { mutableStateOf<CubeLutData?>(null) }
    var loadedLutPath by remember { mutableStateOf<String?>(null) }
    var lookThumbs by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    var customLutThumb by remember { mutableStateOf<Bitmap?>(null) }

    var activeTab by remember { mutableStateOf(DevelopTab.LOOKS) }
    var showIntensitySlider by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val history = remember(effectiveInitialRecipe) { mutableStateListOf(effectiveInitialRecipe) }
    var historyIndex by remember(effectiveInitialRecipe) { mutableIntStateOf(0) }
    var recipe by remember(effectiveInitialRecipe) { mutableStateOf(effectiveInitialRecipe) }
    var isSaving by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            AgslFilmRenderer.releaseCaches()
        }
    }

    fun pushRecipe(next: EditRecipe) {
        if (history.getOrNull(historyIndex) == next) return
        while (history.lastIndex > historyIndex) history.removeAt(history.lastIndex)
        history.add(next)
        historyIndex = history.lastIndex
        recipe = next
    }

    val lutImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    runCatching {
                        val rawBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                            val maxBytes = 16 * 1024 * 1024
                            val out = java.io.ByteArrayOutputStream()
                            val buf = ByteArray(8192)
                            var total = 0
                            while (true) {
                                val read = stream.read(buf)
                                if (read == -1) break
                                total += read
                                if (total > maxBytes) error("LUT file exceeds 16 MB limit")
                                out.write(buf, 0, read)
                            }
                            out.toByteArray()
                        } ?: error("Empty LUT file")
                        val txt = rawBytes.decodeToString()
                        CubeLutParser.saveAndParse(File(context.filesDir, "luts"), txt)
                    }
                }
                loaded.onSuccess { (savedFile, lut) ->
                    customLut = lut
                    loadedLutPath = savedFile.absolutePath
                    pushRecipe(
                        recipe.copy(
                            lookId = "custom_lut",
                            lookIntensity = 1.0f,
                            customLutPath = savedFile.absolutePath,
                        ),
                    )
                    Toast.makeText(context, "Loaded ${lut.title} (${lut.size}³)", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(context, "Invalid .cube LUT: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // Restore persisted custom .cube LUT when reopening from Library or navigating Undo/Redo
    LaunchedEffect(recipe.customLutPath) {
        val targetPath = recipe.customLutPath
        if (targetPath == loadedLutPath) return@LaunchedEffect
        val restored = withContext(Dispatchers.IO) {
            CubeLutParser.loadFromFile(targetPath)
        }
        customLut = restored
        loadedLutPath = if (restored != null) targetPath else null
    }

    // Render thumbnail for active custom LUT when source thumb or LUT changes
    LaunchedEffect(thumbSource, customLut) {
        val baseThumb = thumbSource
        val lut = customLut
        customLutThumb = if (baseThumb != null && lut != null) {
            withContext(Dispatchers.Default) {
                AgslFilmRenderer.render(baseThumb, EditRecipe(lookId = "custom_lut", lookIntensity = 1f), lut)
            }
        } else {
            null
        }
    }

    // Load photo + EXIF off main thread (single stream read + safe 4096px decode cap + stale temp cleanup)
    LaunchedEffect(sourceFile, sourceUri) {
        withContext(Dispatchers.IO) {
            // Clean up stale temporary camera captures older than 2 hours
            val cutoff = System.currentTimeMillis() - STALE_TEMP_AGE_MS
            val activeCanonical = runCatching { sourceFile?.canonicalPath }.getOrNull()
            context.cacheDir.listFiles { f ->
                f.isFile && f.name.startsWith("fc_cap_") && f.name.endsWith(".jpg") && f.lastModified() < cutoff
            }?.forEach { file ->
                val isCurrent = activeCanonical != null && runCatching { file.canonicalPath == activeCanonical }.getOrDefault(false)
                if (!isCurrent) runCatching { file.delete() }
            }

            val uriBytes = if (sourceFile == null && sourceUri != null) {
                context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
            } else {
                null
            }
            val openInput = {
                when {
                    sourceFile != null -> sourceFile.inputStream()
                    uriBytes != null -> ByteArrayInputStream(uriBytes)
                    else -> null
                }
            }

            val specs = openInput()?.use { PhotoExifSpecs.read(it) } ?: PhotoExifSpecs()
            val orientation = openInput()?.use {
                runCatching {
                    ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openInput()?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
            val sampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_EDITOR_DECODE_EDGE)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val rawFull = openInput()?.use { BitmapFactory.decodeStream(it, null, decodeOpts) } ?: return@withContext

            val rotatedFull = applyExifRotation(rawFull, orientation)
            if (rotatedFull !== rawFull) rawFull.recycle()
            val croppedFull = if ((fromCameraCapture || hasStoredOriginal) && captureAspectRatio != null && captureAspectRatio > 0f) {
                centerCropToAspect(rotatedFull, captureAspectRatio).also {
                    if (it !== rotatedFull) rotatedFull.recycle()
                }
            } else {
                rotatedFull
            }

            val proxy = scaleDown(croppedFull, 1280)
            val thumb = scaleDown(croppedFull, 160)
            val thumbs = FilmLookCatalog.all.associate { look ->
                look.id to AgslFilmRenderer.render(thumb, EditRecipe().withLookPreset(look))
            }

            withContext(Dispatchers.Main) {
                exifSpecs = specs
                fullResBitmap = croppedFull
                proxyBitmap = proxy
                thumbSource = thumb
                lookThumbs = thumbs
            }
        }
    }

    // Real-time conflated AGSL preview render (NEVER cancels mid-frame while dragging sliders!)
    LaunchedEffect(Unit) {
        snapshotFlow { Triple(proxyBitmap, recipe, customLut) to exifSpecs }
            .conflate()
            .collect { (triple, specs) ->
                val (base, currentRecipe, lut) = triple
                if (base == null) return@collect
                val rendered = withContext(Dispatchers.Default) {
                    val graded = AgslFilmRenderer.render(base, currentRecipe, lut)
                    val framed = FrameComposer.compose(graded, currentRecipe, specs, serifTypeface, monoTypeface)
                    if (framed !== graded) graded.recycle()
                    framed
                }
                previewBitmap = rendered
            }
    }

    fun savePhoto(shareAfter: Boolean = false) {
        val full = fullResBitmap ?: return
        val shouldOverwrite = hasStoredOriginal && existingOutputUri != null
        isSaving = true
        scope.launch {
            val saved = withContext(Dispatchers.Default) {
                val graded = AgslFilmRenderer.render(full, recipe, customLut)
                val finalBmp = FrameComposer.compose(graded, recipe, exifSpecs, serifTypeface, monoTypeface)
                if (finalBmp !== graded) graded.recycle()
                val res = if (shouldOverwrite) {
                    MediaStoreExporter.updateOrSaveJpeg(context, existingOutputUri, finalBmp)
                } else {
                    MediaStoreExporter.saveJpegToGallery(context, finalBmp)
                }
                if (finalBmp !== full) finalBmp.recycle()
                res.onSuccess { outUri ->
                    context.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putString(PREF_LAST_FRAME_STYLE, recipe.frameStyle.name)
                        .apply()
                    recipeRepository?.saveRecord(
                        outputUri = outUri.toString(),
                        recipe = recipe,
                        sourceFile = sourceFile,
                        existingOriginalPath = if (hasStoredOriginal) sourceFile?.absolutePath else null,
                        aspectRatio = captureAspectRatio,
                    )
                }
                res
            }
            isSaving = false
            saved.onSuccess { uri ->
                val updatedInPlace = shouldOverwrite && uri == existingOutputUri
                val msg = when {
                    updatedInPlace -> "Updated photo"
                    existingOutputUri != null -> "Saved copy to Pictures/FrameCraft"
                    else -> "Saved to Pictures/FrameCraft"
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                if (shareAfter) {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/jpeg"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share photo"))
                } else {
                    onDone(uri)
                }
            }.onFailure { err ->
                Toast.makeText(context, "Save failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun deleteCurrentLibraryPhoto() {
        val targetUri = existingOutputUri
        if (targetUri == null) {
            onCancelOrDelete()
            return
        }
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.delete(targetUri, null, null) }
                runCatching { recipeRepository?.deleteRecord(targetUri.toString()) }
            }
            Toast.makeText(context, "Deleted photo", Toast.LENGTH_SHORT).show()
            onCancelOrDelete()
        }
    }

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val screenWidthDp = configuration.screenWidthDp

    val tabContent: @Composable () -> Unit = {
        when (activeTab) {
            DevelopTab.LOOKS -> EditorLooksPanel(
                recipe = recipe,
                customLut = customLut,
                loadedLutPath = loadedLutPath,
                lookThumbs = lookThumbs,
                customLutThumb = customLutThumb,
                showIntensitySlider = showIntensitySlider,
                isLandscape = isLandscape,
                onToggleIntensitySlider = { showIntensitySlider = !showIntensitySlider },
                onHideIntensitySlider = { showIntensitySlider = false },
                onLiveIntensity = { recipe = recipe.copy(lookIntensity = it) },
                onCommitIntensity = { pushRecipe(recipe) },
                onSelectLook = { look ->
                    pushRecipe(
                        recipe.withLookPreset(look).copy(
                            frameStyle = recipe.frameStyle,
                            showDateStamp = recipe.showDateStamp,
                            customLutPath = null,
                        ),
                    )
                },
                onSelectCustomLut = { path ->
                    pushRecipe(
                        recipe.copy(
                            lookId = "custom_lut",
                            lookIntensity = 1.0f,
                            customLutPath = path,
                        ),
                    )
                },
                onImportLut = { lutImporter.launch(arrayOf("*/*")) },
            )

            DevelopTab.ADJUST -> {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    EditSlider("Exposure", recipe.exposure, -1f..1f, compact = isLandscape, onLive = { recipe = recipe.copy(exposure = it) }, onCommit = { pushRecipe(recipe) })
                    EditSlider("Contrast", recipe.contrast, -1f..1f, compact = isLandscape, onLive = { recipe = recipe.copy(contrast = it) }, onCommit = { pushRecipe(recipe) })
                    EditSlider("Highlights", recipe.highlights, -1f..1f, compact = isLandscape, onLive = { recipe = recipe.copy(highlights = it) }, onCommit = { pushRecipe(recipe) })
                    EditSlider("Shadows", recipe.shadows, -1f..1f, compact = isLandscape, onLive = { recipe = recipe.copy(shadows = it) }, onCommit = { pushRecipe(recipe) })
                    EditSlider("Whites", recipe.whites, -1f..1f, compact = isLandscape, onLive = { recipe = recipe.copy(whites = it) }, onCommit = { pushRecipe(recipe) })
                    EditSlider("Blacks", recipe.blacks, -1f..1f, compact = isLandscape, onLive = { recipe = recipe.copy(blacks = it) }, onCommit = { pushRecipe(recipe) })
                    EditSlider("Fade", recipe.fade, 0f..1f, compact = isLandscape, onLive = { recipe = recipe.copy(fade = it) }, onCommit = { pushRecipe(recipe) })
                    EditSlider("Temperature", recipe.temperature, -1f..1f, compact = isLandscape, onLive = { recipe = recipe.copy(temperature = it) }, onCommit = { pushRecipe(recipe) })
                    EditSlider("Tint", recipe.tint, -1f..1f, compact = isLandscape, onLive = { recipe = recipe.copy(tint = it) }, onCommit = { pushRecipe(recipe) })
                    EditSlider("Saturation", recipe.saturation, -1f..1f, compact = isLandscape, onLive = { recipe = recipe.copy(saturation = it) }, onCommit = { pushRecipe(recipe) })
                }
            }

            DevelopTab.EFFECTS -> {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    EditSlider("Grain", recipe.grain, 0f..1f, compact = isLandscape, onLive = { recipe = recipe.copy(grain = it) }, onCommit = { pushRecipe(recipe) })
                    EditSlider("Halation", recipe.halation, 0f..1f, compact = isLandscape, onLive = { recipe = recipe.copy(halation = it) }, onCommit = { pushRecipe(recipe) })
                    EditSlider("Glow", recipe.glow, 0f..1f, compact = isLandscape, onLive = { recipe = recipe.copy(glow = it) }, onCommit = { pushRecipe(recipe) })
                    EditSlider("Light Leak", recipe.lightLeak, 0f..1f, compact = isLandscape, onLive = { recipe = recipe.copy(lightLeak = it) }, onCommit = { pushRecipe(recipe) })
                    EditSlider("Vignette", recipe.vignette, 0f..1f, compact = isLandscape, onLive = { recipe = recipe.copy(vignette = it) }, onCommit = { pushRecipe(recipe) })
                    EditSlider("Scratches", recipe.scratches, 0f..1f, compact = isLandscape, onLive = { recipe = recipe.copy(scratches = it) }, onCommit = { pushRecipe(recipe) })
                    EditSlider("Dust", recipe.dust, 0f..1f, compact = isLandscape, onLive = { recipe = recipe.copy(dust = it) }, onCommit = { pushRecipe(recipe) })
                }
            }

            DevelopTab.FRAMES -> EditorFramesPanel(
                recipe = recipe,
                exifSpecs = exifSpecs,
                customLutTitle = customLut?.title,
                isLandscape = isLandscape,
                onSelectFrame = { style -> pushRecipe(recipe.copy(frameStyle = style)) },
                onToggleDateStamp = { enabled -> pushRecipe(recipe.copy(showDateStamp = enabled)) },
                onImportLut = { lutImporter.launch(arrayOf("*/*")) },
            )
        }
    }

    if (isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBlack)
                .systemBarsPadding()
                .displayCutoutPadding(),
        ) {
            val rightPaneModifier = if (screenWidthDp >= 720) {
                Modifier.width((screenWidthDp * 0.41f).dp.coerceIn(310.dp, 372.dp))
            } else {
                Modifier.weight(0.92f)
            }

            // ─── Left Pane: Maximized Live Preview ───────────────────────────
            EditorPreviewPane(
                previewBitmap = previewBitmap,
                hasStoredOriginal = hasStoredOriginal,
                compact = true,
                modifier = Modifier
                    .weight(1.1f)
                    .fillMaxHeight()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )

            // ─── 1dp Hairline Divider ────────────────────────────────────────
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(GlassBorder),
            )

            // ─── Right Pane: Split Darkroom Controls ─────────────────────────
            Column(
                modifier = rightPaneModifier
                    .fillMaxHeight()
                    .background(DarkChrome.copy(alpha = 0.38f))
                    .padding(top = 8.dp, bottom = 6.dp),
            ) {
                EditorSegmentedTabs(
                    activeTab = activeTab,
                    recipe = recipe,
                    compact = true,
                    onSelectTab = { activeTab = it },
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(horizontal = 8.dp),
                )

                Spacer(Modifier.height(8.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 10.dp),
                ) {
                    tabContent()
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(GlassBorder.copy(alpha = 0.5f)),
                )

                EditorActionBar(
                    fromCameraCapture = fromCameraCapture,
                    canShareAndSave = !isSaving && fullResBitmap != null,
                    isSaving = isSaving,
                    canUndo = historyIndex > 0,
                    canRedo = historyIndex < history.lastIndex,
                    compact = true,
                    onClose = onCancelOrDelete,
                    onDelete = {
                        if (fromCameraCapture) onCancelOrDelete() else showDeleteConfirm = true
                    },
                    onShare = { savePhoto(shareAfter = true) },
                    onUndo = {
                        historyIndex--
                        recipe = history[historyIndex]
                    },
                    onRedo = {
                        historyIndex++
                        recipe = history[historyIndex]
                    },
                    onSave = { savePhoto(shareAfter = false) },
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBlack)
                .systemBarsPadding()
                .displayCutoutPadding(),
        ) {
            // ─── Live Preview ────────────────────────────────────────────────
            EditorPreviewPane(
                previewBitmap = previewBitmap,
                hasStoredOriginal = hasStoredOriginal,
                compact = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )

            // ─── Segmented Tabs (Looks | Adjust • | Effects • | Frames •) ────
            EditorSegmentedTabs(
                activeTab = activeTab,
                recipe = recipe,
                compact = false,
                onSelectTab = { activeTab = it },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )

            Spacer(Modifier.height(10.dp))

            // ─── Tab Content Panel ───────────────────────────────────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(178.dp)
                    .padding(horizontal = 12.dp),
            ) {
                tabContent()
            }

            // ─── Bottom Action Bar (Symmetric: Camera vs Library) ───────────
            EditorActionBar(
                fromCameraCapture = fromCameraCapture,
                canShareAndSave = !isSaving && fullResBitmap != null,
                isSaving = isSaving,
                canUndo = historyIndex > 0,
                canRedo = historyIndex < history.lastIndex,
                compact = false,
                onClose = onCancelOrDelete,
                onDelete = {
                    if (fromCameraCapture) onCancelOrDelete() else showDeleteConfirm = true
                },
                onShare = { savePhoto(shareAfter = true) },
                onUndo = {
                    historyIndex--
                    recipe = history[historyIndex]
                },
                onRedo = {
                    historyIndex++
                    recipe = history[historyIndex]
                },
                onSave = { savePhoto(shareAfter = false) },
            )
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = SheetSurface,
            title = { Text("Delete photo?", color = TextPrimary) },
            text = {
                Text(
                    "This removes the photo from your Library and Gallery.",
                    color = TextSecondary,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        deleteCurrentLibraryPhoto()
                    },
                ) {
                    Text("Delete", color = DangerCoral, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun EditorPreviewPane(
    previewBitmap: Bitmap?,
    hasStoredOriginal: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (hasStoredOriginal) {
            Text(
                text = "NON-DESTRUCTIVE · ORIGINAL RESTORED",
                style = MaterialTheme.typography.labelSmall,
                color = ExoticSky,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(bottom = if (compact) 6.dp else 8.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(DarkChrome)
                    .border(1.dp, ExoticSky.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = if (compact) 3.dp else 4.dp),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            if (previewBitmap != null) {
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = "Edited preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(8.dp)),
                )
            } else {
                CircularProgressIndicator(color = ExoticSky)
            }
        }
    }
}

@Composable
private fun EditorSegmentedTabs(
    activeTab: DevelopTab,
    recipe: EditRecipe,
    compact: Boolean,
    onSelectTab: (DevelopTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(DarkChrome)
            .border(1.dp, GlassBorder, RoundedCornerShape(24.dp))
            .horizontalScroll(rememberScrollState())
            .padding(if (compact) 3.dp else 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        DevelopTab.entries.forEach { tab ->
            val selected = activeTab == tab
            val hasDot = when (tab) {
                DevelopTab.LOOKS -> recipe.lookId != "original"
                DevelopTab.ADJUST -> recipe.hasAdjustEdits
                DevelopTab.EFFECTS -> recipe.hasEffectEdits
                DevelopTab.FRAMES -> recipe.hasFrameEdits
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (selected) ElevatedCard else Color.Transparent)
                    .clickable { onSelectTab(tab) }
                    .padding(
                        horizontal = if (compact) 10.dp else 14.dp,
                        vertical = if (compact) 7.dp else 8.dp,
                    ),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        tab.label,
                        style = if (compact) {
                            MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp, letterSpacing = 0.sp)
                        } else {
                            MaterialTheme.typography.labelMedium
                        },
                        maxLines = 1,
                        softWrap = false,
                        color = if (selected) TextPrimary else TextSecondary,
                    )
                    if (hasDot) {
                        Spacer(Modifier.width(if (compact) 3.dp else 4.dp))
                        Box(
                            Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(ExoticOrchid),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorLooksPanel(
    recipe: EditRecipe,
    customLut: CubeLutData?,
    loadedLutPath: String?,
    lookThumbs: Map<String, Bitmap>,
    customLutThumb: Bitmap?,
    showIntensitySlider: Boolean,
    isLandscape: Boolean,
    onToggleIntensitySlider: () -> Unit,
    onHideIntensitySlider: () -> Unit,
    onLiveIntensity: (Float) -> Unit,
    onCommitIntensity: () -> Unit,
    onSelectLook: (com.framecraft.core.editor.FilmLookPreset) -> Unit,
    onSelectCustomLut: (String) -> Unit,
    onImportLut: () -> Unit,
) {
    val canAdjustIntensity = recipe.lookId != "original" || customLut != null

    if (isLandscape) {
        val tileItems: List<@Composable () -> Unit> = buildList {
            FilmLookCatalog.all.forEach { look ->
                val isSelected = recipe.lookId == look.id
                add {
                    LookPresetTile(
                        title = look.displayName.uppercase(),
                        thumbnail = lookThumbs[look.id],
                        isSelected = isSelected,
                        showTuneBadge = isSelected && look.id != "original",
                        labelColor = if (isSelected) ExoticSky else TextSecondary,
                        borderColor = if (isSelected) ExoticSky else GlassBorder,
                        compact = true,
                        onClick = {
                            if (isSelected) {
                                if (look.id != "original") onToggleIntensitySlider()
                            } else {
                                if (look.id == "original") onHideIntensitySlider()
                                onSelectLook(look)
                            }
                        },
                    )
                }
            }
            if (customLut != null && loadedLutPath != null) {
                val isLutSelected = recipe.lookId == "custom_lut"
                add {
                    LookPresetTile(
                        title = customLut.title.uppercase(),
                        thumbnail = customLutThumb,
                        isSelected = isLutSelected,
                        showTuneBadge = isLutSelected,
                        labelColor = if (isLutSelected) ExoticSky else ExoticOrchid,
                        borderColor = if (isLutSelected) ExoticSky else ExoticOrchid.copy(alpha = 0.55f),
                        compact = true,
                        onClick = {
                            if (isLutSelected) onToggleIntensitySlider() else onSelectCustomLut(loadedLutPath)
                        },
                    )
                }
            }
            add {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onImportLut),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.92f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(GlassPill)
                            .border(1.dp, ExoticOrchid.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = "Import LUT", tint = ExoticOrchid)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        ".CUBE",
                        fontSize = 9.5.sp,
                        maxLines = 1,
                        fontWeight = FontWeight.SemiBold,
                        color = ExoticOrchid,
                    )
                }
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            if (showIntensitySlider && canAdjustIntensity) {
                EditSlider(
                    label = "Intensity",
                    value = recipe.lookIntensity,
                    range = 0f..1f,
                    compact = true,
                    onLive = onLiveIntensity,
                    onCommit = onCommitIntensity,
                )
                Spacer(Modifier.height(4.dp))
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                tileItems.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowItems.forEach { renderTile ->
                            Box(modifier = Modifier.weight(1f)) {
                                renderTile()
                            }
                        }
                        repeat(3 - rowItems.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
        ) {
            if (showIntensitySlider && canAdjustIntensity) {
                EditSlider(
                    label = "Intensity",
                    value = recipe.lookIntensity,
                    range = 0f..1f,
                    onLive = onLiveIntensity,
                    onCommit = onCommitIntensity,
                )
                Spacer(Modifier.height(6.dp))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilmLookCatalog.all.forEach { look ->
                    val isSelected = recipe.lookId == look.id
                    LookPresetTile(
                        title = look.displayName.uppercase(),
                        thumbnail = lookThumbs[look.id],
                        isSelected = isSelected,
                        showTuneBadge = isSelected && look.id != "original",
                        labelColor = if (isSelected) ExoticSky else TextSecondary,
                        borderColor = if (isSelected) ExoticSky else GlassBorder,
                        compact = false,
                        onClick = {
                            if (isSelected) {
                                if (look.id != "original") onToggleIntensitySlider()
                            } else {
                                if (look.id == "original") onHideIntensitySlider()
                                onSelectLook(look)
                            }
                        },
                    )
                }

                if (customLut != null && loadedLutPath != null) {
                    val isLutSelected = recipe.lookId == "custom_lut"
                    LookPresetTile(
                        title = customLut.title.uppercase(),
                        thumbnail = customLutThumb,
                        isSelected = isLutSelected,
                        showTuneBadge = isLutSelected,
                        labelColor = if (isLutSelected) ExoticSky else ExoticOrchid,
                        borderColor = if (isLutSelected) ExoticSky else ExoticOrchid.copy(alpha = 0.55f),
                        compact = false,
                        onClick = {
                            if (isLutSelected) onToggleIntensitySlider() else onSelectCustomLut(loadedLutPath)
                        },
                    )
                }

                // Import custom .cube 3D LUT tile
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable(onClick = onImportLut),
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 72.dp, height = 88.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(GlassPill)
                            .border(1.dp, ExoticOrchid.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = "Import LUT", tint = ExoticOrchid)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(".CUBE", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = ExoticOrchid)
                }
            }
        }
    }
}

@Composable
private fun LookPresetTile(
    title: String,
    thumbnail: Bitmap?,
    isSelected: Boolean,
    showTuneBadge: Boolean,
    labelColor: Color,
    borderColor: Color,
    compact: Boolean,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .then(if (compact) Modifier.fillMaxWidth() else Modifier)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = (if (compact) {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.92f)
            } else {
                Modifier.size(width = 72.dp, height = 88.dp)
            })
                .clip(RoundedCornerShape(10.dp))
                .background(ElevatedCard)
                .border(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(10.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            thumbnail?.let { tb ->
                Image(
                    tb.asImageBitmap(),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (showTuneBadge) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = "Adjust intensity",
                            tint = TextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(if (compact) 4.dp else 6.dp))
        Text(
            title,
            fontSize = if (compact) 9.5.sp else 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = labelColor,
            modifier = if (compact) Modifier else Modifier.widthIn(max = 72.dp),
        )
    }
}

@Composable
private fun EditorFramesPanel(
    recipe: EditRecipe,
    exifSpecs: PhotoExifSpecs,
    customLutTitle: String?,
    isLandscape: Boolean,
    onSelectFrame: (FrameStyle) -> Unit,
    onToggleDateStamp: (Boolean) -> Unit,
    onImportLut: () -> Unit,
) {
    if (isLandscape) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FrameStyle.entries.chunked(3).forEach { rowStyles ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        rowStyles.forEach { style ->
                            val selected = recipe.frameStyle == style
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) ExoticSkyContainer else GlassPill)
                                    .border(1.dp, if (selected) ExoticSky else GlassBorder, RoundedCornerShape(10.dp))
                                    .clickable { onSelectFrame(style) }
                                    .padding(horizontal = 6.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    style.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 11.sp,
                                        letterSpacing = 0.sp,
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (selected) ExoticSky else TextPrimary,
                                )
                            }
                        }
                        repeat(3 - rowStyles.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ElevatedCard)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Retro Date Stamp", style = MaterialTheme.typography.bodySmall, color = TextPrimary, fontWeight = FontWeight.Medium)
                    Text(exifSpecs.dateStamp.ifBlank { "'26 12 22" }, style = MaterialTheme.typography.labelSmall, color = QuartzOrange)
                }
                Switch(
                    checked = recipe.showDateStamp,
                    onCheckedChange = onToggleDateStamp,
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = ExoticOrchid,
                        checkedThumbColor = TextPrimary,
                    ),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(GlassPill)
                    .border(1.dp, ExoticOrchid.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .clickable(onClick = onImportLut)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        Icons.Rounded.UploadFile,
                        contentDescription = "Import .cube LUT",
                        tint = ExoticOrchid,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = customLutTitle?.let { "LUT: $it" } ?: "Import .cube 3D LUT",
                        style = MaterialTheme.typography.labelMedium,
                        color = ExoticOrchid,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    "Browse",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
            }
        }
    } else {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(top = 14.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            ) {
                FrameStyle.entries.forEach { style ->
                    val selected = recipe.frameStyle == style
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) ExoticSkyContainer else GlassPill)
                            .border(1.dp, if (selected) ExoticSky else GlassBorder, RoundedCornerShape(12.dp))
                            .clickable { onSelectFrame(style) }
                            .padding(horizontal = 7.dp, vertical = 10.dp),
                    ) {
                        Text(
                            style.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.sp,
                                letterSpacing = 0.sp,
                            ),
                            maxLines = 1,
                            softWrap = false,
                            color = if (selected) ExoticSky else TextPrimary,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ElevatedCard)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("Retro Date Stamp", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    Text(exifSpecs.dateStamp.ifBlank { "'26 12 22" }, style = MaterialTheme.typography.labelSmall, color = QuartzOrange)
                }
                Switch(
                    checked = recipe.showDateStamp,
                    onCheckedChange = onToggleDateStamp,
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = ExoticOrchid,
                        checkedThumbColor = TextPrimary,
                    ),
                )
            }
        }
    }
}

@Composable
private fun EditorActionBar(
    fromCameraCapture: Boolean,
    canShareAndSave: Boolean,
    isSaving: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    compact: Boolean,
    onClose: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit,
) {
    val circleSize = 38.dp
    val iconSize = 18.dp
    val undoSize = if (compact) 34.dp else 36.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (compact) 10.dp else 14.dp,
                vertical = if (compact) 8.dp else 12.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!fromCameraCapture) {
                Box(
                    modifier = Modifier
                        .size(circleSize)
                        .clip(CircleShape)
                        .background(GlassPill)
                        .border(1.dp, GlassBorder, CircleShape)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextPrimary, modifier = Modifier.size(iconSize))
                }
            }
            Box(
                modifier = Modifier
                    .size(circleSize)
                    .clip(CircleShape)
                    .background(GlassPill)
                    .border(1.dp, GlassBorder, CircleShape)
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = "Delete",
                    tint = if (fromCameraCapture) TextPrimary else DangerCoral,
                    modifier = Modifier.size(iconSize),
                )
            }
            Box(
                modifier = Modifier
                    .size(circleSize)
                    .clip(CircleShape)
                    .background(GlassPill)
                    .border(1.dp, GlassBorder, CircleShape)
                    .clickable(enabled = canShareAndSave, onClick = onShare),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Share,
                    contentDescription = "Share",
                    tint = if (canShareAndSave) ExoticSky else ExoticSky.copy(alpha = 0.4f),
                    modifier = Modifier.size(iconSize),
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(undoSize)
                    .clip(CircleShape)
                    .clickable(enabled = canUndo, onClick = onUndo),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = "Undo",
                    tint = if (canUndo) TextPrimary else TextSecondary.copy(alpha = 0.35f),
                    modifier = Modifier.size(if (compact) 18.dp else 20.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(undoSize)
                    .clip(CircleShape)
                    .clickable(enabled = canRedo, onClick = onRedo),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = "Redo",
                    tint = if (canRedo) TextPrimary else TextSecondary.copy(alpha = 0.35f),
                    modifier = Modifier.size(if (compact) 18.dp else 20.dp),
                )
            }
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(22.dp))
                .background(ExoticAuraBrush)
                .clickable(enabled = canShareAndSave, onClick = onSave)
                .padding(
                    horizontal = if (compact) 12.dp else 16.dp,
                    vertical = if (compact) 8.dp else 9.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isSaving) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = TextPrimary)
            } else {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(if (compact) 16.dp else 18.dp))
            }
            Spacer(Modifier.width(4.dp))
            Text(
                "Save",
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun EditSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    compact: Boolean = false,
    onLive: (Float) -> Unit,
    onCommit: () -> Unit,
) {
    val isBipolar = range.start < 0f && range.endInclusive > 0f
    val fraction = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
    val zeroFraction = if (isBipolar) ((0f - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f) else 0f
    val latestOnLive by rememberUpdatedState(onLive)
    val latestOnCommit by rememberUpdatedState(onCommit)
    var trackWidthPx by remember { mutableFloatStateOf(1f) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (compact) 32.dp else 34.dp)
            .padding(horizontal = if (compact) 2.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(if (compact) 74.dp else 84.dp),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(32.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(range) {
                    detectTapGestures { offset ->
                        val f = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                        latestOnLive(range.start + f * (range.endInclusive - range.start))
                        latestOnCommit()
                    }
                }
                .pointerInput(range) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val f = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                            latestOnLive(range.start + f * (range.endInclusive - range.start))
                        },
                        onDragEnd = { latestOnCommit() },
                        onDragCancel = { latestOnCommit() },
                    ) { change, _ ->
                        change.consume()
                        val f = (change.position.x / trackWidthPx).coerceIn(0f, 1f)
                        latestOnLive(range.start + f * (range.endInclusive - range.start))
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackH = 4.dp.toPx()
                val cy = size.height * 0.5f
                val leftPad = 6.dp.toPx()
                val usableW = (size.width - leftPad * 2f).coerceAtLeast(1f)
                // Inactive track
                drawRoundRect(
                    color = GlassPill,
                    topLeft = Offset(leftPad, cy - trackH * 0.5f),
                    size = Size(usableW, trackH),
                    cornerRadius = CornerRadius(trackH, trackH),
                )
                // Active track (outward from center for bipolar sliders!)
                val startF = min(zeroFraction, fraction)
                val endF = max(zeroFraction, fraction)
                val actX = leftPad + startF * usableW
                val actW = (endF - startF) * usableW
                if (actW > 0.5f) {
                    drawRoundRect(
                        color = ExoticSky,
                        topLeft = Offset(actX, cy - trackH * 0.5f),
                        size = Size(actW, trackH),
                        cornerRadius = CornerRadius(trackH, trackH),
                    )
                }
                // Center tick for bipolar sliders
                if (isBipolar) {
                    val zx = leftPad + zeroFraction * usableW
                    drawLine(
                        color = TextSecondary.copy(alpha = 0.55f),
                        start = Offset(zx, cy - 6.dp.toPx()),
                        end = Offset(zx, cy + 6.dp.toPx()),
                        strokeWidth = 1.5.dp.toPx(),
                    )
                }
                // Sleek thumb
                val tx = leftPad + fraction * usableW
                drawCircle(color = ObsidianBlack, radius = 8.dp.toPx(), center = Offset(tx, cy))
                drawCircle(color = if (value != 0f) ExoticSky else TextPrimary, radius = 6.dp.toPx(), center = Offset(tx, cy))
            }
        }
        val displayVal = if (abs(value) < 0.005f) 0f else value
        val formattedVal = if (isBipolar) "%+.2f".format(displayVal) else "%.2f".format(displayVal)
        Text(
            formattedVal,
            style = MaterialTheme.typography.labelSmall,
            color = if (displayVal != 0f) ExoticOrchid else TextSecondary,
            maxLines = 1,
            modifier = Modifier
                .width(if (compact) 42.dp else 46.dp)
                .padding(start = if (compact) 4.dp else 6.dp),
        )
    }
}

private fun centerCropToAspect(src: Bitmap, targetAspect: Float): Bitmap {
    val w = src.width
    val h = src.height
    val currentAspect = w.toFloat() / h.toFloat()
    if (kotlin.math.abs(currentAspect - targetAspect) < 0.02f) return src
    return if (currentAspect > targetAspect) {
        val newW = (h * targetAspect).roundToInt().coerceIn(1, w)
        val x = (w - newW) / 2
        Bitmap.createBitmap(src, x, 0, newW, h)
    } else {
        val newH = (w / targetAspect).roundToInt().coerceIn(1, h)
        val y = (h - newH) / 2
        Bitmap.createBitmap(src, 0, y, w, newH)
    }
}

private fun applyExifRotation(bmp: Bitmap, orientation: Int): Bitmap {
    val deg = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> return bmp
    }
    val m = Matrix().apply { postRotate(deg) }
    return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
}

private fun computeInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
    if (width <= 0 || height <= 0) return 1
    var sample = 1
    val longest = max(width, height)
    while (longest / sample > maxEdge) {
        sample *= 2
    }
    return sample
}

private fun scaleDown(src: Bitmap, maxEdge: Int): Bitmap {
    val long = max(src.width, src.height)
    if (long <= maxEdge) return src
    val s = maxEdge.toFloat() / long
    return Bitmap.createScaledBitmap(src, (src.width * s).toInt().coerceAtLeast(1), (src.height * s).toInt().coerceAtLeast(1), true)
}
