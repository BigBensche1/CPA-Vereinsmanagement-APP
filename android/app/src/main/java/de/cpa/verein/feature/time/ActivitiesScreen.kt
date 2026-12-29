package de.cpa.verein.feature.time

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.ActivityDto
import de.cpa.verein.ui.components.CpaActionMenu
import de.cpa.verein.ui.components.CpaFilterChip
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.components.adminListActions
import de.cpa.verein.ui.theme.CpaDimens

@Composable
fun ActivitiesScreen(
    onBack: () -> Unit,
    tokens: TokenChipState?,
    viewModel: ActivitiesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ActivitiesContent(
        state = state,
        onBack = onBack,
        onAdd = viewModel::add,
        onEdit = viewModel::edit,
        onSetRecruitPoints = viewModel::setRecruitPoints,
        onSetActive = viewModel::setActive,
        onMove = viewModel::move,
        onDelete = viewModel::delete,
        tokens = tokens,
    )
}

/**
 * "Tätigkeiten": add, rename, reorder, (de)activate and delete the activities members pick from,
 * and set up the points each one earns (SPEC-token-points).
 */
@Composable
fun ActivitiesContent(
    state: ActivitiesUiState,
    onBack: () -> Unit,
    onAdd: (ActivityForm) -> Boolean,
    onEdit: (ActivityDto, ActivityForm) -> Boolean,
    onSetActive: (ActivityDto, Boolean) -> Unit,
    onMove: (ActivityDto, Int) -> Unit,
    onDelete: (ActivityDto) -> Unit,
    onSetRecruitPoints: (String) -> Boolean = { true },
    tokens: TokenChipState? = null,
) {
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ActivityDto?>(null) }
    var editingRecruit by remember { mutableStateOf(false) }

    CpaScaffold(
        title = stringResource(R.string.time_activities_title),
        tokens = tokens,
        onBack = onBack,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                text = { Text(stringResource(R.string.activities_new)) },
                modifier = Modifier.testTag("activities_add"),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.busy && !state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.error?.let {
                Text(
                    stringResource(it),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(CpaDimens.ScreenPadding).testTag("activities_error"),
                )
            }
            if (state.loading) {
                LoadingState()
            } else {
                LazyColumn(
                    modifier = Modifier.testTag("activities_list"),
                    contentPadding =
                        PaddingValues(
                            start = CpaDimens.ScreenPadding,
                            top = CpaDimens.ScreenPadding,
                            end = CpaDimens.ScreenPadding,
                            bottom = CpaDimens.FabClearance,
                        ),
                    verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
                ) {
                    item {
                        Text(
                            stringResource(R.string.activities_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    state.recruitPointsMilli?.let { milli ->
                        item(key = "recruit") {
                            CpaListTile(
                                title = stringResource(R.string.activities_recruit_title),
                                subtitle = pointsLabel(milli),
                                onClick = if (!state.busy) ({ editingRecruit = true }) else null,
                                modifier = Modifier.testTag("activities_recruit"),
                            )
                        }
                    }
                    itemsIndexed(state.activities, key = { _, a -> a.id }) { index, activity ->
                        ActivityTile(
                            activity = activity,
                            enabled = !state.busy,
                            canMoveUp = index > 0,
                            canMoveDown = index < state.activities.lastIndex,
                            onMove = { onMove(activity, it) },
                            onEdit = { editing = activity },
                            onSetActive = { onSetActive(activity, it) },
                            onDelete = { onDelete(activity) },
                        )
                    }
                }
            }
        }
    }

    if (adding) {
        ActivityDialog(
            title = stringResource(R.string.activities_new),
            initial = ActivityForm(""),
            error = state.error,
            onDismiss = { adding = false },
            onSave = { if (onAdd(it)) adding = false },
        )
    }
    editing?.let { activity ->
        ActivityDialog(
            title = stringResource(R.string.activities_edit),
            initial = ActivityForm.of(activity),
            error = state.error,
            onDismiss = { editing = null },
            onSave = { if (onEdit(activity, it)) editing = null },
        )
    }
    if (editingRecruit) {
        RecruitPointsDialog(
            initial = state.recruitPointsMilli?.let(::formatPoints) ?: "",
            error = state.error,
            onDismiss = { editingRecruit = false },
            onSave = { if (onSetRecruitPoints(it)) editingRecruit = false },
        )
    }
}

/** "2 Punkte", "1 Punkt", "0,5 Punkte". */
@Composable
fun pointsLabel(milli: Int): String =
    if (milli == 1000) {
        stringResource(R.string.points_one)
    } else {
        stringResource(R.string.points_many, formatPoints(milli))
    }

/** Tile subtitle: "2 Punkte", "1 Punkt ab 3 Std", "0,1 Punkte pro Std", "Keine Punkte". */
@Composable
fun activityPointsLabel(activity: ActivityDto): String =
    when (pointsModeOf(activity.pointsMode)) {
        PointsMode.NONE -> {
            stringResource(R.string.activities_points_none)
        }

        PointsMode.PER_HOUR -> {
            stringResource(R.string.activities_points_per_hour, pointsLabel(activity.pointsMilli))
        }

        PointsMode.FLAT -> {
            activity.minMinutes?.let {
                stringResource(R.string.activities_points_from, pointsLabel(activity.pointsMilli), formatMinutes(it))
            } ?: pointsLabel(activity.pointsMilli)
        }
    }

/** Tap edits; the arrows reorder; Deaktivieren/Aktivieren and Löschen are in the ⋮ menu. */
@Composable
private fun ActivityTile(
    activity: ActivityDto,
    enabled: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit,
    onEdit: () -> Unit,
    onSetActive: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val details =
        listOfNotNull(
            activityPointsLabel(activity),
            if (activity.noteRequired) stringResource(R.string.activities_note_required) else null,
            if (!activity.active) stringResource(R.string.activities_inactive) else null,
        )
    val actions =
        adminListActions(
            kind = "activity",
            key = activity.name,
            name = activity.name,
            active = activity.active,
            canDelete = !activity.inUse,
            onSetActive = onSetActive,
            onDelete = onDelete,
        )
    CpaListTile(
        title = activity.name,
        subtitle = details.joinToString(" · ").ifEmpty { null },
        onClick = if (enabled) onEdit else null,
        modifier = Modifier.testTag("activity_${activity.name}"),
        trailing = {
            Column {
                IconButton(
                    onClick = { onMove(-1) },
                    enabled = enabled && canMoveUp,
                    modifier = Modifier.testTag("activity_up_${activity.name}"),
                ) { Icon(painterResource(R.drawable.ic_arrow_upward), stringResource(R.string.activities_up)) }
                IconButton(
                    onClick = { onMove(1) },
                    enabled = enabled && canMoveDown,
                    modifier = Modifier.testTag("activity_down_${activity.name}"),
                ) { Icon(painterResource(R.drawable.ic_arrow_downward), stringResource(R.string.activities_down)) }
            }
            CpaActionMenu(actions, enabled = enabled, tag = "activity_actions_${activity.name}")
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActivityDialog(
    title: String,
    initial: ActivityForm,
    @StringRes error: Int?,
    onDismiss: () -> Unit,
    onSave: (ActivityForm) -> Unit,
) {
    var form by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = form.name,
                    onValueChange = { form = form.copy(name = it.take(60)) },
                    label = { Text(stringResource(R.string.activities_name)) },
                    singleLine = true,
                    modifier = Modifier.testTag("activity_name"),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = form.noteRequired,
                        onCheckedChange = { form = form.copy(noteRequired = it) },
                        modifier = Modifier.testTag("activity_note_required"),
                    )
                    Text(stringResource(R.string.activities_note_required))
                }
                Text(stringResource(R.string.activities_points_title), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PointsMode.entries.forEach { mode ->
                        CpaFilterChip(
                            selected = form.mode == mode,
                            label = stringResource(mode.label),
                            onClick = { form = form.copy(mode = mode) },
                            modifier = Modifier.testTag("activity_mode_${mode.name}"),
                        )
                    }
                }
                if (form.mode != PointsMode.NONE) {
                    OutlinedTextField(
                        value = form.points,
                        onValueChange = { form = form.copy(points = it.take(8)) },
                        label = {
                            Text(
                                stringResource(
                                    if (form.mode == PointsMode.FLAT) {
                                        R.string.activities_points_field
                                    } else {
                                        R.string.activities_points_per_hour_field
                                    },
                                ),
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.testTag("activity_points"),
                    )
                }
                if (form.mode == PointsMode.FLAT) {
                    OutlinedTextField(
                        value = form.minHours,
                        onValueChange = { form = form.copy(minHours = it.take(5)) },
                        label = { Text(stringResource(R.string.activities_min_hours)) },
                        supportingText = { Text(stringResource(R.string.activities_min_hours_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.testTag("activity_min_hours"),
                    )
                }
                error?.let {
                    Text(
                        stringResource(it),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("activity_dialog_error"),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(form) }, modifier = Modifier.testTag("activity_save")) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

private val PointsMode.label: Int
    get() =
        when (this) {
            PointsMode.NONE -> R.string.activities_mode_none
            PointsMode.FLAT -> R.string.activities_mode_flat
            PointsMode.PER_HOUR -> R.string.activities_mode_per_hour
        }

@Composable
private fun RecruitPointsDialog(
    initial: String,
    @StringRes error: Int?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var points by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.activities_recruit_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.activities_recruit_hint), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = points,
                    onValueChange = { points = it.take(8) },
                    label = { Text(stringResource(R.string.activities_points_field)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.testTag("recruit_points"),
                )
                error?.let {
                    Text(stringResource(it), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(points) }, modifier = Modifier.testTag("recruit_save")) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
