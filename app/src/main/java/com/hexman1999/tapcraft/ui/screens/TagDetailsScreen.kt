package com.hexman1999.tapcraft.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.hexman1999.tapcraft.R
import com.hexman1999.tapcraft.data.model.MifareCard
import com.hexman1999.tapcraft.data.model.ScannedTagInfo
import com.hexman1999.tapcraft.ui.components.SectionHeader
import com.hexman1999.tapcraft.ui.components.TagMemoryProgressBar
import com.hexman1999.tapcraft.ui.theme.MonoFontFamily

/**
 * Everything the tag reported, on its own screen, so the read screen can stay short.
 */
@Composable
fun TagDetailsScreen(
    tag: ScannedTagInfo?,
    mifareCard: MifareCard?,
    onReadMifareSectors: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (tag == null) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Text(
                text = stringResource(R.string.no_tag_selected),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(20.dp)
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SectionHeader(
                title = tag.tagType,
                subtitle = tag.dataFormat
            )
        }
        item {
            DetailCard {
                DetailRow(stringResource(R.string.serial_number_uid), tag.uidHex)
                DetailRow("ATQA", tag.atqaHex)
                DetailRow("SAK", tag.sakHex)
                DetailRow(stringResource(R.string.max_transceive), "${tag.maxTransceive} B")
                DetailRow(
                    stringResource(R.string.technologies),
                    tag.technologies.joinToString(" · ").ifBlank { "—" }
                )
                DetailRow(
                    stringResource(R.string.memory),
                    "${tag.memoryUsedBytes} / ${tag.memoryMaxBytes} B"
                )
                Spacer(Modifier.height(8.dp))
                TagMemoryProgressBar(usedBytes = tag.memoryUsedBytes, maxBytes = tag.memoryMaxBytes)
            }
        }

        item {
            SectionHeader(
                title = stringResource(R.string.memory_map),
                subtitle = stringResource(R.string.record_payload_bytes)
            )
        }
        if (tag.records.isEmpty()) {
            item {
                DetailCard {
                    Text(
                        stringResource(R.string.formatted_no_records),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(tag.records) { record ->
                DetailCard {
                    Text(
                        "${record.index + 1}. ${record.title} · ${record.formatLabel} · ${record.payloadSize} B",
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (record.content.isNotBlank()) {
                        Text(record.content, style = MaterialTheme.typography.bodySmall)
                    }
                    if (record.payloadHex.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            record.payloadHex,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = MonoFontFamily
                        )
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = stringResource(R.string.mifare_sectors),
                subtitle = stringResource(R.string.mifare_sectors_subtitle)
            )
        }
        item {
            DetailCard {
                if (mifareCard == null) {
                    Text(
                        stringResource(R.string.mifare_not_read_yet),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    FilledTonalButton(onClick = onReadMifareSectors) {
                        Text(stringResource(R.string.read_mifare_sectors))
                    }
                } else {
                    Text(
                        "${mifareCard.typeName} · ${mifareCard.readableSectors}/${mifareCard.sectors.size}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = mifareCard.sectors.take(8).joinToString("\n") { sector ->
                            if (!sector.authenticated) {
                                "Sector %02X  locked".format(sector.index)
                            } else {
                                "Sector %02X  key A %s  %d blocks".format(
                                    sector.index, sector.keyUsed, sector.blocks.size
                                )
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailCard(content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            content()
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value, style = MaterialTheme.typography.bodySmall, fontFamily = MonoFontFamily)
    }
}
