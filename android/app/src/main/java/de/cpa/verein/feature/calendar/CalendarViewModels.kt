package de.cpa.verein.feature.calendar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.core.network.CalendarApi
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.core.network.MemberDto
import de.cpa.verein.core.network.MembersApi
import de.cpa.verein.core.network.RoleRequest
import de.cpa.verein.core.network.SignupRequest
import de.cpa.verein.core.network.apiErrorCode
import de.cpa.verein.feature.time.loadError
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.feature.tokens.LoadViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable
object GameCalendarRoute

@Serializable
data class GameDetailRoute(
    val gameId: String,
)

/** Game list: upcoming (default) or past games. */
data class GameListUiState(
    val past: Boolean = false,
    val games: LoadUiState<List<GameDto>> = LoadUiState(),
)

@HiltViewModel
class GameCalendarViewModel
    @Inject
    constructor(
        private val api: CalendarApi,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(GameListUiState())
        val state: StateFlow<GameListUiState> = mutableState.asStateFlow()
        private var loading: Job? = null

        fun showPast(past: Boolean) {
            if (past == state.value.past) return
            mutableState.update { GameListUiState(past = past) }
            reload()
        }

        fun reload() {
            val past = state.value.past
            mutableState.update { it.copy(games = it.games.copy(loading = true, error = null)) }
            loading?.cancel()
            loading =
                viewModelScope.launch {
                    try {
                        val games = api.games(if (past) "past" else "upcoming")
                        mutableState.update { it.copy(games = it.games.copy(data = games, loading = false)) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        mutableState.update {
                            it.copy(games = it.games.copy(error = loadError(e.apiErrorCode()), loading = false))
                        }
                    }
                }
        }
    }

@HiltViewModel
class GameDetailViewModel
    @Inject
    constructor(
        private val api: CalendarApi,
        private val membersApi: MembersApi,
        savedStateHandle: SavedStateHandle,
    ) : LoadViewModel<GameDto>({ api.game(savedStateHandle.toRoute<GameDetailRoute>().gameId) }) {
        private val gameId = savedStateHandle.toRoute<GameDetailRoute>().gameId

        private val mutableSignup = MutableStateFlow(SignupUiState())
        val signup: StateFlow<SignupUiState> = mutableSignup.asStateFlow()

        private val mutableMembers = MutableStateFlow<List<MemberDto>?>(null)

        /** Vorstand: all members for the "Mitglied anmelden" picker; null until loaded. */
        val members: StateFlow<List<MemberDto>?> = mutableMembers.asStateFlow()

        fun loadMembers() {
            viewModelScope.launch {
                try {
                    mutableMembers.value = membersApi.list()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // The picker then stays empty; the error shows where sign-up errors do.
                    mutableMembers.value = emptyList()
                    mutableSignup.value = SignupUiState(error = loadError(e.apiErrorCode()))
                }
            }
        }

        /** Signs up or changes the guests; [onDone] runs after success (e.g. to close the dialog). */
        fun signUp(
            guests: Int,
            memberId: String? = null,
            onDone: () -> Unit = {},
        ) = perform(onDone) { api.signUp(gameId, SignupRequest(guests, memberId)) }

        fun leave(memberId: String? = null) = perform { api.leave(gameId, memberId) }

        fun clearError() = mutableSignup.update { it.copy(error = null) }

        private val mutableRoles = MutableStateFlow(RolesUiState())

        /** Role picker members and the state of a role change (SPEC-game-roles). */
        val roles: StateFlow<RolesUiState> = mutableRoles.asStateFlow()

        fun loadPickerMembers() {
            mutableRoles.update { it.copy(error = null) }
            viewModelScope.launch {
                try {
                    val members = api.pickerMembers()
                    mutableRoles.update { it.copy(members = members) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutableRoles.update { it.copy(members = emptyList(), error = loadError(e.apiErrorCode())) }
                }
            }
        }

        /** Saves who holds [role]; [onDone] runs after success (closes the picker). */
        fun saveRole(
            role: GameRole,
            memberIds: List<String>,
            onDone: () -> Unit,
        ) {
            if (mutableRoles.value.saving) return
            mutableRoles.update { it.copy(saving = true, error = null) }
            viewModelScope.launch {
                try {
                    val view = api.saveRole(gameId, role.key, RoleRequest(memberIds))
                    mutableRoles.update { it.copy(saving = false) }
                    mutableState.update {
                        it.copy(data = it.data?.copy(roles = view.roles, rolesEditable = view.rolesEditable))
                    }
                    onDone()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutableRoles.update { it.copy(saving = false, error = rolesError(e.apiErrorCode())) }
                }
            }
        }

        fun clearRolesError() = mutableRoles.update { it.copy(error = null) }

        private fun perform(
            onDone: () -> Unit = {},
            block: suspend () -> GameDto,
        ) {
            if (mutableSignup.value.saving) return
            mutableSignup.value = SignupUiState(saving = true)
            viewModelScope.launch {
                try {
                    val game = block()
                    // Sign-up calls answer without names; the Vorstand's list comes from a reload.
                    val withNames = state.value.data?.signups != null
                    mutableSignup.value = SignupUiState()
                    // Sign-up answers carry neither names nor roles: keep those from the detail.
                    mutableState.update {
                        val old = it.data
                        it.copy(
                            data =
                                game.copy(
                                    signups = old?.signups,
                                    roles = old?.roles,
                                    rolesEditable = old?.rolesEditable ?: false,
                                ),
                        )
                    }
                    onDone()
                    if (withNames) reload()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutableSignup.value = SignupUiState(error = signupError(e.apiErrorCode()))
                }
            }
        }
    }
