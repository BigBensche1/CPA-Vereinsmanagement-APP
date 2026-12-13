package de.cpa.verein.feature.finances

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.R
import de.cpa.verein.core.network.FinanceBookingDto
import de.cpa.verein.core.network.FinanceCategoryDto
import de.cpa.verein.core.network.FinanceSummaryDto
import de.cpa.verein.core.network.FinancesApi
import de.cpa.verein.core.network.GameDaySplitRequest
import de.cpa.verein.core.network.GameDaySuggestionDto
import de.cpa.verein.core.network.apiErrorCode
import de.cpa.verein.feature.time.loadError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.time.YearMonth
import javax.inject.Inject

@Serializable
object FinancesRoute

/** The list filter; null fields mean "all". The category only applies to income or expense. */
data class FinanceFilter(
    val account: String? = null,
    val kind: String? = null,
    val categoryId: String? = null,
    val month: YearMonth? = null,
) {
    val isActive get() = this != FinanceFilter()
}

data class FinancesData(
    val summary: FinanceSummaryDto,
    val bookings: List<FinanceBookingDto>,
    val categories: List<FinanceCategoryDto>,
    val suggestions: List<GameDaySuggestionDto> = emptyList(),
)

data class FinancesUiState(
    val filter: FinanceFilter = FinanceFilter(),
    val data: FinancesData? = null,
    val loading: Boolean = true,
    @param:StringRes val error: Int? = null,
    /** An action is running (Storno, game-day booking). */
    val busy: Boolean = false,
    /** Result of the last action, shown once as a snackbar. */
    @param:StringRes val message: Int? = null,
    /** The open "Wer hat bezahlt?" pop-up, if any. */
    val payers: PayersView? = null,
)

/** Finanzen overview: balances, filtered bookings and sums (SPEC-finances stories 1, 5, 7). */
@HiltViewModel
class FinancesViewModel
    @Inject
    constructor(
        private val api: FinancesApi,
    ) : ViewModel() {
        private val _state = MutableStateFlow(FinancesUiState())
        val state: StateFlow<FinancesUiState> = _state.asStateFlow()
        private var loadJob: Job? = null

        fun setFilter(filter: FinanceFilter) {
            // A category belongs to one type; drop it when the type no longer matches.
            val categories =
                _state.value.data
                    ?.categories
                    .orEmpty()
            val keepCategory = categories.any { it.id == filter.categoryId && it.type == filter.kind }
            _state.update { it.copy(filter = if (keepCategory) filter else filter.copy(categoryId = null)) }
            reload()
        }

        fun reload() {
            val f = _state.value.filter
            _state.update { it.copy(loading = true, error = null) }
            loadJob?.cancel()
            loadJob =
                viewModelScope.launch {
                    try {
                        val data =
                            coroutineScope {
                                val month = f.month?.toString()
                                val summary = async { api.summary(f.account, f.kind, f.categoryId, month) }
                                val bookings = async { api.bookings(f.account, f.kind, f.categoryId, month) }
                                val categories = async { api.categories(all = true) }
                                val suggestions = async { api.gameDaySuggestions() }
                                FinancesData(summary.await(), bookings.await(), categories.await(), suggestions.await())
                            }
                        _state.update { it.copy(data = data, loading = false) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        _state.update { it.copy(error = loadError(e.apiErrorCode()), loading = false) }
                    }
                }
        }

        /** Storno (Kassenwart): the booking stays listed, struck through, and stops counting. */
        fun cancel(booking: FinanceBookingDto) = perform(R.string.finance_cancel_done) { api.cancel(booking.id) }

        /** Books a game day's open fees as Einnahmen, split between Barkasse and Vereinskonto. */
        fun bookGameDay(
            suggestion: GameDaySuggestionDto,
            split: GameDaySplitRequest,
        ) = perform(R.string.finance_gameday_done) { api.bookGameDay(suggestion.gameId, split) }

        /** Opens "Wer hat bezahlt?" for a game day and loads its payers. */
        fun showPayers(
            gameId: String,
            day: String,
        ) {
            _state.update { it.copy(payers = PayersView(gameId, day)) }
            viewModelScope.launch {
                val loaded =
                    try {
                        PayersView(gameId, day, payers = api.gameDayPayers(gameId))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        PayersView(gameId, day, error = financeError(e.apiErrorCode()))
                    }
                _state.update { if (it.payers?.gameId == gameId) it.copy(payers = loaded) else it }
            }
        }

        fun hidePayers() = _state.update { it.copy(payers = null) }

        fun messageShown() = _state.update { it.copy(message = null) }

        private fun perform(
            @StringRes done: Int,
            block: suspend () -> Unit,
        ) {
            if (_state.value.busy) return
            _state.update { it.copy(busy = true) }
            viewModelScope.launch {
                try {
                    block()
                    _state.update { it.copy(message = done) }
                    reload()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(message = financeError(e.apiErrorCode())) }
                    reload()
                } finally {
                    _state.update { it.copy(busy = false) }
                }
            }
        }
    }
