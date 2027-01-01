package com.hexman1999.tapcraft

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.nfc.NdefMessage
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.hexman1999.tapcraft.R
import com.hexman1999.tapcraft.data.codec.NdefCodec
import com.hexman1999.tapcraft.data.model.NfcSessionMode
import com.hexman1999.tapcraft.ui.components.NfcScanModalSheet
import com.hexman1999.tapcraft.ui.screens.HistoryScreen
import com.hexman1999.tapcraft.ui.screens.ReadScreen
import com.hexman1999.tapcraft.ui.screens.TagDetailsScreen
import com.hexman1999.tapcraft.ui.screens.TasksScreen
import com.hexman1999.tapcraft.ui.screens.ToolsScreen
import com.hexman1999.tapcraft.ui.screens.WriteScreen
import com.hexman1999.tapcraft.ui.theme.TapCraftTheme
import com.hexman1999.tapcraft.ui.theme.ThemeMode
import com.hexman1999.tapcraft.viewmodel.TapCraftViewModel
import java.nio.charset.StandardCharsets

private const val ROUTE_TAG_DETAILS = "tag_details"
private const val ROUTE_HISTORY = "history"

private enum class TapCraftTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    READ("read", "Read", Icons.Rounded.Nfc, Icons.Outlined.Nfc),
    WRITE("write", "Write", Icons.Rounded.Edit, Icons.Outlined.Edit),
    TASKS("tasks", "Tasks", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    TOOLS("tools", "Tools", Icons.Rounded.Build, Icons.Outlined.Build)
}

class MainActivity : ComponentActivity() {

    private val viewModel: TapCraftViewModel by viewModels()
    private var nfcAdapter: NfcAdapter? = null

    private val readerCallback = NfcAdapter.ReaderCallback { tag ->
        viewModel.handleTagDiscovered(tag)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        handleIncomingNfcIntent(intent)

        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val themeMode = when (prefs.themeMode) {
                "LIGHT" -> ThemeMode.LIGHT
                "DARK" -> ThemeMode.DARK
                else -> ThemeMode.SYSTEM
            }

            TapCraftTheme(themeMode = themeMode, dynamicColor = prefs.dynamicColor) {
                TapCraftAppRoot(
                    viewModel = viewModel,
                    onOpenNfcSettings = { openNfcSettings() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshHardwareStatus()
        enableNfcReaderMode()
    }

    override fun onPause() {
        super.onPause()
        disableNfcReaderMode()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingNfcIntent(intent)
    }

    private fun enableNfcReaderMode() {
        val adapter = nfcAdapter ?: return
        if (!adapter.isEnabled) return
        val flags = NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or
            NfcAdapter.FLAG_READER_NFC_V or
            NfcAdapter.FLAG_READER_NFC_BARCODE or
            NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS
        runCatching {
            adapter.enableReaderMode(this, readerCallback, flags, null)
        }
    }

    private fun disableNfcReaderMode() {
        runCatching { nfcAdapter?.disableReaderMode(this) }
    }

    private fun openNfcSettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_NFC_SETTINGS))
        }.onFailure {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    @Suppress("DEPRECATION")
    private fun handleIncomingNfcIntent(intent: Intent?) {
        if (intent?.action != NfcAdapter.ACTION_NDEF_DISCOVERED) return
        val rawMsgs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES, NdefMessage::class.java)
        } else {
            intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES)
        }
        val msg = rawMsgs?.firstOrNull() as? NdefMessage ?: return
        val taskRecord = msg.records.firstOrNull { record ->
            val typeStr = String(record.type ?: ByteArray(0), StandardCharsets.US_ASCII)
            typeStr.equals("${NdefCodec.TASK_EXTERNAL_DOMAIN}:${NdefCodec.TASK_EXTERNAL_TYPE}", true)
        }
        if (taskRecord != null) {
            val json = String(taskRecord.payload ?: ByteArray(0), StandardCharsets.UTF_8)
            viewModel.handleIncomingTaskJson(json)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TapCraftAppRoot(
    viewModel: TapCraftViewModel,
    onOpenNfcSettings: () -> Unit
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: TapCraftTab.READ.route
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val hardwareStatus by viewModel.hardwareStatus.collectAsStateWithLifecycle()
    val activeTag by viewModel.activeTag.collectAsStateWithLifecycle()
    val history by viewModel.scanHistory.collectAsStateWithLifecycle()
    val writeRecords by viewModel.writeRecords.collectAsStateWithLifecycle()
    val tasks by viewModel.automationTasks.collectAsStateWithLifecycle()
    val taskLogs by viewModel.taskExecutionLogs.collectAsStateWithLifecycle()
    val profiles by viewModel.allProfiles.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val overlayState by viewModel.overlayState.collectAsStateWithLifecycle()
    val rawLogs by viewModel.rawCommandLogs.collectAsStateWithLifecycle()
    val pendingTasks by viewModel.pendingTaskStack.collectAsStateWithLifecycle()
    val memoryDump by viewModel.memoryDump.collectAsStateWithLifecycle()
    val mifareCard by viewModel.mifareCard.collectAsStateWithLifecycle()
    val mifareUnavailable by viewModel.mifareUnavailable.collectAsStateWithLifecycle()
    val mifareRepair by viewModel.mifareRepair.collectAsStateWithLifecycle()
    val mifareRepairResults by viewModel.mifareRepairResults.collectAsStateWithLifecycle()
    val ntagDiagnosis by viewModel.ntagDiagnosis.collectAsStateWithLifecycle()
    val mifareFormatSteps by viewModel.mifareFormatSteps.collectAsStateWithLifecycle()
    val writeTarget by viewModel.writeTarget.collectAsStateWithLifecycle()
    val tagBindings by viewModel.tagBindings.collectAsStateWithLifecycle()
    val boundProfilePrompt by viewModel.boundProfilePrompt.collectAsStateWithLifecycle()
    val emulationActive by viewModel.emulationActive.collectAsStateWithLifecycle()

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(viewModel.exportWriteJson().toByteArray(StandardCharsets.UTF_8))
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { json ->
                viewModel.importWriteJson(json)
            }
        }
    }

    val exportProfilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(viewModel.exportProfilesJson().toByteArray(StandardCharsets.UTF_8))
                }
            }
        }
    }

    val importProfilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { json ->
                viewModel.importProfilesJson(json)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.openUrlEvents.collect { url ->
            openSafeUri(context, url)
        }
    }

    val navigateTo: (TapCraftTab) -> Unit = { tab ->
        navController.navigate(tab.route) {
            popUpTo(TapCraftTab.READ.route) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = when (currentRoute) {
                                TapCraftTab.WRITE.route -> stringResource(R.string.nav_write)
                                TapCraftTab.TASKS.route -> stringResource(R.string.nav_tasks)
                                TapCraftTab.TOOLS.route -> stringResource(R.string.nav_tools)
                                ROUTE_TAG_DETAILS -> stringResource(R.string.tag_details)
                                ROUTE_HISTORY -> stringResource(R.string.scan_history)
                                else -> stringResource(R.string.app_name)
                            },
                            style = MaterialTheme.typography.headlineMedium
                        )
                    },
                    navigationIcon = {
                        if (currentRoute == ROUTE_TAG_DETAILS || currentRoute == ROUTE_HISTORY) {
                            IconButton(onClick = { navController.popBackStack() }) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.back)
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { viewModel.startSession(NfcSessionMode.READ) },
                            modifier = Modifier.testTag("topbar_scan_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sensors,
                                contentDescription = stringResource(R.string.scan_nfc_tag),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        TapCraftTab.entries.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        TapCraftTab.entries.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_${tab.route}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = TapCraftTab.READ.route,
                        modifier = Modifier.widthIn(max = 720.dp)
                    ) {
                        composable(TapCraftTab.READ.route) {
                            ReadScreen(
                                hardwareStatus = hardwareStatus,
                                activeTag = activeTag,
                                history = history,
                                onStartRead = { viewModel.startSession(NfcSessionMode.READ) },
                                onOpenNfcSettings = onOpenNfcSettings,
                                onSelectTag = { viewModel.selectHistoryTag(it) },
                                onDeleteHistory = { viewModel.deleteHistoryTag(it) },
                                onClearHistory = { viewModel.clearHistory() },
                                onCopyText = { value, msg ->
                                    copyToClipboard(context, value)
                                    coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                                },
                                onOpenUri = { uri -> openSafeUri(context, uri) },
                                onShareText = { text -> shareText(context, text) },
                                onCloneToWrite = { tag ->
                                    viewModel.cloneTagToWriteQueue(tag)
                                    navigateTo(TapCraftTab.WRITE)
                                },
                                onRunTaskJson = { json ->
                                    viewModel.handleIncomingTaskJson(json)
                                    navigateTo(TapCraftTab.TASKS)
                                },
                                onOpenTagDetails = { navController.navigate(ROUTE_TAG_DETAILS) },
                                onViewAllHistory = { navController.navigate(ROUTE_HISTORY) }
                            )
                        }
                        composable(ROUTE_TAG_DETAILS) {
                            TagDetailsScreen(
                                tag = activeTag,
                                mifareCard = mifareCard,
                                onReadMifareSectors = {
                                    viewModel.startSession(NfcSessionMode.MIFARE_READ)
                                    navController.popBackStack()
                                }
                            )
                        }
                        composable(ROUTE_HISTORY) {
                            HistoryScreen(
                                history = history,
                                onSelect = { tag ->
                                    viewModel.selectHistoryTag(tag)
                                    navController.popBackStack()
                                },
                                onDelete = { viewModel.deleteHistoryTag(it.id) },
                                onClearAll = { viewModel.clearHistory() }
                            )
                        }
                        composable(TapCraftTab.WRITE.route) {
                            WriteScreen(
                                records = writeRecords,
                                onAddOrUpdate = { viewModel.addOrUpdateWriteRecord(it) },
                                onDelete = { viewModel.removeWriteRecord(it) },
                                onDuplicate = { viewModel.duplicateWriteRecord(it) },
                                onMove = { id, delta -> viewModel.moveWriteRecord(id, delta) },
                                onClearAll = { viewModel.clearWriteRecords() },
                                onWriteToTag = { viewModel.requestWriteToTag() },
                                onSaveProfile = { name -> viewModel.saveCurrentWriteProfile(name) },
                                onLoadPreset = { preset -> viewModel.loadPresetTemplate(preset) },
                                onExportJson = { exportLauncher.launch("tapcraft_profile.json") },
                                onImportJson = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                                capacityBytes = (writeTarget ?: activeTag)?.memoryMaxBytes?.takeIf { it > 0 },
                                writeTarget = writeTarget,
                                onReadWriteTarget = { viewModel.startWriteTargetScan() },
                                onClearWriteTarget = { viewModel.clearWriteTarget() },
                            )
                        }
                        composable(TapCraftTab.TASKS.route) {
                            TasksScreen(
                                tasks = tasks,
                                executionLogs = taskLogs,
                                onAddOrUpdate = { viewModel.addOrUpdateTask(it) },
                                onToggleEnabled = { viewModel.toggleTaskEnabled(it) },
                                onMove = { id, delta -> viewModel.moveTask(id, delta) },
                                onDelete = { viewModel.removeTask(it) },
                                onClearAll = { viewModel.clearTasks() },
                                onRunNow = { viewModel.runAutomationTasks() },
                                onWriteTasksToTag = { viewModel.startSession(NfcSessionMode.WRITE_TASKS) },
                                onSaveProfile = { name -> viewModel.saveCurrentTaskProfile(name) },
                                onLoadPreset = { preset -> viewModel.loadPresetTemplate(preset) }
                            )
                        }
                        composable(TapCraftTab.TOOLS.route) {
                            ToolsScreen(
                                profiles = profiles,
                                preferences = prefs,
                                rawLogs = rawLogs,
                                memoryDump = memoryDump,
                                onCopyMemoryDump = {
                                    memoryDump?.let { dump ->
                                        copyToClipboard(context, dump.toText())
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar("Memory dump copied")
                                        }
                                    }
                                },
                                onShareMemoryDump = { memoryDump?.let { shareText(context, it.toText()) } },
                                onClearMemoryDump = { viewModel.clearMemoryDump() },
                                mifareCard = mifareCard,
                                mifareUnavailable = mifareUnavailable,
                                emulationActive = emulationActive,
                                onStartEmulation = { viewModel.startEmulation() },
                                onStopEmulation = { viewModel.stopEmulation() },
                                onCopyMifareCard = {
                                    mifareCard?.let { card ->
                                        copyToClipboard(context, card.toText())
                                        coroutineScope.launch { snackbarHostState.showSnackbar("MIFARE dump copied") }
                                    }
                                },
                                onShareMifareCard = { mifareCard?.let { shareText(context, it.toText()) } },
                                onClearMifareCard = { viewModel.clearMifareCard() },
                                onStartToolSession = { mode, pwd, hex, tech ->
                                    viewModel.startSession(mode, password = pwd, rawHex = hex, rawTech = tech)
                                },
                                onLoadProfile = { profile ->
                                    viewModel.loadProfile(profile)
                                    navigateTo(if (profile.kind == "WRITE") TapCraftTab.WRITE else TapCraftTab.TASKS)
                                },
                                onDeleteProfile = { viewModel.deleteProfile(it) },
                                onRenameProfile = { id, name -> viewModel.renameProfile(id, name) },
                                tagBindings = tagBindings,
                                onBindProfile = { viewModel.bindProfileToTag(it) },
                                onUnbindTag = { viewModel.unbindTag(it) },
                                onSetTaskDelay = { viewModel.setTaskDelay(it) },
                                onSetTaskStopOnError = { viewModel.setTaskStopOnError(it) },
                                onRunProfile = { viewModel.runProfileTasks(it) },
                                mifareRepair = mifareRepair,
                                mifareRepairResults = mifareRepairResults,
                                ntagDiagnosis = ntagDiagnosis,
                                mifareFormatSteps = mifareFormatSteps,
                                onReadTagProtection = { viewModel.readTagProtection() },
                                onClearTagProtection = { viewModel.clearTagProtection() },
                                onStartMifareDiagnostic = { viewModel.startMifareDiagnostic() },
                                onRepairMifareSector = { viewModel.repairMifareSector(it) },
                                onProbeMifareKey = { sector, password -> viewModel.probeMifareSectorKey(sector, password) },
                                onCopyMifareReport = {
                                    viewModel.mifareReportText()?.let { report ->
                                        copyToClipboard(context, "TapCraft card report", report)
                                    }
                                },
                                onProtectMifareCard = { viewModel.protectMifareCard(it) },
                                onUnprotectMifareCard = { viewModel.unprotectMifareCard(it) },
                                onShareMifareReport = {
                                    viewModel.mifareReportText()?.let { report -> shareText(context, report) }
                                },
                                onClearMifareRepair = { viewModel.clearMifareRepair() },
                                onExportProfiles = { exportProfilesLauncher.launch("tapcraft-profiles.json") },
                                onImportProfiles = { importProfilesLauncher.launch(arrayOf("application/json", "*/*")) },
                                onClearRawLogs = { viewModel.clearRawLogs() },
                                onSetThemeMode = { viewModel.setThemeMode(it) },
                                onSetDynamicColor = { viewModel.setDynamicColor(it) },
                                onSetVibrate = { viewModel.setVibrateOnScan(it) },
                                onSetSound = { viewModel.setSoundOnScan(it) },
                                onSetAutoOpenUrl = { viewModel.setAutoOpenUrl(it) },
                                onClearHistory = { viewModel.clearHistory() }
                            )
                        }
                    }
                }
            }
        }
    }

    NfcScanModalSheet(
        state = overlayState,
        hardwareStatus = hardwareStatus,
        onDismiss = { viewModel.dismissSession() },
        onOpenSettings = onOpenNfcSettings
    )

    // A tag the user linked to a profile asks before anything is loaded: a tag in someone else's
    // hand must not change the app on its own.
    boundProfilePrompt?.let { profile ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissBoundProfilePrompt() },
            title = { Text(stringResource(R.string.linked_tag_tapped)) },
            text = {
                Text(
                    stringResource(
                        R.string.linked_tag_message,
                        profile.name,
                        if (profile.kind == "WRITE") "Write" else "Tasks"
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.loadBoundProfile() },
                    modifier = Modifier.testTag("load_linked_profile")
                ) { Text(stringResource(R.string.load_profile)) }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissBoundProfilePrompt() }) {
                    Text(stringResource(R.string.not_now))
                }
            }
        )
    }

    // A task stack that came from a scanned tag never runs on its own: the user sees what it
    // would do and decides.
    pendingTasks?.let { pending ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissPendingTaskStack() },
            title = {
                Text(
                    pending.sourceName?.let { stringResource(R.string.run_tasks_from_profile, it) }
                        ?: stringResource(R.string.run_the_tasks_from_this_tag)
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        stringResource(R.string.nothing_has_run_yet),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(10.dp))
                    pending.tasks.forEachIndexed { index, task ->
                        Text(
                            "${index + 1}. ${task.type.title} · ${task.summary()}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = { viewModel.importPendingTaskStack() },
                        modifier = Modifier.testTag("save_tag_tasks_button")
                    ) {
                        Text(stringResource(R.string.save_as_stack))
                    }
                    if (pending.rejected.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "${pending.rejected.size} task(s) were rejected:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        pending.rejected.forEach { reason ->
                            Text(
                                reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.runPendingTaskStack() },
                    modifier = Modifier.testTag("run_tag_tasks_button")
                ) { Text(stringResource(R.string.run_once)) }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissPendingTaskStack() }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("TapCraft", text))
}

private fun openSafeUri(context: Context, rawUri: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawUri)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
    clipboard?.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
}

private fun shareText(context: Context, text: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Share Tag Info"))
    }
}
