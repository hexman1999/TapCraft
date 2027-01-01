package com.hexman1999.tapcraft.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TapCraftDao {
    @Query("SELECT * FROM scan_history ORDER BY scannedAtMs DESC")
    fun observeScanHistory(): Flow<List<ScanHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScan(entity: ScanHistoryEntity): Long

    @Query("DELETE FROM scan_history WHERE id = :id")
    suspend fun deleteScanById(id: Long)

    @Query("DELETE FROM scan_history")
    suspend fun clearScanHistory()

    @Query("SELECT * FROM saved_profiles ORDER BY updatedAtMs DESC")
    fun observeProfiles(): Flow<List<SavedProfileEntity>>

    @Query("SELECT * FROM saved_profiles WHERE kind = :kind ORDER BY updatedAtMs DESC")
    fun observeProfilesByKind(kind: String): Flow<List<SavedProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: SavedProfileEntity): Long

    @Query("DELETE FROM saved_profiles WHERE id = :id")
    suspend fun deleteProfileById(id: Long)
}
