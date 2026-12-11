package de.cpa.verein.feature.inventory

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.ItemDto
import de.cpa.verein.ui.components.CpaListTile

/** Vorstand callbacks on the item detail (SPEC-inventory stories 5 and 6). */
data class ItemAdmin(
    val action: ItemActionUiState,
    val onEdit: () -> Unit,
    val onMove: (from: String, to: String, quantity: Int, onDone: () -> Unit) -> Unit,
    val onAdjust: (delta: Int, onDone: () -> Unit) -> Unit,
    val onSetArchived: (Boolean) -> Unit,
    val onDelete: () -> Unit,
    val onClearError: () -> Unit = {},
)

/** Which Vorstand dialog is open on the item detail. */
enum class ItemDialog { MOVE, ADJUST, DELETE }

/** "Umbuchen", "Bestand ändern", "Archivieren" and "Löschen", with the last error below. */
@Composable
fun ItemAdminSection(
    item: ItemDto,
    admin: ItemAdmin,
    onOpen: (ItemDialog) -> Unit,
) {
    val busy = admin.action.saving
    CpaListTile(title = stringResource(R.string.item_admin_title), modifier = Modifier.testTag("item_admin")) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onOpen(ItemDialog.MOVE) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f).testTag("item_move"),
                ) { Text(stringResource(R.string.item_move)) }
                OutlinedButton(
                    onClick = { onOpen(ItemDialog.ADJUST) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f).testTag("item_adjust"),
                ) { Text(stringResource(R.string.item_adjust)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { admin.onSetArchived(!item.archived) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f).testTag("item_archive"),
                ) { Text(stringResource(if (item.archived) R.string.item_unarchive else R.string.item_archive)) }
                TextButton(
                    onClick = { onOpen(ItemDialog.DELETE) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f).testTag("item_delete"),
                ) { Text(stringResource(R.string.time_delete), color = MaterialTheme.colorScheme.error) }
            }
            admin.action.error?.let {
                Text(
                    stringResource(it),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag("item_admin_error"),
                )
            }
        }
    }
}

/** The dialog [dialog] for [item]; closes itself through [onClose] once the action succeeded. */
@Composable
fun ItemAdminDialog(
    dialog: ItemDialog,
    item: ItemDto,
    admin: ItemAdmin,
    onClose: () -> Unit,
) {
    when (dialog) {
        ItemDialog.MOVE -> {
            MoveDialog(item, admin, onClose)
        }

        ItemDialog.ADJUST -> {
            AdjustDialog(item, admin, onClose)
        }

        ItemDialog.DELETE -> {
            AlertDialog(
                onDismissRequest = onClose,
                title = { Text(stringResource(R.string.item_delete_title)) },
                text = { Text(stringResource(R.string.item_delete_text, item.name)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onClose()
                            admin.onDelete()
                        },
                        modifier = Modifier.testTag("item_dialog_confirm"),
                    ) { Text(stringResource(R.string.time_delete)) }
                },
                dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.action_cancel)) } },
            )
        }
    }
}

/** Moves units between "Auf Lager" and "Intern" (e.g. a gun goes for repair, or comes back). */
@Composable
private fun MoveDialog(
    item: ItemDto,
    admin: ItemAdmin,
    onClose: () -> Unit,
) {
    var toInternal by rememberSaveable { mutableStateOf(item.quantities.inStock > 0) }
    var text by rememberSaveable { mutableStateOf("1") }
    val available = if (toInternal) item.quantities.inStock else item.quantities.internal
    val quantity = text.toIntOrNull()?.takeIf { it in 1..available }
    QuantityDialog(
        title = R.string.item_move,
        text = text,
        onText = { text = it },
        hint = stringResource(R.string.item_move_available, available),
        valid = quantity != null,
        admin = admin,
        onClose = onClose,
        onConfirm = {
            val (from, to) = if (toInternal) "in_stock" to "internal" else "internal" to "in_stock"
            admin.onMove(from, to, quantity!!, onClose)
        },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = toInternal,
                onClick = { toInternal = true },
                label = { Text(stringResource(R.string.item_move_to_internal)) },
                modifier = Modifier.testTag("item_move_to_internal"),
            )
            FilterChip(
                selected = !toInternal,
                onClick = { toInternal = false },
                label = { Text(stringResource(R.string.item_move_to_stock)) },
                modifier = Modifier.testTag("item_move_to_stock"),
            )
        }
    }
}

/** Adds bought units to "Auf Lager" or writes units off from it. */
@Composable
private fun AdjustDialog(
    item: ItemDto,
    admin: ItemAdmin,
    onClose: () -> Unit,
) {
    var add by rememberSaveable { mutableStateOf(true) }
    var text by rememberSaveable { mutableStateOf("1") }
    val q = item.quantities
    // Writing off: never below 0 in stock, and at least one unit must remain overall.
    val max = if (add) QUANTITY_MAX - q.inStock else minOf(q.inStock, q.total - 1)
    val quantity = text.toIntOrNull()?.takeIf { it in 1..max }
    QuantityDialog(
        title = R.string.item_adjust,
        text = text,
        onText = { text = it },
        hint =
            if (add) {
                stringResource(R.string.item_adjust_total, q.total + (quantity ?: 0))
            } else {
                stringResource(R.string.item_adjust_max, max)
            },
        valid = quantity != null,
        admin = admin,
        onClose = onClose,
        onConfirm = { admin.onAdjust(if (add) quantity!! else -quantity!!, onClose) },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = add,
                onClick = { add = true },
                label = { Text(stringResource(R.string.item_adjust_add)) },
                modifier = Modifier.testTag("item_adjust_add"),
            )
            FilterChip(
                selected = !add,
                onClick = { add = false },
                label = { Text(stringResource(R.string.item_adjust_remove)) },
                modifier = Modifier.testTag("item_adjust_remove"),
            )
        }
    }
}

@Composable
private fun QuantityDialog(
    @StringRes title: Int,
    text: String,
    onText: (String) -> Unit,
    hint: String,
    valid: Boolean,
    admin: ItemAdmin,
    onClose: () -> Unit,
    onConfirm: () -> Unit,
    options: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                options()
                OutlinedTextField(
                    value = text,
                    onValueChange = { onText(it.filter(Char::isDigit).take(4)) },
                    label = { Text(stringResource(R.string.item_quantity)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("item_dialog_quantity"),
                )
                Text(hint, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("item_dialog_hint"))
                admin.action.error?.let {
                    Text(
                        stringResource(it),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("item_dialog_error"),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = valid && !admin.action.saving,
                modifier = Modifier.testTag("item_dialog_confirm"),
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.action_cancel)) } },
    )
}
