package de.cpa.verein.feature.inventory

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.core.network.GameAvailabilityDto
import de.cpa.verein.core.network.InventoryApi
import de.cpa.verein.core.network.ReservationGroupDto
import de.cpa.verein.core.network.ReserveBatchRequest
import de.cpa.verein.core.network.ReserveLineDto
import de.cpa.verein.core.network.ReserveRequest
import de.cpa.verein.core.network.apiError
import de.cpa.verein.feature.calendar.GameDetailRoute
import de.cpa.verein.feature.tokens.LoadViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable
object MyReservationsRoute

/**
 * A reservation change in progress: busy flag and the last error. [errorItem] names the item a
 * batch save failed on ("M4 Mietwaffe"), so the dialog can say which line to fix.
 */
data class ReserveActionState(
    val saving: Boolean = false,
    @StringRes val error: Int? = null,
    val errorItem: String? = null,
)

/** Shared by the game detail and "Meine Reservierungen": saves or cancels, then reloads. */
private class ReservationActions(
    private val api: InventoryApi,
    private val scope: CoroutineScope,
    private val reload: () -> Unit,
) {
    val state = MutableStateFlow(ReserveActionState())

    fun reserve(
        gameId: String,
        itemId: String,
        quantity: Int,
        onDone: () -> Unit,
    ) = run(onDone) { api.reserve(ReserveRequest(gameId, itemId, quantity)) }

    fun saveAll(
        gameId: String,
        lines: List<ReserveLineDto>,
        onDone: () -> Unit,
    ) = run(onDone) { api.saveReservations(gameId, ReserveBatchRequest(lines)) }

    fun cancel(
        reservationId: String,
        onDone: () -> Unit,
    ) = run(onDone) { api.cancelReservation(reservationId) }

    fun clearError() = state.update { it.copy(error = null, errorItem = null) }

    private fun run(
        onDone: () -> Unit,
        block: suspend () -> Unit,
    ) {
        if (state.value.saving) return
        state.update { it.copy(saving = true, error = null, errorItem = null) }
        scope.launch {
            try {
                block()
                onDone()
                reload()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val error = e.apiError()
                state.update {
                    it.copy(
                        error = reservationErrorMessage(error?.code),
                        errorItem = error?.let(::failedItemName),
                    )
                }
                reload()
            } finally {
                state.update { it.copy(saving = false) }
            }
        }
    }
}

/** Reservable items with free units for the game on the game detail (SPEC-reservations story 1). */
@HiltViewModel
class ReserveViewModel
    @Inject
    constructor(
        api: InventoryApi,
        savedStateHandle: SavedStateHandle,
    ) : LoadViewModel<GameAvailabilityDto>(
            { api.gameAvailability(savedStateHandle.toRoute<GameDetailRoute>().gameId) },
        ) {
        private val gameId = savedStateHandle.toRoute<GameDetailRoute>().gameId
        private val actions = ReservationActions(api, viewModelScope, ::reload)
        val action: StateFlow<ReserveActionState> = actions.state.asStateFlow()

        fun saveAll(
            lines: List<ReserveLineDto>,
            onDone: () -> Unit,
        ) = actions.saveAll(gameId, lines, onDone)

        fun cancel(
            reservationId: String,
            onDone: () -> Unit,
        ) = actions.cancel(reservationId, onDone)

        fun clearError() = actions.clearError()
    }

/** "Meine Reservierungen": my reservations per game, change and cancel (story 2 and 3). */
@HiltViewModel
class MyReservationsViewModel
    @Inject
    constructor(
        api: InventoryApi,
    ) : LoadViewModel<List<ReservationGroupDto>>({ api.myReservations() }) {
        private val actions = ReservationActions(api, viewModelScope, ::reload)
        val action: StateFlow<ReserveActionState> = actions.state.asStateFlow()

        fun change(
            gameId: String,
            itemId: String,
            quantity: Int,
            onDone: () -> Unit,
        ) = actions.reserve(gameId, itemId, quantity, onDone)

        fun cancel(
            reservationId: String,
            onDone: () -> Unit,
        ) = actions.cancel(reservationId, onDone)

        fun clearError() = actions.clearError()
    }
