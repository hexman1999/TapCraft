package com.hexman1999.tapcraft.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.hexman1999.tapcraft.R
import com.hexman1999.tapcraft.data.model.NfcHardwareStatus
import com.hexman1999.tapcraft.data.model.ParsedNdefRecord
import com.hexman1999.tapcraft.data.model.ScannedTagInfo
import com.hexman1999.tapcraft.ui.components.ExpressiveEmptyState
import com.hexman1999.tapcraft.ui.components.NfcStatusPill
import com.hexman1999.tapcraft.ui.components.ConfirmDestructiveDialog
import com.hexman1999.tapcraft.ui.components.SectionHeader
import com.hexman1999.tapcraft.ui.components.TagMemoryProgressBar
import com.hexman1999.tapcraft.ui.theme.HeroDeepNavy
import com.hexman1999.tapcraft.ui.theme.MonoFontFamily
import com.hexman1999.tapcraft.ui.theme.StatusSuccess
import com.hexman1999.tapcraft.ui.theme.StatusSuccessContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ReadScreen(
    hardwareStatus: NfcHardwareStatus,
    activeTag: ScannedTagInfo?,
    history: List<ScannedTagInfo>,
    onStartRead: () -> Unit,
    onOpenNfcSettings: () -> Unit,
    onSelectTag: (ScannedTagInfo) -> Unit,
    onDeleteHistory: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onCopyText: (String, String) -> Unit,
    onOpenUri: (String) -> Unit,
    onShareText: (String) -> Unit,
    onCloneToWrite: (ScannedTagInfo) -> Unit,
    onRunTaskJson: (String) -> Unit,
    onOpenTagDetails: () -> Unit,
    onViewAllHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmClearHistory by remember { mutableStateOf(false) }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            if (activeTag == null) {
                ReadHeroCard(
                    hardwareStatus = hardwareStatus,
                    onOpenNfcSettings = onOpenNfcSettings
                )
            } else {
                NfcStatusStrip(
                    hardwareStatus = hardwareStatus,
                    onStartRead = onStartRead,
                    onOpenNfcSettings = onOpenNfcSettings
                )
            }
        }

        if (activeTag != null) {
            item {
                AnimatedVisibility(visible = true) {
                    ActiveTagInspectorCard(
                        tag = activeTag,
                        onOpenDetails = onOpenTagDetails,
                        onCopyText = onCopyText,
                        onOpenUri = onOpenUri,
                        onShareText = onShareText,
                        onCloneToWrite = { onCloneToWrite(activeTag) },
                        onRunTaskJson = onRunTaskJson
                    )
                }
            }
        } else {
            item {
                ExpressiveEmptyState(
                    title = "No Tag Scanned Yet",
                    message = "Tap the scanner above and hold any NTAG, MIFARE, or ISO 15693 tag against the back of your device.",
                    primaryButtonText = "Scan NFC Tag",
                    onPrimaryClick = onStartRead
                )
            }
        }

        if (history.isNotEmpty()) {
            item {
                SectionHeader(
                    title = stringResource(R.string.recent_tags),
                    subtitle = "${history.size} saved tag(s) on device",
                    trailing = {
                        TextButton(onClick = onViewAllHistory) {
                            Text(stringResource(R.string.view_all))
                        }
                    }
                )
            }
            items(history.take(3), key = { it.id }) { item ->
                HistoryTagCard(
                    tag = item,
                    selected = activeTag?.id == item.id,
                    onClick = { onSelectTag(item) },
                    onDelete = { onDeleteHistory(item.id) }
                )
            }
        }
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
}

@Composable
private fun ReadHeroCard(
    hardwareStatus: NfcHardwareStatus,
    onOpenNfcSettings: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_nfc_radar_art_1798518954927)
    } else null

    Surface(
        shape = MaterialTheme.shapes.large,
        color = HeroDeepNavy,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("read_hero_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 200.dp)
        ) {
            AsyncImage(
                model = R.drawable.img_nfc_radar_art_1798518954927,
                contentDescription = stringResource(R.string.contactless_nfc_wave_banner),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                HeroDeepNavy.copy(alpha = 0.94f),
                                HeroDeepNavy.copy(alpha = 0.65f),
                                Color.Transparent
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NfcStatusPill(
                        status = hardwareStatus,
                        onOpenSettings = onOpenNfcSettings
                    )
                }

                Column(modifier = Modifier.fillMaxWidth(0.76f)) {
                    Text(
                        text = stringResource(R.string.inspect_any_nnfc_tag),
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color.White
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.chip_uid_technologies_memory_map_decoded_ndef_pa),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.82f)
                    )
                }
            }
        }
    }
}

/**
 * What the hero collapses to once a tag is being shown: the NFC state and the scan action, one
 * line high, so the decoded records stay above the fold.
 */
@Composable
private fun NfcStatusStrip(
    hardwareStatus: NfcHardwareStatus,
    onStartRead: () -> Unit,
    onOpenNfcSettings: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("nfc_status_strip")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            NfcStatusPill(status = hardwareStatus, onOpenSettings = onOpenNfcSettings)
            TextButton(onClick = onStartRead, modifier = Modifier.testTag("strip_scan_button")) {
                Icon(Icons.Rounded.Sensors, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_scan))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveTagInspectorCard(
    tag: ScannedTagInfo,
    onOpenDetails: () -> Unit,
    onCopyText: (String, String) -> Unit,
    onOpenUri: (String) -> Unit,
    onShareText: (String) -> Unit,
    onCloneToWrite: () -> Unit,
    onRunTaskJson: (String) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("active_tag_inspector")
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Column {
                        Text(
                            text = tag.tagType,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = tag.dataFormat,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (tag.isWritable) StatusSuccessContainer else MaterialTheme.colorScheme.errorContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (tag.isWritable) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = if (tag.isWritable) StatusSuccess else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (tag.isWritable) "Writable" else "Locked",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (tag.isWritable) StatusSuccess else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Serial Number / UID highlighted row
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.serial_number_uid),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = tag.uidHex,
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = { onCopyText(tag.uidHex, "Serial number copied") },
                        modifier = Modifier.testTag("copy_uid_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.copy_serial_number),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Compact spec grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SpecTile(label = stringResource(R.string.atqa), value = tag.atqaHex, modifier = Modifier.weight(1f))
                SpecTile(label = stringResource(R.string.sak), value = tag.sakHex, modifier = Modifier.weight(1f))
                SpecTile(label = stringResource(R.string.max_tx), value = "${tag.maxTransceive} B", modifier = Modifier.weight(1f))
            }

            Spacer(Modifier.height(14.dp))

            // Technologies chips
            if (tag.technologies.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tag.technologies.forEach { tech ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = tech,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            TagMemoryProgressBar(usedBytes = tag.memoryUsedBytes, maxBytes = tag.memoryMaxBytes)

            Spacer(Modifier.height(6.dp))
            TextButton(onClick = onOpenDetails, modifier = Modifier.testTag("open_tag_details")) {
                Text(stringResource(R.string.tag_details))
            }

            Spacer(Modifier.height(16.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(
                    onClick = onCloneToWrite,
                    enabled = tag.records.isNotEmpty(),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("clone_to_write_button")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.edit_in_write))
                }
                FilledTonalButton(
                    onClick = {
                        val summary = buildString {
                            appendLine("${tag.tagType} (${tag.uidHex})")
                            appendLine("Format: ${tag.dataFormat}")
                            appendLine("Memory: ${tag.memoryUsedBytes}/${tag.memoryMaxBytes} B")
                            tag.records.forEach { appendLine("- ${it.title}: ${it.content}") }
                        }
                        onShareText(summary)
                    },
                    shape = RoundedCornerShape(50)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.share_tag_info), modifier = Modifier.size(18.dp))
                }
            }

            val meaningfulRecords = tag.records.filterNot { it.formatLabel == "EMPTY" }
            if (meaningfulRecords.isEmpty() && tag.isFormatted) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.formatted_no_records),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (meaningfulRecords.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Decoded NDEF Records (${meaningfulRecords.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    meaningfulRecords.forEach { record ->
                        ParsedRecordCard(
                            record = record,
                            onCopy = { onCopyText(record.content, "Record payload copied") },
                            onOpenUri = onOpenUri,
                            onRunTaskJson = onRunTaskJson
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ParsedRecordCard(
    record: ParsedNdefRecord,
    onCopy: () -> Unit,
    onOpenUri: (String) -> Unit,
    onRunTaskJson: (String) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "#${record.index + 1} · ${record.title}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${record.tnfName} · ${record.formatLabel} · ${record.payloadSize} B",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    if (!record.actionableUri.isNullOrBlank()) {
                        IconButton(onClick = { onOpenUri(record.actionableUri) }) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = stringResource(R.string.open_link), modifier = Modifier.size(20.dp))
                        }
                    }
                    IconButton(onClick = onCopy) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.copy_payload), modifier = Modifier.size(20.dp))
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = record.content,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (record.isTaskPayload) {
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { onRunTaskJson(record.content) },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.run_automation_stack))
                }
            }
            if (record.payloadHex.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "HEX: ${record.payloadHex.take(64)}${if (record.payloadHex.length > 64) "…" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HistoryTagCard(
    tag: ScannedTagInfo,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val timeStr = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(tag.scannedAtMs))
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        else MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = if (selected) 2.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tag.tagType,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${tag.uidHex} · ${tag.records.size} rec · $timeStr",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.delete_scan),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
