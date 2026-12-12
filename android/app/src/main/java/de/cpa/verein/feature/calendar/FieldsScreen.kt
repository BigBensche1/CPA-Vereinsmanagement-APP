package de.cpa.verein.feature.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.FieldDto
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.EmptyState
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

@Composable
fun FieldsScreen(
    onBack: () -> Unit,
    tokens: TokenChipState?,
    viewModel: FieldsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    FieldsContent(
        state = state,
        onBack = onBack,
        onAdd = viewModel::add,
        onEdit = viewModel::edit,
        onSetActive = viewModel::setActive,
        onDelete = viewModel::delete,
        tokens = tokens,
    )
}

/** "Spielfelder verwalten": add, change, (de)activate and delete fields games take place on. */
@Composable
fun FieldsContent(
    state: FieldsUiState,
    onBack: () -> Unit,
    onAdd: (FieldInput) -> Boolean,
    onEdit: (FieldDto, FieldInput) -> Boolean,
    onSetActive: (FieldDto, Boolean) -> Unit,
    onDelete: (FieldDto) -> Unit,
    tokens: TokenChipState? = null,
) {
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<FieldDto?>(null) }
    var deleting by remember { mutableStateOf<FieldDto?>(null) }

    CpaScaffold(
        title = stringResource(R.string.fields_title),
        tokens = tokens,
        onBack = onBack,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                text = { Text(stringResource(R.string.fields_new)) },
                modifier = Modifier.testTag("fields_add"),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.busy && !state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            // While a dialog is open it shows the error itself.
            if (!adding && editing == null) {
                state.error?.let {
                    Text(
                        stringResource(it),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(CpaDimens.ScreenPadding).testTag("fields_error"),
                    )
                }
            }
            if (state.loading) {
                LoadingState()
            } else {
                LazyColumn(
                    modifier = Modifier.testTag("fields_list"),
                    // Room below the last field so the button does not cover it.
                    contentPadding =
                        PaddingValues(
                            start = CpaDimens.ScreenPadding,
                            top = CpaDimens.ScreenPadding,
                            end = CpaDimens.ScreenPadding,
                            bottom = CpaDimens.FabClearance,
                        ),
                    verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
                ) {
                    if (state.fields.isEmpty()) {
                        item { EmptyState(stringResource(R.string.fields_empty)) }
                    }
                    items(state.fields, key = { it.id }) { field ->
                        FieldTile(
                            field = field,
                            enabled = !state.busy,
                            onEdit = { editing = field },
                            onSetActive = { onSetActive(field, it) },
                            onDelete = { deleting = field },
                        )
                    }
                }
            }
        }
    }

    if (adding) {
        FieldDialog(
            title = stringResource(R.string.fields_new),
            initial = FieldInput("", "", ""),
            error = state.error,
            onDismiss = { adding = false },
            onSave = { if (onAdd(it)) adding = false },
        )
    }
    editing?.let { field ->
        FieldDialog(
            title = stringResource(R.string.fields_edit),
            initial = FieldInput(field.name, field.address, field.notes.orEmpty()),
            error = state.error,
            onDismiss = { editing = null },
            onSave = { if (onEdit(field, it)) editing = null },
        )
    }
    deleting?.let { field ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.fields_delete_title, field.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(field)
                        deleting = null
                    },
                    modifier = Modifier.testTag("fields_delete_confirm"),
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
private fun FieldTile(
    field: FieldDto,
    enabled: Boolean,
    onEdit: () -> Unit,
    onSetActive: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val subtitle =
        listOfNotNull(
            field.address,
            field.notes,
            if (!field.active) stringResource(R.string.fields_inactive) else null,
        ).joinToString(" · ")
    CpaListTile(
        title = field.name,
        subtitle = subtitle,
        modifier = Modifier.testTag("field_${field.name}"),
    ) {
        FlowRow {
            TextButton(onClick = onEdit, enabled = enabled, modifier = Modifier.testTag("field_edit_${field.name}")) {
                Text(stringResource(R.string.fields_edit))
            }
            TextButton(
                onClick = { onSetActive(!field.active) },
                enabled = enabled,
                modifier = Modifier.testTag("field_toggle_${field.name}"),
            ) {
                Text(stringResource(if (field.active) R.string.activities_deactivate else R.string.activities_activate))
            }
            if (!field.inUse) {
                TextButton(
                    onClick = onDelete,
                    enabled = enabled,
                    modifier = Modifier.testTag("field_delete_${field.name}"),
                ) { Text(stringResource(R.string.time_delete), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun FieldDialog(
    title: String,
    initial: FieldInput,
    error: Int?,
    onDismiss: () -> Unit,
    onSave: (FieldInput) -> Unit,
) {
    var name by remember { mutableStateOf(initial.name) }
    var address by remember { mutableStateOf(initial.address) }
    var notes by remember { mutableStateOf(initial.notes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text(stringResource(R.string.fields_name)) },
                    singleLine = true,
                    modifier = Modifier.testTag("field_name"),
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it.take(200) },
                    label = { Text(stringResource(R.string.fields_address)) },
                    modifier = Modifier.testTag("field_address"),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(500) },
                    label = { Text(stringResource(R.string.fields_notes)) },
                    modifier = Modifier.testTag("field_notes"),
                )
                error?.let {
                    Text(
                        stringResource(it),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("field_dialog_error"),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(FieldInput(name, address, notes)) },
                modifier = Modifier.testTag("field_save"),
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
