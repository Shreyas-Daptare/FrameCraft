package com.framecraft.camera.ui.library

import android.content.ContentUris
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.MediaStore
import android.util.Size
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import com.framecraft.camera.ui.theme.SheetSurface
import com.framecraft.camera.ui.theme.TextPrimary
import com.framecraft.camera.ui.theme.TextSecondary
import com.framecraft.core.editor.ContactSheetComposer
import com.framecraft.core.editor.ContactSheetLayoutCalculator
import com.framecraft.core.editor.EditRecipeRepository
import com.framecraft.core.editor.MediaStoreExporter
import com.framecraft.core.editor.SavedEditEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import kotlin.math.max

private enum class LibraryFilter(val label: String) {
    ALL("All"),
    PHOTOS("Photos"),
    SHEETS("Sheets"),
}

private data class LibraryItem(
    val uri: Uri,
    val thumb: Bitmap?,
    val displayName: String,
) {
    val isSheet: Boolean
        get() = displayName.startsWith("FRAMECRAFT_SHEET_")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    recipeRepository: EditRecipeRepository,
    onBack: () -> Unit,
    onOpenPhoto: (Uri) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val monoTypeface = remember { ResourcesCompat.getFont(context, R.font.jetbrains_mono) }
    val serifTypeface = remember { ResourcesCompat.getFont(context, R.font.newsreader_regular) }

    var items by remember { mutableStateOf<List<LibraryItem>>(emptyList()) }
    var recipesByUri by remember { mutableStateOf<Map<String, SavedEditEntity>>(emptyMap()) }
    var reloadTick by remember { mutableIntStateOf(0) }
    var activeFilter by remember { mutableStateOf(LibraryFilter.PHOTOS) }

    var selectionMode by remember { mutableStateOf(false) }
    val selectedUris = remember { mutableStateListOf<Uri>() }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showSheetBuilder by remember { mutableStateOf(false) }
    var heroIndex by remember { mutableIntStateOf(0) }
    var rollLabel by remember { mutableStateOf("FRAMECRAFT 400") }
    var isBuildingSheet by remember { mutableStateOf(false) }

    fun exitSelection() {
        selectionMode = false
        selectedUris.clear()
    }

    fun toggleSelection(uri: Uri) {
        if (selectedUris.contains(uri)) {
            selectedUris.remove(uri)
            if (selectedUris.isEmpty()) selectionMode = false
        } else {
            selectedUris.add(uri)
        }
    }

    LaunchedEffect(reloadTick) {
        val loaded = withContext(Dispatchers.IO) {
            val result = mutableListOf<LibraryItem>()
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.RELATIVE_PATH,
                MediaStore.Images.Media.DISPLAY_NAME,
            )
            val sel = "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ? AND ${MediaStore.Images.Media.IS_PENDING} = 0"
            val args = arrayOf("%FrameCraft%")
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                sel,
                args,
                "${MediaStore.Images.Media.DATE_ADDED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                while (cursor.moveToNext() && result.size < 300) {
                    val id = cursor.getLong(idCol)
                    val displayName = cursor.getString(nameCol).orEmpty()
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    val thumb = runCatching {
                        context.contentResolver.loadThumbnail(uri, Size(360, 480), null)
                    }.getOrNull()
                    result.add(LibraryItem(uri, thumb, displayName))
                }
            }
            val map = runCatching { recipeRepository.recipeSummaryByOutputUri() }.getOrDefault(emptyMap())
            result to map
        }
        items = loaded.first
        recipesByUri = loaded.second
        val existingSet = loaded.first.mapTo(HashSet()) { it.uri }
        selectedUris.retainAll(existingSet)
        if (selectedUris.isEmpty() && selectionMode && loaded.first.isEmpty()) {
            selectionMode = false
        }
    }

    val filteredItems = remember(items, activeFilter) {
        when (activeFilter) {
            LibraryFilter.ALL -> items
            LibraryFilter.PHOTOS -> items.filterNot { it.isSheet }
            LibraryFilter.SHEETS -> items.filter { it.isSheet }
        }
    }

    val itemsByUri = remember(items) { items.associateBy { it.uri } }

    fun shareSelected() {
        val uris = selectedUris.toList()
        if (uris.isEmpty()) return
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uris.first())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "image/jpeg"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        context.startActivity(Intent.createChooser(intent, if (uris.size == 1) "Share photo" else "Share ${uris.size} photos"))
    }

    fun deleteSelected() {
        val uris = selectedUris.toList()
        if (uris.isEmpty()) return
        scope.launch {
            val deletedCount = withContext(Dispatchers.IO) {
                var count = 0
                for (uri in uris) {
                    val rows = runCatching { context.contentResolver.delete(uri, null, null) }.getOrDefault(0)
                    runCatching { recipeRepository.deleteRecord(uri.toString()) }
                    if (rows > 0) count++
                }
                count
            }
            exitSelection()
            reloadTick++
            Toast.makeText(
                context,
                if (deletedCount == 1) "Deleted 1 item" else "Deleted $deletedCount items",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun buildContactSheet() {
        val uris = selectedUris.take(ContactSheetLayoutCalculator.MAX_ITEMS)
        if (uris.isEmpty()) return
        val chosenHero = heroIndex.coerceIn(0, uris.lastIndex)
        val label = rollLabel.trim().ifBlank { "FRAMECRAFT 400" }
        isBuildingSheet = true
        scope.launch {
            val res = withContext(Dispatchers.Default) {
                runCatching {
                    val bitmaps = uris.mapNotNull { uri ->
                        decodeSampledRotatedBitmap(context.contentResolver, uri, maxEdge = 1400)
                    }
                    require(bitmaps.isNotEmpty()) { "Could not read selected frames" }
                    val sheet = ContactSheetComposer.compose(
                        bitmaps = bitmaps,
                        filmLabel = label,
                        heroIndex = chosenHero.coerceIn(0, bitmaps.lastIndex),
                        monoTypeface = monoTypeface,
                        serifTypeface = serifTypeface,
                    )
                    bitmaps.forEach { it.recycle() }
                    val saved = MediaStoreExporter.saveJpegToGallery(
                        context = context,
                        bitmap = sheet,
                        displayName = "FRAMECRAFT_SHEET_${System.currentTimeMillis()}.jpg",
                    )
                    sheet.recycle()
                    saved.getOrThrow()
                }
            }
            isBuildingSheet = false
            res.onSuccess {
                showSheetBuilder = false
                exitSelection()
                activeFilter = LibraryFilter.SHEETS
                reloadTick++
                Toast.makeText(context, "Contact sheet saved to Pictures/FrameCraft", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, "Sheet failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val filterChipsRow: @Composable (Modifier) -> Unit = { rowMod ->
        Row(
            modifier = rowMod.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 6.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val allCount = items.size
            val photoCount = items.count { !it.isSheet }
            val sheetCount = items.count { it.isSheet }
            LibraryFilter.entries.forEach { filter ->
                val selected = activeFilter == filter
                val count = when (filter) {
                    LibraryFilter.ALL -> allCount
                    LibraryFilter.PHOTOS -> photoCount
                    LibraryFilter.SHEETS -> sheetCount
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (selected) ExoticSkyContainer else GlassPill)
                        .border(1.dp, if (selected) ExoticSky else GlassBorder, RoundedCornerShape(18.dp))
                        .clickable { activeFilter = filter }
                        .padding(
                            horizontal = if (isLandscape) 11.dp else 14.dp,
                            vertical = if (isLandscape) 5.dp else 6.dp,
                        ),
                ) {
                    Text(
                        "${filter.label} ($count)",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                        color = if (selected) ExoticSky else TextSecondary,
                    )
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .systemBarsPadding()
            .displayCutoutPadding(),
    ) {
        if (isLandscape) {
            // ─── Compact Single-Row Landscape Header + Filter Chips ─────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (selectionMode) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        IconButton(onClick = { exitSelection() }, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel selection", tint = TextPrimary)
                        }
                        Text(
                            if (selectedUris.isEmpty()) "Select photos" else "${selectedUris.size} selected",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Pick 1–${ContactSheetLayoutCalculator.MAX_ITEMS} for a contact sheet",
                            style = MaterialTheme.typography.bodySmall,
                            color = ExoticSky,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.widthIn(max = 240.dp),
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                        }
                        Column {
                            Text(
                                "FrameCraft Library",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val countLabel = when (activeFilter) {
                                LibraryFilter.ALL -> "${filteredItems.size} saved items"
                                LibraryFilter.PHOTOS -> "${filteredItems.size} saved photos"
                                LibraryFilter.SHEETS -> "${filteredItems.size} contact sheets"
                            }
                            Text(countLabel, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1)
                        }
                    }

                    filterChipsRow(Modifier.weight(1f))

                    if (filteredItems.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(GlassPill)
                                .border(1.dp, GlassBorder, RoundedCornerShape(18.dp))
                                .clickable { selectionMode = true }
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.GridView, contentDescription = "Select or Sheet", tint = ExoticSky, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Sheet", style = MaterialTheme.typography.labelMedium, color = TextPrimary, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        } else {
            // ─── Top Bar ─────────────────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (selectionMode) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { exitSelection() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel selection", tint = TextPrimary)
                        }
                        Column {
                            Text(
                                if (selectedUris.isEmpty()) "Select photos" else "${selectedUris.size} selected",
                                style = MaterialTheme.typography.headlineSmall,
                                color = TextPrimary,
                            )
                            Text(
                                "Pick 1–${ContactSheetLayoutCalculator.MAX_ITEMS} for a contact sheet",
                                style = MaterialTheme.typography.bodySmall,
                                color = ExoticSky,
                            )
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                        }
                        Column {
                            Text("FrameCraft Library", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                            val countLabel = when (activeFilter) {
                                LibraryFilter.ALL -> "${filteredItems.size} saved items"
                                LibraryFilter.PHOTOS -> "${filteredItems.size} saved photos"
                                LibraryFilter.SHEETS -> "${filteredItems.size} contact sheets"
                            }
                            Text(countLabel, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                    if (filteredItems.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(GlassPill)
                                .border(1.dp, GlassBorder, RoundedCornerShape(18.dp))
                                .clickable {
                                    selectionMode = true
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.GridView, contentDescription = "Select or Sheet", tint = ExoticSky, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Sheet", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                        }
                    }
                }
            }

            // ─── Filter Chips (All | Photos | Sheets) ────────────────────────
            filterChipsRow(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
            )

            Spacer(Modifier.height(6.dp))
        }

        // ─── Photo Grid ──────────────────────────────────────────────────────
        if (filteredItems.isEmpty()) {
            val emptyMessage = when (activeFilter) {
                LibraryFilter.ALL -> "No saved shots yet — go frame something!"
                LibraryFilter.PHOTOS -> "No saved photos yet — go frame something!"
                LibraryFilter.SHEETS -> "No contact sheets yet — long-press photos to build one!"
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(emptyMessage, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (isLandscape) 5 else 3),
                contentPadding = PaddingValues(if (isLandscape) 10.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                items(filteredItems, key = { it.uri.toString() }) { item ->
                    val savedMeta = recipesByUri[item.uri.toString()]
                    val useFit = savedMeta?.frameStyle == "SPECS" || item.isSheet
                    val selIdx = selectedUris.indexOf(item.uri)
                    val isSelected = selIdx >= 0

                    Box(
                        modifier = Modifier
                            .aspectRatio(0.75f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(ElevatedCard)
                            .border(
                                width = if (isSelected) 2.dp else 0.dp,
                                color = if (isSelected) ExoticSky else Color.Transparent,
                                shape = RoundedCornerShape(8.dp),
                            )
                            .combinedClickable(
                                onClick = {
                                    if (selectionMode) {
                                        toggleSelection(item.uri)
                                    } else {
                                        onOpenPhoto(item.uri)
                                    }
                                },
                                onLongClick = {
                                    if (!selectionMode) selectionMode = true
                                    if (!isSelected) selectedUris.add(item.uri)
                                },
                            ),
                    ) {
                        item.thumb?.let {
                            Image(
                                it.asImageBitmap(),
                                contentDescription = null,
                                contentScale = if (useFit) ContentScale.Fit else ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(if (useFit) Modifier.padding(4.dp) else Modifier),
                            )
                        }
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(ExoticSky.copy(alpha = 0.14f)),
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(6.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(ExoticSky),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "${selIdx + 1}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ObsidianBlack,
                                )
                            }
                        }
                        if (savedMeta != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(ExoticOrchid),
                            )
                        }
                    }
                }
            }
        }

        // ─── Selection Mode Bottom Bar ───────────────────────────────────────
        if (selectionMode) {
            val hasSelection = selectedUris.isNotEmpty()
            val canBuildSheet = selectedUris.size in 1..ContactSheetLayoutCalculator.MAX_ITEMS
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DarkChrome)
                    .border(width = 1.dp, color = GlassBorder)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        enabled = hasSelection,
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(GlassPill),
                    ) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = "Delete selected",
                            tint = if (hasSelection) DangerCoral else TextSecondary.copy(alpha = 0.4f),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(
                        enabled = hasSelection,
                        onClick = { shareSelected() },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(GlassPill),
                    ) {
                        Icon(
                            Icons.Rounded.Share,
                            contentDescription = "Share selected",
                            tint = if (hasSelection) ExoticSky else TextSecondary.copy(alpha = 0.4f),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .background(if (canBuildSheet) ExoticAuraBrush else androidx.compose.ui.graphics.SolidColor(GlassPill))
                        .clickable(enabled = hasSelection && !isBuildingSheet) {
                            if (selectedUris.size > ContactSheetLayoutCalculator.MAX_ITEMS) {
                                Toast.makeText(
                                    context,
                                    "Select up to ${ContactSheetLayoutCalculator.MAX_ITEMS} photos for a contact sheet",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            } else {
                                heroIndex = 0
                                rollLabel = "FRAMECRAFT 400"
                                showSheetBuilder = true
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.GridView,
                        contentDescription = null,
                        tint = if (canBuildSheet) TextPrimary else TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (selectedUris.size > ContactSheetLayoutCalculator.MAX_ITEMS) {
                            "Max ${ContactSheetLayoutCalculator.MAX_ITEMS} for Sheet"
                        } else {
                            "Create Sheet (${selectedUris.size})"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (canBuildSheet) TextPrimary else TextSecondary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = SheetSurface,
            title = {
                Text(
                    if (selectedUris.size == 1) "Delete 1 photo?" else "Delete ${selectedUris.size} photos?",
                    color = TextPrimary,
                )
            },
            text = {
                Text(
                    "Selected items will be removed from your Library and Gallery.",
                    color = TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        deleteSelected()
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

    if (showSheetBuilder) {
        val sheetUris = selectedUris.take(ContactSheetLayoutCalculator.MAX_ITEMS)
        val rows = sheetUris.chunked(3)
        val heroPickerGrid: @Composable (Modifier, Float) -> Unit = { gridModifier, tileAspect ->
            Column(
                modifier = gridModifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                rows.forEachIndexed { rowIdx, rowUris ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        rowUris.forEachIndexed { colIdx, uri ->
                            val idx = rowIdx * 3 + colIdx
                            val isHero = idx == heroIndex
                            val thumb = itemsByUri[uri]?.thumb
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(tileAspect)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ElevatedCard)
                                    .border(
                                        width = if (isHero) 2.dp else 1.dp,
                                        color = if (isHero) ExoticOrchid else GlassBorder,
                                        shape = RoundedCornerShape(8.dp),
                                    )
                                    .clickable(enabled = !isBuildingSheet) { heroIndex = idx },
                            ) {
                                thumb?.let {
                                    Image(
                                        it.asImageBitmap(),
                                        contentDescription = "Frame ${idx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 4.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (isHero) ExoticOrchid else Color.Black.copy(alpha = 0.65f),
                                        )
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                ) {
                                    Text(
                                        if (isHero) "HERO" else "${(idx + 1).toString().padStart(2, '0')}",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isHero) ObsidianBlack else TextPrimary,
                                    )
                                }
                            }
                        }
                        repeat(3 - rowUris.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        val actionButtonsRow: @Composable () -> Unit = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    enabled = !isBuildingSheet,
                    onClick = { showSheetBuilder = false },
                ) {
                    Text("Cancel", color = TextSecondary)
                }
                Spacer(Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(ExoticAuraBrush)
                        .clickable(enabled = !isBuildingSheet) { buildContactSheet() }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isBuildingSheet) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = TextPrimary)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        if (isBuildingSheet) "Saving…" else "Save Sheet",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        Dialog(
            onDismissRequest = { if (!isBuildingSheet) showSheetBuilder = false },
            properties = DialogProperties(usePlatformDefaultWidth = !isLandscape),
        ) {
            if (isLandscape) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .heightIn(max = (configuration.screenHeightDp - 28).dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(SheetSurface)
                        .border(1.dp, GlassBorder, RoundedCornerShape(20.dp))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1.15f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column {
                            Text("Contact Sheet Builder", style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1)
                            Text(
                                "Tap a frame to mark the hero (Orchid ring)",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        heroPickerGrid(Modifier.weight(1f).fillMaxWidth(), 0.95f)
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(GlassBorder),
                    )

                    Column(
                        modifier = Modifier
                            .weight(0.85f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "${sheetUris.size} frame${if (sheetUris.size == 1) "" else "s"} selected",
                                style = MaterialTheme.typography.labelMedium,
                                color = ExoticSky,
                            )
                            OutlinedTextField(
                                value = rollLabel,
                                onValueChange = { if (it.length <= 28) rollLabel = it },
                                label = { Text("Roll label") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ExoticSky,
                                    unfocusedBorderColor = GlassBorder,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary,
                                    focusedLabelColor = ExoticSky,
                                    unfocusedLabelColor = TextSecondary,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        actionButtonsRow()
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = (configuration.screenHeightDp - 64).dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(SheetSurface)
                        .border(1.dp, GlassBorder, RoundedCornerShape(20.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column {
                        Text("Contact Sheet Builder", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                        Text(
                            "Tap a frame to mark the hero (Orchid ring)",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }

                    // Compact 3-column preview grid for hero selection
                    heroPickerGrid(Modifier.weight(1f, fill = false).fillMaxWidth(), 0.78f)

                    OutlinedTextField(
                        value = rollLabel,
                        onValueChange = { if (it.length <= 28) rollLabel = it },
                        label = { Text("Roll label") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ExoticSky,
                            unfocusedBorderColor = GlassBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedLabelColor = ExoticSky,
                            unfocusedLabelColor = TextSecondary,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    actionButtonsRow()
                }
            }
        }
    }
}

private fun decodeSampledRotatedBitmap(
    resolver: android.content.ContentResolver,
    uri: Uri,
    maxEdge: Int,
): Bitmap? {
    val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    val orientation = runCatching {
        ByteArrayInputStream(bytes).use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    val longest = max(bounds.outWidth, bounds.outHeight)
    while (longest / sample > maxEdge) sample *= 2
    val decoded = BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply { inSampleSize = sample },
    ) ?: return null
    val deg = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> return decoded
    }
    val matrix = Matrix().apply { postRotate(deg) }
    val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    if (rotated !== decoded) decoded.recycle()
    return rotated
}
