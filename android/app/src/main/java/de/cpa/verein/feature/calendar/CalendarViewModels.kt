package de.cpa.verein.feature.calendar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.core.network.CalendarApi
import de.cpa.verein.core.network.GameDto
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
        api: CalendarApi,
        savedStateHandle: SavedStateHandle,
    ) : LoadViewModel<GameDto>({ api.game(savedStateHandle.toRoute<GameDetailRoute>().gameId) })
