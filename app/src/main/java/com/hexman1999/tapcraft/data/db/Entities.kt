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
