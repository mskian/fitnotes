package com.santhoshveer.fitnotes.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.santhoshveer.fitnotes.ble.FitbitBleManager
import com.santhoshveer.fitnotes.data.FitNotesRepository
import com.santhoshveer.fitnotes.model.FitNote
import com.santhoshveer.fitnotes.model.ReminderScheduleType
import com.santhoshveer.fitnotes.model.VibrationPriority
import com.santhoshveer.fitnotes.ui.components.ExpressiveWavyProgressBar
import com.santhoshveer.fitnotes.util.InputValidator
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private val DAY_LETTERS = arrayOf("S", "M", "T", "W", "T", "F", "S")
private val DAY_CONTENT_DESC = arrayOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

@Composable
fun NotesScreen(
    repository: FitNotesRepository,
    bleManager: FitbitBleManager,
    onShowMessage: (String) -> Unit
) {
    val totalPages by repository.totalNotesCount.collectAsState()
    val currentPage by repository.currentPageIndex.collectAsState()
    val activeNote by repository.currentPageNote.collectAsState()
    val savedAddress by repository.savedDeviceAddress.collectAsState()
    val savedName by repository.savedDeviceName.collectAsState()
    val connectionUi by bleManager.uiState.collectAsState()
    val scope = rememberCoroutineScope()

    var editorVisible by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<FitNote?>(null) }
    var pendingDeleteNote by remember { mutableStateOf<FitNote?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var isBuzzingNote by remember { mutableStateOf(false) }
    var pageDirection by remember { mutableIntStateOf(1) }

    val isWorking = isSaving || isBuzzingNote

    fun goToPage(target: Int) {
        if (target == currentPage || target !in 0 until totalPages) return
        pageDirection = if (target > currentPage) 1 else -1
        scope.launch { repository.loadPage(target) }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val minContentHeight = (maxHeight - 36.dp).coerceAtLeast(0.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(min = minContentHeight),
                verticalArrangement = Arrangement.SpaceBetween
            ) {

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Notes",
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = if (totalPages == 0) {
                                    "No notes saved yet"
                                } else {
                                    "$totalPages ${if (totalPages == 1) "note" else "notes"} saved • 1 per page"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                editingNote = null
                                editorVisible = true
                            },
                            enabled = !isWorking,
                            shape = RoundedCornerShape(50)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("New Note")
                        }
                    }

                    AnimatedVisibility(
                        visible = isWorking,
                        enter = fadeIn(tween(150)) + expandVertically(),
                        exit = fadeOut(tween(130)) + shrinkVertically()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ExpressiveWavyProgressBar(
                                progress = if (isBuzzingNote) connectionUi.operationProgress else null,
                                contentDescriptionText = if (isBuzzingNote) "Sending buzz" else "Saving note"
                            )
                            val stageText = if (isBuzzingNote) {
                                connectionUi.operationStage.ifBlank { "Sending buzz to your band…" }
                            } else {
                                "Saving changes…"
                            }
                            Text(
                                text = stageText,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val current = activeNote
                    if (totalPages == 0 || current == null) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Vibration,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                Text(
                                    text = "Create Your First Note",
                                    style = MaterialTheme.typography.titleLarge,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Write a quick reminder, choose Daily, specific Days, or a Custom Date, and pick 1, 2, or 3 Fitbit buzzes.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = {
                                        editingNote = null
                                        editorVisible = true
                                    },
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Add Note")
                                }
                            }
                        }
                    } else {
                        AnimatedContent(
                            targetState = current,
                            transitionSpec = {
                                val dir = pageDirection
                                (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 6 * dir } +
                                    fadeIn(tween(200))) togetherWith
                                    (slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -it / 6 * dir } +
                                        fadeOut(tween(140)))
                            },
                            label = "note_page_content"
                        ) { note ->
                            NotePageCard(
                                note = note,
                                isWorking = isWorking,
                                onToggleNotification = { enabled ->
                                    scope.launch {
                                        isSaving = true
                                        try {
                                            repository.toggleNoteNotification(note, enabled)
                                                .onSuccess {
                                                    onShowMessage(
                                                        if (enabled) {
                                                            "Reminder on (${InputValidator.formatScheduleSummary(note)})"
                                                        } else {
                                                            "Reminder turned off"
                                                        }
                                                    )
                                                }
                                                .onFailure { err ->
                                                    onShowMessage(err.message ?: "Couldn’t update reminder.")
                                                }
                                        } finally {
                                            isSaving = false
                                        }
                                    }
                                },
                                onBuzzNow = {
                                    scope.launch {
                                        isBuzzingNote = true
                                        try {
                                            bleManager.sendVibration(
                                                priority = note.priority,
                                                preferredAddress = savedAddress,
                                                preferredName = savedName,
                                                disconnectAfter = false
                                            ).onSuccess {
                                                val buzzLabel = "${note.priority.pulses} ${if (note.priority.pulses == 1) "buzz" else "buzzes"}"
                                                onShowMessage("Fitbit Air buzzed ($buzzLabel) for \"${note.title}\"")
                                            }.onFailure { err ->
                                                onShowMessage(err.message ?: "Couldn’t buzz your Fitbit Air.")
                                            }
                                        } finally {
                                            isBuzzingNote = false
                                        }
                                    }
                                },
                                onEdit = {
                                    editingNote = note
                                    editorVisible = true
                                },
                                onDelete = {
                                    pendingDeleteNote = note
                                }
                            )
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(
                                            onClick = { goToPage(0) },
                                            enabled = currentPage > 0 && !isWorking
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SkipPrevious,
                                                contentDescription = "First note"
                                            )
                                        }
                                        FilledTonalIconButton(
                                            onClick = { goToPage(currentPage - 1) },
                                            enabled = currentPage > 0 && !isWorking
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.NavigateBefore,
                                                contentDescription = "Previous note"
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = "Note ${currentPage + 1} of $totalPages",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        FilledTonalIconButton(
                                            onClick = { goToPage(currentPage + 1) },
                                            enabled = currentPage < totalPages - 1 && !isWorking
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.NavigateNext,
                                                contentDescription = "Next note"
                                            )
                                        }
                                        IconButton(
                                            onClick = { goToPage(totalPages - 1) },
                                            enabled = currentPage < totalPages - 1 && !isWorking
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SkipNext,
                                                contentDescription = "Last note"
                                            )
                                        }
                                    }
                                }

                                if (totalPages in 2..7) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        for (i in 0 until totalPages) {
                                            val active = i == currentPage
                                            Box(
                                                modifier = Modifier
                                                    .height(7.dp)
                                                    .width(if (active) 20.dp else 7.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (active) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.outlineVariant
                                                        }
                                                    )
                                                    .clickable(enabled = !isWorking) { goToPage(i) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(68.dp))
            }
        }

        FloatingActionButton(
            onClick = {
                if (!isWorking) {
                    editingNote = null
                    editorVisible = true
                }
            },
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add Note")
        }
    }

    if (editorVisible) {
        NoteEditorBottomSheet(
            initialNote = editingNote,
            isSaving = isSaving,
            onDismiss = { if (!isSaving) editorVisible = false },
            onSave = { title, content, notify, scheduleType, daysMask, customDateMillis, hour, minute, priority ->
                isSaving = true
                scope.launch {
                    try {
                        val target = editingNote
                        val result = if (target == null) {
                            repository.addNote(
                                title = title,
                                content = content,
                                notificationEnabled = notify,
                                scheduleType = scheduleType,
                                reminderDaysMask = daysMask,
                                reminderDateMillis = customDateMillis,
                                hour = hour,
                                minute = minute,
                                priority = priority
                            )
                        } else {
                            repository.updateNote(
                                existing = target,
                                title = title,
                                content = content,
                                notificationEnabled = notify,
                                scheduleType = scheduleType,
                                reminderDaysMask = daysMask,
                                reminderDateMillis = customDateMillis,
                                hour = hour,
                                minute = minute,
                                priority = priority
                            )
                        }
                        result.onSuccess {
                            editorVisible = false
                            onShowMessage(if (target == null) "Note saved" else "Note updated")
                        }.onFailure { err ->
                            onShowMessage(err.message ?: "Couldn’t save note.")
                        }
                    } finally {
                        isSaving = false
                    }
                }
            }
        )
    }

    val deleteTarget = pendingDeleteNote
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteNote = null },
            title = { Text("Delete Note?") },
            text = {
                Text("Delete \"${deleteTarget.title}\"? Any scheduled reminder for this note will also be turned off.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteNote = null
                        scope.launch {
                            isSaving = true
                            try {
                                repository.deleteNote(deleteTarget.id)
                                    .onSuccess { onShowMessage("Note deleted") }
                                    .onFailure { err -> onShowMessage(err.message ?: "Couldn’t delete note.") }
                            } finally {
                                isSaving = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteNote = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun NotePageCard(
    note: FitNote,
    isWorking: Boolean,
    onToggleNotification: (Boolean) -> Unit,
    onBuzzNow: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val updatedLabel = remember(note.updatedAt) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
            .format(Date(note.updatedAt))
    }
    val scheduleText = remember(
        note.scheduleType,
        note.reminderDaysMask,
        note.reminderDateMillis,
        note.reminderHour,
        note.reminderMinute
    ) {
        InputValidator.formatScheduleSummary(note)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = note.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Updated $updatedLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(50),
                    color = when (note.priority) {
                        VibrationPriority.HIGH -> MaterialTheme.colorScheme.errorContainer
                        VibrationPriority.MEDIUM -> MaterialTheme.colorScheme.tertiaryContainer
                        VibrationPriority.LOW -> MaterialTheme.colorScheme.primaryContainer
                    }
                ) {
                    Text(
                        text = "${note.priority.label} • ${note.priority.pulses}x",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = when (note.priority) {
                            VibrationPriority.HIGH -> MaterialTheme.colorScheme.onErrorContainer
                            VibrationPriority.MEDIUM -> MaterialTheme.colorScheme.onTertiaryContainer
                            VibrationPriority.LOW -> MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            if (note.content.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Text(
                        text = note.content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (note.notificationEnabled) {
                                Icons.Rounded.NotificationsActive
                            } else {
                                Icons.Rounded.NotificationsOff
                            },
                            contentDescription = null,
                            tint = if (note.notificationEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Text(
                            text = if (note.notificationEnabled) "Reminder On" else "Reminder Off",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = note.notificationEnabled,
                        enabled = !isWorking,
                        onCheckedChange = onToggleNotification
                    )
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Text(
                        text = "$scheduleText • ${note.priority.subtitle}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        softWrap = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onBuzzNow,
                    enabled = !isWorking,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(vertical = 12.dp, horizontal = 12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Vibration,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Buzz Now")
                }

                OutlinedButton(
                    onClick = onEdit,
                    enabled = !isWorking,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(vertical = 12.dp, horizontal = 14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Edit")
                }

                IconButton(onClick = onDelete, enabled = !isWorking) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete note",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun NoteEditorBottomSheet(
    initialNote: FitNote?,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        content: String,
        notify: Boolean,
        scheduleType: ReminderScheduleType,
        daysMask: Int,
        customDateMillis: Long?,
        hour: Int,
        minute: Int,
        priority: VibrationPriority
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val todayUtc = remember { InputValidator.todayUtcMidnightMillis() }

    var title by remember { mutableStateOf(initialNote?.title ?: "") }
    var content by remember { mutableStateOf(initialNote?.content ?: "") }
    var notificationEnabled by remember { mutableStateOf(initialNote?.notificationEnabled ?: true) }
    var scheduleType by remember { mutableStateOf(initialNote?.scheduleType ?: ReminderScheduleType.DAILY) }
    var daysMask by remember {
        mutableIntStateOf(
            initialNote?.reminderDaysMask?.takeIf { (it and FitNote.ALL_DAYS_MASK) != 0 }
                ?: FitNote.WEEKDAYS_MASK
        )
    }
    var customDateMillis by remember {
        mutableStateOf(initialNote?.reminderDateMillis ?: todayUtc)
    }
    var hour by remember { mutableIntStateOf(initialNote?.reminderHour ?: 9) }
    var minute by remember { mutableIntStateOf(initialNote?.reminderMinute ?: 0) }
    var priority by remember { mutableStateOf(initialNote?.priority ?: VibrationPriority.LOW) }

    var titleError by remember { mutableStateOf<String?>(null) }
    var scheduleError by remember { mutableStateOf<String?>(null) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initialNote == null) "New Note" else "Edit Note",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onDismiss, enabled = !isSaving) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = {
                    if (it.length <= InputValidator.MAX_TITLE_LENGTH) {
                        title = it
                        titleError = null
                    }
                },
                label = { Text("Title *") },
                placeholder = { Text("e.g. Drink water, Take medicine") },
                singleLine = true,
                isError = titleError != null,
                supportingText = {
                    Text(
                        titleError ?: "${title.length} / ${InputValidator.MAX_TITLE_LENGTH}"
                    )
                },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = content,
                onValueChange = {
                    if (it.length <= InputValidator.MAX_CONTENT_LENGTH) {
                        content = it
                    }
                },
                label = { Text("Details (optional)") },
                placeholder = { Text("Add extra note details…") },
                minLines = 3,
                maxLines = 5,
                supportingText = {
                    Text("${content.length} / ${InputValidator.MAX_CONTENT_LENGTH}")
                },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            )

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Band Reminder",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (notificationEnabled) "Buzz Fitbit Air at scheduled time" else "Save without reminder",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = notificationEnabled,
                        enabled = !isSaving,
                        onCheckedChange = {
                            notificationEnabled = it
                            scheduleError = null
                        }
                    )
                }
            }

            AnimatedVisibility(visible = notificationEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {

                    Text(
                        text = "Repeat Schedule",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReminderScheduleType.entries.forEach { option ->
                            val selected = option == scheduleType
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable(enabled = !isSaving) {
                                        scheduleType = option
                                        scheduleError = null
                                        if (option == ReminderScheduleType.DAYS && (daysMask and FitNote.ALL_DAYS_MASK) == 0) {
                                            daysMask = FitNote.WEEKDAYS_MASK
                                        }
                                    },
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                border = if (selected) {
                                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                } else {
                                    null
                                }
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 11.dp, horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = option.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    if (scheduleType == ReminderScheduleType.DAYS) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            for (bit in 0..6) {
                                val selected = (daysMask and (1 shl bit)) != 0
                                Surface(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .clickable(enabled = !isSaving) {
                                            daysMask = daysMask xor (1 shl bit)
                                            scheduleError = null
                                        },
                                    shape = CircleShape,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = DAY_LETTERS[bit],
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (scheduleType == ReminderScheduleType.CUSTOM_DATE) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable(enabled = !isSaving) { showDatePicker = true },
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CalendarMonth,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Reminder Date",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = InputValidator.formatDateShort(customDateMillis),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable(enabled = !isSaving) { showTimePicker = true },
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AccessTime,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Reminder Time",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = InputValidator.formatTime12Hour(hour, minute),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    if (scheduleError != null) {
                        Text(
                            text = scheduleError!!,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Text(
                        text = "Vibration Priority",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VibrationPriority.entries.forEach { option ->
                            val selected = option == priority
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable(enabled = !isSaving) { priority = option },
                                shape = RoundedCornerShape(18.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                border = if (selected) {
                                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                } else {
                                    null
                                }
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "${option.pulses}x",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    Text(
                                        text = option.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isSaving,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }
                Button(
                    enabled = !isSaving,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier.weight(1.4f),
                    onClick = {
                        val tErr = InputValidator.validateNoteInput(title, content)
                        val sErr = InputValidator.validateReminderSchedule(
                            enabled = notificationEnabled,
                            scheduleType = scheduleType,
                            daysMask = daysMask,
                            customDateUtcMillis = customDateMillis,
                            hour = hour,
                            minute = minute
                        )
                        titleError = tErr
                        scheduleError = sErr
                        if (tErr == null && sErr == null) {
                            onSave(
                                title,
                                content,
                                notificationEnabled,
                                scheduleType,
                                daysMask,
                                if (scheduleType == ReminderScheduleType.CUSTOM_DATE) customDateMillis else null,
                                hour,
                                minute,
                                priority
                            )
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (initialNote == null) "Save Note" else "Update Note")
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = customDateMillis.coerceAtLeast(todayUtc),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    return utcTimeMillis >= todayUtc
                }
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                Button(
                    onClick = {
                        datePickerState.selectedDateMillis?.let {
                            customDateMillis = it
                            scheduleError = null
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Set Date")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val pickerState = rememberTimePickerState(
            initialHour = hour,
            initialMinute = minute,
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Pick Reminder Time") },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(state = pickerState)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        hour = pickerState.hour
                        minute = pickerState.minute
                        scheduleError = null
                        showTimePicker = false
                    }
                ) {
                    Text("Set Time")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
