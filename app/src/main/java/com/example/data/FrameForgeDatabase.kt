package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ProjectEntity::class, ExportedVideoEntity::class],
    version = 1,
    exportSchema = false
)
abstract class FrameForgeDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao

    companion object {
        @Volatile
        private var INSTANCE: FrameForgeDatabase? = null

        fun getInstance(context: Context): FrameForgeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FrameForgeDatabase::class.java,
                    "frameforge_studio.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
