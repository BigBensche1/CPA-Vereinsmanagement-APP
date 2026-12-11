package de.cpa.verein.feature.inventory

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.core.network.CalendarApi
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.core.network.InventoryApi
import de.cpa.verein.core.network.ItemDto
import de.cpa.verein.core.network.PackingListDto
import de.cpa.verein.core.network.ReserveRequest
import de.cpa.verein.core.network.SignupDto
import de.cpa.verein.core.network.apiErrorCode
import de.cpa.verein.feature.time.loadError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable
object PackingListRoute

/**
 * Vorstand packing list (SPEC-reservations story 5): upcoming games as chips, the chosen game's
 * reservations, and who is signed up (only they can get a reservation).
 */
data class PackingListUiState(
    val games: List<GameDto>? = null,
    val gameId: String? = null,
    val list: PackingListDto? = null,
    val signups: List<SignupDto> = emptyList(),
    val items: List<ItemDto> = emptyList(),
    val loading: Boolean = true,
    @StringRes val error: Int? = null,
    val action: ReserveActionState = ReserveActionState(),
)

@HiltViewModel
class PackingListViewModel
    @Inject
    constructor(
        private val api: InventoryApi,
        private val calendarApi: CalendarApi,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(PackingListUiState())
        val state: StateFlow<PackingListUiState> = mutableState.asStateFlow()

        fun reload() = load(state.value.gameId)

        fun selectGame(gameId: String) {
            if (gameId != state.value.gameId) load(gameId)
        }

        fun save(
            memberId: String,
            itemId: String,
            quantity: Int,
            onDone: () -> Unit,
        ) {
            val gameId = state.value.gameId ?: return
            act(onDone) { api.reserve(ReserveRequest(gameId, itemId, quantity, memberId)) }
        }

        fun cancel(
            reservationId: String,
            onDone: () -> Unit,
        ) = act(onDone) { api.cancelReservation(reservationId) }

        fun clearError() = mutableState.update { it.copy(action = it.action.copy(error = null)) }

        private fun load(wanted: String?) {
            mutableState.update { it.copy(loading = true, error = null, gameId = wanted ?: it.gameId) }
            viewModelScope.launch {
                try {
                    val games = calendarApi.games("upcoming").filterNot { it.cancelled }
                    val gameId = wanted?.takeIf { id -> games.any { it.id == id } } ?: games.firstOrNull()?.id
                    val items = state.value.items.ifEmpty { api.items() }
                    if (gameId == null) {
                        mutableState.update { it.copy(games = games, gameId = null, list = null, items = items) }
                    } else {
                        val list = api.packingList(gameId)
                        val signups = calendarApi.game(gameId).signups.orEmpty()
                        mutableState.update {
                            it.copy(games = games, gameId = gameId, list = list, signups = signups, items = items)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutableState.update { it.copy(error = loadError(e.apiErrorCode())) }
                } finally {
                    mutableState.update { it.copy(loading = false) }
                }
            }
        }

        private fun act(
            onDone: () -> Unit,
            block: suspend () -> Unit,
        ) {
            if (state.value.action.saving) return
            mutableState.update { it.copy(action = ReserveActionState(saving = true)) }
            viewModelScope.launch {
                try {
                    block()
                    onDone()
                    reload()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutableState.update {
                        it.copy(action = it.action.copy(error = reservationErrorMessage(e.apiErrorCode())))
                    }
                } finally {
                    mutableState.update { it.copy(action = it.action.copy(saving = false)) }
                }
            }
        }
    }
