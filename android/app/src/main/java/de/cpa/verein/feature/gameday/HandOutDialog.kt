package de.cpa.verein.feature.gameday

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.ItemDto
import de.cpa.verein.core.network.SignupMemberDto
import de.cpa.verein.feature.inventory.Picker
import de.cpa.verein.feature.inventory.QuantityStepper
import de.cpa.verein.feature.inventory.lendingText
import de.cpa.verein.ui.components.CpaButton

/** Upper bound for extra gear; the server checks what is really free. */
private const val EXTRA_MAX = 99

/**
 * What to hand out. With [itemId] and [max] set it is the rest of a reservation (quantity
 * pre-filled, can be lowered); without, the helper picks a member and/or an item (extra gear).
 */
data class HandOutDraft(
    val memberId: String? = null,
    val itemId: String? = null,
    val itemName: String? = null,
    val quantity: Int = 1,
    val max: Int = EXTRA_MAX,
)

@Composable
fun HandOutDialog(
    draft: HandOutDraft,
    members: List<SignupMemberDto>,
    items: List<ItemDto>?,
    saving: Boolean,
    @StringRes error: Int?,
    onDismiss: () -> Unit,
    onConfirm: (memberId: String, itemId: String, quantity: Int) -> Unit,
) {
    var memberId by rememberSaveable { mutableStateOf(draft.memberId) }
    var itemId by rememberSaveable { mutableStateOf(draft.itemId) }
    var quantity by rememberSaveable { mutableIntStateOf(draft.quantity) }
    val chosenItem = items?.firstOrNull { it.id == itemId }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("handout_dialog"),
        title = { Text(stringResource(R.string.gameday_handout_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (draft.memberId == null) {
                    Picker(
                        label =
                            members.firstOrNull { it.memberId == memberId }?.displayName
                                ?: stringResource(R.string.packing_pick_member),
                        groups = listOf("" to members.map { it.memberId to it.displayName }),
                        tag = "handout_member_pick",
                        empty = stringResource(R.string.packing_no_signups),
                        onPick = { memberId = it },
                    )
                } else {
                    Text(members.firstOrNull { it.memberId == draft.memberId }?.displayName.orEmpty())
                }
                if (draft.itemId == null) {
                    Picker(
                        label =
                            chosenItem?.let { "${it.itemNo} · ${it.name}" }
                                ?: stringResource(R.string.packing_pick_item),
                        groups =
                            items.orEmpty().groupBy { it.category.name }.map { (category, list) ->
                                category to list.map { it.id to "${it.itemNo} · ${it.name}" }
                            },
                        tag = "handout_item_pick",
                        empty =
                            stringResource(
                                if (items ==
                                    null
                                ) {
                                    R.string.gameday_items_loading
                                } else {
                                    R.string.inventory_empty
                                },
                            ),
                        onPick = { itemId = it },
                    )
                } else {
                    Text(draft.itemName.orEmpty(), style = MaterialTheme.typography.titleMedium)
                }
                QuantityStepper(
                    quantity = quantity,
                    max = draft.max,
                    onChange = { quantity = it },
                    tagPrefix = "handout",
                )
                chosenItem?.let {
                    Text(
                        lendingText(quantity * it.lendingPriceCents),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (error != null) {
                    Text(
                        stringResource(error),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("handout_error"),
                    )
                }
            }
        },
        confirmButton = {
            val m = memberId
            val i = itemId
            CpaButton(
                onClick = { if (m != null && i != null) onConfirm(m, i, quantity) },
                enabled = !saving && m != null && i != null,
                modifier = Modifier.testTag("handout_ok"),
            ) { Text(stringResource(R.string.gameday_handout_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
