package de.cpa.verein.feature.gameday

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.R
import de.cpa.verein.core.network.GameDayApi
import de.cpa.verein.core.network.GameDayDto
import de.cpa.verein.core.network.PinRequest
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
        "VALIDATION" -> R.string.error_validation
        "OFFLINE" -> R.string.error_offline
        else -> R.string.error_unexpected
    }
