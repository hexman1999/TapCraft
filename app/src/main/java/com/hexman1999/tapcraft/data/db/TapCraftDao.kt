package com.hexman1999.tapcraft.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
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

    @Query("SELECT * FROM saved_profiles ORDER BY updatedAtMs DESC")
    suspend fun allProfilesOnce(): List<SavedProfileEntity>

    @Insert
    suspend fun insertProfiles(profiles: List<SavedProfileEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: SavedProfileEntity): Long

    @Query("UPDATE saved_profiles SET name = :name, updatedAtMs = :nowMs WHERE id = :id")
    suspend fun renameProfile(id: Long, name: String, nowMs: Long)

    @Query("SELECT * FROM tag_bindings ORDER BY boundAtMs DESC")
    fun observeTagBindings(): Flow<List<TagBindingEntity>>

    @Query("SELECT * FROM tag_bindings WHERE uidHex = :uidHex LIMIT 1")
    suspend fun bindingFor(uidHex: String): TagBindingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTagBinding(binding: TagBindingEntity)

    @Query("UPDATE tag_bindings SET profileName = :name WHERE profileId = :profileId")
    suspend fun renameTagBinding(profileId: Long, name: String)

    @Query("DELETE FROM tag_bindings WHERE uidHex = :uidHex")
    suspend fun deleteTagBinding(uidHex: String)

    @Query("DELETE FROM tag_bindings WHERE profileId = :profileId")
    suspend fun deleteTagBindingsForProfile(profileId: Long)

    @Query("DELETE FROM saved_profiles WHERE id = :id")
    suspend fun deleteProfileById(id: Long)

    // Drafts: the write queue and the task stack, kept across app restarts.

    @Query("SELECT * FROM draft_write_records ORDER BY orderIndex ASC")
    suspend fun loadDraftWriteRecords(): List<DraftWriteRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDraftWriteRecords(records: List<DraftWriteRecordEntity>)

    @Query("DELETE FROM draft_write_records")
    suspend fun clearDraftWriteRecords()

    @Transaction
    suspend fun replaceDraftWriteRecords(records: List<DraftWriteRecordEntity>) {
        clearDraftWriteRecords()
        insertDraftWriteRecords(records)
    }

    @Query("SELECT * FROM draft_tasks ORDER BY orderIndex ASC")
    suspend fun loadDraftTasks(): List<DraftTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDraftTasks(tasks: List<DraftTaskEntity>)

    @Query("DELETE FROM draft_tasks")
    suspend fun clearDraftTasks()

    @Transaction
    suspend fun replaceDraftTasks(tasks: List<DraftTaskEntity>) {
        clearDraftTasks()
        insertDraftTasks(tasks)
    }
}
