package de.cpa.verein.feature.calendar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.core.network.AgendaItemDto
import de.cpa.verein.core.network.ClubCalendarApi
import de.cpa.verein.core.network.ClubEventDto
import de.cpa.verein.core.network.apiErrorCode
import de.cpa.verein.feature.time.CLUB_ZONE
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
import java.time.Instant
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import javax.inject.Inject

@Serializable
object ClubCalendarRoute

@Serializable
data class ClubEventRoute(
    val eventId: String,
)

/** The month shown on the home tile and its entries. */
data class MonthCalendarUiState(
    val month: YearMonth = YearMonth.now(CLUB_ZONE),
    val items: LoadUiState<List<AgendaItemDto>> = LoadUiState(),
)

/** Home tile (SPEC-club-calendar story 1): one month of club dates and games. */
@HiltViewModel
class MonthCalendarViewModel
    @Inject
    constructor(
        private val api: ClubCalendarApi,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(MonthCalendarUiState())
        val state: StateFlow<MonthCalendarUiState> = mutableState.asStateFlow()
        private var job: Job? = null

        fun reload() = show(mutableState.value.month)

        fun previous() = show(mutableState.value.month.minusMonths(1))

        fun next() = show(mutableState.value.month.plusMonths(1))

        private fun show(month: YearMonth) {
            val sameMonth = month == mutableState.value.month
            mutableState.update {
                it.copy(
                    month = month,
                    items = LoadUiState(data = if (sameMonth) it.items.data else null, loading = true),
                )
            }
            job?.cancel()
            job =
                viewModelScope.launch {
                    try {
                        val (from, to) = monthRange(month)
                        val items = api.agenda(from, to)
                        mutableState.update { it.copy(items = LoadUiState(data = items, loading = false)) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        mutableState.update {
                            it.copy(items = it.items.copy(loading = false, error = loadError(e.apiErrorCode())))
                        }
                    }
                }
        }
    }

data class ClubListUiState(
    val past: Boolean = false,
    val items: LoadUiState<List<AgendaItemDto>> = LoadUiState(),
)

/** Vereinskalender list: upcoming year, or the past 12 months newest first. */
@HiltViewModel
class ClubCalendarViewModel
    @Inject
    constructor(
        private val api: ClubCalendarApi,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(ClubListUiState())
        val state: StateFlow<ClubListUiState> = mutableState.asStateFlow()

        fun showPast(past: Boolean) {
            mutableState.update { ClubListUiState(past = past) }
            reload()
        }

        fun reload() {
            val past = mutableState.value.past
            mutableState.update { it.copy(items = it.items.copy(loading = true, error = null)) }
            viewModelScope.launch {
                try {
                    val now = Instant.now()
                    val year = now.plus(YEAR_DAYS, ChronoUnit.DAYS)
                    val items =
                        if (past) {
                            api
                                .agenda(now.minus(YEAR_DAYS, ChronoUnit.DAYS).toString(), now.toString())
                                .filter { Instant.parse(it.endsAt ?: it.startsAt) < now }
                                .reversed()
                        } else {
                            api.agenda(now.toString(), year.toString())
                        }
                    mutableState.update { it.copy(items = LoadUiState(data = items, loading = false)) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutableState.update {
                        it.copy(items = it.items.copy(loading = false, error = loadError(e.apiErrorCode())))
                    }
                }
            }
        }

        private companion object {
            const val YEAR_DAYS = 365L
        }
    }

/** One club date. */
@HiltViewModel
class ClubEventViewModel
    @Inject
    constructor(
        api: ClubCalendarApi,
        savedStateHandle: SavedStateHandle,
    ) : LoadViewModel<ClubEventDto>({ api.event(savedStateHandle.toRoute<ClubEventRoute>().eventId) })
