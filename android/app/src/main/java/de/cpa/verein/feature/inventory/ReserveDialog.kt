package de.cpa.verein.feature.inventory

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.ReservableItemDto
import de.cpa.verein.core.network.ReserveLineDto
import de.cpa.verein.ui.components.CpaFilterChip

/** Picked quantities by item id survive rotation as a flat [id, quantity, id, quantity, …] list. */
private val quantitiesSaver =
    listSaver<SnapshotStateMap<String, Int>, Any>(
        save = { map -> map.flatMap { listOf(it.key, it.value) } },
        restore = { list ->
            mutableStateMapOf<String, Int>().apply {
                list.chunked(2).forEach { (id, quantity) -> put(id as String, quantity as Int) }
            }
        },
    )

/**
 * "Ausrüstung reservieren" (SPEC-game-day-payments stories 5 and 6): every item of the game with − / + next
 * to it, so several items are reserved in one go. Rows start at what I already hold; 0 cancels.
 * Items are grouped by category (chips narrow the list), tapping an item opens a small pop-up with
 * its details. "Speichern" sends only the changed lines, all or nothing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReserveDialog(
    items: List<ReservableItemDto>,
    action: ReserveActionState,
    onDismiss: () -> Unit,
    onSave: (lines: List<ReserveLineDto>) -> Unit,
) {
    val quantities = rememberSaveable(saver = quantitiesSaver) { mutableStateMapOf() }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var infoId by rememberSaveable { mutableStateOf<String?>(null) }
    val groups = groupReservable(items)
    val changes = changedLines(items, quantities)
    val totals = pickedTotals(items, quantities)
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
                            ReserveRow(
                                item = option,
                                quantity = quantities[option.id] ?: option.myReservation?.quantity ?: 0,
                                onChange = { quantities[option.id] = it },
                                onInfo = { infoId = option.id },
                            )
                        }
                    }
                }
                HorizontalDivider()
                Text(
                    stringResource(R.string.reservation_total, totals.units),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.testTag("reserve_picked_total"),
                )
                Text(
                    lendingText(totals.lendingCents),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag("reserve_fee"),
                )
                action.error?.let {
                    val text = stringResource(it)
                    Text(
                        action.errorItem?.let { item -> "$item: $text" } ?: text,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("reserve_dialog_error"),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(changes) },
                enabled = !action.saving && changes.isNotEmpty(),
                modifier = Modifier.testTag("reserve_confirm"),
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
    items.firstOrNull { it.id == infoId }?.let { ItemInfoDialog(it, onDismiss = { infoId = null }) }
}

/** One item: "M4 Mietwaffe" over "G-01 · 2 frei · 15 €" (tap for details) and − quantity +. */
@Composable
private fun ReserveRow(
    item: ReservableItemDto,
    quantity: Int,
    onChange: (Int) -> Unit,
    onInfo: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .weight(1f)
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.reservation_info),
                    onClick = onInfo,
                ).padding(vertical = 4.dp)
                .testTag("reserve_item_${item.id}"),
        ) {
            Text(item.name, style = MaterialTheme.typography.bodyMedium)
            Text(
                listOf(
                    item.itemNo,
                    stringResource(R.string.reservation_free, item.free),
                    priceText(item.lendingPriceCents),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        QuantityStepper(
            quantity = quantity,
            max = reservableMax(item),
            onChange = onChange,
            tagPrefix = "reserve_${item.id}",
            min = 0,
            compact = true,
        )
    }
}

/** "15 €" or "kostenlos" for a lending price per unit and game day. */
@Composable
private fun priceText(cents: Int): String =
    if (cents ==
        0
    ) {
        stringResource(R.string.inventory_free)
    } else {
        formatEuro(cents)
    }

/** Small pop-up with an item's details: category, item no., joule, value, lending price, free units. */
@Composable
internal fun ItemInfoDialog(
    item: ReservableItemDto,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("item_info_dialog"),
        title = { Text(item.name) },
        text = {
            Column {
                DetailRow(stringResource(R.string.reservation_info_category), item.categoryName, "item_info_category")
                DetailRow(stringResource(R.string.inventory_item_no), item.itemNo, "item_info_no")
                item.joule?.let {
                    DetailRow(
                        stringResource(R.string.inventory_joule),
                        formatJoule(it),
                        "item_info_joule",
                    )
                }
                DetailRow(stringResource(R.string.inventory_value), formatEuro(item.valueCents), "item_info_value")
                DetailRow(
                    stringResource(R.string.inventory_lending_price),
                    priceText(item.lendingPriceCents),
                    "item_info_price",
                )
                DetailRow(stringResource(R.string.reservation_info_free), "${item.free}", "item_info_free")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("item_info_close")) {
                Text(stringResource(R.string.reservation_info_close))
            }
        },
    )
}
