package de.cpa.verein.feature.inventory

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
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
import de.cpa.verein.core.network.GameAvailabilityDto
import de.cpa.verein.core.network.ReservableItemDto
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.components.CpaButton
import de.cpa.verein.ui.components.CpaFilterChip
import de.cpa.verein.ui.components.CpaListTile

/** Reserving gear on the game detail (SPEC-reservations story 1): availability plus callbacks. */
data class ReserveUi(
    val availability: LoadUiState<GameAvailabilityDto>,
    val action: ReserveActionState,
    val onReserve: (itemId: String, quantity: Int, onDone: () -> Unit) -> Unit,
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

/**
 * Pick an item and a quantity for the game. Items are grouped by category (chips narrow the list to
 * one category) and show their free units; the quantity is limited to what I can still get (free
 * plus what I already hold). Quantity and fee stay below the list, so they are visible while
 * scrolling.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReserveDialog(
    items: List<ReservableItemDto>,
    action: ReserveActionState,
    onDismiss: () -> Unit,
    onConfirm: (itemId: String, quantity: Int) -> Unit,
) {
    val first = items.firstOrNull { reservableMax(it) > 0 }
    var itemId by rememberSaveable { mutableStateOf(first?.id) }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    val item = items.firstOrNull { it.id == itemId }
    val max = item?.let(::reservableMax) ?: 0
    var quantity by rememberSaveable(itemId) {
        mutableIntStateOf((item?.myReservation?.quantity ?: 1).coerceIn(minOf(1, max), maxOf(max, 1)))
    }
    val groups = groupReservable(items)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reservation_reserve)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (groups.size > 1) {
                    // Wraps instead of scrolling sideways, so no chip is cut off at the dialog edge.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("reserve_filters"),
                    ) {
                        CpaFilterChip(
                            selected = category == null,
                            label = stringResource(R.string.reservation_all),
                            onClick = { category = null },
                            modifier = Modifier.testTag("reserve_filter_all"),
                        )
                        for ((name, _) in groups) {
                            CpaFilterChip(
                                selected = category == name,
                                label = name,
                                onClick = { category = name },
                                modifier = Modifier.testTag("reserve_filter_$name"),
                            )
                        }
                    }
                }
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .testTag("reserve_items"),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for ((name, options) in groups) {
                        if (category != null && category != name) continue
                        Text(
                            name,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp).testTag("reserve_group_$name"),
                        )
                        for (option in options) {
                            ItemOption(option, selected = option.id == itemId) { itemId = option.id }
                        }
                    }
                }
                if (item != null && max > 0) {
                    HorizontalDivider()
                    Text(
                        item.name,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.testTag("reserve_selected"),
                    )
                    QuantityStepper(quantity = quantity, max = max, onChange = { quantity = it })
                    Text(
                        lendingText(lendingCents(quantity, item.lendingPriceCents)),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("reserve_fee"),
                    )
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
                onClick = { item?.let { onConfirm(it.id, quantity) } },
                enabled = !action.saving && item != null && quantity in 1..max,
                modifier = Modifier.testTag("reserve_confirm"),
            ) {
                Text(
                    stringResource(
                        if (item?.myReservation != null) R.string.action_save else R.string.reservation_reserve,
                    ),
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** One item in the picker: "M4 Mietwaffe" and "G-01 · 2 frei · 15 €" (the category is the header). */
@Composable
private fun ItemOption(
    item: ReservableItemDto,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val enabled = reservableMax(item) > 0
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
                .testTag("reserve_item_${item.id}"),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Column(Modifier.padding(start = 8.dp)) {
            Text(item.name, style = MaterialTheme.typography.bodyMedium)
            Text(
                listOf(
                    item.itemNo,
                    stringResource(R.string.reservation_free, reservableMax(item)),
                    if (item.lendingPriceCents ==
                        0
                    ) {
                        stringResource(R.string.inventory_free)
                    } else {
                        formatEuro(item.lendingPriceCents)
                    },
                ).joinToString(" · "),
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
