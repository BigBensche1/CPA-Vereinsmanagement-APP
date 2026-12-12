package de.cpa.verein.feature.inventory

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import de.cpa.verein.R
import de.cpa.verein.ui.components.CpaButton

/**
 * Asked before the picker opens (SPEC-game-day, "reservation confirmation"): the lending fee is paid
 * on game day, and a reservation that is no longer wanted must be cancelled before [deadline]
 * ("FR 11.12.2026, 18:00 Uhr"), or before the game starts when there is no deadline.
 */
@Composable
fun ReserveConfirmDialog(
    deadline: String?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val cancelUntil =
        if (deadline != null) {
            stringResource(R.string.reservation_confirm_until, deadline)
        } else {
            stringResource(R.string.reservation_confirm_until_start)
        }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("reserve_confirm_dialog"),
        title = { Text(stringResource(R.string.reservation_confirm_title)) },
        text = {
            Text(
                stringResource(R.string.reservation_confirm_text, cancelUntil),
                modifier = Modifier.testTag("reserve_confirm_text"),
            )
        },
        confirmButton = {
            CpaButton(onClick = onConfirm, modifier = Modifier.testTag("reserve_confirm_ok")) {
                Text(stringResource(R.string.reservation_confirm_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("reserve_confirm_cancel")) {
                Text(stringResource(R.string.reservation_confirm_cancel))
            }
        },
    )
}
