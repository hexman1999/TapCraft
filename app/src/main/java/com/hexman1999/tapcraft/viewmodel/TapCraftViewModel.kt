package com.hexman1999.tapcraft.viewmodel

import android.app.Application
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.nfc.NdefMessage
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.MifareClassic
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hexman1999.tapcraft.TapCraftApplication
import com.hexman1999.tapcraft.data.codec.NdefCodec
import com.hexman1999.tapcraft.data.codec.ProfileArchive
import com.hexman1999.tapcraft.data.codec.TaskPayloadValidator
import com.hexman1999.tapcraft.data.db.SavedProfileEntity
import com.hexman1999.tapcraft.data.db.TagBindingEntity
import com.hexman1999.tapcraft.data.model.AutomationTask
import com.hexman1999.tapcraft.data.model.NfcHardwareStatus
import com.hexman1999.tapcraft.data.model.NfcSessionMode
import com.hexman1999.tapcraft.data.model.RawCommandLog
import com.hexman1999.tapcraft.data.model.RecordType
import com.hexman1999.tapcraft.data.model.ScannedTagInfo
import com.hexman1999.tapcraft.data.model.TaskType
import com.hexman1999.tapcraft.data.model.MifareCard
import com.hexman1999.tapcraft.data.model.Type2MemoryDump
import com.hexman1999.tapcraft.data.model.UserPreferences
import com.hexman1999.tapcraft.data.model.WriteRecord
import com.hexman1999.tapcraft.nfc.NfcHardwareEngine
import com.hexman1999.tapcraft.nfc.NfcOperationResult
import com.hexman1999.tapcraft.nfc.WriteFit
import com.hexman1999.tapcraft.nfc.TaskExecutor
import com.hexman1999.tapcraft.hce.EmulatedNdef
import com.hexman1999.tapcraft.nfc.MifareClassicReader
import com.hexman1999.tapcraft.nfc.MifareClassicFormat
import com.hexman1999.tapcraft.nfc.MifareKeyProbe
import com.hexman1999.tapcraft.nfc.MifareRepair
import com.hexman1999.tapcraft.nfc.MifareReport
import com.hexman1999.tapcraft.nfc.MifareWriteProtect
import com.hexman1999.tapcraft.nfc.NtagPassword
import com.hexman1999.tapcraft.nfc.Type2MemoryReader
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A validated task stack from outside the app, waiting for the user to approve it. */
data class PendingTaskStack(
    val tasks: List<AutomationTask>,
    val rejected: List<String> = emptyList(),
    val sourceName: String? = null
)

data class NfcOverlayState(
    val mode: NfcSessionMode = NfcSessionMode.IDLE,
    val title: String = "",
    val subtitle: String = "",
    val isSuccess: Boolean? = null,
    val statusText: String = "",
    val infiniteCount: Int = 0
)

class TapCraftViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as TapCraftApplication
    private val repository = app.repository
    private val prefsRepo = app.preferencesRepository
    private val taskExecutor = TaskExecutor(application.applicationContext)

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UserPreferences()
    )

    val scanHistory: StateFlow<List<ScannedTagInfo>> = repository.scanHistory.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val allProfiles: StateFlow<List<SavedProfileEntity>> = repository.allProfiles.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _hardwareStatus = MutableStateFlow(NfcHardwareStatus.UNAVAILABLE)
    val hardwareStatus: StateFlow<NfcHardwareStatus> = _hardwareStatus.asStateFlow()

    private var pendingMifareKey: ByteArray? = null

    private var pendingProbeSector: Int? = null
    private var pendingProbePassword: String? = null

    private var pendingBindProfile: SavedProfileEntity? = null
    private var pendingBindProfileName: String? = null

    val tagBindings: StateFlow<List<TagBindingEntity>> = repository.tagBindings.stateIn(
        viewModelScope,
        kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    /** A profile whose tag was just tapped, waiting for the user to say yes. */
    private val _boundProfilePrompt = MutableStateFlow<SavedProfileEntity?>(null)
    val boundProfilePrompt: StateFlow<SavedProfileEntity?> = _boundProfilePrompt.asStateFlow()

    private val _writeTarget = MutableStateFlow<ScannedTagInfo?>(null)
    /** The card the Write screen has read: its capacity and what is already on it. */
    val writeTarget: StateFlow<ScannedTagInfo?> = _writeTarget.asStateFlow()

    private val _activeTag = MutableStateFlow<ScannedTagInfo?>(null)
    val activeTag: StateFlow<ScannedTagInfo?> = _activeTag.asStateFlow()

    private val _copiedMessage = MutableStateFlow<NdefMessage?>(null)
    val copiedMessage: StateFlow<NdefMessage?> = _copiedMessage.asStateFlow()

    private val _writeRecords = MutableStateFlow<List<WriteRecord>>(emptyList())
    val writeRecords: StateFlow<List<WriteRecord>> = _writeRecords.asStateFlow()

    private val _automationTasks = MutableStateFlow<List<AutomationTask>>(emptyList())
    val automationTasks: StateFlow<List<AutomationTask>> = _automationTasks.asStateFlow()

    private val _pendingTaskStack = MutableStateFlow<PendingTaskStack?>(null)
    val pendingTaskStack: StateFlow<PendingTaskStack?> = _pendingTaskStack.asStateFlow()

    private val _taskExecutionLogs = MutableStateFlow<List<String>>(emptyList())
    val taskExecutionLogs: StateFlow<List<String>> = _taskExecutionLogs.asStateFlow()

    private val _overlayState = MutableStateFlow(NfcOverlayState())
    val overlayState: StateFlow<NfcOverlayState> = _overlayState.asStateFlow()

    private val _memoryDump = MutableStateFlow<Type2MemoryDump?>(null)
    val memoryDump: StateFlow<Type2MemoryDump?> = _memoryDump.asStateFlow()

    private val _emulationActive = MutableStateFlow(false)
    val emulationActive: StateFlow<Boolean> = _emulationActive.asStateFlow()

    private val _mifareCard = MutableStateFlow<MifareCard?>(null)
    val mifareCard: StateFlow<MifareCard?> = _mifareCard.asStateFlow()

    private val _mifareUnavailable = MutableStateFlow<String?>(null)
    private var mifareReportHeader: MifareReport.Header? = null

    /**
     * What the last password probe tried, as report lines. Kept so the card report answers "which
     * shapes were tried and what came back" instead of only "nothing opened it".
     */
    private var probeTraceLines: List<String> = emptyList()

    private val _mifareRepair = MutableStateFlow<MifareRepair.Report?>(null)
    val mifareRepair: StateFlow<MifareRepair.Report?> = _mifareRepair.asStateFlow()

    private val _mifareKeyEncoding = MutableStateFlow<String?>(null)
    /** The shape a typed password took on the last card that answered the probe. */
    val mifareKeyEncoding: StateFlow<String?> = _mifareKeyEncoding.asStateFlow()

    private val _mifareRepairResults = MutableStateFlow<List<MifareRepair.SectorResult>>(emptyList())
    val mifareRepairResults: StateFlow<List<MifareRepair.SectorResult>> = _mifareRepairResults.asStateFlow()

    private var pendingRepairSector: Int? = null

    private val _mifareFormatSteps = MutableStateFlow<List<MifareClassicFormat.Step>>(emptyList())
    val mifareFormatSteps: StateFlow<List<MifareClassicFormat.Step>> = _mifareFormatSteps.asStateFlow()

    private val _ntagDiagnosis = MutableStateFlow<String?>(null)
    val ntagDiagnosis: StateFlow<String?> = _ntagDiagnosis.asStateFlow()

    val mifareUnavailable: StateFlow<String?> = _mifareUnavailable.asStateFlow()

    private val _rawCommandLogs = MutableStateFlow<List<RawCommandLog>>(emptyList())
    val rawCommandLogs: StateFlow<List<RawCommandLog>> = _rawCommandLogs.asStateFlow()

    private var pendingPassword: String = "1234"
    private var pendingRawCommandHex: String = "30 04"
    private var pendingRawTech: String = "NfcA"

    private val _snackbarEvents = MutableSharedFlow<String>()
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    private val _openUrlEvents = MutableSharedFlow<String>()
    val openUrlEvents = _openUrlEvents.asSharedFlow()

    init {
        refreshHardwareStatus()
        // Restore the drafts from the last session, then keep the database in step with every
        // edit. drop(1) skips the value that was just loaded, so restoring does not write back.
        viewModelScope.launch {
            _writeRecords.value = repository.loadDraftWriteRecords()
            _automationTasks.value = repository.loadDraftTasks()
            launch { _writeRecords.drop(1).collect { repository.saveDraftWriteRecords(it) } }
            launch { _automationTasks.drop(1).collect { repository.saveDraftTasks(it) } }
        }
    }

    fun refreshHardwareStatus() {
        val adapter = NfcAdapter.getDefaultAdapter(getApplication())
        _hardwareStatus.value = when {
            adapter == null -> NfcHardwareStatus.UNAVAILABLE
            !adapter.isEnabled -> NfcHardwareStatus.DISABLED
            else -> NfcHardwareStatus.READY
        }
    }

    fun startSession(
        mode: NfcSessionMode,
        password: String? = null,
        rawHex: String? = null,
        rawTech: String? = null
    ) {
        if (password != null) pendingPassword = password
        if (rawHex != null) pendingRawCommandHex = rawHex
        if (rawTech != null) pendingRawTech = rawTech

        if (mode == NfcSessionMode.WRITE_RECORDS) {
            NdefCodec.unsupportedWriteProblem(_writeRecords.value)?.let { problem ->
                viewModelScope.launch { _snackbarEvents.emit(problem) }
                return
            }
        }

        val (title, subtitle) = when (mode) {
            NfcSessionMode.READ -> "Ready to Read" to "Hold your device near an NFC tag"
            NfcSessionMode.WRITE_RECORDS -> "Ready to Write" to "${NdefCodec.estimateMessageByteSize(_writeRecords.value)} bytes queued · Tap a writable tag"
            NfcSessionMode.WRITE_TARGET -> "Write target" to "Tap the card you will write to, so its real capacity is known"
            NfcSessionMode.MIFARE_PROTECT -> "Protect writes" to "Tap the card again to require your key for every write"
            NfcSessionMode.MIFARE_UNPROTECT -> "Remove protection" to "Tap the card again to put the public keys back"
            NfcSessionMode.MIFARE_PROBE -> "Try the key" to "Tap the card again to try the password on sector ${pendingProbeSector ?: 0}"
            NfcSessionMode.BIND_TAG -> "Link a tag" to "Tap the tag you want to link to \"${pendingBindProfileName ?: "a profile"}\""
            NfcSessionMode.WRITE_TASKS -> "Write Task Stack" to "${_automationTasks.value.count { it.enabled }} tasks · Tap a writable tag"
            NfcSessionMode.COPY_SOURCE -> "Step 1: Read Source Tag" to "Tap the tag you want to clone"
            NfcSessionMode.COPY_TARGET -> "Step 2: Write Target Tag" to "Tap the blank destination tag"
            NfcSessionMode.COPY_INFINITE -> "Copy to Infinity" to "Tap the reference tag first, then the tags to copy onto"
            NfcSessionMode.ERASE -> "Erase Tag" to "Tap a tag to wipe its NDEF memory"
            NfcSessionMode.BULK_ERASE -> "Bulk Erase" to "Stay here and tap tag after tag; each one is erased as you go"
            NfcSessionMode.BULK_FORMAT -> "Bulk Format" to "Stay here and tap tag after tag; each one is formatted as you go"
            NfcSessionMode.FORMAT -> "Format Memory" to "Tap a blank or existing tag to format NDEF"
            NfcSessionMode.LOCK_READ_ONLY -> "Permanent Lock" to "Tap a tag to make it permanently Read-Only"
            NfcSessionMode.SET_PASSWORD -> "Set Password" to "Tap an NTAG213/215/216 tag to lock writes"
            NfcSessionMode.MEMORY_DUMP -> "Memory Dump" to "Tap an NTAG213/215/216 or Ultralight tag to read every page"
            NfcSessionMode.MIFARE_READ -> "MIFARE Classic" to "Tap a MIFARE Classic card to open its sectors"
            NfcSessionMode.NTAG_INFO -> "Tag protection" to "Tap an NTAG21x tag to read its password protection state"
            NfcSessionMode.MIFARE_REPAIR ->
                if (pendingRepairSector == null) "Card check" to "Tap the MIFARE Classic card to test every sector"
                else "Card repair" to "Tap the same card again to restore sector $pendingRepairSector"
            NfcSessionMode.REMOVE_PASSWORD -> "Remove Password" to "Tap your protected NTAG tag to unlock"
            NfcSessionMode.RAW_COMMAND -> "Send Raw Command" to "$pendingRawTech · $pendingRawCommandHex"
            NfcSessionMode.IDLE -> "" to ""
        }
        if (mode == NfcSessionMode.COPY_INFINITE) {
            // A new session starts without a reference: the first tag tapped becomes one.
            _copiedMessage.value = null
        }
        _overlayState.value = NfcOverlayState(
            mode = mode,
            title = title,
            subtitle = subtitle,
            isSuccess = null,
            statusText = "",
            infiniteCount = if (mode == NfcSessionMode.COPY_INFINITE ||
                mode == NfcSessionMode.BULK_ERASE ||
                mode == NfcSessionMode.BULK_FORMAT
            ) 0 else _overlayState.value.infiniteCount
        )
    }

    fun dismissSession() {
        _overlayState.value = NfcOverlayState(mode = NfcSessionMode.IDLE)
    }

    fun handleTagDiscovered(tag: Tag) {
        val current = _overlayState.value
        val mode = if (current.mode == NfcSessionMode.IDLE) NfcSessionMode.READ else current.mode
        viewModelScope.launch {
            when (mode) {
                NfcSessionMode.READ -> {
                    val (info, rawMsg) = NfcHardwareEngine.inspectTag(tag)
                    _activeTag.value = info
                    _copiedMessage.value = rawMsg
                    repository.saveScannedTag(info)
                    playFeedback(success = true)
                    _overlayState.value = current.copy(
                        isSuccess = true,
                        statusText = "${info.tagType} read · ${info.records.size} record(s)"
                    )
                    // A tag the user linked to a profile offers that profile instead of running
                    // anything on its own.
                    viewModelScope.launch {
                        val binding = repository.bindingFor(info.uidHex)
                        if (binding != null) {
                            allProfiles.value.firstOrNull { it.id == binding.profileId }
                                ?.let { _boundProfilePrompt.value = it }
                        }
                    }
                    if (preferences.value.autoOpenUrl) {
                        info.records.firstOrNull { !it.actionableUri.isNullOrBlank() }?.actionableUri?.let {
                            _openUrlEvents.emit(it)
                        }
                    }
                }
                NfcSessionMode.MIFARE_PROTECT -> "Protect writes" to "Tap the card again to require your key for every write"
            NfcSessionMode.MIFARE_UNPROTECT -> "Remove protection" to "Tap the card again to put the public keys back"
            NfcSessionMode.MIFARE_PROBE -> {
                    val sector = pendingProbeSector
                    val password = pendingProbePassword
                    pendingProbeSector = null
                    pendingProbePassword = null
                    val classic = MifareClassic.get(tag)
                    if (classic == null) {
                        _snackbarEvents.emit("That tag is not a MIFARE Classic, so it has no sector keys.")
                        dismissSession()
                    } else if (sector == null || password == null) {
                        dismissSession()
                    } else {
                        try {
                            classic.connect()
                            val probe = MifareKeyProbe.probe(classic, sector, password)
                            _mifareRepairResults.value = _mifareRepairResults.value +
                                MifareRepair.SectorResult(sector, probe.opened != null, probe.message)
                            probeTraceLines = MifareKeyProbe.reportSection(probe)
                            val uid = NdefCodec.bytesToHex(tag.id ?: ByteArray(0), ":")
                            probe.opened?.let { opened ->
                                _mifareKeyEncoding.value = opened.label
                                viewModelScope.launch { prefsRepo.rememberMifareKeyEncoding(uid, opened.label) }
                            }
                            // No sector re-diagnosis here: the probe has just put the card through
                            // up to MAX_ATTEMPTS authentications, and a fresh sweep would hammer it
                            // again for a report that has not changed. Nothing was written.
                            playFeedback(success = probe.opened != null)
                            _overlayState.value = current.copy(
                                isSuccess = probe.opened != null,
                                statusText = probe.message
                            )
                        } catch (e: Exception) {
                            _snackbarEvents.emit("The card stopped answering: ${e.message ?: "no response"}")
                        } finally {
                            runCatching { classic.close() }
                        }
                        dismissSession()
                    }
                }
                NfcSessionMode.BIND_TAG -> {
                    val profile = pendingBindProfile
                    pendingBindProfile = null
                    pendingBindProfileName = null
                    if (profile == null) {
                        dismissSession()
                    } else {
                        val uid = NdefCodec.bytesToHex(tag.id ?: ByteArray(0), ":")
                        viewModelScope.launch {
                            repository.bindTag(uid, profile)
                            _snackbarEvents.emit("\"${profile.name}\" is now linked to tag $uid")
                        }
                        playFeedback(success = true)
                        dismissSession()
                    }
                }
                NfcSessionMode.WRITE_TARGET -> {
                    // Only a card that was actually read may set the capacity: the write screen
                    // refuses to draw a bar, or start a write, without one.
                    val (info, _) = NfcHardwareEngine.inspectTag(tag)
                    if (info.memoryMaxBytes > 0) {
                        _writeTarget.value = info
                        playFeedback(success = true)
                        _overlayState.value = current.copy(
                            isSuccess = true,
                            statusText = "${info.tagType} · ${info.memoryUsedBytes} of ${info.memoryMaxBytes} B used · " +
                                "${info.memoryMaxBytes - info.memoryUsedBytes} B free"
                        )
                    } else {
                        _writeTarget.value = null
                        playFeedback(success = false)
                        _overlayState.value = current.copy(
                            isSuccess = false,
                            statusText = "This card has no NDEF area, so it cannot be written yet. Format it first, then read it here."
                        )
                    }
                }
                NfcSessionMode.WRITE_RECORDS -> {
                    val msg = NdefCodec.buildNdefMessage(_writeRecords.value)
                    val res = NfcHardwareEngine.writeMessage(tag, msg)
                    // The card that was just written is the card in hand: its used bytes changed,
                    // so the bar and the fit check move with it.
                    if (res is NfcOperationResult.Success) {
                        val (info, _) = NfcHardwareEngine.inspectTag(tag)
                        if (info.memoryMaxBytes > 0) _writeTarget.value = info
                    }
                    handleOpResult(res)
                }
                NfcSessionMode.WRITE_TASKS -> {
                    val msg = NdefCodec.buildTaskNdefMessage(_automationTasks.value)
                    val res = NfcHardwareEngine.writeMessage(tag, msg)
                    handleOpResult(res)
                }
                NfcSessionMode.COPY_SOURCE -> {
                    val (info, rawMsg) = NfcHardwareEngine.inspectTag(tag)
                    if (rawMsg == null) {
                        playFeedback(success = false)
                        _overlayState.value = current.copy(
                            isSuccess = false,
                            statusText = "Source tag has no NDEF message to copy."
                        )
                    } else {
                        _copiedMessage.value = rawMsg
                        _activeTag.value = info
                        playFeedback(success = true)
                        _overlayState.value = NfcOverlayState(
                            mode = NfcSessionMode.COPY_TARGET,
                            title = "Step 2: Write Target Tag",
                            subtitle = "Copied ${rawMsg.toByteArray().size} B from ${info.tagType}",
                            isSuccess = null,
                            statusText = "Now tap a blank destination tag"
                        )
                    }
                }
                NfcSessionMode.COPY_TARGET -> {
                    val msg = _copiedMessage.value
                    if (msg == null) {
                        handleOpResult(NfcOperationResult.Error("No source tag buffered yet."))
                    } else {
                        handleOpResult(NfcHardwareEngine.writeMessage(tag, msg))
                    }
                }
                NfcSessionMode.COPY_INFINITE -> {
                    // The first tag of the session is the reference: it is read, never written.
                    // Everything tapped after it gets that content.
                    val reference = _copiedMessage.value
                    if (reference == null) {
                        val (info, rawMsg) = NfcHardwareEngine.inspectTag(tag)
                        if (rawMsg == null) {
                            playFeedback(success = false)
                            _overlayState.value = current.copy(
                                isSuccess = false,
                                statusText = "This tag has no NDEF content to use as the reference. Tap another one."
                            )
                        } else {
                            _copiedMessage.value = rawMsg
                            _activeTag.value = info
                            playFeedback(success = true)
                            _overlayState.value = current.copy(
                                isSuccess = null,
                                statusText = "Reference captured: ${rawMsg.toByteArray().size} B from ${info.tagType} · tap the tags to copy onto"
                            )
                        }
                    } else {
                        val res = NfcHardwareEngine.writeMessage(tag, reference)
                        if (res is NfcOperationResult.Success) {
                            playFeedback(success = true)
                            val newCount = current.infiniteCount + 1
                            _overlayState.value = current.copy(
                                isSuccess = null,
                                infiniteCount = newCount,
                                statusText = "Wrote tag #$newCount · Ready for next tag!"
                            )
                        } else if (res is NfcOperationResult.Error) {
                            playFeedback(success = false)
                            _overlayState.value = current.copy(isSuccess = false, statusText = res.message)
                        }
                    }
                }
                // Single-tag erase and format end with the tag: the session closes instead of
                // staying armed for the next card.
                NfcSessionMode.ERASE, NfcSessionMode.FORMAT -> {
                    val isErase = mode == NfcSessionMode.ERASE
                    // A MIFARE Classic Android cannot read is not "unsupported": its trailers are
                    // on the factory keys, and putting the NFC keys back is what makes it a tag again.
                    val classic = if (isErase) null else MifareClassic.get(tag)
                    if (classic != null && Ndef.get(tag) == null && NdefFormatable.get(tag) == null) {
                        val prep = MifareClassicFormat.prepare(classic)
                        _mifareFormatSteps.value = prep.steps
                        playFeedback(success = prep.ok)
                        _overlayState.value = current.copy(isSuccess = prep.ok, statusText = prep.message)
                        _snackbarEvents.emit(prep.message)
                        // The session stays armed when the card was prepared: the next tap lets
                        // Android write the directory and the empty NDEF message on a fresh read.
                        if (!prep.ok) dismissSession()
                    } else {
                    val result = if (isErase) NfcHardwareEngine.eraseTag(tag) else NfcHardwareEngine.formatTag(tag)
                    when (result) {
                        is NfcOperationResult.Success -> {
                            playFeedback(success = true)
                            dismissSession()
                            _snackbarEvents.emit(
                                if (isErase) "Tag erased. Nothing else will be erased."
                                else "Tag formatted. Nothing else will be formatted."
                            )
                        }
                        is NfcOperationResult.Error -> {
                            playFeedback(success = false)
                            _overlayState.value = current.copy(isSuccess = false, statusText = result.message)
                        }
                    }
                    }
                }
                NfcSessionMode.BULK_ERASE, NfcSessionMode.BULK_FORMAT -> {
                    val isErase = mode == NfcSessionMode.BULK_ERASE
                    val result = if (isErase) NfcHardwareEngine.eraseTag(tag) else NfcHardwareEngine.formatTag(tag)
                    when (result) {
                        is NfcOperationResult.Success -> {
                            playFeedback(success = true)
                            val done = current.infiniteCount + 1
                            _overlayState.value = current.copy(
                                isSuccess = null,
                                infiniteCount = done,
                                statusText = "Tag #$done ${if (isErase) "erased" else "formatted"} · tap the next tag"
                            )
                        }
                        is NfcOperationResult.Error -> {
                            playFeedback(success = false)
                            _overlayState.value = current.copy(isSuccess = false, statusText = result.message)
                        }
                    }
                }
                NfcSessionMode.LOCK_READ_ONLY -> handleOpResult(NfcHardwareEngine.lockReadOnly(tag))
                NfcSessionMode.SET_PASSWORD -> {
                    val result = NtagPassword.apply(tag, pendingPassword)
                    handleOpResult(
                        if (result.success) NfcOperationResult.Success(result.message)
                        else NfcOperationResult.Error(result.message)
                    )
                }
                NfcSessionMode.REMOVE_PASSWORD -> {
                    val result = NtagPassword.remove(tag, pendingPassword)
                    handleOpResult(
                        if (result.success) NfcOperationResult.Success(result.message)
                        else NfcOperationResult.Error(result.message)
                    )
                }
                NfcSessionMode.NTAG_INFO -> "Tag protection" to "Tap an NTAG21x tag to read its password protection state"
            NfcSessionMode.MIFARE_REPAIR -> {
                    val classic = MifareClassic.get(tag)
                    if (classic == null) {
                        _mifareUnavailable.value = MifareClassicReader.unsupportedReason()
                        playFeedback(success = false)
                        _overlayState.value = current.copy(
                            isSuccess = false,
                            statusText = "This phone's NFC controller cannot open MIFARE Classic sectors"
                        )
                    } else {
                        val sector = pendingRepairSector
                        try {
                            classic.connect()
                            if (sector == null) {
                                val (info, _) = NfcHardwareEngine.inspectTag(tag)
                                mifareReportHeader = MifareReport.Header(
                                    uid = info.uidHex,
                                    atqa = info.atqaHex,
                                    sak = info.sakHex,
                                    techs = info.technologies,
                                    capacityBytes = info.memoryMaxBytes,
                                    ndefState = if (info.isFormatted) {
                                        "readable, ${info.memoryUsedBytes} of ${info.memoryMaxBytes} B" +
                                            if (info.isWritable) ", writable" else ", read-only"
                                    } else "not NDEF"
                                )
                                val report = MifareRepair.diagnose(classic)
                                _mifareRepair.value = report
                                probeTraceLines = emptyList()
                                _overlayState.value = current.copy(
                                    isSuccess = true,
                                    statusText = "${report.sectors.count { it.writable }} of ${report.sectors.size} sectors open with a default key"
                                )
                            } else {
                                val result = MifareRepair.repairSector(classic, sector)
                                _mifareRepairResults.value = _mifareRepairResults.value + result
                                _mifareRepair.value = MifareRepair.diagnose(classic)
                                _overlayState.value = current.copy(isSuccess = result.repaired, statusText = result.message)
                            }
                            playFeedback(success = true)
                        } catch (e: Exception) {
                            playFeedback(success = false)
                            _overlayState.value = current.copy(
                                isSuccess = false,
                                statusText = "The card stopped answering: ${e.message ?: "no response"}"
                            )
                        } finally {
                            runCatching { classic.close() }
                        }
                        pendingRepairSector = null
                        _overlayState.value = _overlayState.value.copy(mode = NfcSessionMode.IDLE)
                    }
                }
                NfcSessionMode.MIFARE_READ -> {
                    val card = MifareClassicReader.readCard(tag)
                    if (card == null) {
                        _mifareCard.value = null
                        _mifareUnavailable.value = MifareClassicReader.unsupportedReason()
                        playFeedback(success = false)
                        _overlayState.value = current.copy(
                            isSuccess = false,
                            statusText = "MIFARE Classic is not available on this phone's NFC controller"
                        )
                    } else {
                        _mifareUnavailable.value = null
                        _mifareCard.value = card
                        playFeedback(success = true)
                        _overlayState.value = current.copy(
                            isSuccess = true,
                            statusText = "${card.typeName} · ${card.readableSectors} of ${card.sectors.size} sectors opened"
                        )
                    }
                }
                NfcSessionMode.MEMORY_DUMP -> {
                    val dump = Type2MemoryReader.read(tag)
                    _memoryDump.value = dump
                    playFeedback(success = dump.pages.isNotEmpty())
                    _overlayState.value = current.copy(
                        isSuccess = dump.pages.isNotEmpty(),
                        statusText = if (dump.pages.isEmpty()) {
                            dump.error ?: "No memory could be read."
                        } else {
                            "${dump.chip} · ${dump.pages.size} pages (${dump.pages.size * 4} bytes) read"
                        }
                    )
                }
                NfcSessionMode.RAW_COMMAND -> {
                    val log = NfcHardwareEngine.sendRawCommand(tag, pendingRawCommandHex, pendingRawTech)
                    _rawCommandLogs.value = listOf(log) + _rawCommandLogs.value.take(29)
                    playFeedback(success = log.success)
                    _overlayState.value = current.copy(
                        isSuccess = log.success,
                        statusText = if (log.success) "RX: ${log.responseHex.take(40)}" else log.responseHex
                    )
                }
                NfcSessionMode.IDLE -> Unit
            }
        }
    }

    private fun handleOpResult(result: NfcOperationResult) {
        val current = _overlayState.value
        when (result) {
            is NfcOperationResult.Success -> {
                playFeedback(success = true)
                _overlayState.value = current.copy(isSuccess = true, statusText = result.message)
            }
            is NfcOperationResult.Error -> {
                playFeedback(success = false)
                _overlayState.value = current.copy(isSuccess = false, statusText = result.message)
            }
        }
    }

    /**
     * A task stack that arrived from outside the app (a scanned tag, or a payload the read
     * screen handed over). It is parsed and validated, then held for the user to look at:
     * nothing in it runs, and it does not replace the stack the user built here, until they
     * say so.
     */
    fun handleIncomingTaskJson(json: String) {
        val parsed = NdefCodec.parseTasksFromJson(json)
        val result = TaskPayloadValidator.validate(json, parsed)
        val rejected = result.rejected.map { "Task ${it.index + 1}: ${it.reason}" }
        if (result.isEmpty) {
            _pendingTaskStack.value = null
            viewModelScope.launch {
                _snackbarEvents.emit(
                    "This tag's task stack was rejected. " + (rejected.firstOrNull() ?: "It contains no tasks.")
                )
            }
            return
        }
        _pendingTaskStack.value = PendingTaskStack(result.accepted, rejected)
    }

    /**
     * Serves the queued NDEF message as an ISO-DEP Type 4 tag. Android cannot emulate MIFARE
     * Classic, and phones without host card emulation cannot emulate anything.
     */
    fun startEmulation() {
        val context = getApplication<Application>()
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION)) {
            viewModelScope.launch { _snackbarEvents.emit("This phone does not support NFC card emulation") }
            return
        }
        val records = _writeRecords.value
        if (records.isEmpty()) {
            viewModelScope.launch { _snackbarEvents.emit("Add a record to the write queue first") }
            return
        }
        val message = NdefCodec.buildNdefMessage(records).toByteArray()
        EmulatedNdef.start(message)
        _emulationActive.value = true
        viewModelScope.launch {
            _snackbarEvents.emit("Emulating ${records.size} record(s) as a Type 4 tag")
        }
    }

    fun stopEmulation() {
        EmulatedNdef.stop()
        _emulationActive.value = false
    }

    fun clearMifareCard() {
        _mifareCard.value = null
        _mifareUnavailable.value = null
    }

    fun clearMemoryDump() {
        _memoryDump.value = null
    }

    /**
     * Starts a write only when a card has been read and the message fits it. The numbers come from
     * the card, never from the message size, so the refusal happens before the tap that writes.
     */
    fun requestWriteToTag() {
        val records = _writeRecords.value
        if (records.isEmpty()) {
            viewModelScope.launch { _snackbarEvents.emit("Add something to write first") }
            return
        }
        val payload = NdefCodec.estimateMessageByteSize(records)
        val target = _writeTarget.value
        val fit = WriteFit.check(payload, target?.memoryMaxBytes)
        if (!fit.fits) {
            viewModelScope.launch { _snackbarEvents.emit(fit.problem ?: "This card cannot take the message") }
            return
        }
        startSession(NfcSessionMode.WRITE_RECORDS)
    }

    /**
     * Puts a key on the NDEF sectors' writes, leaving Key A public so the card keeps reading.
     * The password is not stored: removal asks for it again, which is what the warning says.
     */
    fun protectMifareCard(password: String) {
        val key = mifareKeyBytes(password) ?: run {
            viewModelScope.launch { _snackbarEvents.emit("Type the key first") }
            return
        }
        pendingMifareKey = key
        startSession(NfcSessionMode.MIFARE_PROTECT)
    }

    /** Takes the protection off with the key that was set, putting the public trailer back. */
    fun unprotectMifareCard(password: String) {
        val key = mifareKeyBytes(password) ?: run {
            viewModelScope.launch { _snackbarEvents.emit("Type the key first") }
            return
        }
        pendingMifareKey = key
        startSession(NfcSessionMode.MIFARE_UNPROTECT)
    }

    /**
     * The six bytes a typed key becomes. The shape recorded by the probe wins, so a key set by
     * another app is read the same way here; otherwise the plainest reading is used.
     */
    private fun mifareKeyBytes(password: String): ByteArray? {
        val candidates = MifareKeyProbe.candidates(password)
        if (candidates.isEmpty()) return null
        val recorded = mifareKeyEncoding.value
        return candidates.firstOrNull { it.label == recorded }?.key ?: candidates.first().key
    }

    /**
     * Tries a typed password against one sector, read-only. Nothing is written: this is how the
     * encoding another app used is found out rather than assumed.
     */
    fun probeMifareSectorKey(sector: Int, password: String) {
        pendingProbeSector = sector
        pendingProbePassword = password
        startSession(NfcSessionMode.MIFARE_PROBE)
    }

    /** Arms a link: the next tag tapped is remembered as this profile's tag. */
    fun bindProfileToTag(profile: SavedProfileEntity) {
        pendingBindProfile = profile
        pendingBindProfileName = profile.name
        startSession(NfcSessionMode.BIND_TAG)
    }

    fun unbindTag(uidHex: String) {
        viewModelScope.launch {
            repository.unbindTag(uidHex)
            _snackbarEvents.emit("Tag $uidHex is no longer linked")
        }
    }

    fun dismissBoundProfilePrompt() {
        _boundProfilePrompt.value = null
    }

    /** Loads the profile a tapped tag is linked to, and closes the prompt. */
    fun loadBoundProfile() {
        val profile = _boundProfilePrompt.value ?: return
        _boundProfilePrompt.value = null
        loadProfile(profile)
    }

    /** Arms a read of the card the user intends to write to. */
    fun startWriteTargetScan() {
        _writeTarget.value = null
        startSession(NfcSessionMode.WRITE_TARGET)
    }

    fun clearWriteTarget() {
        _writeTarget.value = null
    }

    /** Reads what a tag says about its own password protection, without changing anything. */
    fun readTagProtection() {
        _ntagDiagnosis.value = null
        startSession(NfcSessionMode.NTAG_INFO)
    }

    fun clearTagProtection() {
        _ntagDiagnosis.value = null
    }

    /** Arms a read-only key test on the next MIFARE Classic tap. */
    fun startMifareDiagnostic() {
        pendingRepairSector = null
        startSession(NfcSessionMode.MIFARE_REPAIR)
    }

    /** Arms a trailer repair for one sector; the card has to be tapped again to write. */
    fun repairMifareSector(sector: Int) {
        pendingRepairSector = sector
        startSession(NfcSessionMode.MIFARE_REPAIR)
    }

    /** The whole card check as text, so a result can be pasted instead of photographed. */
    fun mifareReportText(): String? {
        val report = _mifareRepair.value ?: return null
        val header = mifareReportHeader ?: return null
        return MifareReport.build(header, report.sectors, probeTraceLines)
    }

    fun clearMifareRepair() {
        _mifareRepair.value = null
        _mifareRepairResults.value = emptyList()
        probeTraceLines = emptyList()
    }

    fun dismissPendingTaskStack() {
        _pendingTaskStack.value = null
    }

    /** Runs a saved TASK profile without a tag, after the user confirms it. */
    fun runProfileTasks(profile: SavedProfileEntity) {
        val tasks = NdefCodec.parseTasksFromJson(profile.payloadJson)
        if (tasks.isEmpty()) {
            viewModelScope.launch { _snackbarEvents.emit("\"${profile.name}\" has no tasks in it.") }
            return
        }
        val validation = TaskPayloadValidator.validate(profile.payloadJson, tasks)
        val rejected = validation.rejected.map { "Task ${it.index + 1}: ${it.reason}" }
        if (validation.isEmpty) {
            viewModelScope.launch { _snackbarEvents.emit("\"${profile.name}\" has no runnable tasks.") }
            return
        }
        _pendingTaskStack.value = PendingTaskStack(
            tasks = validation.accepted,
            rejected = rejected,
            sourceName = profile.name
        )
    }

    /** Keeps a stack from a tag or a profile as the current task stack, without running it. */
    fun importPendingTaskStack() {
        val pending = _pendingTaskStack.value ?: return
        _pendingTaskStack.value = null
        _automationTasks.value = pending.tasks
        viewModelScope.launch {
            _snackbarEvents.emit("Saved ${pending.tasks.size} task(s) to the stack")
        }
    }

    /** Runs a stack the user confirmed, optionally keeping it as the current stack. */
    fun runPendingTaskStack(keepAsCurrentStack: Boolean = false) {
        val pending = _pendingTaskStack.value ?: return
        _pendingTaskStack.value = null
        if (keepAsCurrentStack) _automationTasks.value = pending.tasks
        viewModelScope.launch {
            val prefs = preferences.value
            val logs = taskExecutor.executeStack(pending.tasks, prefs.taskDelayMs, prefs.taskStopOnError)
            _taskExecutionLogs.value = logs
            _snackbarEvents.emit("Executed ${pending.tasks.count { it.enabled }} task(s) from a tag")
        }
    }

    fun selectHistoryTag(tag: ScannedTagInfo) {
        _activeTag.value = tag
    }

    fun deleteHistoryTag(id: Long) {
        viewModelScope.launch {
            repository.deleteScan(id)
            if (_activeTag.value?.id == id) {
                _activeTag.value = null
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearScans()
            _activeTag.value = null
            _snackbarEvents.emit("Scan history cleared")
        }
    }

    fun cloneTagToWriteQueue(tag: ScannedTagInfo) {
        val converted = tag.records.mapIndexed { idx, rec ->
            when {
                rec.typeLabel == "Text" -> WriteRecord(
                    type = RecordType.TEXT,
                    primaryValue = rec.content,
                    languageCode = rec.languageCode ?: "en",
                    orderIndex = idx
                )
                !rec.actionableUri.isNullOrBlank() -> WriteRecord(
                    type = RecordType.CUSTOM_URL,
                    primaryValue = rec.actionableUri,
                    orderIndex = idx
                )
                rec.typeLabel == "App Record" -> WriteRecord(
                    type = RecordType.APPLICATION,
                    primaryValue = rec.content,
                    orderIndex = idx
                )
                else -> WriteRecord(
                    type = RecordType.RAW_MIME,
                    primaryValue = rec.formatLabel.ifBlank { "text/plain" },
                    secondaryValue = rec.content,
                    orderIndex = idx
                )
            }
        }
        _writeRecords.value = converted
        viewModelScope.launch { _snackbarEvents.emit("Loaded ${converted.size} record(s) into Write") }
    }

    // Write queue management
    fun addOrUpdateWriteRecord(record: WriteRecord) {
        val current = _writeRecords.value.toMutableList()
        val idx = current.indexOfFirst { it.id == record.id }
        if (idx >= 0) current[idx] = record else current.add(record.copy(orderIndex = current.size))
        _writeRecords.value = current
    }

    fun removeWriteRecord(id: String) {
        _writeRecords.value = _writeRecords.value.filterNot { it.id == id }
    }

    fun moveWriteRecord(id: String, delta: Int) {
        val list = _writeRecords.value.toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        val target = idx + delta
        if (idx in list.indices && target in list.indices) {
            val item = list.removeAt(idx)
            list.add(target, item)
            _writeRecords.value = list
        }
    }

    fun duplicateWriteRecord(record: WriteRecord) {
        val copy = record.copy(id = java.util.UUID.randomUUID().toString())
        _writeRecords.value = _writeRecords.value + copy
    }

    fun clearWriteRecords() {
        _writeRecords.value = emptyList()
    }

    fun saveCurrentWriteProfile(name: String) {
        val records = _writeRecords.value
        if (records.isEmpty()) return
        viewModelScope.launch {
            repository.saveWriteProfile(name, records)
            _snackbarEvents.emit("Saved profile \"$name\"")
        }
    }

    // Task stack management
    fun addOrUpdateTask(task: AutomationTask) {
        val current = _automationTasks.value.toMutableList()
        val idx = current.indexOfFirst { it.id == task.id }
        if (idx >= 0) current[idx] = task else current.add(task.copy(orderIndex = current.size))
        _automationTasks.value = current
    }

    fun toggleTaskEnabled(id: String) {
        _automationTasks.value = _automationTasks.value.map {
            if (it.id == id) it.copy(enabled = !it.enabled) else it
        }
    }

    fun removeTask(id: String) {
        _automationTasks.value = _automationTasks.value.filterNot { it.id == id }
    }

    fun moveTask(id: String, delta: Int) {
        val list = _automationTasks.value.toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        val target = idx + delta
        if (idx in list.indices && target in list.indices) {
            val item = list.removeAt(idx)
            list.add(target, item)
            _automationTasks.value = list
        }
    }

    fun clearTasks() {
        _automationTasks.value = emptyList()
        _taskExecutionLogs.value = emptyList()
    }

    fun saveCurrentTaskProfile(name: String) {
        val tasks = _automationTasks.value
        if (tasks.isEmpty()) return
        viewModelScope.launch {
            repository.saveTaskProfile(name, tasks)
            _snackbarEvents.emit("Saved task stack \"$name\"")
        }
    }

    fun runAutomationTasks(tasks: List<AutomationTask> = _automationTasks.value) {
        viewModelScope.launch {
            val prefs = preferences.value
            val logs = taskExecutor.executeStack(tasks, prefs.taskDelayMs, prefs.taskStopOnError)
            _taskExecutionLogs.value = logs
            _snackbarEvents.emit("Executed ${tasks.count { it.enabled }} task(s)")
        }
    }

    fun loadProfile(profile: SavedProfileEntity) {
        if (profile.kind == "WRITE") {
            _writeRecords.value = NdefCodec.parseWriteRecordsFromJson(profile.payloadJson)
            viewModelScope.launch { _snackbarEvents.emit("Loaded \"${profile.name}\" into Write") }
        } else {
            _automationTasks.value = NdefCodec.parseTasksFromJson(profile.payloadJson)
            viewModelScope.launch { _snackbarEvents.emit("Loaded \"${profile.name}\" into Tasks") }
        }
    }

    /** Renames a saved profile. The name is what the tag and task dialogs show, so it must be usable. */
    fun renameProfile(id: Long, rawName: String) {
        val name = rawName.trim()
        if (name.isEmpty()) {
            viewModelScope.launch { _snackbarEvents.emit("A profile needs a name") }
            return
        }
        if (name.length > 60) {
            viewModelScope.launch { _snackbarEvents.emit("That name is too long (60 characters at most)") }
            return
        }
        val current = allProfiles.value.firstOrNull { it.id == id }
        if (current == null) {
            viewModelScope.launch { _snackbarEvents.emit("That profile no longer exists") }
            return
        }
        val clash = allProfiles.value.any { it.id != id && it.name.equals(name, ignoreCase = true) && it.kind == current.kind }
        if (clash) {
            viewModelScope.launch { _snackbarEvents.emit("Another profile already uses \"$name\"") }
            return
        }
        viewModelScope.launch {
            repository.renameProfile(id, name)
            _snackbarEvents.emit("Renamed to \"$name\"")
        }
    }

    fun deleteProfile(id: Long) {
        viewModelScope.launch { repository.deleteProfile(id) }
    }

    /** Every saved profile as one JSON document. */
    fun exportProfilesJson(): String = ProfileArchive.encode(allProfiles.value)

    /** Restores profiles from a document made by [exportProfilesJson]. */
    fun importProfilesJson(json: String) {
        val parsed = try {
            ProfileArchive.decode(json)
        } catch (e: IllegalArgumentException) {
            viewModelScope.launch { _snackbarEvents.emit(e.message ?: "Could not read that file") }
            return
        }
        if (parsed.isEmpty()) {
            viewModelScope.launch { _snackbarEvents.emit("That file has no profiles in it") }
            return
        }
        viewModelScope.launch {
            val added = repository.importProfiles(parsed)
            val skipped = parsed.size - added
            _snackbarEvents.emit(
                if (skipped == 0) "Imported $added profile(s)"
                else "Imported $added profile(s), skipped $skipped already saved"
            )
        }
    }

    fun exportWriteJson(): String = NdefCodec.writeRecordsToJson(_writeRecords.value)

    fun importWriteJson(json: String) {
        val parsed = NdefCodec.parseWriteRecordsFromJson(json)
        if (parsed.isNotEmpty()) {
            _writeRecords.value = parsed
            viewModelScope.launch { _snackbarEvents.emit("Imported ${parsed.size} record(s)") }
        } else {
            viewModelScope.launch { _snackbarEvents.emit("Could not parse profile JSON") }
        }
    }

    fun loadPresetTemplate(kind: String) {
        when (kind) {
            "WIFI" -> _writeRecords.value = listOf(
                WriteRecord(type = RecordType.WIFI, primaryValue = "StudioGuest", secondaryValue = "Welcome2026!", wifiAuth = "WPA2")
            )
            "CONTACT" -> _writeRecords.value = listOf(
                WriteRecord(type = RecordType.CONTACT, primaryValue = "Jordan Lee", secondaryValue = "+15550192834", extraValue = "jordan@tapcraft.dev")
            )
            "DESK_TASKS" -> _automationTasks.value = listOf(
                AutomationTask(type = TaskType.SET_MEDIA_VOLUME, param1 = "45"),
                AutomationTask(type = TaskType.VIBRATE, param1 = "180"),
                AutomationTask(type = TaskType.SET_TIMER, param1 = "1500", param2 = "Focus Session"),
                AutomationTask(type = TaskType.SHOW_ALERT, param1 = "Focus Desk active at %TIME%")
            )
            "NIGHT_TASKS" -> _automationTasks.value = listOf(
                AutomationTask(type = TaskType.SET_MEDIA_VOLUME, param1 = "15"),
                AutomationTask(type = TaskType.TOGGLE_FLASHLIGHT, param1 = "OFF"),
                AutomationTask(type = TaskType.SET_ALARM, param1 = "07:00", param2 = "Morning Alarm")
            )
        }
    }

    fun clearRawLogs() {
        _rawCommandLogs.value = emptyList()
    }

    // Preferences
    fun setThemeMode(mode: String) { viewModelScope.launch { prefsRepo.setThemeMode(mode) } }
    fun setDynamicColor(enabled: Boolean) { viewModelScope.launch { prefsRepo.setDynamicColor(enabled) } }
    fun setVibrateOnScan(enabled: Boolean) { viewModelScope.launch { prefsRepo.setVibrateOnScan(enabled) } }
    fun setSoundOnScan(enabled: Boolean) { viewModelScope.launch { prefsRepo.setSoundOnScan(enabled) } }
    fun setAutoOpenUrl(enabled: Boolean) { viewModelScope.launch { prefsRepo.setAutoOpenUrl(enabled) } }
    fun setTaskDelay(delayMs: Int) { viewModelScope.launch { prefsRepo.setTaskDelayMs(delayMs) } }
    fun setTaskStopOnError(enabled: Boolean) { viewModelScope.launch { prefsRepo.setTaskStopOnError(enabled) } }

    @Suppress("DEPRECATION")
    private fun playFeedback(success: Boolean) {
        val prefs = preferences.value
        if (prefs.vibrateOnScan) {
            val ctx = getApplication<Application>()
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (ctx.getSystemService(Application.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                ctx.getSystemService(Application.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = if (success) longArrayOf(0, 60) else longArrayOf(0, 70, 50, 70)
                vibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
            } else {
                vibrator.vibrate(if (success) 60 else 180)
            }
        }
        if (prefs.soundOnScan) {
            runCatching {
                val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75)
                tone.startTone(if (success) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_NACK, 160)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        taskExecutor.release()
    }
}
