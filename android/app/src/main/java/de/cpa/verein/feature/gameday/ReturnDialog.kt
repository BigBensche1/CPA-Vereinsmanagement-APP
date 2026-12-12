package de.cpa.verein.feature.gameday

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.ReturnRequest
import de.cpa.verein.ui.components.CpaButton

/**
 * Takes a hand-out back (SPEC-game-day): Zurück (default: all), Reparatur (→ Intern), Verloren.
 * The three must add up to [quantity]; the dialog checks before sending.
 */
@Composable
fun ReturnDialog(
    itemName: String,
    quantity: Int,
    saving: Boolean,
    @StringRes error: Int?,
    onDismiss: () -> Unit,
    onConfirm: (ReturnRequest) -> Unit,
) {
    var returned by rememberSaveable { mutableIntStateOf(quantity) }
    var repair by rememberSaveable { mutableIntStateOf(0) }
    var lost by rememberSaveable { mutableIntStateOf(0) }
    val sumOk = returned + repair + lost == quantity
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("return_dialog"),
        title = { Text(stringResource(R.string.gameday_return_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.gameday_return_text, quantity, itemName),
                    style = MaterialTheme.typography.bodyMedium,
                )
                CountRow(R.string.gameday_return_back, returned, quantity, "return_back") { returned = it }
                CountRow(R.string.gameday_return_repair, repair, quantity, "return_repair") { repair = it }
                CountRow(R.string.gameday_return_lost, lost, quantity, "return_lost") { lost = it }
                if (!sumOk) {
                    Text(
                        stringResource(R.string.gameday_return_sum_hint, quantity),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("return_sum_hint"),
                    )
                }
                if (error != null) {
                    Text(
                        stringResource(error),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("return_error"),
                    )
                }
            }
        },
        confirmButton = {
            CpaButton(
                onClick = { onConfirm(ReturnRequest(returned, repair, lost)) },
                enabled = sumOk && !saving,
                modifier = Modifier.testTag("return_ok"),
            ) { Text(stringResource(R.string.gameday_return_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Label with − count + between 0 and [max]. */
@Composable
private fun CountRow(
    @StringRes label: Int,
    value: Int,
    max: Int,
    tag: String,
    onChange: (Int) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(label), modifier = Modifier.weight(1f))
        FilledTonalIconButton(
            onClick = { onChange(value - 1) },
            enabled = value > 0,
            modifier = Modifier.testTag("${tag}_minus"),
        ) { Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.reservation_less)) }
        Text("$value", style = MaterialTheme.typography.titleLarge, modifier = Modifier.testTag("${tag}_value"))
        FilledTonalIconButton(
            onClick = { onChange(value + 1) },
            enabled = value < max,
            modifier = Modifier.testTag("${tag}_plus"),
        ) { Icon(painterResource(R.drawable.ic_add), stringResource(R.string.reservation_more)) }
    }
}
