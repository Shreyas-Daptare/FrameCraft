package com.framecraft.core.editor

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedEditDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SavedEditEntity): Long

    @Query("SELECT * FROM saved_edits WHERE output_uri = :outputUri LIMIT 1")
    suspend fun findByOutputUri(outputUri: String): SavedEditEntity?

    @Query("SELECT * FROM saved_edits ORDER BY updated_at DESC")
    fun observeAll(): Flow<List<SavedEditEntity>>

    @Query("SELECT * FROM saved_edits ORDER BY updated_at DESC")
    suspend fun listAll(): List<SavedEditEntity>

    @Query("DELETE FROM saved_edits WHERE output_uri = :outputUri")
    suspend fun deleteByOutputUri(outputUri: String): Int
}
