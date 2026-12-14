package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PlaceEntity::class, ObstacleReportEntity::class],
    version = 1,
    exportSchema = false
)
abstract class RaahSaathiDatabase : RoomDatabase() {
    abstract fun placeDao(): PlaceDao
    abstract fun obstacleReportDao(): ObstacleReportDao

    companion object {
        @Volatile
        private var INSTANCE: RaahSaathiDatabase? = null

        fun getInstance(context: Context): RaahSaathiDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RaahSaathiDatabase::class.java,
                    "raahsaathi_local.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
