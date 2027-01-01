package com.hexman1999.tapcraft.data.repository

import com.hexman1999.tapcraft.data.codec.NdefCodec
import com.hexman1999.tapcraft.data.db.DraftTaskEntity
import com.hexman1999.tapcraft.data.db.DraftWriteRecordEntity
import com.hexman1999.tapcraft.data.db.SavedProfileEntity
import com.hexman1999.tapcraft.data.db.TagBindingEntity
import com.hexman1999.tapcraft.data.db.ScanHistoryEntity
import com.hexman1999.tapcraft.data.db.TapCraftDao
import com.hexman1999.tapcraft.data.model.AutomationTask
import com.hexman1999.tapcraft.data.model.RecordType
import com.hexman1999.tapcraft.data.model.TaskType
import com.hexman1999.tapcraft.data.model.ScannedTagInfo
import com.hexman1999.tapcraft.data.model.WriteRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class TapCraftRepository(private val dao: TapCraftDao) {

    val scanHistory: Flow<List<ScannedTagInfo>> = dao.observeScanHistory().map { list ->
        list.map { it.toDomain() }
    }

    val allProfiles: Flow<List<SavedProfileEntity>> = dao.observeProfiles()
    val writeProfiles: Flow<List<SavedProfileEntity>> = dao.observeProfilesByKind("WRITE")
    val taskProfiles: Flow<List<SavedProfileEntity>> = dao.observeProfilesByKind("TASK")

    suspend fun saveScannedTag(tag: ScannedTagInfo): Long {
        return dao.insertScan(tag.toEntity())
    }

    suspend fun deleteScan(id: Long) = dao.deleteScanById(id)

    suspend fun clearScans() = dao.clearScanHistory()

    suspend fun saveWriteProfile(name: String, records: List<WriteRecord>): Long {
        val entity = SavedProfileEntity(
            name = name.trim().ifBlank { "Untitled Tag" },
            kind = "WRITE",
            payloadJson = NdefCodec.writeRecordsToJson(records),
            byteSize = NdefCodec.estimateMessageByteSize(records),
            itemCount = records.size
        )
        return dao.insertProfile(entity)
    }

    suspend fun saveTaskProfile(name: String, tasks: List<AutomationTask>): Long {
        val entity = SavedProfileEntity(
            name = name.trim().ifBlank { "Untitled Task Stack" },
            kind = "TASK",
            payloadJson = NdefCodec.tasksToJson(tasks),
            byteSize = NdefCodec.estimateTaskMessageByteSize(tasks),
            itemCount = tasks.size
        )
        return dao.insertProfile(entity)
    }

    suspend fun deleteProfile(id: Long) {
        dao.deleteTagBindingsForProfile(id)
        dao.deleteProfileById(id)
    }

    val tagBindings: Flow<List<TagBindingEntity>> = dao.observeTagBindings()

    suspend fun bindingFor(uidHex: String): TagBindingEntity? = dao.bindingFor(uidHex)

    suspend fun bindTag(uidHex: String, profile: SavedProfileEntity) {
        // One tag holds one profile, and one profile shows on one tag: rebinding either side
        // replaces the old pairing instead of leaving a stale one behind.
        dao.deleteTagBindingsForProfile(profile.id)
        dao.saveTagBinding(
            TagBindingEntity(uidHex = uidHex, profileId = profile.id, profileName = profile.name)
        )
    }

    suspend fun unbindTag(uidHex: String) = dao.deleteTagBinding(uidHex)

    suspend fun renameProfile(id: Long, name: String) {
        dao.renameProfile(id, name, System.currentTimeMillis())
        // The binding carries the name for display, so it moves with the rename.
        dao.renameTagBinding(id, name)
    }

    suspend fun allProfilesOnce(): List<SavedProfileEntity> = dao.allProfilesOnce()

    /**
     * Adds profiles that are not already present. Two profiles count as the same when they have
     * the same name, kind and payload, so re-importing a file does not duplicate anything.
     * Returns how many rows were added.
     */
    suspend fun importProfiles(profiles: List<SavedProfileEntity>): Int {
        if (profiles.isEmpty()) return 0
        val existing = dao.allProfilesOnce()
            .map { Triple(it.name, it.kind, it.payloadJson) }
            .toHashSet()
        val fresh = profiles.filter { Triple(it.name, it.kind, it.payloadJson) !in existing }
        if (fresh.isEmpty()) return 0
        dao.insertProfiles(fresh.map { it.copy(id = 0) })
        return fresh.size
    }

    // Drafts: the in-progress write queue and task stack.

    suspend fun loadDraftWriteRecords(): List<WriteRecord> =
        dao.loadDraftWriteRecords().map { it.toDomain() }

    suspend fun saveDraftWriteRecords(records: List<WriteRecord>) =
        dao.replaceDraftWriteRecords(records.map { it.toDraftEntity() })

    suspend fun loadDraftTasks(): List<AutomationTask> =
        dao.loadDraftTasks().map { it.toDomain() }

    suspend fun saveDraftTasks(tasks: List<AutomationTask>) =
        dao.replaceDraftTasks(tasks.map { it.toDraftEntity() })

    private fun DraftWriteRecordEntity.toDomain(): WriteRecord = WriteRecord(
        id = id,
        type = runCatching { RecordType.valueOf(type) }.getOrDefault(RecordType.TEXT),
        primaryValue = primaryValue,
        secondaryValue = secondaryValue,
        extraValue = extraValue,
        languageCode = languageCode,
        schemePrefix = schemePrefix,
        wifiAuth = wifiAuth,
        wifiHidden = wifiHidden,
        socialPlatform = socialPlatform,
        orderIndex = orderIndex
    )

    private fun WriteRecord.toDraftEntity(): DraftWriteRecordEntity = DraftWriteRecordEntity(
        id = id,
        type = type.name,
        primaryValue = primaryValue,
        secondaryValue = secondaryValue,
        extraValue = extraValue,
        languageCode = languageCode,
        schemePrefix = schemePrefix,
        wifiAuth = wifiAuth,
        wifiHidden = wifiHidden,
        socialPlatform = socialPlatform,
        orderIndex = orderIndex
    )

    private fun DraftTaskEntity.toDomain(): AutomationTask = AutomationTask(
        id = id,
        type = runCatching { TaskType.valueOf(type) }.getOrDefault(TaskType.SHOW_ALERT),
        param1 = param1,
        param2 = param2,
        enabled = enabled,
        orderIndex = orderIndex
    )

    private fun AutomationTask.toDraftEntity(): DraftTaskEntity = DraftTaskEntity(
        id = id,
        type = type.name,
        param1 = param1,
        param2 = param2,
        enabled = enabled,
        orderIndex = orderIndex
    )

    private fun ScanHistoryEntity.toDomain(): ScannedTagInfo = ScannedTagInfo(
        id = id,
        uidHex = uidHex,
        tagType = tagType,
        technologies = techListCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() },
        atqaHex = atqaHex,
        sakHex = sakHex,
        maxTransceive = maxTransceive,
        dataFormat = dataFormat,
        memoryUsedBytes = memoryUsedBytes,
        memoryMaxBytes = memoryMaxBytes,
        isWritable = isWritable,
        canMakeReadOnly = canMakeReadOnly,
        isFormatted = isFormatted,
        records = NdefCodec.parseRecordsFromJson(recordsJson),
        scannedAtMs = scannedAtMs
    )

    private fun ScannedTagInfo.toEntity(): ScanHistoryEntity = ScanHistoryEntity(
        uidHex = uidHex,
        tagType = tagType,
        techListCsv = technologies.joinToString(","),
        atqaHex = atqaHex,
        sakHex = sakHex,
        maxTransceive = maxTransceive,
        dataFormat = dataFormat,
        memoryUsedBytes = memoryUsedBytes,
        memoryMaxBytes = memoryMaxBytes,
        isWritable = isWritable,
        canMakeReadOnly = canMakeReadOnly,
        isFormatted = isFormatted,
        recordsJson = NdefCodec.parsedRecordsToJson(records),
        scannedAtMs = scannedAtMs
    )
}
