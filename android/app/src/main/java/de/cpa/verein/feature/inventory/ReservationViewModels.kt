package de.cpa.verein.feature.inventory

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.core.network.AvailabilityDto
import de.cpa.verein.core.network.CalendarApi
import de.cpa.verein.core.network.InventoryApi
import de.cpa.verein.core.network.ReservationGroupDto
import de.cpa.verein.core.network.ReserveRequest
import de.cpa.verein.core.network.SignupRequest
import de.cpa.verein.core.network.apiErrorCode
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

/** A reservation change in progress: busy flag and the last error. */
data class ReserveActionState(
    val saving: Boolean = false,
    @StringRes val error: Int? = null,
)

/** Shared by the item detail and "Meine Reservierungen": saves or cancels, then reloads. */
private class ReservationActions(
    private val api: InventoryApi,
    private val calendarApi: CalendarApi,
    private val scope: CoroutineScope,
    private val reload: () -> Unit,
) {
    val state = MutableStateFlow(ReserveActionState())

    fun reserve(
        gameId: String,
        itemId: String,
        quantity: Int,
        signUpFirst: Boolean,
        onDone: () -> Unit,
    ) = run(onDone) {
        if (signUpFirst) calendarApi.signUp(gameId, SignupRequest(guests = 0))
        api.reserve(ReserveRequest(gameId, itemId, quantity))
    }

    fun cancel(
        reservationId: String,
        onDone: () -> Unit,
    ) = run(onDone) { api.cancelReservation(reservationId) }

    fun clearError() = state.update { it.copy(error = null) }

    private fun run(
        onDone: () -> Unit,
        block: suspend () -> Unit,
    ) {
        if (state.value.saving) return
        state.update { it.copy(saving = true, error = null) }
        scope.launch {
            try {
                block()
                onDone()
                reload()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state.update { it.copy(error = reservationErrorMessage(e.apiErrorCode())) }
                reload()
            } finally {
                state.update { it.copy(saving = false) }
            }
        }
    }
}

/** Free units per game for the item on the detail screen, and reserving it (SPEC-reservations story 1). */
@HiltViewModel
class ReserveViewModel
    @Inject
    constructor(
        api: InventoryApi,
        calendarApi: CalendarApi,
        savedStateHandle: SavedStateHandle,
    ) : LoadViewModel<AvailabilityDto>({ api.availability(savedStateHandle.toRoute<ItemDetailRoute>().itemId) }) {
        private val itemId = savedStateHandle.toRoute<ItemDetailRoute>().itemId
        private val actions = ReservationActions(api, calendarApi, viewModelScope, ::reload)
        val action: StateFlow<ReserveActionState> = actions.state.asStateFlow()

        fun reserve(
            gameId: String,
            quantity: Int,
            signUpFirst: Boolean,
            onDone: () -> Unit,
        ) = actions.reserve(gameId, itemId, quantity, signUpFirst, onDone)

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
        calendarApi: CalendarApi,
    ) : LoadViewModel<List<ReservationGroupDto>>({ api.myReservations() }) {
        private val actions = ReservationActions(api, calendarApi, viewModelScope, ::reload)
        val action: StateFlow<ReserveActionState> = actions.state.asStateFlow()

        fun change(
            gameId: String,
            itemId: String,
            quantity: Int,
            onDone: () -> Unit,
        ) = actions.reserve(gameId, itemId, quantity, signUpFirst = false, onDone)

        fun cancel(
            reservationId: String,
            onDone: () -> Unit,
        ) = actions.cancel(reservationId, onDone)

        fun clearError() = actions.clearError()
    }
