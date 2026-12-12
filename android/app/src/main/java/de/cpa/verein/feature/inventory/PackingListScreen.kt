package de.cpa.verein.feature.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.feature.calendar.formatGameDay
import de.cpa.verein.ui.components.CpaFilterChip
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.EmptyState
import de.cpa.verein.ui.components.ErrorState
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

@Composable
fun PackingListScreen(
    onBack: () -> Unit,
    tokens: TokenChipState?,
    viewModel: PackingListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reload() }
    PackingListContent(
        state = state,
        onBack = onBack,
        onRetry = viewModel::reload,
        onSelectGame = viewModel::selectGame,
        onSave = viewModel::save,
        onCancel = viewModel::cancel,
        onClearError = viewModel::clearError,
        tokens = tokens,
    )
}

/** Packing list per game for the Vorstand: totals per item, names, add / change / cancel. */
@Composable
fun PackingListContent(
    state: PackingListUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelectGame: (String) -> Unit,
    onSave: (memberId: String, itemId: String, quantity: Int, onDone: () -> Unit) -> Unit,
    onCancel: (reservationId: String, onDone: () -> Unit) -> Unit,
    onClearError: () -> Unit = {},
    tokens: TokenChipState? = null,
    initialByPerson: Boolean = false,
) {
    var editing by remember { mutableStateOf<PackingEditing?>(null) }
    var byPerson by rememberSaveable { mutableStateOf(initialByPerson) }
    CpaScaffold(
        title = stringResource(R.string.packing_title),
        tokens = tokens,
        onBack = onBack,
        floatingActionButton = {
            if (state.gameId != null && state.list != null) {
                ExtendedFloatingActionButton(
                    onClick = {
                        onClearError()
                        editing = PackingEditing(null, null, 1)
                    },
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                    text = { Text(stringResource(R.string.packing_add)) },
                    modifier = Modifier.testTag("packing_add"),
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val games = state.games
            if (state.loading && games != null) {
                LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
            }
            when {
                games == null && state.error != null -> {
                    ErrorState(stringResource(state.error), onRetry = onRetry)
                }

                games == null -> {
                    LoadingState()
                }

                games.isEmpty() -> {
                    EmptyState(stringResource(R.string.packing_no_games))
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("packing_list"),
                        contentPadding =
                            PaddingValues(
                                start = CpaDimens.ScreenPadding,
                                top = CpaDimens.ScreenPadding,
                                end = CpaDimens.ScreenPadding,
                                bottom = CpaDimens.FabClearance,
                            ),
                        verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
                    ) {
                        item(key = "games") {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap)) {
                                items(games, key = { it.id }) { game ->
                                    CpaFilterChip(
                                        selected = game.id == state.gameId,
                                        label = formatGameDay(game.startsAt),
                                        onClick = { onSelectGame(game.id) },
                                        modifier = Modifier.testTag("packing_game_${game.id}"),
                                    )
                                }
                            }
                        }
                        state.action.error?.let { error ->
                            item(key = "error") {
                                Text(
                                    stringResource(error),
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.testTag("packing_error"),
                                )
                            }
                        }
                        val list = state.list
                        if (list != null) {
                            item(key = "field") {
                                Text(
                                    list.game.fieldName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (list.items.isEmpty()) {
                                item(key = "empty") { EmptyState(stringResource(R.string.packing_empty)) }
                            } else {
                                item(key = "view") {
                                    Row(horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap)) {
                                        CpaFilterChip(
                                            selected = !byPerson,
                                            label = stringResource(R.string.packing_by_item),
                                            onClick = { byPerson = false },
                                            modifier = Modifier.testTag("packing_view_items"),
                                        )
                                        CpaFilterChip(
                                            selected = byPerson,
                                            label = stringResource(R.string.packing_by_person),
                                            onClick = { byPerson = true },
                                            modifier = Modifier.testTag("packing_view_persons"),
                                        )
                                    }
                                }
                            }
                            if (byPerson) {
                                items(summarizeByPerson(list), key = { "person_${it.memberId}" }) { person ->
                                    PersonTile(
                                        person = person,
                                        busy = state.action.saving,
                                        onEdit = { l ->
                                            onClearError()
                                            editing = PackingEditing(person.memberId, l.item.id, l.quantity)
                                        },
                                        onCancel = { l ->
                                            onClearError()
                                            onCancel(l.reservationId) {}
                                        },
                                    )
                                }
                            } else {
                                items(list.items, key = { it.item.id }) { line ->
                                    PackingLineTile(
                                        line = line,
                                        busy = state.action.saving,
                                        onEdit = { m ->
                                            onClearError()
                                            editing = PackingEditing(m.memberId, line.item.id, m.quantity)
                                        },
                                        onCancel = { m ->
                                            onClearError()
                                            onCancel(m.reservationId) {}
                                        },
                                    )
                                }
                            }
                            if (list.items.isNotEmpty()) {
                                item(key = "total") {
                                    CpaListTile(
                                        title = lendingText(list.lendingTotalCents),
                                        modifier = Modifier.testTag("packing_total"),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    editing?.let { current ->
        PackingEditDialog(
            state = state,
            initial = current,
            onDismiss = { editing = null },
            onConfirm = { memberId, itemId, quantity -> onSave(memberId, itemId, quantity) { editing = null } },
        )
    }
}
