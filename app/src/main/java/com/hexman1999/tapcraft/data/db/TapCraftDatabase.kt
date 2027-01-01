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
        DraftTaskEntity::class,
        TagBindingEntity::class
    ],
    version = 3,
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

        /**
         * Adds the tag bindings table. Scans, profiles and drafts are untouched, so upgrading
         * cannot lose a user's history or their unsaved work.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tag_bindings` (" +
                        "`uidHex` TEXT NOT NULL, `profileId` INTEGER NOT NULL, " +
                        "`profileName` TEXT NOT NULL, `boundAtMs` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`uidHex`))"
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
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
