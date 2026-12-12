package de.cpa.verein.feature.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.PackingLineDto
import de.cpa.verein.core.network.PackingMemberDto
import de.cpa.verein.feature.calendar.formatGameDay
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.EmptyState
import de.cpa.verein.ui.components.ErrorState
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

/** Upper bound for the stepper; the server checks what is really free. */
private const val PACKING_MAX = 99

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

/** Which member's reservation the Vorstand is adding or changing. */
private data class Editing(
    val memberId: String?,
    val itemId: String?,
    val quantity: Int,
)

/** A reservation the Vorstand is about to cancel. */
private data class Cancelling(
    val reservationId: String,
    val displayName: String,
    val quantity: Int,
    val itemName: String,
)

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
    var editing by remember { mutableStateOf<Editing?>(null) }
    var cancelling by remember { mutableStateOf<Cancelling?>(null) }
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
                        editing = Editing(null, null, 1)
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
                                    FilterChip(
                                        selected = game.id == state.gameId,
                                        onClick = { onSelectGame(game.id) },
                                        label = { Text(formatGameDay(game.startsAt)) },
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
                                        FilterChip(
                                            selected = !byPerson,
                                            onClick = { byPerson = false },
                                            label = { Text(stringResource(R.string.packing_by_item)) },
                                            modifier = Modifier.testTag("packing_view_items"),
                                        )
                                        FilterChip(
                                            selected = byPerson,
                                            onClick = { byPerson = true },
                                            label = { Text(stringResource(R.string.packing_by_person)) },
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
                                            editing = Editing(person.memberId, l.item.id, l.quantity)
                                        },
                                        onCancel = { l ->
                                            onClearError()
                                            cancelling =
                                                Cancelling(l.reservationId, person.displayName, l.quantity, l.item.name)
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
                                            editing = Editing(m.memberId, line.item.id, m.quantity)
                                        },
                                        onCancel = { m ->
                                            onClearError()
                                            cancelling =
                                                Cancelling(m.reservationId, m.displayName, m.quantity, line.item.name)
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
    cancelling?.let { current ->
        AlertDialog(
            onDismissRequest = { cancelling = null },
            title = { Text(stringResource(R.string.reservation_cancel_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.packing_cancel_text,
                        current.displayName,
                        current.quantity,
                        current.itemName,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        cancelling = null
                        onCancel(current.reservationId) {}
                    },
                    modifier = Modifier.testTag("packing_cancel_confirm"),
                ) { Text(stringResource(R.string.reservation_cancel)) }
            },
            dismissButton = {
                TextButton(onClick = { cancelling = null }) { Text(stringResource(R.string.action_back)) }
            },
        )
    }
}

/** One item: "3 Stück" in total, then each member with their quantity. */
@Composable
private fun PackingLineTile(
    line: PackingLineDto,
    busy: Boolean,
    onEdit: (PackingMemberDto) -> Unit,
    onCancel: (PackingMemberDto) -> Unit,
) {
    CpaListTile(
        title = line.item.name,
        subtitle = line.item.itemNo,
        modifier = Modifier.testTag("packing_item_${line.item.id}"),
        trailing = {
            Text(
                stringResource(R.string.packing_total_units, line.total),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("packing_item_total_${line.item.id}"),
            )
        },
    ) {
        Column {
            for (m in line.members) {
                Column(Modifier.fillMaxWidth().padding(top = 4.dp).testTag("packing_member_${m.reservationId}")) {
                    Text(
                        stringResource(R.string.packing_member, m.displayName, m.quantity),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    ChangeCancelRow(
                        tag = m.reservationId,
                        busy = busy,
                        onEdit = { onEdit(m) },
                        onCancel = { onCancel(m) },
                    )
                }
            }
        }
    }
}

/** One member: "3 Stück" in total, each item with its quantity, and the member's lending fee. */
@Composable
private fun PersonTile(
    person: PersonSummary,
    busy: Boolean,
    onEdit: (PersonLine) -> Unit,
    onCancel: (PersonLine) -> Unit,
) {
    CpaListTile(
        title = person.displayName,
        subtitle = lendingText(person.lendingCents),
        modifier = Modifier.testTag("packing_person_${person.memberId}"),
        trailing = {
            Text(
                stringResource(R.string.packing_total_units, person.units),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("packing_person_total_${person.memberId}"),
            )
        },
    ) {
        Column {
            for (l in person.lines) {
                Column(Modifier.fillMaxWidth().padding(top = 4.dp).testTag("packing_line_${l.reservationId}")) {
                    Text(
                        stringResource(R.string.reservation_mine, l.quantity, l.item.name),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    ChangeCancelRow(
                        tag = l.reservationId,
                        busy = busy,
                        onEdit = { onEdit(l) },
                        onCancel = { onCancel(l) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ChangeCancelRow(
    tag: String,
    busy: Boolean,
    onEdit: () -> Unit,
    onCancel: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(
            onClick = onEdit,
            enabled = !busy,
            modifier = Modifier.testTag("packing_edit_$tag"),
        ) { Text(stringResource(R.string.reservation_change)) }
        TextButton(
            onClick = onCancel,
            enabled = !busy,
            modifier = Modifier.testTag("packing_cancel_$tag"),
        ) { Text(stringResource(R.string.reservation_cancel), color = MaterialTheme.colorScheme.error) }
    }
}

/** Add a reservation (pick a signed-up member and an item) or change a member's quantity. */
@Composable
private fun PackingEditDialog(
    state: PackingListUiState,
    initial: Editing,
    onDismiss: () -> Unit,
    onConfirm: (memberId: String, itemId: String, quantity: Int) -> Unit,
) {
    val isChange = initial.memberId != null && initial.itemId != null
    var memberId by rememberSaveable { mutableStateOf(initial.memberId) }
    var itemId by rememberSaveable { mutableStateOf(initial.itemId) }
    var quantity by rememberSaveable { mutableIntStateOf(initial.quantity) }
    val member = state.signups.firstOrNull { it.memberId == memberId }
    val chosenItem = state.items.firstOrNull { it.id == itemId }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isChange) R.string.reservation_change else R.string.packing_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!isChange) {
                    Picker(
                        label = member?.displayName ?: stringResource(R.string.packing_pick_member),
                        groups = listOf("" to state.signups.map { it.memberId to it.displayName }),
                        tag = "packing_member_pick",
                        empty = stringResource(R.string.packing_no_signups),
                        onPick = { memberId = it },
                    )
                    Picker(
                        label =
                            chosenItem?.let { "${it.itemNo} · ${it.name}" }
                                ?: stringResource(R.string.packing_pick_item),
                        groups =
                            state.items
                                .groupBy { it.category.name }
                                .map { (category, items) ->
                                    category to
                                        items.map { it.id to "${it.itemNo} · ${it.name}" }
                                },
                        tag = "packing_item_pick",
                        empty = stringResource(R.string.inventory_empty),
                        onPick = { itemId = it },
                    )
                }
                QuantityStepper(quantity = quantity, max = PACKING_MAX, onChange = { quantity = it })
                chosenItem?.let {
                    Text(
                        lendingText(lendingCents(quantity, it.lendingPriceCents)),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                state.action.error?.let {
                    Text(
                        stringResource(it),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("reserve_dialog_error"),
                    )
                }
            }
        },
        confirmButton = {
            val m = memberId
            val i = itemId
            TextButton(
                onClick = { if (m != null && i != null) onConfirm(m, i, quantity) },
                enabled = !state.action.saving && m != null && i != null,
                modifier = Modifier.testTag("reserve_confirm"),
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** A dropdown; [groups] are (header, options) pairs, and an empty header shows none. */
@Composable
private fun Picker(
    label: String,
    groups: List<Pair<String, List<Pair<String, String>>>>,
    tag: String,
    empty: String,
    onPick: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val hasOptions = groups.any { it.second.isNotEmpty() }
    Box {
        OutlinedButton(
            onClick = { open = true },
            enabled = hasOptions,
            modifier = Modifier.fillMaxWidth().testTag(tag),
        ) { Text(if (hasOptions) label else empty) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            groups.forEach { (header, options) ->
                if (header.isNotEmpty()) {
                    Text(
                        header,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier =
                            Modifier
                                .padding(
                                    horizontal = 12.dp,
                                    vertical = 8.dp,
                                ).testTag("${tag}_group_$header"),
                    )
                }
                options.forEach { (id, text) ->
                    DropdownMenuItem(
                        text = { Text(text) },
                        onClick = {
                            onPick(id)
                            open = false
                        },
                        modifier = Modifier.testTag("${tag}_$id"),
                    )
                }
            }
        }
    }
}
