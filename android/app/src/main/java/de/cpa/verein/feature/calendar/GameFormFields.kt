package de.cpa.verein.feature.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.ui.theme.CpaDimens
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

// The field chooser and the date / time pills of the game form (split out of GameFormScreen).

/** Narrower side padding, so "SA 12.12.2026" and "10:00" fit their pills on a 320dp screen. */
private val PillPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)

@Composable
internal fun FieldChooser(
    state: GameFormUiState,
    onChange: ((GameInput) -> GameInput) -> Unit,
    onOpenFields: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    FormLabel(R.string.game_form_field)
    Box {
        OutlinedButton(
            onClick = { open = true },
            enabled = state.fields.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().testTag("game_form_field"),
        ) { Text(state.field?.name ?: stringResource(R.string.game_form_field_choose)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            state.fields.forEach { field ->
                DropdownMenuItem(
                    text = { Text(field.name) },
                    onClick = {
                        onChange { it.copy(fieldId = field.id) }
                        open = false
                    },
                    modifier = Modifier.testTag("game_form_field_${field.id}"),
                )
            }
        }
    }
    if (!state.loading && state.fields.isEmpty()) {
        Text(
            stringResource(R.string.game_form_no_fields),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    TextButton(onClick = onOpenFields, modifier = Modifier.testTag("game_form_fields")) {
        Text(stringResource(R.string.fields_manage))
    }
}

@Composable
internal fun DeadlineFields(
    input: GameInput,
    onChange: ((GameInput) -> GameInput) -> Unit,
) {
    FormLabel(R.string.calendar_deadline)
    val deadline = input.deadlineDate
    if (deadline == null) {
        // Picking a day turns the deadline on; the default is the evening before the game.
        DateButton(null, "game_form_deadline_date", initial = input.date.minusDays(1)) { date ->
            onChange { it.copy(deadlineDate = date) }
        }
    } else {
        // Date on its own line, time and clear below: side by side the pills wrap on a 320dp screen.
        DateButton(deadline, "game_form_deadline_date") { date -> onChange { it.copy(deadlineDate = date) } }
        Row(
            horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                TimeButton(input.deadlineTime, "game_form_deadline_time") { time ->
                    onChange { it.copy(deadlineTime = time) }
                }
            }
            IconButton(
                onClick = { onChange { it.copy(deadlineDate = null, deadlineTime = DEFAULT_DEADLINE_TIME) } },
                modifier = Modifier.testTag("game_form_deadline_clear"),
            ) { Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.game_form_deadline_clear)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateButton(
    date: LocalDate?,
    tag: String,
    initial: LocalDate = date ?: LocalDate.now(),
    onDate: (LocalDate) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(
        onClick = { open = true },
        contentPadding = PillPadding,
        modifier = Modifier.fillMaxWidth().testTag(tag),
    ) {
        Text(date?.let(::formatDate) ?: stringResource(R.string.game_form_none), maxLines = 1)
    }
    if (open) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = initial.toUtcMillis())
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        picker.selectedDateMillis?.let { onDate(it.toUtcDate()) }
                        open = false
                    },
                    modifier = Modifier.testTag("game_form_date_done"),
                ) { Text(stringResource(R.string.action_done)) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(state = picker) }
    }
}

@Composable
internal fun TimeButton(
    time: LocalTime,
    tag: String,
    onTime: (LocalTime) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(
        onClick = { open = true },
        contentPadding = PillPadding,
        modifier = Modifier.fillMaxWidth().testTag(tag),
    ) {
        Text(formatClock(time), maxLines = 1)
    }
    if (open) {
        TimeDialog(time, onDismiss = { open = false }) {
            onTime(it)
            open = false
        }
    }
}

/** An end time that can stay empty ("—"); picking sets it, the clear button empties it again. */
@Composable
internal fun OptionalTimeButton(
    time: LocalTime?,
    initial: LocalTime,
    tag: String,
    onTime: (LocalTime?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(
            onClick = { open = true },
            contentPadding = PillPadding,
            modifier = Modifier.weight(1f).testTag(tag),
        ) {
            Text(time?.let(::formatClock) ?: stringResource(R.string.game_form_none), maxLines = 1)
        }
        if (time != null) {
            IconButton(onClick = { onTime(null) }, modifier = Modifier.testTag("${tag}_clear")) {
                Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.game_form_end_clear))
            }
        }
    }
    if (open) {
        TimeDialog(time ?: initial, onDismiss = { open = false }) {
            onTime(it)
            open = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(
    time: LocalTime,
    onDismiss: () -> Unit,
    onDone: (LocalTime) -> Unit,
) {
    val picker = rememberTimePickerState(initialHour = time.hour, initialMinute = time.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimeInput(state = picker, modifier = Modifier.testTag("game_form_time_input")) },
        confirmButton = {
            TextButton(
                onClick = { onDone(LocalTime.of(picker.hour, picker.minute)) },
                modifier = Modifier.testTag("game_form_time_done"),
            ) { Text(stringResource(R.string.action_done)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
internal fun FormLabel(label: Int) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun LocalDate.toUtcMillis() = atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

private fun Long.toUtcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
