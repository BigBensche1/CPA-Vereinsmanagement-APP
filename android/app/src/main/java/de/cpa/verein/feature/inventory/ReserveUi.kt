package de.cpa.verein.feature.inventory

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.GameAvailabilityDto
import de.cpa.verein.core.network.ReserveLineDto
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.components.CpaButton
import de.cpa.verein.ui.components.CpaListTile

/** Reserving gear on the game detail (SPEC-reservations story 1): availability plus callbacks. */
data class ReserveUi(
    val availability: LoadUiState<GameAvailabilityDto>,
    val action: ReserveActionState,
    val onSave: (lines: List<ReserveLineDto>, onDone: () -> Unit) -> Unit,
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

/**
 * "Ausrüstung" on the game detail: my reserved items (cancellable while open) and "Ausrüstung
 * reservieren". Before signing up it only says to sign up first.
 */
@Composable
fun ReserveSection(
    reserve: ReserveUi,
    onOpenDialog: () -> Unit,
) {
    val data = reserve.availability.data
    CpaListTile(
        title = stringResource(R.string.reservation_title),
        modifier = Modifier.testTag("reserve_section"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                data == null && reserve.availability.error != null -> {
                    Text(stringResource(reserve.availability.error), color = MaterialTheme.colorScheme.error)
                }

                data == null -> {
                    Text(stringResource(R.string.reservation_loading), style = MaterialTheme.typography.bodyMedium)
                }

                !data.game.signedUp -> {
                    Hint(R.string.reservation_signup_first, "reserve_signup_first")
                }

                else -> {
                    for (item in myReservedItems(data.items)) {
                        val mine = item.myReservation ?: continue
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().testTag("reserve_mine_${item.id}"),
                        ) {
                            Text(
                                stringResource(R.string.reservation_mine, mine.quantity, item.name),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            if (data.game.reservationOpen) {
                                TextButton(
                                    onClick = { reserve.onCancel(mine.id) {} },
                                    enabled = !reserve.action.saving,
                                    modifier = Modifier.testTag("reserve_cancel_${item.id}"),
                                ) { Text(stringResource(R.string.reservation_cancel)) }
                            }
                        }
                    }
                    val totals = myReservationTotals(data.items)
                    if (totals.units > 0) {
                        Column(Modifier.fillMaxWidth().testTag("reserve_total")) {
                            Text(
                                stringResource(R.string.reservation_total, totals.units),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                lendingText(totals.lendingCents),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    when {
                        !data.game.reservationOpen -> {
                            Hint(R.string.reservation_closed_game, "reserve_closed")
                        }

                        data.items.isEmpty() -> {
                            Hint(R.string.reservation_no_items, "reserve_no_items")
                        }

                        else -> {
                            CpaButton(
                                onClick = {
                                    reserve.onClearError()
                                    onOpenDialog()
                                },
                                enabled = !reserve.action.saving,
                                modifier = Modifier.fillMaxWidth().testTag("reserve_open"),
                            ) { Text(stringResource(R.string.reservation_reserve)) }
                        }
                    }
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

@Composable
private fun Hint(
    @StringRes text: Int,
    tag: String,
) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag(tag),
    )
}

/** − quantity + between [min] and [max]; [compact] for one row per item in a list. */
@Composable
fun QuantityStepper(
    quantity: Int,
    max: Int,
    onChange: (Int) -> Unit,
    tagPrefix: String = "reserve",
    min: Int = 1,
    compact: Boolean = false,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 16.dp),
    ) {
        FilledTonalIconButton(
            onClick = { onChange(quantity - 1) },
            enabled = quantity > min,
            modifier = Modifier.testTag("${tagPrefix}_minus"),
        ) { Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.reservation_less)) }
        Text(
            "$quantity",
            style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = if (compact) 24.dp else 0.dp).testTag("${tagPrefix}_quantity"),
        )
        FilledTonalIconButton(
            onClick = { onChange(quantity + 1) },
            enabled = quantity < max,
            modifier = Modifier.testTag("${tagPrefix}_plus"),
        ) { Icon(painterResource(R.drawable.ic_add), stringResource(R.string.reservation_more)) }
    }
}
