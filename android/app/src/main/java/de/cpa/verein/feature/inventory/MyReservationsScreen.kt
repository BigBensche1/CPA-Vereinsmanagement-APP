package de.cpa.verein.feature.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.ReservationGroupDto
import de.cpa.verein.core.network.ReservationLineDto
import de.cpa.verein.feature.calendar.formatGameDay
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.EmptyState
import de.cpa.verein.ui.components.ErrorState
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

/** Upper bound for the stepper when changing; the server checks what is really free. */
private const val CHANGE_MAX = 99

@Composable
fun MyReservationsScreen(
    onBack: () -> Unit,
    tokens: TokenChipState?,
    viewModel: MyReservationsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val action by viewModel.action.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reload() }
    MyReservationsContent(
        state = state,
        action = action,
        onBack = onBack,
        onRetry = viewModel::reload,
        onChange = viewModel::change,
        onCancel = viewModel::cancel,
        onClearError = viewModel::clearError,
        tokens = tokens,
    )
}

/** "Meine Reservierungen" (SPEC-reservations stories 2 and 3): one tile per game. */
@Composable
fun MyReservationsContent(
    state: LoadUiState<List<ReservationGroupDto>>,
    action: ReserveActionState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onChange: (gameId: String, itemId: String, quantity: Int, onDone: () -> Unit) -> Unit,
    onCancel: (reservationId: String, onDone: () -> Unit) -> Unit,
    onClearError: () -> Unit = {},
    tokens: TokenChipState? = null,
) {
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var cancellingId by rememberSaveable { mutableStateOf<String?>(null) }
    val groups = state.data
    CpaScaffold(title = stringResource(R.string.reservation_my_title), tokens = tokens, onBack = onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.loading && groups != null) LinearProgressIndicator(Modifier.fillMaxWidth())
            when {
                groups == null && state.error != null -> {
                    ErrorState(stringResource(state.error), onRetry = onRetry)
                }

                groups == null -> {
                    LoadingState()
                }

                groups.isEmpty() -> {
                    EmptyState(stringResource(R.string.reservation_my_empty))
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.testTag("my_reservations"),
                        contentPadding = PaddingValues(CpaDimens.ScreenPadding),
                        verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
                    ) {
                        action.error?.let { error ->
                            item(key = "error") {
                                Text(
                                    stringResource(error),
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.testTag("my_reservations_error"),
                                )
                            }
                        }
                        items(groups, key = { it.game.id }) { group ->
                            ReservationGroupTile(
                                group = group,
                                busy = action.saving,
                                onEdit = {
                                    onClearError()
                                    editingId = it
                                },
                                onCancel = {
                                    onClearError()
                                    cancellingId = it
                                },
                            )
                        }
                    }
                }
            }
        }
    }
    val all = groups.orEmpty().flatMap { g -> g.reservations.map { g.game.id to it } }
    all.firstOrNull { it.second.id == editingId }?.let { (gameId, line) ->
        ChangeQuantityDialog(
            line = line,
            action = action,
            onDismiss = { editingId = null },
            onConfirm = { quantity -> onChange(gameId, line.item.id, quantity) { editingId = null } },
        )
    }
    all.firstOrNull { it.second.id == cancellingId }?.let { (_, line) ->
        AlertDialog(
            onDismissRequest = { cancellingId = null },
            title = { Text(stringResource(R.string.reservation_cancel_title)) },
            text = { Text(stringResource(R.string.reservation_cancel_text, line.quantity, line.item.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        cancellingId = null
                        onCancel(line.id) {}
                    },
                    modifier = Modifier.testTag("reservation_cancel_confirm"),
                ) { Text(stringResource(R.string.reservation_cancel)) }
            },
            dismissButton = {
                TextButton(onClick = { cancellingId = null }) { Text(stringResource(R.string.action_back)) }
            },
        )
    }
}

@Composable
private fun ReservationGroupTile(
    group: ReservationGroupDto,
    busy: Boolean,
    onEdit: (String) -> Unit,
    onCancel: (String) -> Unit,
) {
    val game = group.game
    CpaListTile(
        title = formatGameDay(game.startsAt),
        subtitle =
            if (game.cancelled) {
                stringResource(R.string.reservation_game_cancelled, game.fieldName)
            } else {
                game.fieldName
            },
        modifier = Modifier.testTag("reservation_group_${game.id}"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (line in group.reservations) {
                ReservationLine(
                    line,
                    canEdit = game.reservationOpen,
                    canCancel = game.reservationOpen || game.cancelled,
                    busy = busy,
                    onEdit = onEdit,
                    onCancel = onCancel,
                )
            }
            Text(
                lendingText(group.lendingTotalCents),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp).testTag("reservation_total_${game.id}"),
            )
            if (!game.reservationOpen && !game.cancelled) {
                Text(
                    stringResource(R.string.reservation_locked),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** "2× M4 Mietwaffe · 30 €" with "Ändern" and "Stornieren" while allowed (cancelled games: cancel only). */
@Composable
private fun ReservationLine(
    line: ReservationLineDto,
    canEdit: Boolean,
    canCancel: Boolean,
    busy: Boolean,
    onEdit: (String) -> Unit,
    onCancel: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth().testTag("reservation_${line.id}")) {
        Text(
            stringResource(
                R.string.reservation_line,
                line.quantity,
                line.item.name,
                if (line.lendingCents == 0) stringResource(R.string.inventory_free) else formatEuro(line.lendingCents),
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (canCancel) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (canEdit) {
                    TextButton(
                        onClick = { onEdit(line.id) },
                        enabled = !busy,
                        modifier = Modifier.testTag("reservation_edit_${line.id}"),
                    ) { Text(stringResource(R.string.reservation_change)) }
                }
                TextButton(
                    onClick = { onCancel(line.id) },
                    enabled = !busy,
                    modifier = Modifier.testTag("reservation_cancel_${line.id}"),
                ) { Text(stringResource(R.string.reservation_cancel), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun ChangeQuantityDialog(
    line: ReservationLineDto,
    action: ReserveActionState,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var quantity by rememberSaveable(line.id) { mutableIntStateOf(line.quantity) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(line.item.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                QuantityStepper(quantity = quantity, max = CHANGE_MAX, onChange = { quantity = it })
                Text(
                    lendingText(lendingCents(quantity, line.item.lendingPriceCents)),
                    style = MaterialTheme.typography.bodyMedium,
                )
                action.error?.let {
                    Text(
                        stringResource(it),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("reserve_dialog_error"),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(quantity) },
                enabled = !action.saving && quantity != line.quantity,
                modifier = Modifier.testTag("reserve_confirm"),
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
