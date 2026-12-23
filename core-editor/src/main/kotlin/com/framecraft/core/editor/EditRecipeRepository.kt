package com.framecraft.core.editor

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * Pure-JVM JSON codec for [EditRecipe] so serialization is covered by unit tests
 * without Robolectric/Android.
 */
object EditRecipeCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(recipe: EditRecipe): String = json.encodeToString(EditRecipe.serializer(), recipe)

    fun decode(raw: String): EditRecipe? = runCatching {
        json.decodeFromString(EditRecipe.serializer(), raw)
    }.getOrNull()
}

data class RestoredEditRecord(
    val outputUri: String,
    val originalFile: File?,
    val recipe: EditRecipe,
    val aspectRatio: Float?,
    val createdAt: Long,
)

/**
 * Coordinates untouched-original archiving inside app-private storage (`filesDir/originals/`)
 * and Room persistence in [FrameCraftDatabase] so reopening a saved frame from Library
 * restores the exact sliders, look, border, date stamp, and ungraded source image.
 */
class EditRecipeRepository(context: Context) {
    private val appContext = context.applicationContext
    private val dao = FrameCraftDatabase.get(appContext).savedEditDao()
    private val originalsDir: File
        get() = File(appContext.filesDir, "originals").apply { mkdirs() }

    /**
     * Copies [sourceFile] into private `originals/` (unless already stored there) and
     * records [recipe] mapped to [outputUri].
     */
    suspend fun saveRecord(
        outputUri: String,
        recipe: EditRecipe,
        sourceFile: File?,
        existingOriginalPath: String? = null,
        aspectRatio: Float? = null,
    ): SavedEditEntity = withContext(Dispatchers.IO) {
        val archivedOriginalPath = when {
            !existingOriginalPath.isNullOrBlank() && File(existingOriginalPath).exists() -> existingOriginalPath
            sourceFile != null && sourceFile.exists() -> {
                if (sourceFile.canonicalPath.startsWith(originalsDir.canonicalPath)) {
                    sourceFile.absolutePath
                } else {
                    val dest = File(originalsDir, "orig_${UUID.randomUUID()}.jpg")
                    sourceFile.copyTo(dest, overwrite = true)
                    dest.absolutePath
                }
            }
            else -> existingOriginalPath.orEmpty()
        }
        val existing = dao.findByOutputUri(outputUri)
        val now = System.currentTimeMillis()
        val entity = SavedEditEntity(
            id = existing?.id ?: 0L,
            outputUri = outputUri,
            originalPath = archivedOriginalPath,
            recipeJson = EditRecipeCodec.encode(recipe),
            aspectRatio = aspectRatio ?: existing?.aspectRatio,
            lookId = recipe.lookId,
            frameStyle = recipe.frameStyle.name,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )
        dao.upsert(entity)
        entity
    }

    suspend fun loadRecord(outputUri: String): RestoredEditRecord? = withContext(Dispatchers.IO) {
        val entity = dao.findByOutputUri(outputUri) ?: return@withContext null
        val recipe = EditRecipeCodec.decode(entity.recipeJson) ?: return@withContext null
        val orig = entity.originalPath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
        RestoredEditRecord(
            outputUri = entity.outputUri,
            originalFile = orig,
            recipe = recipe,
            aspectRatio = entity.aspectRatio,
            createdAt = entity.createdAt,
        )
    }

    suspend fun deleteRecord(outputUri: String, removeUnreferencedOriginal: Boolean = true) = withContext(Dispatchers.IO) {
        val existing = dao.findByOutputUri(outputUri)
        dao.deleteByOutputUri(outputUri)
        if (removeUnreferencedOriginal && existing != null && existing.originalPath.isNotBlank()) {
            val stillUsed = dao.listAll().any { it.originalPath == existing.originalPath }
            if (!stillUsed) {
                runCatching {
                    val f = File(existing.originalPath)
                    if (f.exists() && f.canonicalPath.startsWith(originalsDir.canonicalPath)) {
                        f.delete()
                    }
                }
            }
        }
    }

    suspend fun recipeSummaryByOutputUri(): Map<String, SavedEditEntity> = withContext(Dispatchers.IO) {
        dao.listAll().associateBy { it.outputUri }
    }
}
