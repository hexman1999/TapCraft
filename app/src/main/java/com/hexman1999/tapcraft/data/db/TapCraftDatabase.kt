package com.hexman1999.tapcraft.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ScanHistoryEntity::class, SavedProfileEntity::class],
    version = 1,
    exportSchema = false
)
abstract class TapCraftDatabase : RoomDatabase() {
    abstract fun tapCraftDao(): TapCraftDao

    companion object {
        @Volatile
        private var INSTANCE: TapCraftDatabase? = null

        fun getInstance(context: Context): TapCraftDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TapCraftDatabase::class.java,
                    "tapcraft_db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
