package de.cpa.verein.feature.inventory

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
import de.cpa.verein.core.network.CategoryDto
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

@Composable
fun CategoriesScreen(
    onBack: () -> Unit,
    tokens: TokenChipState?,
    viewModel: CategoriesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    CategoriesContent(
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

/** "Kategorien": add, rename, reorder, flag as weapon category, (de)activate and delete unused ones. */
@Composable
fun CategoriesContent(
    state: CategoriesUiState,
    onBack: () -> Unit,
    onAdd: (name: String, isWeapon: Boolean) -> Boolean,
    onEdit: (CategoryDto, String, Boolean) -> Boolean,
    onSetActive: (CategoryDto, Boolean) -> Unit,
    onMove: (CategoryDto, Int) -> Unit,
    onDelete: (CategoryDto) -> Unit,
    tokens: TokenChipState? = null,
) {
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<CategoryDto?>(null) }
    var deleting by remember { mutableStateOf<CategoryDto?>(null) }

    CpaScaffold(
        title = stringResource(R.string.categories_title),
        tokens = tokens,
        onBack = onBack,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                text = { Text(stringResource(R.string.categories_new)) },
                modifier = Modifier.testTag("categories_add"),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.busy && !state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.error?.let {
                Text(
                    stringResource(it),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(CpaDimens.ScreenPadding).testTag("categories_error"),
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
                            stringResource(R.string.categories_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    itemsIndexed(state.categories, key = { _, c -> c.id }) { index, category ->
                        CategoryTile(
                            category = category,
                            enabled = !state.busy,
                            canMoveUp = index > 0,
                            canMoveDown = index < state.categories.lastIndex,
                            onMove = { onMove(category, it) },
                            onEdit = { editing = category },
                            onSetActive = { onSetActive(category, it) },
                            onDelete = { deleting = category },
                        )
                    }
                }
            }
        }
    }

    if (adding) {
        CategoryDialog(
            title = stringResource(R.string.categories_new),
            initialName = "",
            initialIsWeapon = false,
            onDismiss = { adding = false },
            onSave = { name, weapon -> if (onAdd(name, weapon)) adding = false },
        )
    }
    editing?.let { category ->
        CategoryDialog(
            title = stringResource(R.string.categories_edit),
            initialName = category.name,
            initialIsWeapon = category.isWeapon,
            onDismiss = { editing = null },
            onSave = { name, weapon -> if (onEdit(category, name, weapon)) editing = null },
        )
    }
    deleting?.let { category ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.categories_delete_title, category.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(category)
                        deleting = null
                    },
                    modifier = Modifier.testTag("categories_delete_confirm"),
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
private fun CategoryTile(
    category: CategoryDto,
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
            if (category.isWeapon) stringResource(R.string.categories_weapon) else null,
            if (!category.active) stringResource(R.string.categories_inactive) else null,
        )
    CpaListTile(
        title = category.name,
        subtitle = details.joinToString(" · ").ifEmpty { null },
        modifier = Modifier.testTag("category_${category.id}"),
        trailing = {
            Column {
                IconButton(
                    onClick = { onMove(-1) },
                    enabled = enabled && canMoveUp,
                    modifier = Modifier.testTag("category_up_${category.id}"),
                ) { Icon(painterResource(R.drawable.ic_arrow_upward), stringResource(R.string.categories_up)) }
                IconButton(
                    onClick = { onMove(1) },
                    enabled = enabled && canMoveDown,
                    modifier = Modifier.testTag("category_down_${category.id}"),
                ) { Icon(painterResource(R.drawable.ic_arrow_downward), stringResource(R.string.categories_down)) }
            }
        },
    ) {
        FlowRow {
            TextButton(
                onClick = onEdit,
                enabled = enabled,
                modifier = Modifier.testTag("category_edit_${category.id}"),
            ) { Text(stringResource(R.string.categories_edit)) }
            TextButton(
                onClick = { onSetActive(!category.active) },
                enabled = enabled,
                modifier = Modifier.testTag("category_toggle_${category.id}"),
            ) {
                Text(
                    stringResource(
                        if (category.active) R.string.categories_deactivate else R.string.categories_activate,
                    ),
                )
            }
            if (!category.inUse) {
                TextButton(
                    onClick = onDelete,
                    enabled = enabled,
                    modifier = Modifier.testTag("category_delete_${category.id}"),
                ) { Text(stringResource(R.string.time_delete), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun CategoryDialog(
    title: String,
    initialName: String,
    initialIsWeapon: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, Boolean) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var isWeapon by remember { mutableStateOf(initialIsWeapon) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(CATEGORY_NAME_MAX) },
                    label = { Text(stringResource(R.string.categories_name)) },
                    singleLine = true,
                    modifier = Modifier.testTag("category_name"),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = isWeapon,
                        onCheckedChange = { isWeapon = it },
                        modifier = Modifier.testTag("category_weapon"),
                    )
                    Text(stringResource(R.string.categories_weapon_check))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, isWeapon) }, modifier = Modifier.testTag("category_save")) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
