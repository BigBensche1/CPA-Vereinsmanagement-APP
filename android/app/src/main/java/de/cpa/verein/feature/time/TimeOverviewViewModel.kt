package de.cpa.verein.feature.time

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.core.network.TimeApi
import de.cpa.verein.core.network.TimeEntryDto
import de.cpa.verein.core.network.TimeOverviewDto
import de.cpa.verein.core.network.apiErrorCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable
object TimeOverviewRoute

/** One member's hours, opened from the Vorstand overview. */
@Serializable
data class MemberTimeRoute(
    val memberId: String,
    val memberName: String,
)

/** Year-based screen state shared by the Vorstand overview and the member detail. */
data class YearUiState<T>(
    val year: Int,
    val currentYear: Int,
    val data: T? = null,
    val loading: Boolean = true,
    @StringRes val error: Int? = null,
)

/** Loads data per year; [load] is the API call for one year. */
abstract class YearViewModel<T>(
    private val load: suspend (Int) -> T,
) : ViewModel() {
    private val today = clubToday()
    private val _state = MutableStateFlow(YearUiState<T>(today.year, today.year))
    val state: StateFlow<YearUiState<T>> = _state.asStateFlow()

    fun reload() {
        val year = _state.value.year
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val data = load(year)
                _state.update { it.copy(data = data) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = loadError(e.apiErrorCode())) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    fun showYear(year: Int) {
        if (year > _state.value.currentYear) return
        _state.update { it.copy(year = year, data = null) }
        reload()
    }
}

@HiltViewModel
class TimeOverviewViewModel
    @Inject
    constructor(
        api: TimeApi,
    ) : YearViewModel<TimeOverviewDto>({ year -> api.overview(year) })

@HiltViewModel
class MemberTimeViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        api: TimeApi,
    ) : YearViewModel<List<TimeEntryDto>>(
            { year -> api.memberEntries(savedStateHandle.toRoute<MemberTimeRoute>().memberId, year) },
        ) {
        val route = savedStateHandle.toRoute<MemberTimeRoute>()
    }
