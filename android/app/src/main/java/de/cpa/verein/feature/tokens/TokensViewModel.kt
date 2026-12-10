package de.cpa.verein.feature.tokens

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.core.network.BookingDto
import de.cpa.verein.core.network.BookingRequest
import de.cpa.verein.core.network.TokenBalancesDto
import de.cpa.verein.core.network.TokenOverviewDto
import de.cpa.verein.core.network.TokensApi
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

/** Everyone's tokens (Vorstand, Kassenwart). */
@Serializable
object TokenOverviewRoute

/** One member's tokens, opened from the overview. */
@Serializable
data class MemberTokensRoute(
    val memberId: String,
    val memberName: String,
)

data class LoadUiState<T>(
    val data: T? = null,
    val loading: Boolean = true,
    @StringRes val error: Int? = null,
)

typealias TokensUiState = LoadUiState<TokenOverviewDto>

/** Loads one thing from the API, keeping the last data while reloading. */
abstract class LoadViewModel<T>(
    private val load: suspend () -> T,
) : ViewModel() {
    protected val mutableState = MutableStateFlow(LoadUiState<T>())
    val state: StateFlow<LoadUiState<T>> = mutableState.asStateFlow()

    fun reload() {
        mutableState.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val data = load()
                mutableState.update { it.copy(data = data) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableState.update { it.copy(error = loadError(e.apiErrorCode())) }
            } finally {
                mutableState.update { it.copy(loading = false) }
            }
        }
    }
}

/** The logged-in member's own tokens. */
@HiltViewModel
class TokensViewModel
    @Inject
    constructor(
        api: TokensApi,
    ) : LoadViewModel<TokenOverviewDto>({ api.mine() })

@HiltViewModel
class TokenOverviewViewModel
    @Inject
    constructor(
        api: TokensApi,
    ) : LoadViewModel<TokenBalancesDto>({ api.overview() })

data class BookingUiState(
    val saving: Boolean = false,
    @StringRes val error: Int? = null,
)

@HiltViewModel
class MemberTokensViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val api: TokensApi,
    ) : LoadViewModel<TokenOverviewDto>({ api.member(savedStateHandle.toRoute<MemberTokensRoute>().memberId) }) {
        val route = savedStateHandle.toRoute<MemberTokensRoute>()

        private val _booking = MutableStateFlow(BookingUiState())
        val booking: StateFlow<BookingUiState> = _booking.asStateFlow()

        /** Books tokens; [onDone] runs after success (e.g. to close the dialog). */
        fun book(
            request: BookingRequest,
            onDone: () -> Unit = {},
        ) = perform(onDone) { api.book(route.memberId, request) }

        fun cancel(booking: BookingDto) = perform { api.cancel(booking.id) }

        fun clearError() = _booking.update { it.copy(error = null) }

        private fun perform(
            onDone: () -> Unit = {},
            block: suspend () -> Unit,
        ) {
            if (_booking.value.saving) return
            _booking.update { BookingUiState(saving = true) }
            viewModelScope.launch {
                try {
                    block()
                    _booking.update { BookingUiState() }
                    onDone()
                    reload()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _booking.update { BookingUiState(error = bookingError(e.apiErrorCode())) }
                }
            }
        }
    }
