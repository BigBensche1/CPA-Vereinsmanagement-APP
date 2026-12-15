package de.cpa.verein.feature.calendar

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.GameRolesDto
import de.cpa.verein.core.network.PickerMemberDto
import de.cpa.verein.core.network.RoleHolderDto
import de.cpa.verein.ui.components.CpaListTile

/** The three jobs per game (SPEC-game-roles), in display order, with their API key. */
enum class GameRole(
    val key: String,
    @param:StringRes val label: Int,
) {
    ORGA("orga", R.string.roles_orga),
    LEITUNG("leitung", R.string.roles_leitung),
    AUFBAU("aufbau", R.string.roles_aufbau),
}

fun GameRolesDto.holders(role: GameRole): List<RoleHolderDto> =
    when (role) {
        GameRole.ORGA -> orga
        GameRole.LEITUNG -> leitung
        GameRole.AUFBAU -> aufbau
    }

/** A role change in progress and the members for the picker (null until loaded). */
data class RolesUiState(
    val members: List<PickerMemberDto>? = null,
    val saving: Boolean = false,
    @param:StringRes val error: Int? = null,
)

/** What the game detail needs to show and edit the roles. */
data class RolesUi(
    val state: RolesUiState,
    val onLoadMembers: () -> Unit,
    val onSave: (role: GameRole, memberIds: List<String>, onDone: () -> Unit) -> Unit,
    val onClearError: () -> Unit,
    /** Guests see the helpers but can't change them (no `calendar.help`, SPEC-guest-role). */
    val canEdit: Boolean = true,
)

/** "Helfer" tile: one row per job with the names or "Keiner"; rows open the picker when [onEdit] is set. */
@Composable
fun HelferTile(
    roles: GameRolesDto,
    onEdit: ((GameRole) -> Unit)?,
) {
    CpaListTile(
        title = stringResource(R.string.roles_title),
        modifier = Modifier.testTag("roles_tile"),
        subtitle = if (onEdit == null) stringResource(R.string.roles_locked) else null,
    ) {
        Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            GameRole.entries.forEach { role ->
                val names = roles.holders(role).joinToString(", ") { it.name }
                val rowModifier =
                    Modifier
                        .fillMaxWidth()
                        .testTag("roles_row_${role.key}")
                        .let { m -> if (onEdit != null) m.clickable { onEdit(role) } else m }
                        .padding(vertical = 6.dp)
                Row(rowModifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(role.label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(0.35f),
                    )
                    Text(
                        names.ifEmpty { stringResource(R.string.roles_open) },
                        style = MaterialTheme.typography.bodyMedium,
                        color =
                            if (names.isEmpty()) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        modifier = Modifier.weight(0.65f).testTag("roles_names_${role.key}"),
                    )
                }
            }
        }
    }
}

/** Checkbox list of all active members for one job; starts with the current holders ticked. */
@Composable
fun RolePickerDialog(
    role: GameRole,
    current: List<RoleHolderDto>,
    state: RolesUiState,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit,
) {
    var picked by rememberSaveable(role) { mutableStateOf(current.map { it.memberId }) }
    val members = state.members
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.roles_pick_title, stringResource(role.label))) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (members == null) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else {
                    LazyColumn(Modifier.heightIn(max = 360.dp).testTag("roles_picker")) {
                        items(members, key = { it.id }) { member ->
                            val checked = member.id in picked
                            val toggle = { picked = if (checked) picked - member.id else picked + member.id }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = toggle)
                                    .testTag("roles_pick_${member.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = checked, onCheckedChange = { toggle() })
                                Text(member.name, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
                state.error?.let {
                    Text(
                        stringResource(it),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("roles_error"),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(picked) },
                enabled = members != null && !state.saving,
                modifier = Modifier.testTag("roles_save"),
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@StringRes
fun rolesError(code: String?): Int =
    when (code) {
        "GAME_DAY_CLOSED" -> R.string.roles_error_closed
        "INVALID_MEMBERS" -> R.string.roles_error_members
        else -> signupError(code)
    }
