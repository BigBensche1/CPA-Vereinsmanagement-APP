package de.cpa.verein.feature.gameday

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.BorrowerDto
import de.cpa.verein.core.network.BorrowerItemDto
import de.cpa.verein.core.network.BorrowerLendingDto
import de.cpa.verein.feature.inventory.formatEuro
import de.cpa.verein.ui.components.CpaAction
import de.cpa.verein.ui.components.CpaActionMenu
import de.cpa.verein.ui.components.CpaConfirm

/** What a tap in the borrower dialog asks for. */
data class BorrowerCallbacks(
    val onHandOut: (HandOutDraft) -> Unit,
    val onReturn: (BorrowerItemDto, BorrowerLendingDto) -> Unit,
    val onUndo: (BorrowerLendingDto) -> Unit,
    val onPaid: (Boolean) -> Unit,
)

/**
 * One borrower on the game day: per item hand out the rest of the reservation, take open hand-outs
 * back or undo them (⋮), add extra gear, and tick "bezahlt".
 */
@Composable
fun BorrowerDialog(
    borrower: BorrowerDto,
    saving: Boolean,
    @StringRes error: Int?,
    callbacks: BorrowerCallbacks,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("borrower_dialog"),
        title = { Text(borrower.displayName) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                borrower.items.forEach { line ->
                    ItemSection(borrower, line, saving, callbacks)
                    HorizontalDivider()
                }
                OutlinedButton(
                    onClick = { callbacks.onHandOut(HandOutDraft(memberId = borrower.memberId)) },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth().testTag("borrower_extra"),
                ) { Text(stringResource(R.string.gameday_extra)) }
                PaidRow(borrower, saving, callbacks.onPaid)
                if (error != null) {
                    Text(
                        stringResource(error),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("borrower_error"),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("borrower_done")) {
                Text(stringResource(R.string.gameday_done))
            }
        },
    )
}

@Composable
private fun ItemSection(
    borrower: BorrowerDto,
    line: BorrowerItemDto,
    saving: Boolean,
    callbacks: BorrowerCallbacks,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("${line.itemNo} · ${line.name}", style = MaterialTheme.typography.titleSmall)
        val rest = line.reserved - line.handedOut
        if (rest > 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.gameday_reserved_rest, rest), modifier = Modifier.weight(1f))
                TextButton(
                    onClick = {
                        callbacks.onHandOut(
                            HandOutDraft(borrower.memberId, line.itemId, line.name, quantity = rest, max = rest),
                        )
                    },
                    enabled = !saving,
                    modifier = Modifier.testTag("handout_${borrower.memberId}_${line.itemId}"),
                ) { Text(stringResource(R.string.gameday_handout_ok)) }
            }
        }
        line.lendings.forEach { lending -> LendingRow(line, lending, saving, callbacks) }
    }
}

@Composable
private fun LendingRow(
    line: BorrowerItemDto,
    lending: BorrowerLendingDto,
    saving: Boolean,
    callbacks: BorrowerCallbacks,
) {
    val back = lending.returned
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (back != null) {
            Text(
                stringResource(R.string.gameday_returned, back.returned, back.repair, back.lost),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).testTag("lending_back_${lending.id}"),
            )
        } else {
            Text(stringResource(R.string.gameday_lent, lending.quantity), modifier = Modifier.weight(1f))
            TextButton(
                onClick = { callbacks.onReturn(line, lending) },
                enabled = !saving,
                modifier = Modifier.testTag("return_${lending.id}"),
            ) { Text(stringResource(R.string.gameday_return_ok)) }
            CpaActionMenu(
                listOf(
                    CpaAction(
                        label = stringResource(R.string.gameday_undo),
                        tag = "undo_${lending.id}",
                        destructive = true,
                        confirm =
                            CpaConfirm(
                                stringResource(R.string.gameday_undo),
                                stringResource(R.string.gameday_undo_text, lending.quantity, line.name),
                                stringResource(R.string.gameday_undo),
                            ),
                        onClick = { callbacks.onUndo(lending) },
                    ),
                ),
                enabled = !saving,
                tag = "lending_menu_${lending.id}",
            )
        }
    }
}

@Composable
private fun PaidRow(
    borrower: BorrowerDto,
    saving: Boolean,
    onPaid: (Boolean) -> Unit,
) {
    val anyHandedOut = borrower.items.any { it.handedOut > 0 }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            checked = borrower.paid != null,
            onCheckedChange = onPaid,
            enabled = !saving && (anyHandedOut || borrower.paid != null),
            modifier = Modifier.testTag("paid_${borrower.memberId}"),
        )
        Text(
            if (borrower.feeCents == 0) {
                stringResource(R.string.gameday_paid_free)
            } else {
                stringResource(R.string.gameday_paid, formatEuro(borrower.paid?.amountCents ?: borrower.feeCents))
            },
        )
    }
}
