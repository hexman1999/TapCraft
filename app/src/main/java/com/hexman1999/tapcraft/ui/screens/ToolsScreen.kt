package com.hexman1999.tapcraft.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FormatClear
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyOff
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hexman1999.tapcraft.R
import com.hexman1999.tapcraft.data.db.SavedProfileEntity
import com.hexman1999.tapcraft.data.db.TagBindingEntity
import com.hexman1999.tapcraft.data.model.NfcSessionMode
import com.hexman1999.tapcraft.data.model.RawCommandLog
import com.hexman1999.tapcraft.data.model.MifareCard
import com.hexman1999.tapcraft.nfc.MifareClassicFormat
import com.hexman1999.tapcraft.nfc.MifareRepair
import com.hexman1999.tapcraft.nfc.MifareTrailer
import com.hexman1999.tapcraft.nfc.TaskStackOptions
import com.hexman1999.tapcraft.data.model.Type2MemoryDump
import com.hexman1999.tapcraft.data.model.UserPreferences
import com.hexman1999.tapcraft.ui.components.ConfirmDestructiveDialog
import com.hexman1999.tapcraft.ui.components.SectionHeader
import com.hexman1999.tapcraft.ui.theme.MonoFontFamily
import com.hexman1999.tapcraft.ui.theme.StatusSuccess

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolsScreen(
    profiles: List<SavedProfileEntity>,
    preferences: UserPreferences,
    rawLogs: List<RawCommandLog>,
    memoryDump: Type2MemoryDump?,
    mifareCard: MifareCard?,
    mifareUnavailable: String?,
    emulationActive: Boolean,
    onStartEmulation: () -> Unit,
    onStopEmulation: () -> Unit,
    onStartToolSession: (NfcSessionMode, String?, String?, String?) -> Unit,
    onCopyMemoryDump: () -> Unit,
    onShareMemoryDump: () -> Unit,
    onClearMemoryDump: () -> Unit,
    onCopyMifareCard: () -> Unit,
    onShareMifareCard: () -> Unit,
    onClearMifareCard: () -> Unit,
    onLoadProfile: (SavedProfileEntity) -> Unit,
    onDeleteProfile: (Long) -> Unit,
    onRenameProfile: (Long, String) -> Unit,
    tagBindings: List<TagBindingEntity>,
    onBindProfile: (SavedProfileEntity) -> Unit,
    onUnbindTag: (String) -> Unit,
    onSetTaskDelay: (Int) -> Unit,
    onSetTaskStopOnError: (Boolean) -> Unit,
    onRunProfile: (SavedProfileEntity) -> Unit,
    onExportProfiles: () -> Unit,
    mifareRepair: MifareRepair.Report?,
    mifareRepairResults: List<MifareRepair.SectorResult>,
    ntagDiagnosis: String?,
    mifareFormatSteps: List<MifareClassicFormat.Step>,
    onReadTagProtection: () -> Unit,
    onClearTagProtection: () -> Unit,
    onStartMifareDiagnostic: () -> Unit,
    onRepairMifareSector: (Int) -> Unit,
    onProbeMifareKey: (Int, String) -> Unit,
    onCopyMifareReport: () -> Unit,
    onProtectMifareCard: (String) -> Unit,
    onUnprotectMifareCard: (String) -> Unit,
    onShareMifareReport: () -> Unit,
    onClearMifareRepair: () -> Unit,
    onImportProfiles: () -> Unit,
    onClearRawLogs: () -> Unit,
    onSetThemeMode: (String) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onSetVibrate: (Boolean) -> Unit,
    onSetSound: (Boolean) -> Unit,
    onSetAutoOpenUrl: (Boolean) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showLockConfirm by remember { mutableStateOf(false) }
    var pendingTagWipe by remember { mutableStateOf<NfcSessionMode?>(null) }
    var keepGoing by remember { mutableStateOf(false) }
    var confirmClearHistory by remember { mutableStateOf(false) }
    var pendingProfileDelete by remember { mutableStateOf<SavedProfileEntity?>(null) }
    var pendingProfileRename by remember { mutableStateOf<SavedProfileEntity?>(null) }
    var probeSector by remember { mutableStateOf<Int?>(null) }
    var protectDialog by remember { mutableStateOf<String?>(null) }
    var showPasswordDialog by remember { mutableStateOf<Boolean?>(null) } // true=set, false=remove
    var showRawConsole by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SectionHeader(
                title = "Tag Utilities",
                subtitle = "Clone, wipe, format, lock, and inspect raw chips"
            )
        }

        // Bento-style tool grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ToolBentoTile(
                        title = "Copy Tag",
                        subtitle = "Read then clone",
                        icon = Icons.Rounded.ContentCopy,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = { onStartToolSession(NfcSessionMode.COPY_SOURCE, null, null, null) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tool_copy_tag")
                    )
                    ToolBentoTile(
                        title = "Copy Infinity",
                        subtitle = "Batch write loop",
                        icon = Icons.Rounded.AllInclusive,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        onClick = { onStartToolSession(NfcSessionMode.COPY_INFINITE, null, null, null) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tool_copy_infinity")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ToolBentoTile(
                        title = stringResource(R.string.memory_dump),
                        subtitle = stringResource(R.string.memory_dump_subtitle),
                        icon = Icons.Rounded.GridOn,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        onClick = { onStartToolSession(NfcSessionMode.MEMORY_DUMP, null, null, null) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tool_memory_dump")
                    )
                    ToolBentoTile(
                        title = stringResource(R.string.emulate_tag),
                        subtitle = if (emulationActive) {
                            stringResource(R.string.emulate_tag_on)
                        } else {
                            stringResource(R.string.emulate_tag_subtitle)
                        },
                        icon = Icons.Rounded.Sensors,
                        containerColor = if (emulationActive) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLowest
                        },
                        contentColor = if (emulationActive) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        onClick = { if (emulationActive) onStopEmulation() else onStartEmulation() },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tool_emulate")
                    )
                    ToolBentoTile(
                        title = stringResource(R.string.mifare_classic),
                        subtitle = stringResource(R.string.mifare_classic_subtitle),
                        icon = Icons.Rounded.CreditCard,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        onClick = { onStartToolSession(NfcSessionMode.MIFARE_READ, null, null, null) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tool_mifare")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ToolBentoTile(
                        title = "Erase Tag",
                        subtitle = "Write empty NDEF",
                        icon = Icons.Rounded.CleaningServices,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        onClick = { keepGoing = false; pendingTagWipe = NfcSessionMode.ERASE },
                        modifier = Modifier.weight(1f)
                    )
                    ToolBentoTile(
                        title = "Format Memory",
                        subtitle = "Reset NDEF area",
                        icon = Icons.Rounded.FormatClear,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        onClick = { keepGoing = false; pendingTagWipe = NfcSessionMode.FORMAT },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ToolBentoTile(
                        title = "Set Password",
                        subtitle = "NTAG213/215/216",
                        icon = Icons.Rounded.Key,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        onClick = { showPasswordDialog = true },
                        modifier = Modifier.weight(1f)
                    )
                    ToolBentoTile(
                        title = "Remove Password",
                        subtitle = "Unlock NTAG auth",
                        icon = Icons.Rounded.KeyOff,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        onClick = { showPasswordDialog = false },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ToolBentoTile(
                        title = "Lock Read-Only",
                        subtitle = "Irreversible lock",
                        icon = Icons.Rounded.Lock,
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        onClick = { showLockConfirm = true },
                        modifier = Modifier.weight(1f)
                    )
                    ToolBentoTile(
                        title = "Raw Command",
                        subtitle = "APDU / Hex console",
                        icon = Icons.Rounded.Terminal,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        onClick = { showRawConsole = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tool_raw_command")
                    )
                }
            }
        }

        // Saved Profiles section
        memoryDump?.let { dump ->
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            stringResource(R.string.tag_memory),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "${dump.chip} · UID ${dump.uidHex} · ${dump.pages.size} ${stringResource(R.string.pages_read)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        dump.error?.let { note ->
                            Text(
                                note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = dump.pages.take(64).joinToString("\n") { page ->
                                "%04X  %-16s %s".format(page.index, page.hex, page.ascii)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = MonoFontFamily
                        )
                        if (dump.pages.size > 64) {
                            Text(
                                "… ${dump.pages.size - 64} more pages in the copy/share text",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = onCopyMemoryDump) { Text(stringResource(R.string.copy)) }
                            FilledTonalButton(onClick = onShareMemoryDump) { Text(stringResource(R.string.share)) }
                            TextButton(onClick = onClearMemoryDump) { Text(stringResource(R.string.clear)) }
                        }
                    }
                }
            }
        }

        mifareUnavailable?.let { reason ->
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.errorContainer,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            stringResource(R.string.mifare_unavailable_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(reason, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = onClearMifareCard) { Text(stringResource(R.string.clear)) }
                    }
                }
            }
        }

        mifareCard?.let { card ->
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.mifare_card), style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${card.typeName} · UID ${card.uidHex} · ${card.readableSectors}/${card.sectors.size} sectors",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        card.error?.let { note ->
                            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = card.sectors.take(8).joinToString("\n") { sector ->
                                if (!sector.authenticated) {
                                    "Sector %02X  locked".format(sector.index)
                                } else {
                                    "Sector %02X  key A %s  %d blocks".format(
                                        sector.index, sector.keyUsed, sector.blocks.size
                                    )
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = MonoFontFamily
                        )
                        if (card.sectors.size > 8) {
                            Text(
                                "… ${card.sectors.size - 8} more sectors in the copy/share text",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = onCopyMifareCard) { Text(stringResource(R.string.copy)) }
                            FilledTonalButton(onClick = onShareMifareCard) { Text(stringResource(R.string.share)) }
                            TextButton(onClick = onClearMifareCard) { Text(stringResource(R.string.clear)) }
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Tag protection",
                subtitle = "Read GET_VERSION and the configuration pages of an NTAG21x, without changing them"
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = onReadTagProtection,
                    modifier = Modifier.testTag("read_tag_protection_button")
                ) { Text(stringResource(R.string.read_tag_protection)) }
                if (ntagDiagnosis != null) {
                    TextButton(onClick = onClearTagProtection) { Text(stringResource(R.string.clear)) }
                }
            }
        }
        ntagDiagnosis?.let { text ->
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        item {
            SectionHeader(
                title = "Card check & repair",
                subtitle = "Test each sector of a MIFARE Classic with the default keys, then restore the ones that open"
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = onStartMifareDiagnostic,
                    modifier = Modifier.testTag("mifare_diagnose_button")
                ) { Text(stringResource(R.string.test_card_sectors)) }
                if (mifareRepair != null) {
                    TextButton(onClick = onClearMifareRepair) { Text(stringResource(R.string.clear)) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = { protectDialog = "protect" },
                    modifier = Modifier.testTag("protect_writes_button")
                ) { Text(stringResource(R.string.protect_writes)) }
                TextButton(
                    onClick = { protectDialog = "unprotect" },
                    modifier = Modifier.testTag("unprotect_writes_button")
                ) { Text(stringResource(R.string.remove_protection)) }
            }
            if (mifareRepair != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = onCopyMifareReport,
                        modifier = Modifier.testTag("copy_card_report_button")
                    ) { Text(stringResource(R.string.copy_report)) }
                    TextButton(
                        onClick = onShareMifareReport,
                        modifier = Modifier.testTag("share_card_report_button")
                    ) { Text(stringResource(R.string.share_report)) }
                }
            }
        }
        if (mifareRepair != null) {
            item {
                Text(
                    text = stringResource(
                        R.string.card_sector_summary,
                        mifareRepair.sectors.count { it.writable },
                        mifareRepair.sectors.size
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            items(mifareRepair.sectors, key = { "sector-${it.sector}" }) { sector ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.sector_number, sector.sector),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                stringResource(
                                    R.string.sector_keys,
                                    if (sector.keysA.isEmpty()) "—" else sector.keysA.joinToString(", "),
                                    if (sector.keysB.isEmpty()) "—" else sector.keysB.joinToString(", ")
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                            )
                            Text(sector.verdict, style = MaterialTheme.typography.bodySmall)
                            sector.trailer?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                            }
                            sector.decoded?.let { decoded ->
                                Text(
                                    text = MifareTrailer.labelled(
                                        (sector.trailer ?: "").split(" ").filter { it.isNotBlank() }
                                            .map { it.toInt(16).toByte() }.toByteArray()
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                )
                                Text(
                                    if (decoded.keyBReadable) {
                                        stringResource(R.string.key_b_readable, decoded.keyBHex)
                                    } else {
                                        stringResource(R.string.key_b_hidden)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                decoded.dataBlocks.forEach { b ->
                                    Text(
                                        stringResource(R.string.trailer_block_perm, b.block, b.c1, b.c2, b.c3, b.read, b.write),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    stringResource(
                                        R.string.trailer_block_perm,
                                        decoded.trailer.block,
                                        decoded.trailer.c1,
                                        decoded.trailer.c2,
                                        decoded.trailer.c3,
                                        decoded.trailer.read,
                                        decoded.trailer.write
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!decoded.consistent) {
                                    Text(
                                        stringResource(R.string.trailer_inconsistent),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            // Why Restore is not offered belongs with the sector's description, not
                            // beside the buttons: a long text in the Row would be measured into the
                            // sliver the weighted Column leaves and wrap one character per line.
                            if (!sector.canRestore) {
                                sector.restoreBlockedReason?.let { reason ->
                                    Text(
                                        reason,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        // A sector whose Key B is not a default is exactly what the probe is for,
                        // even when Key A still opens it for reading.
                        if (sector.keysB.isEmpty()) {
                            TextButton(
                                onClick = { probeSector = sector.sector },
                                modifier = Modifier.testTag("probe_sector_${sector.sector}")
                            ) { Text(stringResource(R.string.try_key)) }
                        }
                        if (sector.canRestore) {
                            TextButton(
                                onClick = { onRepairMifareSector(sector.sector) },
                                modifier = Modifier.testTag("repair_sector_${sector.sector}")
                            ) { Text(stringResource(R.string.repair_sector)) }
                        }
                    }
                }
            }
        }
        if (mifareFormatSteps.isNotEmpty()) {
            item {
                Column {
                    Text(
                        stringResource(R.string.card_prepare_results),
                        style = MaterialTheme.typography.titleSmall
                    )
                    mifareFormatSteps.forEach { step ->
                        Text(step.message, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (mifareRepairResults.isNotEmpty()) {
            item {
                Column {
                    Text(
                        stringResource(R.string.repair_results),
                        style = MaterialTheme.typography.titleSmall
                    )
                    mifareRepairResults.forEach { result ->
                        Text(result.message, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Saved Profiles",
                subtitle = "${profiles.size} reusable tag & task template(s)"
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                if (profiles.isNotEmpty()) {
                    TextButton(
                        onClick = onExportProfiles,
                        modifier = Modifier.testTag("export_profiles_button")
                    ) { Text(stringResource(R.string.export_all_profiles)) }
                }
                TextButton(
                    onClick = onImportProfiles,
                    modifier = Modifier.testTag("import_profiles_button")
                ) { Text(stringResource(R.string.import_profiles)) }
            }
        }
        if (profiles.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.save_any_write_payload_or_task_stack_to_reuse_it),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(profiles, key = { it.id }) { profile ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onLoadProfile(profile) }
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (profile.kind == "WRITE") MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(profile.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                buildString {
                                    append(if (profile.kind == "WRITE") "Write" else "Tasks")
                                    append(" · ${profile.itemCount} item(s) · ${profile.byteSize} B")
                                    tagBindings.firstOrNull { it.profileId == profile.id }?.let {
                                        append(" · tag ${it.uidHex}")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val binding = tagBindings.firstOrNull { it.profileId == profile.id }
                        if (binding != null) {
                            IconButton(onClick = { onUnbindTag(binding.uidHex) }) {
                                Icon(
                                    Icons.Rounded.Nfc,
                                    contentDescription = stringResource(R.string.unlink_tag),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        } else {
                            IconButton(onClick = { onBindProfile(profile) }) {
                                Icon(
                                    Icons.Rounded.Nfc,
                                    contentDescription = stringResource(R.string.link_a_tag),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (profile.kind == "TASK") {
                            IconButton(onClick = { onRunProfile(profile) }) {
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.run_profile),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        IconButton(onClick = { pendingProfileRename = profile }) {
                            Icon(
                                Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.rename_profile),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = { pendingProfileDelete = profile }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.delete_profile), modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }

        // Settings section
        item {
            SectionHeader(title = "Preferences", subtitle = "Theme and NFC scan behavior")
        }
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Text(stringResource(R.string.theme_mode), style = MaterialTheme.typography.titleSmall)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("SYSTEM" to "System", "LIGHT" to "Light", "DARK" to "Dark").forEach { (key, label) ->
                            FilterChip(
                                selected = preferences.themeMode == key,
                                onClick = { onSetThemeMode(key) },
                                label = { Text(label) }
                            )
                        }
                    }
                    Text(
                        stringResource(R.string.task_execution),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        stringResource(R.string.pause_between_tasks),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TaskStackOptions.DELAY_CHOICES.forEach { ms ->
                            FilterChip(
                                selected = preferences.taskDelayMs == ms,
                                onClick = { onSetTaskDelay(ms) },
                                label = { Text(if (ms == 0) stringResource(R.string.no_pause) else "${ms} ms") }
                            )
                        }
                    }
                    PrefToggleRow(
                        stringResource(R.string.stop_stack_on_failure),
                        preferences.taskStopOnError,
                        onSetTaskStopOnError
                    )
                    PrefToggleRow("Dynamic Color (Android 12+)", preferences.dynamicColor, onSetDynamicColor)
                    PrefToggleRow("Haptic vibration on scan", preferences.vibrateOnScan, onSetVibrate)
                    PrefToggleRow("Sound chime on scan", preferences.soundOnScan, onSetSound)
                    PrefToggleRow("Auto-open URL after read", preferences.autoOpenUrl, onSetAutoOpenUrl)
                    TextButton(
                        onClick = { confirmClearHistory = true },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(stringResource(R.string.clear_scan_history))
                    }
                }
            }
        }
    }

    pendingTagWipe?.let { mode ->
        val isErase = mode == NfcSessionMode.ERASE || mode == NfcSessionMode.BULK_ERASE
        AlertDialog(
            onDismissRequest = { pendingTagWipe = null },
            title = {
                Text(
                    stringResource(if (isErase) R.string.confirm_erase_title else R.string.confirm_format_title),
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(if (isErase) R.string.confirm_erase_message else R.string.confirm_format_message),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            stringResource(R.string.keep_going_with_next_tags),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(checked = keepGoing, onCheckedChange = { keepGoing = it })
                    }
                    if (keepGoing) {
                        Text(
                            stringResource(R.string.keep_going_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val single = if (isErase) NfcSessionMode.ERASE else NfcSessionMode.FORMAT
                        val bulk = if (isErase) NfcSessionMode.BULK_ERASE else NfcSessionMode.BULK_FORMAT
                        val chosen = if (keepGoing) bulk else single
                        pendingTagWipe = null
                        onStartToolSession(chosen, null, null, null)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(50)
                ) {
                    Text(stringResource(if (isErase) R.string.erase_anyway else R.string.format_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingTagWipe = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (confirmClearHistory) {
        ConfirmDestructiveDialog(
            title = stringResource(R.string.confirm_clear_history_title),
            message = stringResource(R.string.confirm_clear_history_message),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                confirmClearHistory = false
                onClearHistory()
            },
            onDismiss = { confirmClearHistory = false }
        )
    }

    protectDialog?.let { action ->
        var key by remember(action) { mutableStateOf("") }
        val protecting = action == "protect"
        AlertDialog(
            onDismissRequest = { protectDialog = null },
            title = { Text(if (protecting) stringResource(R.string.protect_writes) else stringResource(R.string.remove_protection)) },
            text = {
                Column {
                    Text(
                        stringResource(
                            if (protecting) R.string.protect_writes_explainer else R.string.remove_protection_explainer
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (protecting) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.protect_writes_limit),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    OutlinedTextField(
                        value = key,
                        onValueChange = { key = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.key_field)) },
                        modifier = Modifier.testTag("mifare_key_field")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val typed = key
                        protectDialog = null
                        if (protecting) onProtectMifareCard(typed) else onUnprotectMifareCard(typed)
                    },
                    modifier = Modifier.testTag("mifare_key_confirm")
                ) { Text(if (protecting) stringResource(R.string.apply) else stringResource(R.string.remove)) }
            },
            dismissButton = { TextButton(onClick = { protectDialog = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    probeSector?.let { sector ->
        var password by remember(sector) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { probeSector = null },
            title = { Text(stringResource(R.string.try_key_title, sector)) },
            text = {
                Column {
                    Text(
                        stringResource(R.string.try_key_explainer),
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.password)) },
                        modifier = Modifier.testTag("probe_password_field")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val typed = password
                        probeSector = null
                        onProbeMifareKey(sector, typed)
                    },
                    modifier = Modifier.testTag("probe_confirm")
                ) { Text(stringResource(R.string.try_the_key)) }
            },
            dismissButton = { TextButton(onClick = { probeSector = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    pendingProfileRename?.let { profile ->
        var name by remember(profile.id) { mutableStateOf(profile.name) }
        AlertDialog(
            onDismissRequest = { pendingProfileRename = null },
            title = { Text(stringResource(R.string.rename_profile)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.profile_name)) },
                    modifier = Modifier.testTag("rename_profile_field")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val newName = name
                        pendingProfileRename = null
                        onRenameProfile(profile.id, newName)
                    },
                    modifier = Modifier.testTag("rename_profile_confirm")
                ) { Text(stringResource(R.string.rename)) }
            },
            dismissButton = { TextButton(onClick = { pendingProfileRename = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    pendingProfileDelete?.let { profile ->
        ConfirmDestructiveDialog(
            title = stringResource(R.string.confirm_delete_profile_title),
            message = stringResource(R.string.confirm_delete_profile_message, profile.name),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                pendingProfileDelete = null
                onDeleteProfile(profile.id)
            },
            onDismiss = { pendingProfileDelete = null }
        )
    }

    if (showLockConfirm) {
        AlertDialog(
            onDismissRequest = { showLockConfirm = false },
            icon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.lock_tag_permanently)) },
            text = {
                Text(stringResource(R.string.making_an_nfc_tag_read_only_is_irreversible_once))
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLockConfirm = false
                        onStartToolSession(NfcSessionMode.LOCK_READ_ONLY, null, null, null)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(50)
                ) { Text(stringResource(R.string.proceed_to_lock)) }
            },
            dismissButton = { TextButton(onClick = { showLockConfirm = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    showPasswordDialog?.let { isSetting ->
        var pwd by remember { mutableStateOf("1234") }
        AlertDialog(
            onDismissRequest = { showPasswordDialog = null },
            title = { Text(if (isSetting) "Set NTAG Password" else "Remove NTAG Password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.uses_4_character_password_auth_on_ntag213_215_21),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = pwd,
                        onValueChange = { if (it.length <= 4) pwd = it },
                        label = { Text(stringResource(R.string.n_4_char_password)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPasswordDialog = null
                        onStartToolSession(
                            if (isSetting) NfcSessionMode.SET_PASSWORD else NfcSessionMode.REMOVE_PASSWORD,
                            pwd,
                            null,
                            null
                        )
                    },
                    enabled = pwd.length == 4,
                    shape = RoundedCornerShape(50)
                ) { Text(if (isSetting) "Arm & Tap Tag" else "Unlock Tag") }
            },
            dismissButton = { TextButton(onClick = { showPasswordDialog = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    if (showRawConsole) {
        RawCommandSheet(
            logs = rawLogs,
            onDismiss = { showRawConsole = false },
            onSend = { tech, hex ->
                onStartToolSession(NfcSessionMode.RAW_COMMAND, null, hex, tech)
            },
            onClearLogs = onClearRawLogs
        )
    }
}

@Composable
private fun ToolBentoTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        tonalElevation = 1.dp,
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(26.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, color = contentColor)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PrefToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RawCommandSheet(
    logs: List<RawCommandLog>,
    onDismiss: () -> Unit,
    onSend: (String, String) -> Unit,
    onClearLogs: () -> Unit
) {
    var tech by remember { mutableStateOf("NfcA") }
    var hex by remember { mutableStateOf("30 04") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.advanced_nfc_command), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.send_raw_transceive_bytes_e_g_30_04_to_read_ntag),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("NfcA", "IsoDep", "NfcV").forEach { t ->
                    FilterChip(selected = tech == t, onClick = { tech = t }, label = { Text(t) })
                }
            }
            OutlinedTextField(
                value = hex,
                onValueChange = { hex = it.uppercase() },
                label = { Text(stringResource(R.string.command_hex_bytes)) },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { onSend(tech, hex) },
                    enabled = hex.isNotBlank(),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.arm_send))
                }
                if (logs.isNotEmpty()) {
                    TextButton(onClick = onClearLogs) { Text(stringResource(R.string.clear_log)) }
                }
            }
            if (logs.isNotEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        logs.take(5).forEach { log ->
                            Column {
                                Text(
                                    text = "TX [${log.tech}]: ${log.commandHex}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "RX: ${log.responseHex}${if (log.responseAscii.isNotBlank()) "  (${log.responseAscii})" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (log.success) StatusSuccess else MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
