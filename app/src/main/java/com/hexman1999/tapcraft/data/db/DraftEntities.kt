package com.hexman1999.tapcraft.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * The write queue and the task stack are works in progress, not saved profiles: the user builds
 * them over several sessions, so they are stored as drafts and restored when the app starts.
 */
@Entity(tableName = "draft_write_records")
data class DraftWriteRecordEntity(
    @PrimaryKey val id: String,
    val type: String,
    val primaryValue: String,
    val secondaryValue: String,
    val extraValue: String,
    val languageCode: String,
    val schemePrefix: String,
    val wifiAuth: String,
    val wifiHidden: Boolean,
    val socialPlatform: String,
    val orderIndex: Int
)

@Entity(tableName = "draft_tasks")
data class DraftTaskEntity(
    @PrimaryKey val id: String,
    val type: String,
    val param1: String,
    val param2: String,
    val enabled: Boolean,
    val orderIndex: Int
)
