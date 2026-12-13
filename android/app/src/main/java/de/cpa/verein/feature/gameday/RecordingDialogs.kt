package de.cpa.verein.feature.gameday

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.BorrowerItemDto
import de.cpa.verein.core.network.BorrowerLendingDto
import de.cpa.verein.core.network.GameDayDto
import de.cpa.verein.ui.components.CpaButton

/** Which recording dialogs are open; the borrower dialog can stay open below the others. */
@Stable
class RecordingDialogState {
    var borrower by mutableStateOf<String?>(null)
    var handOut by mutableStateOf<HandOutDraft?>(null)
    var returning by mutableStateOf<Pair<BorrowerItemDto, BorrowerLendingDto>?>(null)

    val anyOpen: Boolean get() = borrower != null || handOut != null || returning != null
}

@Composable
internal fun RecordingDialogs(
    day: GameDayDto,
    action: GameDayActionState,
    recording: GameDayRecording,
    dialogs: RecordingDialogState,
    onClearError: () -> Unit,
) {
    val borrower = day.borrowers.orEmpty().firstOrNull { it.memberId == dialogs.borrower }
    if (borrower != null) {
        BorrowerDialog(
            borrower = borrower,
            saving = action.saving,
            error = action.error.takeIf { dialogs.handOut == null && dialogs.returning == null },
            callbacks =
                BorrowerCallbacks(
                    onHandOut = { draft ->
                        onClearError()
                        if (draft.itemId == null) recording.onLoadItems()
                        dialogs.handOut = draft
                    },
                    onReturn = { line, lending ->
                        onClearError()
                        dialogs.returning = line to lending
                    },
                    onUndo = { recording.onUndo(it.id) },
                    onPaid = { itemId, paid -> recording.onPaid(borrower.memberId, itemId, paid) },
                    onGamePaid = { paid -> recording.onGamePaid(borrower.memberId, paid) },
                ),
            onDismiss = { dialogs.borrower = null },
        )
    }
    dialogs.handOut?.let { draft ->
        HandOutDialog(
            draft = draft,
            members = day.signedUp.orEmpty(),
            items = recording.items,
            saving = action.saving,
            error = action.error,
            onDismiss = { dialogs.handOut = null },
            onConfirm = { memberId, itemId, quantity ->
                recording.onHandOut(memberId, itemId, quantity) { dialogs.handOut = null }
            },
        )
    }
    dialogs.returning?.let { (line, lending) ->
        ReturnDialog(
            itemName = line.name,
            quantity = lending.quantity,
            saving = action.saving,
            error = action.error,
            onDismiss = { dialogs.returning = null },
            onConfirm = { back -> recording.onReturn(lending.id, back) { dialogs.returning = null } },
        )
    }
}

/** "Spieltag abschließen": only when nothing is out any more, after a confirmation. */
@Composable
internal fun CloseSection(
    day: GameDayDto,
    saving: Boolean,
    onClose: (onDone: () -> Unit) -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val out = day.borrowers.orEmpty().sumOf { it.stillOut }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        CpaButton(
            onClick = { confirming = true },
            enabled = out == 0 && !saving,
            modifier = Modifier.fillMaxWidth().testTag("gameday_close"),
        ) { Text(stringResource(R.string.gameday_close)) }
        if (out > 0) {
            Text(
                stringResource(R.string.gameday_close_blocked, out),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("gameday_close_hint"),
            )
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            modifier = Modifier.testTag("close_dialog"),
            title = { Text(stringResource(R.string.gameday_close)) },
            text = { Text(stringResource(R.string.gameday_close_text)) },
            confirmButton = {
                CpaButton(
                    onClick = { onClose { confirming = false } },
                    enabled = !saving,
                    modifier = Modifier.testTag("close_ok"),
                ) { Text(stringResource(R.string.gameday_close)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
