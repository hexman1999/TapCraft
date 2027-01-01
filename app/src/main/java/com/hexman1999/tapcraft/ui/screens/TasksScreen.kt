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
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import com.hexman1999.tapcraft.data.model.AutomationTask
import com.hexman1999.tapcraft.data.model.TaskCategory
import com.hexman1999.tapcraft.data.model.TaskType
import com.hexman1999.tapcraft.ui.components.ExpressiveEmptyState
import com.hexman1999.tapcraft.ui.components.SaveProfileDialog
import com.hexman1999.tapcraft.ui.components.ConfirmDestructiveDialog
import com.hexman1999.tapcraft.ui.components.SectionHeader
import com.hexman1999.tapcraft.ui.components.taskIcon
import com.hexman1999.tapcraft.ui.theme.MonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasksScreen(
    tasks: List<AutomationTask>,
    executionLogs: List<String>,
    onAddOrUpdate: (AutomationTask) -> Unit,
    onToggleEnabled: (String) -> Unit,
    onMove: (String, Int) -> Unit,
    onDelete: (String) -> Unit,
    onClearAll: () -> Unit,
    onRunNow: () -> Unit,
    onWriteTasksToTag: () -> Unit,
    onSaveProfile: (String) -> Unit,
    onLoadPreset: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showTaskPicker by remember { mutableStateOf(false) }
    var confirmClearTasks by remember { mutableStateOf(false) }
    var pendingTaskDelete by remember { mutableStateOf<AutomationTask?>(null) }
    var editingTask by remember { mutableStateOf<AutomationTask?>(null) }
    var showSaveDialog by remember { mutableStateOf(false) }

    val enabledCount = remember(tasks) { tasks.count { it.enabled } }
    val estimatedBytes = remember(tasks) { NdefCodec.estimateTaskMessageByteSize(tasks) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Automation Stack Header
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.secondaryContainer,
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
                                text = "$enabledCount active task(s)",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = if (estimatedBytes > 0) "Tag payload ~$estimatedBytes B · Tap executes in TapCraft"
                                else "Chain sound, torch, TTS, timers, intents & webhooks",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        if (tasks.isNotEmpty()) {
                            IconButton(onClick = { showSaveDialog = true }) {
                                Icon(
                                    Icons.Rounded.BookmarkAdd,
                                    contentDescription = stringResource(R.string.save_task_stack),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onRunNow,
                            enabled = enabledCount > 0,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("run_tasks_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.run_now))
                        }
                        FilledTonalButton(
                            onClick = onWriteTasksToTag,
                            enabled = enabledCount > 0,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("write_tasks_button")
                        ) {
                            Icon(Icons.Rounded.Nfc, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.write_tag))
                        }
                        FilledTonalButton(
                            onClick = { showTaskPicker = true },
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("add_task_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.add_task))
                        }
                    }
                }
            }
        }

        // Preset automation stacks
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = { onLoadPreset("DESK_TASKS") },
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Workspaces, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.focus_desk))
                }
                FilledTonalButton(
                    onClick = { onLoadPreset("NIGHT_TASKS") },
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Bedtime, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.night_stand))
                }
            }
        }

        // Execution log card if recently run
        if (executionLogs.isNotEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Terminal,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(stringResource(R.string.last_execution_log), style = MaterialTheme.typography.titleSmall)
                        }
                        executionLogs.forEach { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        if (tasks.isEmpty()) {
            item {
                ExpressiveEmptyState(
                    title = "Automate With a Tap",
                    message = "Stack actions like volume levels, flashlight, spoken TTS alerts, timers, clipboard text, and HTTP webhooks onto any NFC tag.",
                    drawableResId = R.drawable.img_empty_tasks_1798518953944,
                    primaryButtonText = "Add Task",
                    onPrimaryClick = { showTaskPicker = true }
                )
            }
        } else {
            item {
                SectionHeader(
                    title = "Automation Sequence",
                    subtitle = "Runs top to bottom when tapped",
                    trailing = {
                        TextButton(onClick = { confirmClearTasks = true }) { Text(stringResource(R.string.clear)) }
                    }
                )
            }
            itemsIndexed(tasks, key = { _, task -> task.id }) { index, task ->
                TaskItemCard(
                    step = index + 1,
                    task = task,
                    canMoveUp = index > 0,
                    canMoveDown = index < tasks.lastIndex,
                    onToggle = { onToggleEnabled(task.id) },
                    onEdit = { editingTask = task },
                    onMoveUp = { onMove(task.id, -1) },
                    onMoveDown = { onMove(task.id, 1) },
                    onDelete = { pendingTaskDelete = task }
                )
            }
        }

        // Variable tokens hint
        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.dynamic_task_variables),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("%DATE%", "%TIME%", "%BATTERY%", "%DEVICE%").forEach { token ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest
                            ) {
                                Text(
                                    text = token,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTaskPicker) {
        AddTaskTypeSheet(
            onDismiss = { showTaskPicker = false },
            onSelect = { type ->
                showTaskPicker = false
                editingTask = AutomationTask(
                    type = type,
                    param1 = type.param1Hint,
                    param2 = type.param2Hint ?: ""
                )
            }
        )
    }

    editingTask?.let { task ->
        TaskEditorSheet(
            initial = task,
            onDismiss = { editingTask = null },
            onSave = { updated ->
                onAddOrUpdate(updated)
                editingTask = null
            }
        )
    }

    if (confirmClearTasks) {
        ConfirmDestructiveDialog(
            title = stringResource(R.string.confirm_clear_tasks_title),
            message = stringResource(R.string.confirm_clear_tasks_message),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                confirmClearTasks = false
                onClearAll()
            },
            onDismiss = { confirmClearTasks = false }
        )
    }

    pendingTaskDelete?.let { task ->
        ConfirmDestructiveDialog(
            title = stringResource(R.string.confirm_delete_task_title),
            message = stringResource(R.string.confirm_delete_task_message, task.type.title),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                pendingTaskDelete = null
                onDelete(task.id)
            },
            onDismiss = { pendingTaskDelete = null }
        )
    }

    if (showSaveDialog) {
        SaveProfileDialog(
            title = "Save Task Stack",
            initialName = "My Automation",
            onDismiss = { showSaveDialog = false },
            onSave = { name ->
                onSaveProfile(name)
                showSaveDialog = false
            }
        )
    }
}

@Composable
private fun TaskItemCard(
    step: Int,
    task: AutomationTask,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = if (task.enabled) 1.dp else 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (task.enabled) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = taskIcon(task.type),
                            contentDescription = null,
                            tint = if (task.enabled) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$step. ${task.type.title}",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (task.enabled) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = task.summary(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(checked = task.enabled, onCheckedChange = { onToggle() })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.edit_task), modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                    Icon(Icons.Rounded.ArrowUpward, contentDescription = stringResource(R.string.move_up), modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                    Icon(Icons.Rounded.ArrowDownward, contentDescription = stringResource(R.string.move_down), modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.delete_task),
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
private fun AddTaskTypeSheet(
    onDismiss: () -> Unit,
    onSelect: (TaskType) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Text(stringResource(R.string.add_automation_task), style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.choose_from_24_policy_safe_android_actions),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
            }
            TaskCategory.entries.forEach { category ->
                item {
                    Text(
                        text = category.title,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                    )
                }
                val list = TaskType.entries.filter { it.category == category }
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
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = taskIcon(type),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskEditorSheet(
    initial: AutomationTask,
    onDismiss: () -> Unit,
    onSave: (AutomationTask) -> Unit
) {
    var param1 by remember { mutableStateOf(initial.param1) }
    var param2 by remember { mutableStateOf(initial.param2) }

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
            Text(initial.type.title, style = MaterialTheme.typography.headlineSmall)
            Text(
                initial.type.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = param1,
                onValueChange = { param1 = it },
                label = { Text(initial.type.param1Label) },
                placeholder = { Text(initial.type.param1Hint) },
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            )
            if (initial.type.param2Label != null) {
                OutlinedTextField(
                    value = param2,
                    onValueChange = { param2 = it },
                    label = { Text(initial.type.param2Label) },
                    placeholder = { Text(initial.type.param2Hint ?: "") },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.cancel))
                }
                Button(
                    onClick = { onSave(initial.copy(param1 = param1.trim(), param2 = param2.trim())) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("task_save_button")
                ) {
                    Text(stringResource(R.string.save_task))
                }
            }
        }
    }
}
