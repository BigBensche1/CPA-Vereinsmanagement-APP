package de.cpa.verein.feature.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.cpa.verein.R

/** Upper bound for the stepper; the server checks what is really free. */
private const val PACKING_MAX = 99

/** Which member's reservation the Vorstand is adding or changing. */
internal data class PackingEditing(
    val memberId: String?,
    val itemId: String?,
    val quantity: Int,
)

/** Add a reservation (pick a signed-up member and an item) or change a member's quantity. */
@Composable
internal fun PackingEditDialog(
    state: PackingListUiState,
    initial: PackingEditing,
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
internal fun Picker(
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
