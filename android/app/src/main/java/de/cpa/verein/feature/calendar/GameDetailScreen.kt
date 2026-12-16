package de.cpa.verein.feature.calendar

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.core.network.SignupDto
import de.cpa.verein.feature.inventory.ReserveConfirmDialog
import de.cpa.verein.feature.inventory.ReserveDialog
import de.cpa.verein.feature.inventory.ReserveSection
import de.cpa.verein.feature.inventory.ReserveUi
import de.cpa.verein.feature.inventory.ReserveViewModel
import de.cpa.verein.feature.legal.LegalViewModel
import de.cpa.verein.feature.legal.TermsAcceptDialog
import de.cpa.verein.feature.legal.TermsUi
import de.cpa.verein.feature.time.clubToday
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.components.CpaButton
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.ErrorState
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens
import java.time.LocalDate

@Composable
fun GameDetailScreen(
    onBack: () -> Unit,
    tokens: TokenChipState?,
    onEdit: (() -> Unit)? = null,
    canManageSignups: Boolean = false,
    canReserve: Boolean = false,
    onOpenGameDay: (() -> Unit)? = null,
    gameDayAlways: Boolean = false,
    canHelp: Boolean = true,
    viewModel: GameDetailViewModel = hiltViewModel(),
    reserveViewModel: ReserveViewModel = hiltViewModel(),
    termsViewModel: LegalViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val signup by viewModel.signup.collectAsStateWithLifecycle()
    val members by viewModel.members.collectAsStateWithLifecycle()
    val roles by viewModel.roles.collectAsStateWithLifecycle()
    val availability by reserveViewModel.state.collectAsStateWithLifecycle()
    val reserveAction by reserveViewModel.action.collectAsStateWithLifecycle()
    val terms by termsViewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.reload()
        termsViewModel.load()
    }
    // The server refused for missing acceptance (texts published meanwhile): fetch them for the pop-up.
    val notAccepted = R.string.legal_error_not_accepted
    LaunchedEffect(signup.error, reserveAction.error) {
        if (signup.error == notAccepted || reserveAction.error == notAccepted) termsViewModel.load()
    }
    // Signing up or off changes what may be reserved (and signing off cancels reservations).
    val game = state.data
    LaunchedEffect(game?.id, game?.mySignup) { if (canReserve && game != null) reserveViewModel.reload() }
    GameDetailContent(
        state = state,
        onBack = onBack,
        onRetry = viewModel::reload,
        tokens = tokens,
        onOpenMap = { address ->
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(address)))
            try {
                context.startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                // No maps app installed: nothing to open.
            }
        },
        signup = signup,
        onSignUp = { guests, done -> viewModel.signUp(guests, onDone = done) },
        onLeave = { viewModel.leave() },
        onClearError = viewModel::clearError,
        onEdit = onEdit,
        admin =
            if (canManageSignups) {
                SignupAdmin(
                    members = members,
                    onLoadMembers = viewModel::loadMembers,
                    onSignUp = { memberId, guests, done -> viewModel.signUp(guests, memberId, done) },
                    onRemove = { viewModel.leave(it) },
                )
            } else {
                null
            },
        reserve =
            if (canReserve) {
                ReserveUi(
                    availability = availability,
                    action = reserveAction,
                    onSave = reserveViewModel::saveAll,
                    onCancel = reserveViewModel::cancel,
                    onClearError = reserveViewModel::clearError,
                )
            } else {
                null
            },
        onOpenGameDay = onOpenGameDay,
        gameDayAlways = gameDayAlways,
        roles =
            RolesUi(
                state = roles,
                onLoadMembers = viewModel::loadPickerMembers,
                onSave = viewModel::saveRole,
                onClearError = viewModel::clearRolesError,
                canEdit = canHelp,
            ),
        terms =
            TermsUi(
                overview = terms.overview,
                busy = terms.busy,
                error = terms.error,
                onAccept = termsViewModel::accept,
            ),
    )
}

/**
 * One game: where, when, price, deadline, notes and the number signed up, with the member's own
 * sign-up controls. [admin] (Vorstand) adds the name list with add, change and remove below.
 */
@Composable
fun GameDetailContent(
    state: LoadUiState<GameDto>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    tokens: TokenChipState? = null,
    onOpenMap: (String) -> Unit = {},
    signup: SignupUiState = SignupUiState(),
    onSignUp: ((guests: Int, onDone: () -> Unit) -> Unit)? = null,
    onLeave: () -> Unit = {},
    onClearError: () -> Unit = {},
    onEdit: (() -> Unit)? = null,
    admin: SignupAdmin? = null,
    reserve: ReserveUi? = null,
    onOpenGameDay: (() -> Unit)? = null,
    gameDayAlways: Boolean = false,
    roles: RolesUi? = null,
    terms: TermsUi? = null,
    today: LocalDate = clubToday(),
) {
    val game = state.data
    var editing by rememberSaveable { mutableStateOf(false) }
    var reserving by rememberSaveable { mutableStateOf(false) }
    var confirmingReserve by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    // The member the Vorstand signs up or changes; isChange false for a new sign-up.
    var adminTarget by remember { mutableStateOf<Pair<SignupDto, Boolean>?>(null) }
    var removing by remember { mutableStateOf<SignupDto?>(null) }
    var editingRole by rememberSaveable { mutableStateOf<GameRole?>(null) }
    // SPEC-legal: own sign-up and reserving first ask to accept the current AGB + Datenschutz.
    var afterTerms by remember { mutableStateOf<(() -> Unit)?>(null) }
    val withTerms: (() -> Unit) -> Unit = { action ->
        if (terms?.required == true) {
            afterTerms = action
        } else {
            action()
        }
    }
    CpaScaffold(
        title = game?.let { formatGameDay(it.startsAt) } ?: stringResource(R.string.calendar_game),
        tokens = tokens,
        onBack = onBack,
        actions = {
            if (onEdit != null && game != null) {
                IconButton(onClick = onEdit, modifier = Modifier.testTag("game_edit")) {
                    Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.calendar_edit_game))
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.loading && game != null) LinearProgressIndicator(Modifier.fillMaxWidth())
            when {
                game == null && state.error != null -> {
                    ErrorState(stringResource(state.error), onRetry = onRetry)
                }

                game == null -> {
                    LoadingState()
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.testTag("game_detail"),
                        contentPadding = PaddingValues(CpaDimens.ScreenPadding),
                        verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
                    ) {
                        item(key = "tile") { GameTile(game, onClick = null, onOpenMap = onOpenMap) }
                        // SPEC-gameday-lock: a closed game day hides sign-up and gear for everyone;
                        // the Vorstand changes sign-ups through its list below.
                        if (onSignUp != null && !game.gameDayDone) {
                            item(key = "signup") {
                                SignupSection(
                                    game,
                                    signup,
                                    onEdit = {
                                        onClearError()
                                        withTerms { editing = true }
                                    },
                                    onLeave = {
                                        onClearError()
                                        leaving = true
                                    },
                                )
                            }
                        }
                        if (reserve != null && !game.cancelled && !game.gameDayDone) {
                            item(
                                key = "reserve",
                            ) { ReserveSection(reserve, onOpenDialog = { withTerms { confirmingReserve = true } }) }
                        }
                        if (onOpenGameDay != null && !game.cancelled &&
                            (gameDayAlways || isGameDayWindow(game, today))
                        ) {
                            item(key = "gameday") {
                                CpaButton(
                                    onClick = onOpenGameDay,
                                    modifier = Modifier.fillMaxWidth().testTag("game_day_open"),
                                ) { Text(stringResource(R.string.gameday_open)) }
                            }
                        }
                        val gameRoles = game.roles
                        if (roles != null && gameRoles != null && !game.cancelled) {
                            item(key = "roles") {
                                HelferTile(
                                    gameRoles,
                                    onEdit =
                                        { role: GameRole ->
                                            roles.onClearError()
                                            roles.onLoadMembers()
                                            editingRole = role
                                        }.takeIf { game.rolesEditable && roles.canEdit },
                                )
                            }
                        }
                        gameDetails(game)
                        val signups = game.signups
                        if (admin != null && signups != null) {
                            signupList(
                                game,
                                signups,
                                onAdd = {
                                    onClearError()
                                    admin.onLoadMembers()
                                    picking = true
                                },
                                onEdit = {
                                    onClearError()
                                    adminTarget = it to true
                                },
                                onRemove = { removing = it },
                            )
                        }
                    }
                }
            }
        }
    }
    val pending = afterTerms
    if (pending != null && terms != null) {
        TermsAcceptDialog(
            terms = terms,
            onDismiss = { afterTerms = null },
            onAccepted = {
                afterTerms = null
                pending()
            },
        )
    }
    if (confirmingReserve && game != null) {
        ReserveConfirmDialog(
            deadline = game.signupDeadline?.let(::formatDateTime),
            onDismiss = { confirmingReserve = false },
            onConfirm = {
                confirmingReserve = false
                reserving = true
            },
        )
    }
    val reservable = reserve?.availability?.data?.items
    if (reserving && reserve != null && !reservable.isNullOrEmpty()) {
        ReserveDialog(
            items = reservable,
            action = reserve.action,
            onDismiss = { reserving = false },
            onSave = { lines -> reserve.onSave(lines) { reserving = false } },
        )
    }
    if (game != null && onSignUp != null && editing) {
        SignupDialog(
            initialGuests = game.mySignup?.guests ?: 0,
            maxGuests = maxGuestsFor(game),
            isChange = game.mySignup != null,
            saving = signup.saving,
            error = signup.error,
            onDismiss = { editing = false },
            onConfirm = { guests -> onSignUp(guests) { editing = false } },
        )
    }
    if (game != null && admin != null) {
        if (picking) {
            MemberPickerDialog(
                members = admin.members?.let { pickableMembers(it, game.signups.orEmpty()) },
                onDismiss = { picking = false },
                onPick = { member ->
                    picking = false
                    adminTarget = SignupDto(member.id, member.displayName, 0) to false
                },
            )
        }
        adminTarget?.let { (target, isChange) ->
            SignupDialog(
                initialGuests = target.guests,
                maxGuests = maxGuestsFor(game, if (isChange) target.guests else null),
                isChange = isChange,
                saving = signup.saving,
                error = signup.error,
                memberName = target.displayName,
                onDismiss = { adminTarget = null },
                onConfirm = { guests -> admin.onSignUp(target.memberId, guests) { adminTarget = null } },
            )
        }
        removing?.let { target ->
            LeaveDialog(
                text = stringResource(R.string.signups_remove_confirm, target.displayName),
                onDismiss = { removing = null },
                onConfirm = {
                    removing = null
                    admin.onRemove(target.memberId)
                },
            )
        }
    }
    val role = editingRole
    val currentRoles = game?.roles
    if (role != null && roles != null && currentRoles != null) {
        RolePickerDialog(
            role = role,
            current = currentRoles.holders(role),
            state = roles.state,
            onDismiss = { editingRole = null },
            onSave = { ids -> roles.onSave(role, ids) { editingRole = null } },
        )
    }
    if (leaving) {
        LeaveDialog(
            onDismiss = { leaving = false },
            onConfirm = {
                leaving = false
                onLeave()
            },
        )
    }
}

/**
 * Members see "Spieltag öffnen" on the day of the game and the day after (until the automatic close,
 * SPEC-game-day decision 3); the Vorstand always.
 */
fun isGameDayWindow(
    game: GameDto,
    today: LocalDate,
): Boolean {
    val day = clubTime(game.startsAt).toLocalDate()
    return !today.isBefore(day) && !today.isAfter(day.plusDays(1))
}

/** Game notes below the top tile; field, address, map and deadline are in the top tile. */
private fun LazyListScope.gameDetails(game: GameDto) {
    game.notes?.let { notes ->
        item {
            CpaListTile(title = stringResource(R.string.calendar_notes), modifier = Modifier.testTag("game_notes")) {
                Text(
                    notes,
                    style = MaterialTheme.typography.bodyMedium,
                    textDecoration = if (game.cancelled) TextDecoration.LineThrough else null,
                )
            }
        }
    }
}
