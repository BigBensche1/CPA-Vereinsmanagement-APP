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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.GuestCodeDto
import de.cpa.verein.core.network.MemberDto
import de.cpa.verein.ui.components.CpaAction
import de.cpa.verein.ui.components.CpaActionMenu
import de.cpa.verein.ui.components.CpaConfirm
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChip
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

private val EXTRA_ROLES =
    listOf(
        "KASSENWART" to R.string.role_kassenwart,
        "VORSTAND" to R.string.role_vorstand,
        ROLE_GAST to R.string.role_gast,
    )

/** List filter: everyone, members only, guests only (SPEC-guest-role story 7). */
enum class MemberFilter { ALL, MEMBERS, GUESTS }

private fun MemberDto.isGuest() = ROLE_GAST in roles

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
        onSetRecruiter = viewModel::setRecruiter,
        onSetActive = viewModel::setActive,
        onResetCode = viewModel::createResetCode,
        onDismissCode = viewModel::dismissCode,
        onDismissError = viewModel::dismissError,
        tokens = tokens,
        onOpenTokens = onOpenTokens,
        guestCodes =
            GuestCodeActions(
                onOpen = viewModel::loadGuestCodes,
                onCreate = viewModel::createGuestCode,
                onRevoke = viewModel::revokeGuestCode,
                onDismissNew = viewModel::dismissGuestCode,
                onClose = viewModel::closeGuestCodes,
            ),
    )
}

/** What the Gast-Codes dialog can do; null hides the menu entry. */
class GuestCodeActions(
    val onOpen: () -> Unit,
    val onCreate: (maxUses: Int, days: Int) -> Boolean,
    val onRevoke: (GuestCodeDto) -> Unit,
    val onDismissNew: () -> Unit,
    val onClose: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MembersContent(
    state: MembersUiState,
    onBack: () -> Unit,
    onInvite: (email: String, name: String, roles: Set<String>, recruitedBy: String?) -> Boolean,
    onSetRoles: (MemberDto, Set<String>) -> Unit,
    onSetActive: (MemberDto, Boolean) -> Unit,
    onResetCode: (MemberDto) -> Unit,
    onDismissCode: () -> Unit,
    onDismissError: () -> Unit = {},
    tokens: TokenChipState? = null,
    onOpenTokens: ((MemberDto) -> Unit)? = null,
    guestCodes: GuestCodeActions? = null,
    onSetRecruiter: (MemberDto, String?) -> Unit = { _, _ -> },
) {
    // A wrong invite or guest-code input is shown inside the open dialog; other errors go to the snackbar.
    val inviteError = state.error == R.string.members_error_invite_input
    val guestCodeError = state.error == R.string.guest_codes_error_input
    var inviting by remember { mutableStateOf(false) }
    var editingRoles by remember { mutableStateOf<MemberDto?>(null) }
    var editingRecruiter by remember { mutableStateOf<MemberDto?>(null) }
    var showingCodes by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(MemberFilter.ALL) }
    val shown =
        when (filter) {
            MemberFilter.ALL -> state.members
            MemberFilter.MEMBERS -> state.members.filterNot { it.isGuest() }
            MemberFilter.GUESTS -> state.members.filter { it.isGuest() }
        }

    CpaScaffold(
        title = stringResource(R.string.members_title),
        tokens = tokens,
        onBack = onBack,
        message = state.error?.takeUnless { inviteError || guestCodeError }?.let { stringResource(it) },
        onMessageShown = onDismissError,
        actions = {
            if (guestCodes != null) {
                CpaActionMenu(
                    listOf(
                        CpaAction(stringResource(R.string.guest_codes_title), "members_guest_codes") {
                            showingCodes = true
                            guestCodes.onOpen()
                        },
                    ),
                    tag = "members_menu",
                )
            }
        },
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
            if (state.loading && state.members.isEmpty()) LoadingState()
            LazyColumn(
                contentPadding =
                    PaddingValues(
                        start = CpaDimens.ScreenPadding,
                        top = CpaDimens.ScreenPadding,
                        end = CpaDimens.ScreenPadding,
                        bottom = CpaDimens.FabClearance,
                    ),
                verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
            ) {
                if (state.members.any { it.isGuest() }) {
                    item(key = "filter") { FilterChips(filter) { filter = it } }
                }
                items(shown, key = { it.id }) { member ->
                    MemberTile(
                        member = member,
                        enabled = !state.busy,
                        onEditRoles = { editingRoles = member },
                        onEditRecruiter = { editingRecruiter = member },
                        recruiter = recruiterName(member, state.members),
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
            candidates = recruiterCandidates(state.members, null),
            error = if (inviteError) stringResource(R.string.members_error_invite_input) else null,
            onDismiss = {
                inviting = false
                if (inviteError) onDismissError()
            },
            onInvite = { email, name, roles, recruiter ->
                if (onInvite(email, name, roles, recruiter)) inviting = false
            },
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
    editingRecruiter?.let { member ->
        RecruiterDialog(
            member = member,
            members = state.members,
            onDismiss = { editingRecruiter = null },
            onSave = { recruiter ->
                onSetRecruiter(member, recruiter)
                editingRecruiter = null
            },
        )
    }
    state.shownCode?.let { CodeDialog(it, onDismissCode) }
    if (showingCodes && guestCodes != null) {
        GuestCodesDialog(
            codes = state.guestCodes,
            busy = state.busy,
            error = if (guestCodeError) stringResource(R.string.guest_codes_error_input) else null,
            onCreate = guestCodes.onCreate,
            onRevoke = guestCodes.onRevoke,
            onDismiss = {
                showingCodes = false
                if (guestCodeError) onDismissError()
                guestCodes.onClose()
            },
        )
    }
    state.newGuestCode?.let { NewGuestCodeDialog(it, onDismiss = guestCodes?.onDismissNew ?: {}) }
}

@Composable
private fun FilterChips(
    selected: MemberFilter,
    onSelect: (MemberFilter) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap)) {
        items(MemberFilter.entries.toList(), key = { it.name }) { option ->
            FilterChip(
                selected = selected == option,
                onClick = { onSelect(option) },
                label = {
                    Text(
                        stringResource(
                            when (option) {
                                MemberFilter.ALL -> R.string.members_filter_all
                                MemberFilter.MEMBERS -> R.string.members_filter_members
                                MemberFilter.GUESTS -> R.string.members_filter_guests
                            },
                        ),
                    )
                },
                modifier = Modifier.testTag("members_filter_${option.name.lowercase()}"),
            )
        }
    }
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
    onEditRecruiter: () -> Unit = {},
    recruiter: String? = null,
) {
    val actions = memberActions(member, onEditRoles, onSetActive, onResetCode, onEditRecruiter)
    CpaListTile(
        title = member.displayName,
        modifier = Modifier.testTag("member_${member.email}"),
        trailing = {
            // The member's CPA Token balance; tapping opens their tokens (bookings) for the Vorstand.
            if (tokenBalance != null) {
                Box(Modifier.testTag("member_tokens_${member.id}")) { TokenChip(tokenBalance, onOpenTokens) }
            }
            CpaActionMenu(actions, enabled = enabled, tag = "member_actions_${member.id}")
        },
    ) {
        // One line each, so the tile stays compact on narrow phones (SPEC-ui-polish B).
        Text(
            member.email,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            listOf(roleNames(member.roles), statusName(member.status)).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (recruiter != null) {
            Text(
                stringResource(R.string.recruiter_by, recruiter),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("member_recruiter_${member.id}"),
            )
        }
    }
}

/** Rollen, Reset-Code and Deaktivieren/Aktivieren live in the ⋮ menu (SPEC-ui-polish B/C). */
@Composable
private fun memberActions(
    member: MemberDto,
    onEditRoles: () -> Unit,
    onSetActive: (Boolean) -> Unit,
    onResetCode: () -> Unit,
    onEditRecruiter: () -> Unit,
): List<CpaAction> {
    val roles = CpaAction(stringResource(R.string.members_roles), "member_roles", onClick = onEditRoles)
    // Guests can't be "angeworben" (SPEC-token-points).
    val recruiter =
        CpaAction(stringResource(R.string.recruiter_action), "member_recruiter", onClick = onEditRecruiter)
            .takeUnless { member.isGuest() }
    if (member.status == "deactivated") {
        return listOfNotNull(
            roles,
            recruiter,
            CpaAction(stringResource(R.string.members_activate), "member_activate") { onSetActive(true) },
        )
    }
    return listOfNotNull(
        roles,
        recruiter,
        CpaAction(stringResource(R.string.members_reset_code), "member_reset_code", onClick = onResetCode),
        CpaAction(
            label = stringResource(R.string.members_deactivate),
            tag = "member_deactivate",
            destructive = true,
            confirm =
                CpaConfirm(
                    title = stringResource(R.string.members_deactivate_title),
                    text = stringResource(R.string.members_deactivate_text, member.displayName),
                    confirmLabel = stringResource(R.string.members_deactivate),
                ),
        ) { onSetActive(false) },
    )
}

@Composable
private fun roleNames(roles: List<String>): String =
    roles
        .sortedBy { listOf("MITGLIED", "KASSENWART", "VORSTAND", ROLE_GAST).indexOf(it) }
        .map {
            when (it) {
                "VORSTAND" -> stringResource(R.string.role_vorstand)
                "KASSENWART" -> stringResource(R.string.role_kassenwart)
                ROLE_GAST -> stringResource(R.string.role_gast)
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
                // Gast is held alone: ticking it clears the others, ticking another clears Gast.
                onCheckedChange = { checked ->
                    onChange(
                        when {
                            !checked -> selected - role
                            role == ROLE_GAST -> setOf(ROLE_GAST)
                            else -> selected - ROLE_GAST + role
                        },
                    )
                },
                modifier = Modifier.testTag("role_$role"),
            )
            Text(stringResource(label))
        }
    }
}

@Composable
private fun InviteDialog(
    candidates: List<MemberDto>,
    error: String?,
    onDismiss: () -> Unit,
    onInvite: (String, String, Set<String>, String?) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var roles by remember { mutableStateOf(emptySet<String>()) }
    var recruiter by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.members_invite)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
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
                if (ROLE_GAST !in roles) RecruiterPicker(recruiter, candidates) { recruiter = it }
                if (error != null) {
                    Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("members_error"))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onInvite(email, name, roles, recruiter.takeUnless { ROLE_GAST in roles }) },
                modifier = Modifier.testTag("invite_submit"),
            ) {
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
