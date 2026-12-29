package de.cpa.verein.feature.members

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.MemberDto

/** Who can be "Angeworben von" for [memberId]: non-guests other than the member, by name. */
fun recruiterCandidates(
    members: List<MemberDto>,
    memberId: String?,
): List<MemberDto> = members.filter { ROLE_GAST !in it.roles && it.id != memberId }.sortedBy { it.displayName }

/** Name of the member's recruiter, or null (none set, or no longer in the list). */
fun recruiterName(
    member: MemberDto,
    members: List<MemberDto>,
): String? = member.recruitedBy?.let { id -> members.firstOrNull { it.id == id }?.displayName }

/** "Angeworben von: Anna" button with a dropdown of [candidates] and "Niemand" (SPEC-token-points). */
@Composable
fun RecruiterPicker(
    selected: String?,
    candidates: List<MemberDto>,
    onPick: (String?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val name = candidates.firstOrNull { it.id == selected }?.displayName ?: stringResource(R.string.recruiter_none)
    Box {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth().testTag("recruiter_picker"),
        ) { Text(stringResource(R.string.recruiter_label, name)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.recruiter_none)) },
                onClick = {
                    onPick(null)
                    open = false
                },
                modifier = Modifier.testTag("recruiter_none"),
            )
            candidates.forEach { candidate ->
                DropdownMenuItem(
                    text = { Text(candidate.displayName) },
                    onClick = {
                        onPick(candidate.id)
                        open = false
                    },
                    modifier = Modifier.testTag("recruiter_${candidate.id}"),
                )
            }
        }
    }
}

/** Changes "Angeworben von" of an existing member; the recruiting points move with it. */
@Composable
fun RecruiterDialog(
    member: MemberDto,
    members: List<MemberDto>,
    onDismiss: () -> Unit,
    onSave: (String?) -> Unit,
) {
    var selected by remember { mutableStateOf(member.recruitedBy) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.recruiter_title, member.displayName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.recruiter_hint),
                    style = MaterialTheme.typography.bodySmall,
                )
                RecruiterPicker(selected, recruiterCandidates(members, member.id)) { selected = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(selected) }, modifier = Modifier.testTag("recruiter_save")) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
