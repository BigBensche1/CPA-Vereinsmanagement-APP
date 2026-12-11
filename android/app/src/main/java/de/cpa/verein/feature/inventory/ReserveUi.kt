package de.cpa.verein.feature.inventory

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.AvailabilityDto
import de.cpa.verein.core.network.GameAvailabilityDto
import de.cpa.verein.feature.calendar.formatGameDay
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.components.CpaListTile

/** Reserving on the item detail (SPEC-reservations story 1): availability plus callbacks. */
data class ReserveUi(
    val availability: LoadUiState<AvailabilityDto>,
    val action: ReserveActionState,
    val onReserve: (gameId: String, quantity: Int, signUpFirst: Boolean, onDone: () -> Unit) -> Unit,
    val onCancel: (reservationId: String, onDone: () -> Unit) -> Unit,
    val onClearError: () -> Unit = {},
)

/** "Leihgebühr 30 €, zahlbar am Spieltag", or "Leihgebühr: kostenlos". */
@Composable
fun lendingText(cents: Int): String =
    if (cents == 0) {
        stringResource(R.string.reservation_fee_free)
    } else {
        stringResource(R.string.reservation_fee, formatEuro(cents))
    }

/** My reservations of this item per game, each cancellable while open, and "Reservieren". */
@Composable
fun ReserveSection(
    reserve: ReserveUi,
    onOpenDialog: () -> Unit,
) {
    val games = reserve.availability.data?.games
    CpaListTile(
        title = stringResource(R.string.reservation_title),
        modifier = Modifier.testTag("reserve_section"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                games == null && reserve.availability.error != null -> {
                    Text(stringResource(reserve.availability.error), color = MaterialTheme.colorScheme.error)
                }

                games == null -> {
                    Text(stringResource(R.string.reservation_loading), style = MaterialTheme.typography.bodyMedium)
                }

                games.isEmpty() -> {
                    Text(
                        stringResource(R.string.reservation_no_games),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("reserve_no_games"),
                    )
                }

                else -> {
                    for (game in myReservedGames(games)) {
                        val mine = game.myReservation ?: continue
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().testTag("reserve_mine_${game.gameId}"),
                        ) {
                            Text(
                                stringResource(R.string.reservation_mine, formatGameDay(game.startsAt), mine.quantity),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            if (game.reservationOpen) {
                                TextButton(
                                    onClick = { reserve.onCancel(mine.id) {} },
                                    enabled = !reserve.action.saving,
                                    modifier = Modifier.testTag("reserve_cancel_${game.gameId}"),
                                ) { Text(stringResource(R.string.reservation_cancel)) }
                            }
                        }
                    }
                    Button(
                        onClick = {
                            reserve.onClearError()
                            onOpenDialog()
                        },
                        enabled = !reserve.action.saving && games.any { it.reservationOpen },
                        modifier = Modifier.fillMaxWidth().testTag("reserve_open"),
                    ) { Text(stringResource(R.string.reservation_reserve)) }
                }
            }
            reserve.action.error?.let {
                Text(
                    stringResource(it),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag("reserve_error"),
                )
            }
        }
    }
}

/**
 * Pick a game and a quantity for [itemName]. Games show their free units; the quantity is limited
 * to what I can still get. Without a sign-up the button says "Anmelden und reservieren".
 */
@Composable
fun ReserveDialog(
    itemName: String,
    games: List<GameAvailabilityDto>,
    lendingPriceCents: Int,
    action: ReserveActionState,
    onDismiss: () -> Unit,
    onConfirm: (gameId: String, quantity: Int, signUpFirst: Boolean) -> Unit,
) {
    val firstOpen = games.firstOrNull { it.reservationOpen && reservableMax(it) > 0 } ?: games.firstOrNull()
    var gameId by rememberSaveable { mutableStateOf(firstOpen?.gameId) }
    val game = games.firstOrNull { it.gameId == gameId }
    val max = game?.let(::reservableMax) ?: 0
    var quantity by rememberSaveable(gameId) {
        mutableIntStateOf((game?.myReservation?.quantity ?: 1).coerceIn(minOf(1, max), maxOf(max, 1)))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(itemName) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.reservation_pick_game), style = MaterialTheme.typography.bodyMedium)
                for (g in games) {
                    GameOption(g, selected = g.gameId == gameId) { gameId = g.gameId }
                }
                if (game != null && game.reservationOpen) {
                    QuantityStepper(
                        quantity = quantity,
                        max = max,
                        onChange = { quantity = it },
                    )
                    Text(
                        lendingText(lendingCents(quantity, lendingPriceCents)),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("reserve_fee"),
                    )
                    if (!game.signedUp) {
                        Text(
                            stringResource(R.string.reservation_signup_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("reserve_signup_hint"),
                        )
                    }
                }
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
                onClick = { game?.let { onConfirm(it.gameId, quantity, !it.signedUp) } },
                enabled = !action.saving && game != null && game.reservationOpen && quantity in 1..max,
                modifier = Modifier.testTag("reserve_confirm"),
            ) { Text(stringResource(confirmLabel(game))) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@StringRes
private fun confirmLabel(game: GameAvailabilityDto?): Int =
    when {
        game == null -> R.string.reservation_reserve
        !game.signedUp -> R.string.reservation_signup_and_reserve
        game.myReservation != null -> R.string.action_save
        else -> R.string.reservation_reserve
    }

/** One game in the picker: "SO 14.12.2026 · Waldgelände" and "3 frei" or why it's closed. */
@Composable
private fun GameOption(
    game: GameAvailabilityDto,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .selectable(
                    selected = selected,
                    enabled = game.reservationOpen,
                    role = Role.RadioButton,
                    onClick = onSelect,
                ).testTag("reserve_game_${game.gameId}"),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = game.reservationOpen)
        Column(Modifier.padding(start = 8.dp)) {
            Text(
                "${formatGameDay(game.startsAt)} · ${game.fieldName}",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                if (game.reservationOpen) {
                    stringResource(R.string.reservation_free, reservableMax(game))
                } else {
                    stringResource(R.string.reservation_closed)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** − quantity + between 1 and [max]. */
@Composable
fun QuantityStepper(
    quantity: Int,
    max: Int,
    onChange: (Int) -> Unit,
    tagPrefix: String = "reserve",
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        FilledTonalIconButton(
            onClick = { onChange(quantity - 1) },
            enabled = quantity > 1,
            modifier = Modifier.testTag("${tagPrefix}_minus"),
        ) { Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.reservation_less)) }
        Text(
            "$quantity",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.testTag("${tagPrefix}_quantity"),
        )
        FilledTonalIconButton(
            onClick = { onChange(quantity + 1) },
            enabled = quantity < max,
            modifier = Modifier.testTag("${tagPrefix}_plus"),
        ) { Icon(painterResource(R.drawable.ic_add), stringResource(R.string.reservation_more)) }
    }
}
