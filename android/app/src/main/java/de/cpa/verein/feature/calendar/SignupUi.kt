package de.cpa.verein.feature.calendar

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.ui.components.CpaButton
import de.cpa.verein.ui.components.CpaListTile

/**
 * The member's own sign-up on the game detail: "Anmelden", or "Gäste ändern" / "Abmelden", or the
 * reason why nothing can be changed (cancelled, full, closed).
 */
@Composable
fun SignupSection(
    game: GameDto,
    signup: SignupUiState,
    onEdit: () -> Unit,
    onLeave: () -> Unit,
) {
    val mine = game.mySignup
    // The top tile already shows the "Du bist dabei" badge, so this title does not repeat it.
    CpaListTile(
        title = stringResource(if (mine == null) R.string.calendar_not_signed_up else R.string.calendar_your_signup),
        subtitle =
            mine?.let {
                if (it.guests == 0) {
                    stringResource(R.string.calendar_no_guests)
                } else {
                    pluralStringResource(R.plurals.calendar_with_guests, it.guests, it.guests)
                }
            },
        modifier = Modifier.testTag("signup_section"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val reason =
                when {
                    game.cancelled -> R.string.calendar_reason_cancelled
                    !game.signupOpen -> R.string.calendar_reason_closed
                    mine == null && maxGuestsFor(game) < 0 -> R.string.calendar_reason_full
                    else -> null
                }
            if (reason != null) {
                Text(
                    stringResource(reason),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("signup_reason"),
                )
            } else if (mine == null) {
                CpaButton(
                    onClick = onEdit,
                    enabled = !signup.saving,
                    modifier = Modifier.fillMaxWidth().testTag("signup_join"),
                ) {
                    Text(stringResource(R.string.calendar_join))
                }
            } else {
                // Stacked full width: side by side, "Gäste ändern" wraps on a 320dp screen.
                OutlinedButton(
                    onClick = onEdit,
                    enabled = !signup.saving,
                    modifier = Modifier.fillMaxWidth().testTag("signup_edit"),
                ) {
                    Text(stringResource(R.string.calendar_edit_guests), maxLines = 1)
                }
                OutlinedButton(
                    onClick = onLeave,
                    enabled = !signup.saving,
                    modifier = Modifier.fillMaxWidth().testTag("signup_leave"),
                ) {
                    Text(stringResource(R.string.calendar_leave), maxLines = 1)
                }
            }
            signup.error?.let {
                Text(
                    stringResource(it),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag("signup_error"),
                )
            }
        }
    }
}

/**
 * Number of guests (0 to [maxGuests]) for a new or changed sign-up; with [memberName] the Vorstand
 * signs up someone else.
 */
@Composable
fun SignupDialog(
    initialGuests: Int,
    maxGuests: Int,
    isChange: Boolean,
    saving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
    @StringRes error: Int? = null,
    memberName: String? = null,
) {
    var guests by rememberSaveable { mutableIntStateOf(initialGuests.coerceIn(0, maxOf(maxGuests, 0))) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(memberName ?: stringResource(if (isChange) R.string.calendar_edit_guests else R.string.calendar_join))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    memberName?.let { stringResource(R.string.calendar_guests_question_member, it) }
                        ?: stringResource(R.string.calendar_guests_question),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    FilledTonalIconButton(
                        onClick = { guests -= 1 },
                        enabled = guests > 0,
                        modifier = Modifier.testTag("signup_guests_minus"),
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_remove),
                            contentDescription = stringResource(R.string.calendar_guests_minus),
                        )
                    }
                    Text(
                        "$guests",
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.testTag("signup_guests"),
                    )
                    FilledTonalIconButton(
                        onClick = { guests += 1 },
                        enabled = guests < maxGuests,
                        modifier = Modifier.testTag("signup_guests_plus"),
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_add),
                            contentDescription = stringResource(R.string.calendar_guests_plus),
                        )
                    }
                }
                Text(
                    pluralStringResource(
                        if (memberName == null) R.plurals.calendar_places else R.plurals.calendar_places_member,
                        guests + 1,
                        guests + 1,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                error?.let {
                    Text(
                        stringResource(it),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("signup_dialog_error"),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(guests) },
                enabled = !saving,
                modifier = Modifier.testTag("signup_confirm"),
            ) {
                Text(stringResource(if (isChange) R.string.action_save else R.string.calendar_join))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Confirmation before cancelling one's own sign-up. */
@Composable
fun LeaveDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    text: String? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(text ?: stringResource(R.string.calendar_leave_confirm)) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("signup_leave_confirm")) {
                Text(stringResource(R.string.calendar_leave))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.calendar_stay)) } },
    )
}
