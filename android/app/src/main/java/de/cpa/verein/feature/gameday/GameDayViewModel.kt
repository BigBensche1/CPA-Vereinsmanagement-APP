package de.cpa.verein.feature.gameday

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.R
import de.cpa.verein.core.network.GameDayApi
import de.cpa.verein.core.network.GameDayDto
import de.cpa.verein.core.network.HandOutRequest
import de.cpa.verein.core.network.InventoryApi
import de.cpa.verein.core.network.ItemDto
import de.cpa.verein.core.network.PinRequest
import de.cpa.verein.core.network.ReturnRequest
import de.cpa.verein.core.network.apiErrorCode
import de.cpa.verein.feature.tokens.LoadViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable
data class GameDayRoute(
    val gameId: String,
)

/** A running action on the game day (PIN, reopen, later hand-outs): saving flag and error. */
data class GameDayActionState(
    val saving: Boolean = false,
    @StringRes val error: Int? = null,
)

@HiltViewModel
class GameDayViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val api: GameDayApi,
        private val inventoryApi: InventoryApi,
    ) : LoadViewModel<GameDayDto>({ api.gameDay(savedStateHandle.toRoute<GameDayRoute>().gameId) }) {
        private val gameId = savedStateHandle.toRoute<GameDayRoute>().gameId

        private val mutableAction = MutableStateFlow(GameDayActionState())
        val action: StateFlow<GameDayActionState> = mutableAction.asStateFlow()

        fun unlock(
            pin: String,
            onDone: () -> Unit,
        ) = perform(onDone) { api.unlock(gameId, PinRequest(pin)) }

        fun setPin(
            pin: String,
            onDone: () -> Unit,
        ) = perform(onDone) { api.setPin(gameId, PinRequest(pin)) }

        fun reopen() = perform { api.reopen(gameId) }

        private val mutableItems = MutableStateFlow<List<ItemDto>?>(null)

        /** Stock items for the hand-out picker; null until loaded. */
        val items: StateFlow<List<ItemDto>?> = mutableItems.asStateFlow()

        fun loadItems() {
            if (mutableItems.value != null) return
            viewModelScope.launch {
                try {
                    mutableItems.value = inventoryApi.items()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutableItems.value = emptyList()
                    mutableAction.update { it.copy(error = gameDayErrorMessage(e.apiErrorCode())) }
                }
            }
        }

        fun handOut(
            memberId: String,
            itemId: String,
            quantity: Int,
            onDone: () -> Unit,
        ) = perform(onDone) { api.handOut(gameId, HandOutRequest(memberId, itemId, quantity)) }

        fun undoHandOut(lendingId: String) = perform { api.undoHandOut(lendingId) }

        fun giveBack(
            lendingId: String,
            back: ReturnRequest,
            onDone: () -> Unit,
        ) = perform(onDone) { api.returnLending(lendingId, back) }

        /** [itemId] null = all of the borrower's lines ("Alles bezahlt"). */
        fun setPaid(
            memberId: String,
            itemId: String?,
            paid: Boolean,
        ) = perform {
            when {
                itemId == null && paid -> api.markPaid(gameId, memberId)
                itemId == null -> api.unmarkPaid(gameId, memberId)
                paid -> api.markItemPaid(gameId, memberId, itemId)
                else -> api.unmarkItemPaid(gameId, memberId, itemId)
            }
        }

        fun setGamePaid(
            memberId: String,
            paid: Boolean,
        ) = perform { if (paid) api.markGamePaid(gameId, memberId) else api.unmarkGamePaid(gameId, memberId) }

        fun close(onDone: () -> Unit) = perform(onDone) { api.close(gameId) }

        fun clearError() = mutableAction.update { it.copy(error = null) }

        /** Runs [block], then reloads the game day; [onDone] runs only after success. */
        private fun perform(
            onDone: () -> Unit = {},
            block: suspend () -> Unit,
        ) {
            if (action.value.saving) return
            mutableAction.value = GameDayActionState(saving = true)
            viewModelScope.launch {
                try {
                    block()
                    onDone()
                    reload()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutableAction.update { it.copy(error = gameDayErrorMessage(e.apiErrorCode())) }
                } finally {
                    mutableAction.update { it.copy(saving = false) }
                }
            }
        }
    }

@StringRes
fun gameDayErrorMessage(code: String?): Int =
    when (code) {
        "PIN_WRONG" -> R.string.gameday_error_pin_wrong
        "PIN_LOCKED" -> R.string.gameday_error_pin_locked
        "PIN_NOT_SET" -> R.string.gameday_error_pin_not_set
        "NOT_GAME_DAY" -> R.string.gameday_error_not_game_day
        "GAME_DAY_CLOSED" -> R.string.gameday_error_closed
        "GAME_DAY_NOT_CLOSED" -> R.string.gameday_error_not_closed
        "FORBIDDEN" -> R.string.gameday_error_forbidden
        "HANDOUTS_OPEN" -> R.string.gameday_error_handouts_open
        "NOT_ENOUGH_IN_STOCK" -> R.string.gameday_error_not_in_stock
        "NOT_ENOUGH_AVAILABLE" -> R.string.gameday_error_not_free
        "NOT_SIGNED_UP" -> R.string.gameday_error_not_signed_up
        "ITEM_NOT_RESERVABLE" -> R.string.reservation_error_not_reservable
        "RETURN_SUM_MISMATCH" -> R.string.gameday_error_return_sum
        "ALREADY_RETURNED" -> R.string.gameday_error_already_returned
        "NOTHING_TO_PAY" -> R.string.gameday_error_nothing_to_pay
        "NOT_FOUND" -> R.string.gameday_error_not_found
        "VALIDATION" -> R.string.error_validation
        "OFFLINE" -> R.string.error_offline
        else -> R.string.error_unexpected
    }
