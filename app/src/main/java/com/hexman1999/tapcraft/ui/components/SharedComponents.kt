package com.hexman1999.tapcraft.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContactPhone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CurrencyBitcoin
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Http
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.hexman1999.tapcraft.R
import com.hexman1999.tapcraft.data.model.NfcHardwareStatus
import com.hexman1999.tapcraft.data.model.NfcSessionMode
import com.hexman1999.tapcraft.data.model.RecordType
import com.hexman1999.tapcraft.data.model.TaskType
import com.hexman1999.tapcraft.ui.theme.MonoFontFamily
import com.hexman1999.tapcraft.ui.theme.StatusSuccess
import com.hexman1999.tapcraft.ui.theme.StatusWarning
import com.hexman1999.tapcraft.viewmodel.NfcOverlayState

fun recordIcon(type: RecordType): ImageVector = when (type) {
    RecordType.TEXT -> Icons.Rounded.TextFields
    RecordType.URL -> Icons.Rounded.Language
    RecordType.CUSTOM_URL -> Icons.Rounded.Link
    RecordType.SEARCH -> Icons.Rounded.Search
    RecordType.SOCIAL -> Icons.Rounded.Share
    RecordType.VIDEO -> Icons.Rounded.Videocam
    RecordType.FILE_PATH -> Icons.Rounded.Description
    RecordType.APPLICATION -> Icons.Rounded.Apps
    RecordType.MAIL -> Icons.Rounded.AlternateEmail
    RecordType.CONTACT -> Icons.Rounded.ContactPhone
    RecordType.PHONE -> Icons.Rounded.Phone
    RecordType.SMS -> Icons.Rounded.Sms
    RecordType.LOCATION -> Icons.Rounded.LocationOn
    RecordType.ADDRESS -> Icons.Rounded.Home
    RecordType.EMERGENCY -> Icons.Rounded.MedicalServices
    RecordType.WIFI -> Icons.Rounded.Wifi
    RecordType.BLUETOOTH -> Icons.Rounded.Bluetooth
    RecordType.CRYPTO -> Icons.Rounded.CurrencyBitcoin
    RecordType.RAW_MIME -> Icons.Rounded.Code
}

fun taskIcon(type: TaskType): ImageVector = when (type) {
    TaskType.SET_MEDIA_VOLUME -> Icons.Rounded.MusicNote
    TaskType.SET_RING_VOLUME, TaskType.SET_ALARM_VOLUME -> Icons.Rounded.VolumeUp
    TaskType.MEDIA_PLAY_PAUSE -> Icons.Rounded.PlayArrow
    TaskType.MEDIA_NEXT -> Icons.Rounded.SkipNext
    TaskType.SPEAK_TEXT -> Icons.Rounded.RecordVoiceOver
    TaskType.TOGGLE_FLASHLIGHT -> Icons.Rounded.FlashlightOn
    TaskType.VIBRATE -> Icons.Rounded.Vibration
    TaskType.OPEN_WIFI_SETTINGS -> Icons.Rounded.Wifi
    TaskType.OPEN_BLUETOOTH_SETTINGS -> Icons.Rounded.Bluetooth
    TaskType.OPEN_DISPLAY_SETTINGS, TaskType.OPEN_SOUND_SETTINGS -> Icons.Rounded.Settings
    TaskType.LAUNCH_APP -> Icons.Rounded.Apps
    TaskType.OPEN_URL -> Icons.Rounded.Language
    TaskType.OPEN_MAPS -> Icons.Rounded.LocationOn
    TaskType.DIAL_NUMBER -> Icons.Rounded.Phone
    TaskType.COMPOSE_SMS -> Icons.Rounded.Sms
    TaskType.COMPOSE_EMAIL -> Icons.Rounded.AlternateEmail
    TaskType.COPY_CLIPBOARD -> Icons.Rounded.ContentCopy
    TaskType.SHOW_ALERT -> Icons.Rounded.NotificationsActive
    TaskType.SET_TIMER -> Icons.Rounded.Timer
    TaskType.SET_ALARM -> Icons.Rounded.Schedule
    TaskType.DELAY -> Icons.Rounded.Timer
    TaskType.HTTP_WEBHOOK -> Icons.Rounded.Http
}

@Composable
fun NfcStatusPill(
    status: NfcHardwareStatus,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (bg, fg, label) = when (status) {
        NfcHardwareStatus.READY -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            "NFC Ready"
        )
        NfcHardwareStatus.DISABLED -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            "NFC Off · Enable"
        )
        NfcHardwareStatus.UNAVAILABLE -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurfaceVariant,
            "No NFC Radio"
        )
    }
    Surface(
        onClick = { if (status == NfcHardwareStatus.DISABLED) onOpenSettings() },
        enabled = status == NfcHardwareStatus.DISABLED,
        shape = RoundedCornerShape(50),
        color = bg,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        when (status) {
                            NfcHardwareStatus.READY -> StatusSuccess
                            NfcHardwareStatus.DISABLED -> StatusWarning
                            NfcHardwareStatus.UNAVAILABLE -> fg.copy(alpha = 0.5f)
                        }
                    )
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun TagMemoryProgressBar(
    usedBytes: Int,
    maxBytes: Int,
    modifier: Modifier = Modifier
) {
    val fraction = if (maxBytes > 0) (usedBytes.toFloat() / maxBytes).coerceIn(0f, 1f) else 0f
    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 260f),
        label = stringResource(R.string.membar)
    )
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val barColor by animateColorAsState(
        targetValue = when {
            fraction > 0.9f -> MaterialTheme.colorScheme.error
            fraction > 0.7f -> MaterialTheme.colorScheme.tertiary
            else -> MaterialTheme.colorScheme.secondary
        },
        label = stringResource(R.string.membarcolor)
    )
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.memory_usage),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = if (maxBytes > 0) "$usedBytes / $maxBytes B (${(fraction * 100).toInt()}%)" else "$usedBytes B",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(50))
                .background(trackColor)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedFraction.coerceAtLeast(if (usedBytes > 0) 0.04f else 0f))
                    .height(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(barColor)
            )
        }
    }
}

@Composable
fun ExpressiveEmptyState(
    title: String,
    message: String,
    drawableResId: Int? = null,
    primaryButtonText: String? = null,
    onPrimaryClick: (() -> Unit)? = null,
    secondaryButtonText: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (drawableResId != null) {
                val previewPainter = if (LocalInspectionMode.current) painterResource(drawableResId) else null
                AsyncImage(
                    model = drawableResId,
                    contentDescription = title,
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .aspectRatio(4f / 3f)
                        .clip(MaterialTheme.shapes.medium)
                )
                Spacer(Modifier.height(20.dp))
            } else {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Nfc,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (primaryButtonText != null && onPrimaryClick != null) {
                Spacer(Modifier.height(20.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onPrimaryClick,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("empty_state_primary_button")
                    ) {
                        Text(primaryButtonText)
                    }
                    if (secondaryButtonText != null && onSecondaryClick != null) {
                        FilledTonalButton(
                            onClick = onSecondaryClick,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(secondaryButtonText)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NfcScanModalSheet(
    state: NfcOverlayState,
    hardwareStatus: NfcHardwareStatus,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit
) {
    if (state.mode == NfcSessionMode.IDLE) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = state.title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (state.statusText.isNotBlank()) state.statusText else state.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = when (state.isSuccess) {
                    true -> StatusSuccess
                    false -> MaterialTheme.colorScheme.error
                    null -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(28.dp))

            AnimatedRfRadar(
                isSuccess = state.isSuccess,
                primaryColor = MaterialTheme.colorScheme.primary,
                secondaryColor = MaterialTheme.colorScheme.secondary,
                errorColor = MaterialTheme.colorScheme.error
            )

            if (state.mode == NfcSessionMode.COPY_INFINITE && state.infiniteCount > 0) {
                Spacer(Modifier.height(16.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "${state.infiniteCount} tag(s) written",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            if (hardwareStatus != NfcHardwareStatus.READY && state.isSuccess == null) {
                Spacer(Modifier.height(16.dp))
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = if (hardwareStatus == NfcHardwareStatus.DISABLED) {
                                "Turn on NFC in system settings to scan physical tags."
                            } else {
                                "No NFC antenna detected on this device/emulator."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        if (hardwareStatus == NfcHardwareStatus.DISABLED) {
                            TextButton(onClick = onOpenSettings) {
                                Text(stringResource(R.string.enable))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(28.dp))

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(50),
                colors = if (state.isSuccess == true) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                } else {
                    ButtonDefaults.filledTonalButtonColors()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("scan_sheet_close_button")
            ) {
                Text(if (state.isSuccess != null) "Done" else "Cancel")
            }
        }
    }
}

@Composable
private fun AnimatedRfRadar(
    isSuccess: Boolean?,
    primaryColor: Color,
    secondaryColor: Color,
    errorColor: Color
) {
    val infiniteTransition = rememberInfiniteTransition(label = stringResource(R.string.rfpulse))
    val pulse1 by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = stringResource(R.string.pulse1)
    )
    val pulse2 by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, delayMillis = 600, easing = LinearEasing), RepeatMode.Restart),
        label = stringResource(R.string.pulse2)
    )

    val centerColor = when (isSuccess) {
        true -> StatusSuccess
        false -> errorColor
        null -> primaryColor
    }

    Box(
        modifier = Modifier.size(168.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isSuccess == null) {
            Canvas(modifier = Modifier.size(168.dp)) {
                val maxR = size.minDimension / 2f
                drawCircle(
                    color = primaryColor.copy(alpha = (1f - pulse1) * 0.45f),
                    radius = maxR * pulse1,
                    style = Stroke(width = 6f, cap = StrokeCap.Round)
                )
                drawCircle(
                    color = secondaryColor.copy(alpha = (1f - pulse2) * 0.4f),
                    radius = maxR * pulse2,
                    style = Stroke(width = 4f, cap = StrokeCap.Round)
                )
            }
        }
        Surface(
            shape = CircleShape,
            color = centerColor.copy(alpha = 0.14f),
            modifier = Modifier.size(96.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Surface(
                    shape = CircleShape,
                    color = centerColor,
                    modifier = Modifier.size(68.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when (isSuccess) {
                                true -> Icons.Rounded.CheckCircle
                                false -> Icons.Rounded.ErrorOutline
                                null -> Icons.Rounded.Nfc
                            },
                            contentDescription = stringResource(R.string.nfc_status),
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
            }
        }
    }
}


/**
 * Confirmation for anything that cannot be undone. The confirm button is the error colour on
 * purpose: the safe choice must never look like the dangerous one.
 */
@Composable
fun ConfirmDestructiveDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                shape = RoundedCornerShape(50),
                modifier = Modifier.testTag("destructive_confirm_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
fun SaveProfileDialog(
    title: String,
    initialName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.profile_name)) },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_name_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onSave(name.trim()) },
                enabled = name.isNotBlank(),
                shape = RoundedCornerShape(50),
                modifier = Modifier.testTag("save_profile_confirm_button")
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
