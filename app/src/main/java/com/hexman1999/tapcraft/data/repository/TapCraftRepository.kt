package com.hexman1999.tapcraft.data.repository

import com.hexman1999.tapcraft.data.codec.NdefCodec
import com.hexman1999.tapcraft.data.db.SavedProfileEntity
import com.hexman1999.tapcraft.data.db.ScanHistoryEntity
import com.hexman1999.tapcraft.data.db.TapCraftDao
import com.hexman1999.tapcraft.data.model.AutomationTask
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

    suspend fun deleteProfile(id: Long) = dao.deleteProfileById(id)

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
