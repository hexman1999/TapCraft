package com.hexman1999.tapcraft.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ScanHistoryEntity::class,
        SavedProfileEntity::class,
        DraftWriteRecordEntity::class,
        DraftTaskEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class TapCraftDatabase : RoomDatabase() {
    abstract fun tapCraftDao(): TapCraftDao

    companion object {
        /**
         * Adds the two draft tables. Scans and profiles are left untouched: this is the first
         * version bump, so nobody's history is lost by upgrading.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `draft_write_records` (" +
                        "`id` TEXT NOT NULL, `type` TEXT NOT NULL, `primaryValue` TEXT NOT NULL, " +
                        "`secondaryValue` TEXT NOT NULL, `extraValue` TEXT NOT NULL, " +
                        "`languageCode` TEXT NOT NULL, `schemePrefix` TEXT NOT NULL, " +
                        "`wifiAuth` TEXT NOT NULL, `wifiHidden` INTEGER NOT NULL, " +
                        "`socialPlatform` TEXT NOT NULL, `orderIndex` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `draft_tasks` (" +
                        "`id` TEXT NOT NULL, `type` TEXT NOT NULL, `param1` TEXT NOT NULL, " +
                        "`param2` TEXT NOT NULL, `enabled` INTEGER NOT NULL, " +
                        "`orderIndex` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
            }
        }

        @Volatile
        private var INSTANCE: TapCraftDatabase? = null

        fun getInstance(context: Context): TapCraftDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TapCraftDatabase::class.java,
                    "tapcraft_db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
