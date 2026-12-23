package com.framecraft.core.editor

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [SavedEditEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class FrameCraftDatabase : RoomDatabase() {
    abstract fun savedEditDao(): SavedEditDao

    companion object {
        @Volatile
        private var instance: FrameCraftDatabase? = null

        fun get(context: Context): FrameCraftDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    FrameCraftDatabase::class.java,
                    "framecraft_edits.db",
                ).build().also { instance = it }
            }
    }
}
