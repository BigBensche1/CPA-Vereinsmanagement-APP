package de.cpa.verein.feature.members

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.MemberDto
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChip
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

private val EXTRA_ROLES = listOf("KASSENWART" to R.string.role_kassenwart, "VORSTAND" to R.string.role_vorstand)

@Composable
fun MembersScreen(
    onBack: () -> Unit,
    tokens: TokenChipState?,
    onOpenTokens: ((MemberDto) -> Unit)? = null,
    viewModel: MembersViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    MembersContent(
        state = state,
        onBack = onBack,
        onInvite = viewModel::invite,
        onSetRoles = viewModel::setRoles,
        onSetActive = viewModel::setActive,
        onResetCode = viewModel::createResetCode,
        onDismissCode = viewModel::dismissCode,
        tokens = tokens,
        onOpenTokens = onOpenTokens,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MembersContent(
    state: MembersUiState,
    onBack: () -> Unit,
    onInvite: (email: String, name: String, roles: Set<String>) -> Boolean,
    onSetRoles: (MemberDto, Set<String>) -> Unit,
    onSetActive: (MemberDto, Boolean) -> Unit,
    onResetCode: (MemberDto) -> Unit,
    onDismissCode: () -> Unit,
    tokens: TokenChipState? = null,
    onOpenTokens: ((MemberDto) -> Unit)? = null,
) {
    var inviting by remember { mutableStateOf(false) }
    var editingRoles by remember { mutableStateOf<MemberDto?>(null) }

    CpaScaffold(
        title = stringResource(R.string.members_title),
        tokens = tokens,
        onBack = onBack,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { inviting = true },
                modifier = Modifier.testTag("members_invite"),
            ) { Text(stringResource(R.string.members_invite)) }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.busy || (state.loading && state.members.isNotEmpty())) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            state.error?.let {
                Text(
                    stringResource(it),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(CpaDimens.ScreenPadding).testTag("members_error"),
                )
            }
            if (state.loading && state.members.isEmpty()) LoadingState()
            LazyColumn(
                contentPadding = PaddingValues(CpaDimens.ScreenPadding),
                verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
            ) {
                items(state.members, key = { it.id }) { member ->
                    MemberTile(
                        member = member,
                        enabled = !state.busy,
                        onEditRoles = { editingRoles = member },
                        onSetActive = { onSetActive(member, it) },
                        onResetCode = { onResetCode(member) },
                        tokenBalance = state.tokenBalances?.get(member.id),
                        onOpenTokens = onOpenTokens?.let { open -> { open(member) } },
                    )
                }
            }
        }
    }

    if (inviting) {
        InviteDialog(
            onDismiss = { inviting = false },
            onInvite = { email, name, roles -> if (onInvite(email, name, roles)) inviting = false },
        )
    }
    editingRoles?.let { member ->
        RolesDialog(
            member = member,
            onDismiss = { editingRoles = null },
            onSave = { roles ->
                onSetRoles(member, roles)
                editingRoles = null
            },
        )
    }
    state.shownCode?.let { CodeDialog(it, onDismissCode) }
}

@Composable
private fun MemberTile(
    member: MemberDto,
    enabled: Boolean,
    onEditRoles: () -> Unit,
    onSetActive: (Boolean) -> Unit,
    onResetCode: () -> Unit,
    tokenBalance: Int? = null,
    onOpenTokens: (() -> Unit)? = null,
) {
    CpaListTile(
        title = member.displayName,
        subtitle = member.email,
        modifier = Modifier.testTag("member_${member.email}"),
        trailing = {
            // The member's CPA Token balance; tapping opens their tokens (bookings) for the Vorstand.
            if (tokenBalance != null) {
                Box(Modifier.testTag("member_tokens_${member.id}")) { TokenChip(tokenBalance, onOpenTokens) }
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                listOf(roleNames(member.roles), statusName(member.status)).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onEditRoles, enabled = enabled) { Text(stringResource(R.string.members_roles)) }
                if (member.status != "deactivated") {
                    TextButton(onClick = onResetCode, enabled = enabled) {
                        Text(stringResource(R.string.members_reset_code))
                    }
                    TextButton(onClick = { onSetActive(false) }, enabled = enabled) {
                        Text(stringResource(R.string.members_deactivate))
                    }
                } else {
                    TextButton(onClick = { onSetActive(true) }, enabled = enabled) {
                        Text(stringResource(R.string.members_activate))
                    }
                }
            }
        }
    }
}

@Composable
private fun roleNames(roles: List<String>): String =
    roles
        .sortedBy { listOf("MITGLIED", "KASSENWART", "VORSTAND").indexOf(it) }
        .map {
            when (it) {
                "VORSTAND" -> stringResource(R.string.role_vorstand)
                "KASSENWART" -> stringResource(R.string.role_kassenwart)
                else -> stringResource(R.string.role_mitglied)
            }
        }.joinToString(", ")

@Composable
private fun statusName(status: String): String =
    when (status) {
        "active" -> stringResource(R.string.status_active)
        "invited" -> stringResource(R.string.status_invited)
        else -> stringResource(R.string.status_deactivated)
    }

@Composable
private fun RoleCheckboxes(
    selected: Set<String>,
    onChange: (Set<String>) -> Unit,
) {
    EXTRA_ROLES.forEach { (role, label) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = role in selected,
                onCheckedChange = { onChange(if (it) selected + role else selected - role) },
                modifier = Modifier.testTag("role_$role"),
            )
            Text(stringResource(label))
        }
    }
}

@Composable
private fun InviteDialog(
    onDismiss: () -> Unit,
    onInvite: (String, String, Set<String>) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var roles by remember { mutableStateOf(emptySet<String>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.members_invite)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.field_name)) },
                    singleLine = true,
                    modifier = Modifier.testTag("invite_name"),
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text(stringResource(R.string.field_email)) },
                    singleLine = true,
                    modifier = Modifier.testTag("invite_email"),
                )
                Text(stringResource(R.string.members_extra_roles))
                RoleCheckboxes(roles) { roles = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { onInvite(email, name, roles) }, modifier = Modifier.testTag("invite_submit")) {
                Text(stringResource(R.string.members_create_invite))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun RolesDialog(
    member: MemberDto,
    onDismiss: () -> Unit,
    onSave: (Set<String>) -> Unit,
) {
    var roles by remember { mutableStateOf(member.roles.filter { it != "MITGLIED" }.toSet()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.members_roles_of, member.displayName)) },
        text = { Column { RoleCheckboxes(roles) { roles = it } } },
        confirmButton = {
            TextButton(onClick = { onSave(roles) }, modifier = Modifier.testTag("roles_save")) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun CodeDialog(
    shown: ShownCode,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val shareText =
        stringResource(
            if (shown.isReset) R.string.members_share_reset else R.string.members_share_invite,
            shown.code,
        )
    val shareTitle = stringResource(R.string.members_share)
    AlertDialog(
        onDismissRequest = {},
        title = {
            Text(
                stringResource(
                    if (shown.isReset) R.string.members_reset_for else R.string.members_invite_for,
                    shown.memberName,
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    shown.code,
                    style = MaterialTheme.typography.displaySmall,
                    modifier = Modifier.testTag("shown_code"),
                )
                Text(stringResource(R.string.members_code_once))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText)
                context.startActivity(Intent.createChooser(send, shareTitle))
            }) { Text(shareTitle) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("code_done")) {
                Text(stringResource(R.string.action_done))
            }
        },
    )
}
