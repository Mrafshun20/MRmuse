package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SiteCredentialEntity::class,
        SavedMissionEntity::class,
        RunHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MuseDatabase : RoomDatabase() {
    abstract fun museDao(): MuseDao

    companion object {
        @Volatile
        private var INSTANCE: MuseDatabase? = null

        fun getInstance(context: Context): MuseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MuseDatabase::class.java,
                    "muse_agent_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
