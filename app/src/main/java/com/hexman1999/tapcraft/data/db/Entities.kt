package com.hexman1999.tapcraft.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "scan_history")
data class ScanHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uidHex: String,
    val tagType: String,
    val techListCsv: String,
    val atqaHex: String,
    val sakHex: String,
    val maxTransceive: Int,
    val dataFormat: String,
    val memoryUsedBytes: Int,
    val memoryMaxBytes: Int,
    val isWritable: Boolean,
    val canMakeReadOnly: Boolean,
    val isFormatted: Boolean,
    val recordsJson: String,
    val scannedAtMs: Long
)

@Entity(tableName = "saved_profiles")
data class SavedProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: String, // "WRITE" or "TASK"
    val payloadJson: String,
    val byteSize: Int,
    val itemCount: Int,
    val updatedAtMs: Long = System.currentTimeMillis()
)

/**
 * A tag the user has tied to a saved profile. The UID is the card's own identity, and the profile
 * name is copied in so the screen can say what a tag is bound to without a join.
 */
@Entity(tableName = "tag_bindings")
data class TagBindingEntity(
    @PrimaryKey val uidHex: String,
    val profileId: Long,
    val profileName: String,
    val boundAtMs: Long = System.currentTimeMillis()
)
