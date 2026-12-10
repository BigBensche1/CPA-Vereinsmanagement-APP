package de.cpa.verein.feature.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.core.network.MemberDto
import de.cpa.verein.core.network.SignupDto
import de.cpa.verein.ui.components.CpaListTile

/**
 * Vorstand only (SPEC-calendar, decision 4): sign up, change or remove other members, also after
 * the deadline. [members] is null until [onLoadMembers] fetched them for the picker.
 */
class SignupAdmin(
    val members: List<MemberDto>?,
    val onLoadMembers: () -> Unit,
    val onSignUp: (memberId: String, guests: Int, onDone: () -> Unit) -> Unit,
    val onRemove: (memberId: String) -> Unit,
)

/** The name list below the game details: a summary, one tile per sign-up and "Mitglied anmelden". */
fun LazyListScope.signupList(
    game: GameDto,
    signups: List<SignupDto>,
    onAdd: () -> Unit,
    onEdit: (SignupDto) -> Unit,
    onRemove: (SignupDto) -> Unit,
) {
    item(key = "signups_header") {
        val guests = signups.sumOf { it.guests }
        CpaListTile(
            title = stringResource(R.string.signups_title),
            subtitle =
                if (signups.isEmpty()) {
                    stringResource(R.string.signups_none)
                } else {
                    stringResource(R.string.signups_summary, signups.size, guests, signups.size + guests)
                },
            modifier = Modifier.testTag("signups_header"),
        ) {
            if (!game.cancelled) {
                OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth().testTag("signups_add_member")) {
                    Text(stringResource(R.string.signups_add_member))
                }
            }
        }
    }
    items(signups, key = { "signup_${it.memberId}" }) { signup ->
        CpaListTile(
            title = signup.displayName,
            subtitle = if (signup.guests > 0) stringResource(R.string.signups_guests, signup.guests) else null,
            modifier = Modifier.testTag("signup_${signup.memberId}"),
            trailing = {
                if (!game.cancelled) {
                    IconButton(
                        onClick = { onEdit(signup) },
                        modifier = Modifier.testTag("signup_edit_${signup.memberId}"),
                    ) {
                        Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.signups_edit))
                    }
                }
                IconButton(
                    onClick = { onRemove(signup) },
                    modifier = Modifier.testTag("signup_remove_${signup.memberId}"),
                ) {
                    Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.signups_remove))
                }
            },
        )
    }
}

/** Active members who are not signed up yet, A–Z. */
fun pickableMembers(
    members: List<MemberDto>,
    signups: List<SignupDto>,
): List<MemberDto> {
    val signedUp = signups.map { it.memberId }.toSet()
    return members
        .filter { it.status == "active" && it.id !in signedUp }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayName })
}

@Composable
fun MemberPickerDialog(
    members: List<MemberDto>?,
    onDismiss: () -> Unit,
    onPick: (MemberDto) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.signups_pick_member)) },
        text = {
            when {
                members == null -> {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }

                members.isEmpty() -> {
                    Text(stringResource(R.string.signups_all_signed_up))
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp).testTag("member_picker"),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(members, key = { it.id }) { member ->
                            TextButton(
                                onClick = { onPick(member) },
                                modifier = Modifier.fillMaxWidth().testTag("member_pick_${member.id}"),
                            ) {
                                Text(
                                    member.displayName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
