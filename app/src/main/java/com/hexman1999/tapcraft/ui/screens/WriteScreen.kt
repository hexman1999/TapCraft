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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ContactPhone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hexman1999.tapcraft.R
import com.hexman1999.tapcraft.data.codec.NdefCodec
import com.hexman1999.tapcraft.data.model.ScannedTagInfo
import com.hexman1999.tapcraft.nfc.WriteFit
import com.hexman1999.tapcraft.data.model.RecordCategory
import com.hexman1999.tapcraft.data.model.RecordType
import com.hexman1999.tapcraft.data.model.WriteRecord
import com.hexman1999.tapcraft.ui.components.ExpressiveEmptyState
import com.hexman1999.tapcraft.ui.components.SaveProfileDialog
import com.hexman1999.tapcraft.ui.components.ConfirmDestructiveDialog
import com.hexman1999.tapcraft.ui.components.SectionHeader
import com.hexman1999.tapcraft.ui.components.TagMemoryProgressBar
import com.hexman1999.tapcraft.ui.components.recordIcon
import com.hexman1999.tapcraft.ui.theme.MonoFontFamily

@Composable
fun WriteScreen(
    records: List<WriteRecord>,
    onAddOrUpdate: (WriteRecord) -> Unit,
    onDelete: (String) -> Unit,
    onDuplicate: (WriteRecord) -> Unit,
    onMove: (String, Int) -> Unit,
    onClearAll: () -> Unit,
    onWriteToTag: () -> Unit,
    onSaveProfile: (String) -> Unit,
    onLoadPreset: (String) -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    capacityBytes: Int? = null,
    writeTarget: ScannedTagInfo? = null,
    onReadWriteTarget: () -> Unit = {},
    onClearWriteTarget: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showAddPicker by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<WriteRecord?>(null) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var confirmClearAll by remember { mutableStateOf(false) }

    val totalBytes = remember(records) { NdefCodec.estimateMessageByteSize(records) }
    val fit = remember(totalBytes, writeTarget?.memoryMaxBytes) {
        WriteFit.check(totalBytes, writeTarget?.memoryMaxBytes)
    }
    val chipHint = remember(totalBytes) { NdefCodec.recommendedTagChip(totalBytes) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Payload Capacity Header Card
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$totalBytes bytes",
                                style = MaterialTheme.typography.displaySmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = chipHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        Box {
                            IconButton(onClick = { showMoreMenu = true }) {
                                Icon(
                                    Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.more_write_options),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.save_as_profile)) },
                                    leadingIcon = { Icon(Icons.Rounded.BookmarkAdd, null) },
                                    enabled = records.isNotEmpty(),
                                    onClick = { showMoreMenu = false; showSaveDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.export_json)) },
                                    leadingIcon = { Icon(Icons.Rounded.Upload, null) },
                                    enabled = records.isNotEmpty(),
                                    onClick = { showMoreMenu = false; onExportJson() }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.import_json)) },
                                    leadingIcon = { Icon(Icons.Rounded.Download, null) },
                                    onClick = { showMoreMenu = false; onImportJson() }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.clear_all_records)) },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null) },
                                    enabled = records.isNotEmpty(),
                                    onClick = { showMoreMenu = false; confirmClearAll = true }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    // The bar is only honest when the capacity comes from a card that was read.
                    // With no card there is no bar: a guessed capacity made every queue look like
                    // it almost fit.
                    if (writeTarget != null && capacityBytes != null && capacityBytes > 0) {
                        Text(
                            text = stringResource(
                                R.string.card_ready_for_write,
                                writeTarget.tagType,
                                (capacityBytes - writeTarget.memoryUsedBytes).coerceAtLeast(0),
                                capacityBytes
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(8.dp))
                        TagMemoryProgressBar(usedBytes = totalBytes, maxBytes = capacityBytes)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = onReadWriteTarget, modifier = Modifier.testTag("read_write_target_button")) {
                                Text(stringResource(R.string.read_another_card))
                            }
                            TextButton(onClick = onClearWriteTarget) {
                                Text(stringResource(R.string.forget_card))
                            }
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.no_card_read_for_write),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        FilledTonalButton(
                            onClick = onReadWriteTarget,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.testTag("read_write_target_button")
                        ) { Text(stringResource(R.string.read_the_card)) }
                    }
                    if (!fit.fits && records.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = fit.problem ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onWriteToTag,
                            enabled = records.isNotEmpty() && fit.fits,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("write_to_tag_button")
                        ) {
                            Icon(Icons.Rounded.Nfc, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (records.isEmpty()) "Write Tag" else "Write · $totalBytes B")
                        }
                        FilledTonalButton(
                            onClick = { showAddPicker = true },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("add_record_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.add))
                        }
                    }
                }
            }
        }

        // Quick preset templates row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = { onLoadPreset("WIFI") },
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.wi_fi_preset))
                }
                FilledTonalButton(
                    onClick = { onLoadPreset("CONTACT") },
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.ContactPhone, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.vcard_preset))
                }
            }
        }

        if (records.isEmpty()) {
            item {
                ExpressiveEmptyState(
                    title = "Build Your NFC Payload",
                    message = "Queue text, URLs, Wi-Fi credentials, vCards, Bluetooth MACs, Android App Records, or custom MIME payloads.",
                    primaryButtonText = "Add Record",
                    onPrimaryClick = { showAddPicker = true }
                )
            }
        } else {
            item {
                SectionHeader(
                    title = "Queued Records",
                    subtitle = "${records.size} NDEF record(s) · reorder or edit before writing",
                    trailing = {
                        TextButton(onClick = { showSaveDialog = true }) {
                            Text(stringResource(R.string.save))
                        }
                    }
                )
            }
            itemsIndexed(records, key = { _, rec -> rec.id }) { index, record ->
                WriteRecordCard(
                    record = record,
                    canMoveUp = index > 0,
                    canMoveDown = index < records.lastIndex,
                    onEdit = { editingRecord = record },
                    onDuplicate = { onDuplicate(record) },
                    onMoveUp = { onMove(record.id, -1) },
                    onMoveDown = { onMove(record.id, 1) },
                    onDelete = { onDelete(record.id) }
                )
            }
        }
    }

    if (showAddPicker) {
        AddRecordTypeSheet(
            onDismiss = { showAddPicker = false },
            onSelect = { type ->
                showAddPicker = false
                editingRecord = WriteRecord(type = type)
            }
        )
    }

    editingRecord?.let { rec ->
        RecordEditorSheet(
            initial = rec,
            onDismiss = { editingRecord = null },
            onSave = { updated ->
                onAddOrUpdate(updated)
                editingRecord = null
            }
        )
    }

    if (confirmClearAll) {
        ConfirmDestructiveDialog(
            title = stringResource(R.string.confirm_clear_queue_title),
            message = stringResource(R.string.confirm_clear_queue_message),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                confirmClearAll = false
                onClearAll()
            },
            onDismiss = { confirmClearAll = false }
        )
    }

    if (showSaveDialog) {
        SaveProfileDialog(
            title = "Save Write Profile",
            initialName = records.firstOrNull()?.displayTitle()?.take(24) ?: "My Tag",
            onDismiss = { showSaveDialog = false },
            onSave = { name ->
                onSaveProfile(name)
                showSaveDialog = false
            }
        )
    }
}

@Composable
private fun WriteRecordCard(
    record: WriteRecord,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = recordIcon(record.type),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.displayTitle(),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = record.displaySummary(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.edit_record), modifier = Modifier.size(20.dp))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                    Icon(Icons.Rounded.ArrowUpward, contentDescription = stringResource(R.string.move_up), modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                    Icon(Icons.Rounded.ArrowDownward, contentDescription = stringResource(R.string.move_down), modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDuplicate) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.duplicate), modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.delete_record),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddRecordTypeSheet(
    onDismiss: () -> Unit,
    onSelect: (RecordType) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Text(
                    text = stringResource(R.string.add_ndef_record),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.n_19_nfc_forum_utility_record_encoders),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
            }
            RecordCategory.entries.forEach { category ->
                item {
                    Text(
                        text = category.title,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                    )
                }
                val list = RecordType.entries.filter { it.category == category }
                itemsIndexed(list) { _, type ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onSelect(type) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = recordIcon(type),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(type.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    type.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RecordEditorSheet(
    initial: WriteRecord,
    onDismiss: () -> Unit,
    onSave: (WriteRecord) -> Unit
) {
    var primary by remember { mutableStateOf(initial.primaryValue) }
    var secondary by remember { mutableStateOf(initial.secondaryValue) }
    var extra by remember { mutableStateOf(initial.extraValue) }
    var lang by remember { mutableStateOf(initial.languageCode) }
    var scheme by remember { mutableStateOf(initial.schemePrefix) }
    var wifiAuth by remember { mutableStateOf(initial.wifiAuth) }
    var wifiHidden by remember { mutableStateOf(initial.wifiHidden) }
    var socialPlatform by remember { mutableStateOf(initial.socialPlatform) }

    val primaryLabel = when (initial.type) {
        RecordType.WIFI -> "Network SSID"
        RecordType.CONTACT -> "Full Name"
        RecordType.APPLICATION -> "Android Package Name"
        RecordType.RAW_MIME -> "MIME Type (e.g. application/json)"
        RecordType.BLUETOOTH -> "Bluetooth MAC Address"
        RecordType.MAIL -> "Recipient Email"
        RecordType.PHONE, RecordType.SMS -> "Phone Number"
        RecordType.LOCATION -> "Coordinates (lat,lng)"
        RecordType.CRYPTO -> "Wallet Address"
        RecordType.SOCIAL -> "Username / Handle"
        else -> initial.type.title
    }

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
            Text(
                text = initial.type.title,
                style = MaterialTheme.typography.headlineSmall
            )

            if (initial.type == RecordType.URL) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("https://", "http://", "https://www.", "tel:", "mailto:").forEach { prefix ->
                        FilterChip(
                            selected = scheme == prefix,
                            onClick = { scheme = prefix },
                            label = { Text(prefix) }
                        )
                    }
                }
            }

            if (initial.type == RecordType.CRYPTO) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("bitcoin:", "ethereum:", "solana:").forEach { prefix ->
                        FilterChip(
                            selected = scheme == prefix,
                            onClick = { scheme = prefix },
                            label = { Text(prefix.removeSuffix(":")) }
                        )
                    }
                }
            }

            if (initial.type == RecordType.SOCIAL) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("GitHub", "X / Twitter", "Instagram", "LinkedIn", "YouTube", "TikTok").forEach { plat ->
                        FilterChip(
                            selected = socialPlatform == plat,
                            onClick = { socialPlatform = plat },
                            label = { Text(plat) }
                        )
                    }
                }
            }

            if (initial.type == RecordType.TEXT) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("en", "es", "fr", "de", "ja").forEach { code ->
                        FilterChip(
                            selected = lang == code,
                            onClick = { lang = code },
                            label = { Text(code.uppercase()) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = primary,
                onValueChange = { primary = it },
                label = { Text(primaryLabel) },
                placeholder = { Text(initial.type.defaultPrimaryHint) },
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("record_primary_input")
            )

            if (initial.type in listOf(
                    RecordType.WIFI, RecordType.CONTACT, RecordType.MAIL, RecordType.SMS,
                    RecordType.LOCATION, RecordType.RAW_MIME, RecordType.BLUETOOTH, RecordType.CRYPTO
                )
            ) {
                val secLabel = when (initial.type) {
                    RecordType.WIFI -> "Password"
                    RecordType.CONTACT -> "Phone Number"
                    RecordType.MAIL -> "Subject"
                    RecordType.SMS -> "Message Body"
                    RecordType.LOCATION -> "Place Label"
                    RecordType.RAW_MIME -> "Payload (UTF-8 text or space-separated hex)"
                    RecordType.BLUETOOTH -> "Friendly Device Name (optional)"
                    RecordType.CRYPTO -> "Amount (optional)"
                    else -> "Details"
                }
                OutlinedTextField(
                    value = secondary,
                    onValueChange = { secondary = it },
                    label = { Text(secLabel) },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (initial.type == RecordType.CONTACT || initial.type == RecordType.MAIL) {
                OutlinedTextField(
                    value = extra,
                    onValueChange = { extra = it },
                    label = { Text(if (initial.type == RecordType.CONTACT) "Email Address" else "Email Body") },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (initial.type == RecordType.WIFI) {
                Text(
                    stringResource(R.string.wifi_hidden_network_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("WPA2", "WPA3", "WPA", "WEP", "OPEN").forEach { auth ->
                        FilterChip(
                            selected = wifiAuth == auth,
                            onClick = { wifiAuth = auth },
                            label = { Text(auth) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.hidden_network_label_only), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = wifiHidden, onCheckedChange = { wifiHidden = it })
                }
            }

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.cancel))
                }
                Button(
                    onClick = {
                        onSave(
                            initial.copy(
                                primaryValue = primary.trim(),
                                secondaryValue = secondary.trim(),
                                extraValue = extra.trim(),
                                languageCode = lang,
                                schemePrefix = scheme,
                                wifiAuth = wifiAuth,
                                wifiHidden = wifiHidden,
                                socialPlatform = socialPlatform
                            )
                        )
                    },
                    enabled = primary.isNotBlank() || initial.type == RecordType.WIFI,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("record_save_button")
                ) {
                    Text(stringResource(R.string.save_record))
                }
            }
        }
    }
}
