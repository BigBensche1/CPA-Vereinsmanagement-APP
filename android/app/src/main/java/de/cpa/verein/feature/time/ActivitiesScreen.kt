package de.cpa.verein.feature.time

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
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.ActivityDto
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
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
        onSetActive = viewModel::setActive,
        onMove = viewModel::move,
        onDelete = viewModel::delete,
        tokens = tokens,
    )
}

/** "Tätigkeiten": add, rename, reorder, (de)activate and delete the activities members pick from. */
@Composable
fun ActivitiesContent(
    state: ActivitiesUiState,
    onBack: () -> Unit,
    onAdd: (name: String, noteRequired: Boolean) -> Boolean,
    onEdit: (ActivityDto, String, Boolean) -> Boolean,
    onSetActive: (ActivityDto, Boolean) -> Unit,
    onMove: (ActivityDto, Int) -> Unit,
    onDelete: (ActivityDto) -> Unit,
    tokens: TokenChipState? = null,
) {
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ActivityDto?>(null) }
    var deleting by remember { mutableStateOf<ActivityDto?>(null) }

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
                    contentPadding = PaddingValues(CpaDimens.ScreenPadding),
                    verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
                ) {
                    item {
                        Text(
                            stringResource(R.string.activities_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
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
                            onDelete = { deleting = activity },
                        )
                    }
                }
            }
        }
    }

    if (adding) {
        ActivityDialog(
            title = stringResource(R.string.activities_new),
            initialName = "",
            initialNoteRequired = false,
            onDismiss = { adding = false },
            onSave = { name, note -> if (onAdd(name, note)) adding = false },
        )
    }
    editing?.let { activity ->
        ActivityDialog(
            title = stringResource(R.string.activities_edit),
            initialName = activity.name,
            initialNoteRequired = activity.noteRequired,
            onDismiss = { editing = null },
            onSave = { name, note -> if (onEdit(activity, name, note)) editing = null },
        )
    }
    deleting?.let { activity ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.activities_delete_title, activity.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(activity)
                        deleting = null
                    },
                    modifier = Modifier.testTag("activities_delete_confirm"),
                ) { Text(stringResource(R.string.time_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
            if (activity.noteRequired) stringResource(R.string.activities_note_required) else null,
            if (!activity.active) stringResource(R.string.activities_inactive) else null,
        )
    CpaListTile(
        title = activity.name,
        subtitle = details.joinToString(" · ").ifEmpty { null },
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
        },
    ) {
        FlowRow {
            TextButton(onClick = onEdit, enabled = enabled) { Text(stringResource(R.string.activities_edit)) }
            TextButton(
                onClick = { onSetActive(!activity.active) },
                enabled = enabled,
                modifier = Modifier.testTag("activity_toggle_${activity.name}"),
            ) {
                Text(
                    stringResource(
                        if (activity.active) R.string.activities_deactivate else R.string.activities_activate,
                    ),
                )
            }
            if (!activity.inUse) {
                TextButton(
                    onClick = onDelete,
                    enabled = enabled,
                    modifier = Modifier.testTag("activity_delete_${activity.name}"),
                ) { Text(stringResource(R.string.time_delete), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun ActivityDialog(
    title: String,
    initialName: String,
    initialNoteRequired: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, Boolean) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var noteRequired by remember { mutableStateOf(initialNoteRequired) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text(stringResource(R.string.activities_name)) },
                    singleLine = true,
                    modifier = Modifier.testTag("activity_name"),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = noteRequired,
                        onCheckedChange = { noteRequired = it },
                        modifier = Modifier.testTag("activity_note_required"),
                    )
                    Text(stringResource(R.string.activities_note_required))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, noteRequired) }, modifier = Modifier.testTag("activity_save")) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
