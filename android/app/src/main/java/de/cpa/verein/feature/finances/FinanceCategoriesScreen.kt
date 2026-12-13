package de.cpa.verein.feature.finances

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.FinanceCategoryDto
import de.cpa.verein.feature.inventory.CATEGORY_NAME_MAX
import de.cpa.verein.ui.components.CpaActionMenu
import de.cpa.verein.ui.components.CpaFilterChip
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.components.adminListActions
import de.cpa.verein.ui.theme.CpaDimens

@Composable
fun FinanceCategoriesScreen(
    onBack: () -> Unit,
    tokens: TokenChipState?,
    viewModel: FinanceCategoriesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    FinanceCategoriesContent(
        state = state,
        onBack = onBack,
        onType = viewModel::showType,
        actions =
            FinanceCategoryActions(
                onAdd = viewModel::add,
                onRename = viewModel::rename,
                onSetActive = viewModel::setActive,
                onMove = viewModel::move,
                onDelete = viewModel::delete,
            ),
        tokens = tokens,
    )
}

/** What the category screen can do; the add and rename callbacks return false to keep the dialog open. */
data class FinanceCategoryActions(
    val onAdd: (String) -> Boolean,
    val onRename: (FinanceCategoryDto, String) -> Boolean,
    val onSetActive: (FinanceCategoryDto, Boolean) -> Unit,
    val onMove: (FinanceCategoryDto, Int) -> Unit,
    val onDelete: (FinanceCategoryDto) -> Unit,
)

/**
 * "Finanz-Kategorien": one list each for Einnahmen and Ausgaben; add, rename, reorder,
 * (de)activate and delete unused ones. The game-day categories can only be renamed.
 */
@Composable
fun FinanceCategoriesContent(
    state: FinanceCategoriesUiState,
    onBack: () -> Unit,
    onType: (String) -> Unit,
    actions: FinanceCategoryActions,
    tokens: TokenChipState? = null,
) {
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<FinanceCategoryDto?>(null) }

    CpaScaffold(
        title = stringResource(R.string.finance_categories_title),
        tokens = tokens,
        onBack = onBack,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                text = { Text(stringResource(R.string.categories_new)) },
                modifier = Modifier.testTag("fin_categories_add"),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.busy && !state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            Row(
                Modifier.padding(
                    start = CpaDimens.ScreenPadding,
                    top = CpaDimens.ScreenPadding,
                    end = CpaDimens.ScreenPadding,
                ),
                horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
            ) {
                for (type in listOf("INCOME", "EXPENSE")) {
                    CpaFilterChip(
                        selected = state.type == type,
                        label = stringResource(kindLabel(type)),
                        onClick = { onType(type) },
                        modifier = Modifier.testTag("fin_categories_type_$type"),
                    )
                }
            }
            state.error?.let {
                Text(
                    stringResource(it),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(CpaDimens.ScreenPadding).testTag("fin_categories_error"),
                )
            }
            if (state.loading) {
                LoadingState()
            } else {
                val shown = state.shown
                LazyColumn(
                    modifier = Modifier.testTag("fin_categories_list"),
                    contentPadding =
                        PaddingValues(
                            start = CpaDimens.ScreenPadding,
                            top = CpaDimens.ScreenPadding,
                            end = CpaDimens.ScreenPadding,
                            bottom = CpaDimens.FabClearance,
                        ),
                    verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
                ) {
                    itemsIndexed(shown, key = { _, c -> c.id }) { index, category ->
                        FinanceCategoryTile(
                            category = category,
                            enabled = !state.busy,
                            canMoveUp = index > 0,
                            canMoveDown = index < shown.lastIndex,
                            actions = actions,
                            onEdit = { editing = category },
                        )
                    }
                }
            }
        }
    }

    if (adding) {
        NameDialog(
            title = stringResource(R.string.categories_new),
            initialName = "",
            onDismiss = { adding = false },
            onSave = { name -> if (actions.onAdd(name)) adding = false },
        )
    }
    editing?.let { category ->
        NameDialog(
            title = stringResource(R.string.categories_edit),
            initialName = category.name,
            onDismiss = { editing = null },
            onSave = { name -> if (actions.onRename(category, name)) editing = null },
        )
    }
}

/** Tap renames; the arrows reorder; (De)aktivieren and Löschen in ⋮, never for game-day categories. */
@Composable
private fun FinanceCategoryTile(
    category: FinanceCategoryDto,
    enabled: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    actions: FinanceCategoryActions,
    onEdit: () -> Unit,
) {
    val details =
        listOfNotNull(
            if (category.systemKey != null) stringResource(R.string.finance_category_system) else null,
            if (!category.active) stringResource(R.string.categories_inactive) else null,
        )
    val menu =
        if (category.systemKey != null) {
            emptyList()
        } else {
            adminListActions(
                kind = "fin_category",
                key = category.id,
                name = category.name,
                active = category.active,
                canDelete = !category.inUse,
                onSetActive = { actions.onSetActive(category, it) },
                onDelete = { actions.onDelete(category) },
            )
        }
    CpaListTile(
        title = category.name,
        subtitle = details.joinToString(" · ").ifEmpty { null },
        onClick = if (enabled) onEdit else null,
        modifier = Modifier.testTag("fin_category_${category.id}"),
        trailing = {
            Column {
                IconButton(
                    onClick = { actions.onMove(category, -1) },
                    enabled = enabled && canMoveUp,
                    modifier = Modifier.testTag("fin_category_up_${category.id}"),
                ) { Icon(painterResource(R.drawable.ic_arrow_upward), stringResource(R.string.categories_up)) }
                IconButton(
                    onClick = { actions.onMove(category, 1) },
                    enabled = enabled && canMoveDown,
                    modifier = Modifier.testTag("fin_category_down_${category.id}"),
                ) { Icon(painterResource(R.drawable.ic_arrow_downward), stringResource(R.string.categories_down)) }
            }
            if (menu.isNotEmpty()) CpaActionMenu(menu, enabled = enabled, tag = "fin_category_actions_${category.id}")
        },
    )
}

@Composable
private fun NameDialog(
    title: String,
    initialName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(CATEGORY_NAME_MAX) },
                label = { Text(stringResource(R.string.categories_name)) },
                singleLine = true,
                modifier = Modifier.testTag("fin_category_name"),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(name) }, modifier = Modifier.testTag("fin_category_save")) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
