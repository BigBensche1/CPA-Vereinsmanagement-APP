package de.cpa.verein.feature.time

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.R
import de.cpa.verein.core.network.TimeApi
import de.cpa.verein.core.network.TimeEntryDto
import de.cpa.verein.core.network.TimeSummaryDto
import de.cpa.verein.core.network.apiErrorCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MyTimeUiState(
    val year: Int,
    val currentYear: Int,
    val summary: TimeSummaryDto? = null,
    val entries: List<TimeEntryDto> = emptyList(),
    val loading: Boolean = true,
    @StringRes val error: Int? = null,
)

@HiltViewModel
class MyTimeViewModel
    @Inject
    constructor(
        private val api: TimeApi,
    ) : ViewModel() {
        private val today = clubToday()
        private val _state = MutableStateFlow(MyTimeUiState(year = today.year, currentYear = today.year))
        val state: StateFlow<MyTimeUiState> = _state.asStateFlow()

        init {
            reload()
        }

        fun reload() {
            val year = _state.value.year
            _state.update { it.copy(loading = true, error = null) }
            viewModelScope.launch {
                try {
                    // coroutineScope: a failed call surfaces here instead of crashing the scope.
                    val (summary, entries) =
                        coroutineScope {
                            val summary = async { api.summary() }
                            val entries = async { api.entries(year) }
                            summary.await() to entries.await()
                        }
                    _state.update { it.copy(summary = summary, entries = entries) }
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
            _state.update { it.copy(year = year, entries = emptyList()) }
            reload()
        }
    }

@StringRes
internal fun loadError(code: String?): Int =
    if (code ==
        "OFFLINE"
    ) {
        R.string.error_offline
    } else {
        R.string.error_unexpected
    }
