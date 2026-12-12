package de.cpa.verein.feature.time

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import java.time.ZoneOffset

@Composable
fun TimeEntryFormScreen(
    onDone: () -> Unit,
    tokens: TokenChipState?,
    viewModel: TimeEntryFormViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onDone() }
    TimeEntryFormContent(
        state = state,
        onBack = onDone,
        onDate = viewModel::setDate,
        onMinutes = viewModel::setMinutes,
        onActivity = viewModel::setActivity,
        onNote = viewModel::setNote,
        onSave = viewModel::save,
        onDelete = viewModel::delete,
        tokens = tokens,
    )
}

/** Add or change one time entry: date, duration in 15-minute steps, activity, note. */
@Composable
fun TimeEntryFormContent(
    state: EntryFormUiState,
    onBack: () -> Unit,
    onDate: (LocalDate) -> Unit,
    onMinutes: (Int) -> Unit,
    onActivity: (String) -> Unit,
    onNote: (String) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    tokens: TokenChipState? = null,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    val title =
        stringResource(if (state.isEdit) R.string.time_form_edit else R.string.time_form_new) +
            (state.memberName?.let { " · $it" } ?: "")
    CpaScaffold(title = title, tokens = tokens, onBack = onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.saving || state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(CpaDimens.ScreenPadding),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                DateField(state, onDate)
                DurationField(state.minutes, onMinutes)
                ActivityField(state, onActivity)
                OutlinedTextField(
                    value = state.note,
                    onValueChange = onNote,
                    label = {
                        Text(
                            stringResource(
                                if (state.activity?.noteRequired == true) {
                                    R.string.time_note_required
                                } else {
                                    R.string.time_note_optional
                                },
                            ),
                        )
                    },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("time_note"),
                )
                state.error?.let {
                    Text(
                        stringResource(it),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("time_form_error"),
                    )
                }
                CpaButton(
                    onClick = onSave,
                    enabled = !state.saving,
                    modifier = Modifier.fillMaxWidth().testTag("time_save"),
                ) { Text(stringResource(R.string.action_save)) }
                if (state.isEdit) {
                    TextButton(
                        onClick = { confirmDelete = true },
                        enabled = !state.saving,
                        modifier = Modifier.fillMaxWidth().testTag("time_delete"),
                    ) { Text(stringResource(R.string.time_delete), color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.time_delete_title)) },
            text = { Text(stringResource(R.string.time_delete_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("time_delete_confirm"),
                ) { Text(stringResource(R.string.time_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(
    state: EntryFormUiState,
    onDate: (LocalDate) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    FieldLabel(R.string.time_field_date)
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().testTag("time_date")) {
        Text(formatDay(state.date.toString()))
    }
    if (open) {
        val earliest = earliestDay(state.today, state.canWriteAll)
        val picker =
            rememberDatePickerState(
                initialSelectedDateMillis = state.date.toUtcMillis(),
                selectableDates =
                    object : SelectableDates {
                        override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                            val day = utcTimeMillis.toUtcDate()
                            return !day.isAfter(state.today) && (earliest == null || !day.isBefore(earliest))
                        }

                        override fun isSelectableYear(year: Int) = year <= state.today.year
                    },
            )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let { onDate(it.toUtcDate()) }
                    open = false
                }) { Text(stringResource(R.string.action_done)) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(state = picker) }
    }
}

private fun LocalDate.toUtcMillis() = atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

private fun Long.toUtcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DurationField(
    minutes: Int,
    onMinutes: (Int) -> Unit,
) {
    val hours = minutes / 60
    val quarter = minutes % 60
    FieldLabel(R.string.time_field_duration)
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = { onMinutes(minutes - 60) },
            enabled = hours > 0,
            modifier = Modifier.testTag("time_hours_minus"),
        ) { Text("−", style = MaterialTheme.typography.titleLarge) }
        Text(
            stringResource(R.string.time_hours_value, hours),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.testTag("time_hours"),
        )
        IconButton(
            onClick = { onMinutes(minutes + 60) },
            enabled = minutes + 60 <= 24 * 60,
            modifier = Modifier.testTag("time_hours_plus"),
        ) { Icon(painterResource(R.drawable.ic_add), stringResource(R.string.time_hours_plus)) }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap)) {
        listOf(0, 15, 30, 45).forEach { q ->
            FilterChip(
                selected = quarter == q,
                onClick = { onMinutes(hours * 60 + q) },
                enabled = hours < 24 || q == 0,
                label = { Text(stringResource(R.string.time_minutes_value, q)) },
                modifier = Modifier.testTag("time_quarter_$q"),
            )
        }
    }
    Text(
        formatMinutes(minutes),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("time_duration_total"),
    )
}

@Composable
private fun ActivityField(
    state: EntryFormUiState,
    onActivity: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    FieldLabel(R.string.time_field_activity)
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().testTag("time_activity")) {
            Text(state.activity?.name ?: stringResource(R.string.time_activity_choose))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            state.activities.forEach { activity ->
                DropdownMenuItem(
                    text = { Text(activity.name) },
                    onClick = {
                        onActivity(activity.id)
                        open = false
                    },
                    modifier = Modifier.testTag("time_activity_${activity.id}"),
                )
            }
        }
    }
}

@Composable
private fun FieldLabel(label: Int) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
