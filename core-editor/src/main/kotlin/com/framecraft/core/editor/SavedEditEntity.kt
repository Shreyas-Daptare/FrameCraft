package com.framecraft.core.editor

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Persists a non-destructive [EditRecipe] linked to an untouched original image
 * and its exported MediaStore JPEG URI so Library re-edits never double-process.
 */
@Entity(
    tableName = "saved_edits",
    indices = [
        Index(value = ["output_uri"], unique = true),
        Index(value = ["updated_at"]),
    ],
)
data class SavedEditEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "output_uri")
    val outputUri: String,
    @ColumnInfo(name = "original_path")
    val originalPath: String,
    @ColumnInfo(name = "recipe_json")
    val recipeJson: String,
    @ColumnInfo(name = "aspect_ratio")
    val aspectRatio: Float? = null,
    @ColumnInfo(name = "look_id")
    val lookId: String = "original",
    @ColumnInfo(name = "frame_style")
    val frameStyle: String = FrameStyle.PLAIN.name,
    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis(),
)
