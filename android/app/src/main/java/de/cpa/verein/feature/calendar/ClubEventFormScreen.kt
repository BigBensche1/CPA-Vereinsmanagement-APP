package de.cpa.verein.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.feature.time.clubToday
import de.cpa.verein.ui.components.CpaButton
import de.cpa.verein.ui.components.CpaFilterChip
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

@Composable
fun ClubEventFormScreen(
    onBack: () -> Unit,
    onDeleted: () -> Unit,
    tokens: TokenChipState?,
    viewModel: ClubEventFormViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.result) {
        when (state.result) {
            ClubFormResult.SAVED -> onBack()
            ClubFormResult.DELETED -> onDeleted()
            null -> Unit
        }
    }
    ClubEventFormContent(state, onBack, viewModel::update, viewModel::save, viewModel::delete, viewModel::load, tokens)
}

/** Vorstand: create or change a club date with kind, colour, day/time, place and description. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClubEventFormContent(
    state: ClubEventFormUiState,
    onBack: () -> Unit,
    onChange: ((ClubEventInput) -> ClubEventInput) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onRetry: () -> Unit = {},
    tokens: TokenChipState? = null,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    val input = state.input
    CpaScaffold(
        title = stringResource(if (state.isEdit) R.string.club_form_edit else R.string.club_new_event),
        tokens = tokens,
        onBack = onBack,
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.saving || state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(CpaDimens.ScreenPadding).testTag("club_form"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = input.title,
                    onValueChange = { text -> onChange { it.copy(title = text.take(CLUB_TITLE_MAX)) } },
                    label = { Text(stringResource(R.string.club_form_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("club_form_title"),
                )
                FormLabel(R.string.club_form_kind)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap)) {
                    ClubKind.entries.forEach { kind ->
                        CpaFilterChip(
                            selected = input.kind == kind,
                            label = stringResource(kind.label),
                            onClick = { onChange { it.withKind(kind) } },
                            modifier = Modifier.testTag("club_kind_${kind.key}"),
                        )
                    }
                }
                FormLabel(R.string.club_form_color)
                ColorPicker(input.color) { color -> onChange { it.copy(color = color) } }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.club_all_day), modifier = Modifier.weight(1f))
                    Switch(
                        checked = input.allDay,
                        onCheckedChange = { allDay -> onChange { it.copy(allDay = allDay) } },
                        modifier = Modifier.testTag("club_form_all_day"),
                    )
                }
                FormLabel(R.string.game_form_date)
                DateButton(input.date, "club_form_date") { date -> onChange { it.copy(date = date) } }
                if (!input.allDay) {
                    Row(horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap)) {
                        Column(Modifier.weight(1f)) {
                            FormLabel(R.string.game_form_start)
                            TimeButton(input.start, "club_form_start") { time -> onChange { it.copy(start = time) } }
                        }
                        Column(Modifier.weight(1f)) {
                            FormLabel(R.string.game_form_end)
                            OptionalTimeButton(
                                time = input.end,
                                initial = input.start.plusHours(2),
                                tag = "club_form_end",
                                onTime = { time -> onChange { it.copy(end = time) } },
                            )
                        }
                    }
                }
                FormLabel(R.string.club_form_end_date)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        DateButton(
                            input.endDate,
                            "club_form_end_date",
                            initial =
                                input.endDate ?: input.date ?: clubToday(),
                        ) { date ->
                            onChange { it.copy(endDate = date) }
                        }
                    }
                    if (input.endDate != null) {
                        IconButton(onClick = {
                            onChange { it.copy(endDate = null) }
                        }, modifier = Modifier.testTag("club_form_end_date_clear")) {
                            Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.game_form_end_clear))
                        }
                    }
                }
                OutlinedTextField(
                    value = input.place,
                    onValueChange = { text -> onChange { it.copy(place = text.take(CLUB_PLACE_MAX)) } },
                    label = { Text(stringResource(R.string.club_form_place)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("club_form_place"),
                )
                OutlinedTextField(
                    value = input.description,
                    onValueChange = { text -> onChange { it.copy(description = text.take(CLUB_DESCRIPTION_MAX)) } },
                    label = { Text(stringResource(R.string.club_form_description)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("club_form_description"),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = input.vorstandOnly,
                        onCheckedChange = { only -> onChange { it.copy(vorstandOnly = only) } },
                        modifier = Modifier.testTag("club_form_vorstand_only"),
                    )
                    Text(stringResource(R.string.club_form_vorstand_only))
                }
                state.error?.let {
                    Text(
                        stringResource(it),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("club_form_error"),
                    )
                }
                if (!state.loaded && !state.loading) {
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
                }
                CpaButton(
                    onClick = onSave,
                    enabled = !state.saving && state.loaded,
                    modifier = Modifier.fillMaxWidth().testTag("club_form_save"),
                ) { Text(stringResource(R.string.action_save)) }
                if (state.isEdit) {
                    TextButton(
                        onClick = { confirmDelete = true },
                        enabled = !state.saving && state.loaded,
                        modifier = Modifier.fillMaxWidth().testTag("club_form_delete"),
                    ) { Text(stringResource(R.string.time_delete), color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.club_form_delete_title)) },
            text = { Text(stringResource(R.string.club_form_delete_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("club_form_confirm"),
                ) { Text(stringResource(R.string.time_delete)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmDelete = false },
                ) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

/** The 8 marker colours as round swatches; the chosen one has a ring. */
@Composable
private fun ColorPicker(
    selected: ClubColor,
    onSelect: (ClubColor) -> Unit,
) {
    val ring = MaterialTheme.colorScheme.onSurface
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ClubColor.entries.forEach { color ->
            val label = stringResource(color.label)
            Box(
                Modifier
                    .size(32.dp)
                    .then(if (color == selected) Modifier.border(2.dp, ring, CircleShape) else Modifier)
                    .padding(4.dp)
                    .background(color.color, CircleShape)
                    .selectable(selected = color == selected, role = Role.RadioButton, onClick = { onSelect(color) })
                    .semantics { contentDescription = label }
                    .testTag("club_color_${color.key}"),
            )
        }
    }
}
