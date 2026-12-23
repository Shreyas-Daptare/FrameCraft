package com.framecraft.camera

import android.content.ContentUris
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.framecraft.camera.ui.editor.DevelopEditorScreen
import com.framecraft.camera.ui.library.LibraryScreen
import com.framecraft.camera.ui.settings.AppSettingsScreen
import com.framecraft.camera.ui.settings.SettingsScreen
import com.framecraft.camera.ui.viewfinder.ViewfinderScreen
import com.framecraft.core.ai.CredentialVault
import com.framecraft.core.editor.EditRecipe
import com.framecraft.core.editor.EditRecipeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun MainNavigation() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vault = remember { CredentialVault(context) }
    val recipeRepo = remember { EditRecipeRepository(context) }
    val backStack = rememberNavBackStack(ViewfinderRoute)

    var pendingFile by remember { mutableStateOf<File?>(null) }
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var pendingOutputUri by remember { mutableStateOf<Uri?>(null) }
    var pendingAspect by remember { mutableStateOf<Float?>(null) }
    var pendingInitialRecipe by remember { mutableStateOf(EditRecipe()) }
    var pendingHasStoredOriginal by remember { mutableStateOf(false) }
    var fromCamera by remember { mutableStateOf(false) }
    var aspectIndex by remember { mutableIntStateOf(0) }
    var lastThumb by remember { mutableStateOf<Bitmap?>(null) }

    // Cold-start Library thumbnail from newest MediaStore FrameCraft image
    LaunchedEffect(Unit) {
        if (lastThumb == null) {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val projection = arrayOf(MediaStore.Images.Media._ID)
                    val selection = "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ? AND ${MediaStore.Images.Media.IS_PENDING} = 0"
                    val args = arrayOf("Pictures/FrameCraft%")
                    val sortOrder = "${MediaStore.Images.Media.DATE_MODIFIED} DESC, ${MediaStore.Images.Media.DATE_ADDED} DESC"
                    context.contentResolver.query(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        projection,
                        selection,
                        args,
                        sortOrder,
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID))
                            val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                            runCatching {
                                context.contentResolver.loadThumbnail(uri, Size(160, 160), null)
                            }.getOrElse {
                                context.contentResolver.openInputStream(uri)?.use { stream ->
                                    val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
                                    BitmapFactory.decodeStream(stream, null, opts)
                                }
                            }
                        } else {
                            null
                        }
                    }
                }.getOrNull()
            }
            if (lastThumb == null && loaded != null) {
                lastThumb = loaded
            }
        }
    }

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryProvider = entryProvider {
            entry<ViewfinderRoute> {
                ViewfinderScreen(
                    vault = vault,
                    lastThumbnail = lastThumb,
                    aspectIndex = aspectIndex,
                    onAspectIndexChange = { aspectIndex = it },
                    onCapturedFile = { file, isCamera, aspect ->
                        pendingFile = file
                        pendingUri = null
                        pendingOutputUri = null
                        pendingAspect = aspect
                        pendingInitialRecipe = EditRecipe()
                        pendingHasStoredOriginal = false
                        fromCamera = isCamera
                        lastThumb = runCatching {
                            val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
                            BitmapFactory.decodeFile(file.absolutePath, opts)
                        }.getOrNull()
                        backStack.add(DevelopRoute)
                    },
                    onOpenAiProviders = { backStack.add(SettingsRoute) },
                    onOpenSettings = { backStack.add(AppSettingsRoute) },
                    onOpenLibrary = { backStack.add(LibraryRoute) },
                )
            }
            entry<DevelopRoute> {
                DevelopEditorScreen(
                    sourceFile = pendingFile,
                    sourceUri = pendingUri,
                    existingOutputUri = pendingOutputUri,
                    fromCameraCapture = fromCamera,
                    captureAspectRatio = pendingAspect,
                    initialRecipe = pendingInitialRecipe,
                    hasStoredOriginal = pendingHasStoredOriginal,
                    recipeRepository = recipeRepo,
                    onDone = { savedUri ->
                        if (savedUri != null) {
                            lastThumb = runCatching {
                                context.contentResolver.loadThumbnail(savedUri, Size(160, 160), null)
                            }.getOrNull()
                        }
                        if (fromCamera) pendingFile?.delete()
                        pendingFile = null
                        pendingUri = null
                        pendingOutputUri = null
                        pendingAspect = null
                        pendingInitialRecipe = EditRecipe()
                        pendingHasStoredOriginal = false
                        backStack.removeLastOrNull()
                    },
                    onCancelOrDelete = {
                        if (fromCamera) pendingFile?.delete()
                        pendingFile = null
                        pendingUri = null
                        pendingOutputUri = null
                        pendingAspect = null
                        pendingInitialRecipe = EditRecipe()
                        pendingHasStoredOriginal = false
                        backStack.removeLastOrNull()
                    },
                )
            }
            entry<SettingsRoute> {
                SettingsScreen(
                    vault = vault,
                    onBack = { backStack.removeLastOrNull() },
                )
            }
            entry<AppSettingsRoute> {
                AppSettingsScreen(
                    vault = vault,
                    onBack = { backStack.removeLastOrNull() },
                    onOpenAiProviders = { backStack.add(SettingsRoute) },
                )
            }
            entry<LibraryRoute> {
                LibraryScreen(
                    recipeRepository = recipeRepo,
                    onBack = { backStack.removeLastOrNull() },
                    onOpenPhoto = { uri ->
                        scope.launch {
                            val restored = recipeRepo.loadRecord(uri.toString())
                            pendingFile = restored?.originalFile
                            pendingUri = if (restored?.originalFile != null) null else uri
                            pendingOutputUri = uri
                            pendingAspect = restored?.aspectRatio
                            pendingInitialRecipe = restored?.recipe ?: EditRecipe()
                            pendingHasStoredOriginal = restored?.originalFile != null
                            fromCamera = false
                            backStack.add(DevelopRoute)
                        }
                    },
                )
            }
        },
    )
}
