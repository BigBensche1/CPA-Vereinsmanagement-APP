package de.cpa.verein.feature.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.ui.components.CpaButton
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

@Composable
fun GameFormScreen(
    onBack: () -> Unit,
    onDeleted: () -> Unit,
    onOpenFields: () -> Unit,
    tokens: TokenChipState?,
    viewModel: GameFormViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.result) {
        when (state.result) {
            GameFormResult.SAVED -> onBack()
            GameFormResult.DELETED -> onDeleted()
            null -> Unit
        }
    }
    GameFormContent(
        state = state,
        onBack = onBack,
        onChange = viewModel::update,
        onSave = viewModel::save,
        onSetCancelled = viewModel::setCancelled,
        onDelete = viewModel::delete,
        onOpenFields = onOpenFields,
        onRetry = viewModel::load,
        tokens = tokens,
    )
}

/** Vorstand: plan or change a game (field, day, times, price, max. players, deadline, infos). */
@Composable
fun GameFormContent(
    state: GameFormUiState,
    onBack: () -> Unit,
    onChange: ((GameInput) -> GameInput) -> Unit,
    onSave: () -> Unit,
    onSetCancelled: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onOpenFields: () -> Unit,
    onRetry: () -> Unit = {},
    tokens: TokenChipState? = null,
) {
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    val input = state.input
    CpaScaffold(
        title = stringResource(if (state.isEdit) R.string.game_form_edit else R.string.game_form_new),
        tokens = tokens,
        onBack = onBack,
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.saving || state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(CpaDimens.ScreenPadding).testTag("game_form"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FieldChooser(state, onChange, onOpenFields)
                FormLabel(R.string.game_form_date)
                DateButton(input.date, "game_form_date") { date -> onChange { it.copy(date = date) } }
                Row(horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap)) {
                    Column(Modifier.weight(1f)) {
                        FormLabel(R.string.game_form_start)
                        TimeButton(input.start, "game_form_start") { time -> onChange { it.copy(start = time) } }
                    }
                    Column(Modifier.weight(1f)) {
                        FormLabel(R.string.game_form_end)
                        OptionalTimeButton(
                            time = input.end,
                            initial = input.start.plusHours(6),
                            tag = "game_form_end",
                            onTime = { time -> onChange { it.copy(end = time) } },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap)) {
                    OutlinedTextField(
                        value = input.price,
                        onValueChange = { text -> onChange { it.copy(price = text.take(7)) } },
                        label = { Text(stringResource(R.string.game_form_price)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("game_form_price"),
                    )
                    OutlinedTextField(
                        value = input.maxPlayers,
                        onValueChange = { text ->
                            onChange { it.copy(maxPlayers = text.filter(Char::isDigit).take(3)) }
                        },
                        label = { Text(stringResource(R.string.game_form_max_players)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f).testTag("game_form_max"),
                    )
                }
                DeadlineFields(input, onChange)
                OutlinedTextField(
                    value = input.notes,
                    onValueChange = { text -> onChange { it.copy(notes = text.take(GAME_NOTES_MAX)) } },
                    label = { Text(stringResource(R.string.game_form_notes)) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("game_form_notes"),
                )
                state.error?.let {
                    Text(
                        stringResource(it),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("game_form_error"),
                    )
                }
                if (!state.loaded && !state.loading) {
                    TextButton(onClick = onRetry, modifier = Modifier.testTag("game_form_retry")) {
                        Text(stringResource(R.string.action_retry))
                    }
                }
                CpaButton(
                    onClick = onSave,
                    enabled = !state.saving && state.loaded,
                    modifier = Modifier.fillMaxWidth().testTag("game_form_save"),
                ) { Text(stringResource(R.string.action_save)) }
                if (state.isEdit) {
                    OutlinedButton(
                        onClick = { confirm = if (state.cancelled) Confirm.UNCANCEL else Confirm.CANCEL },
                        enabled = !state.saving && state.loaded,
                        modifier = Modifier.fillMaxWidth().testTag("game_form_cancel"),
                    ) {
                        Text(
                            stringResource(
                                if (state.cancelled) R.string.game_form_uncancel else R.string.game_form_cancel,
                            ),
                        )
                    }
                    if (state.canDelete) {
                        TextButton(
                            onClick = { confirm = Confirm.DELETE },
                            enabled = !state.saving && state.loaded,
                            modifier = Modifier.fillMaxWidth().testTag("game_form_delete"),
                        ) { Text(stringResource(R.string.time_delete), color = MaterialTheme.colorScheme.error) }
                    } else if (!state.loading) {
                        Text(
                            stringResource(R.string.game_form_delete_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("game_form_delete_hint"),
                        )
                    }
                }
            }
        }
    }
    confirm?.let { what ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(stringResource(what.title)) },
            text = { Text(stringResource(what.text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirm = null
                        when (what) {
                            Confirm.CANCEL -> onSetCancelled(true)
                            Confirm.UNCANCEL -> onSetCancelled(false)
                            Confirm.DELETE -> onDelete()
                        }
                    },
                    modifier = Modifier.testTag("game_form_confirm"),
                ) { Text(stringResource(what.action)) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

private enum class Confirm(
    val title: Int,
    val text: Int,
    val action: Int,
) {
    CANCEL(R.string.game_form_cancel, R.string.game_form_cancel_text, R.string.game_form_cancel),
    UNCANCEL(R.string.game_form_uncancel, R.string.game_form_uncancel_text, R.string.game_form_uncancel),
    DELETE(R.string.game_form_delete_title, R.string.game_form_delete_text, R.string.time_delete),
}

@Composable
private fun FieldChooser(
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
        Text(stringResource(R.string.fields_title))
    }
}

@Composable
private fun DeadlineFields(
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
        Row(
            horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1.4f)) {
                DateButton(deadline, "game_form_deadline_date") { date -> onChange { it.copy(deadlineDate = date) } }
            }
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
private fun DateButton(
    date: LocalDate?,
    tag: String,
    initial: LocalDate = date ?: LocalDate.now(),
    onDate: (LocalDate) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().testTag(tag)) {
        Text(date?.let(::formatDate) ?: stringResource(R.string.game_form_none))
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
private fun TimeButton(
    time: LocalTime,
    tag: String,
    onTime: (LocalTime) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().testTag(tag)) {
        Text(formatTime(time))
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
private fun OptionalTimeButton(
    time: LocalTime?,
    initial: LocalTime,
    tag: String,
    onTime: (LocalTime?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.weight(1f).testTag(tag)) {
            Text(time?.let(::formatTime) ?: stringResource(R.string.game_form_none))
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
private fun FormLabel(label: Int) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun LocalDate.toUtcMillis() = atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

private fun Long.toUtcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
