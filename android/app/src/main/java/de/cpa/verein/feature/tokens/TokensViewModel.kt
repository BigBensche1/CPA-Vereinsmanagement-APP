package de.cpa.verein.feature.tokens

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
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
import javax.inject.Inject

data class TokensUiState(
    val overview: TokenOverviewDto? = null,
    val loading: Boolean = true,
    @StringRes val error: Int? = null,
)

/** The logged-in member's own tokens. */
@HiltViewModel
class TokensViewModel
    @Inject
    constructor(
        private val api: TokensApi,
    ) : ViewModel() {
        private val _state = MutableStateFlow(TokensUiState())
        val state: StateFlow<TokensUiState> = _state.asStateFlow()

        fun reload() {
            _state.update { it.copy(loading = true, error = null) }
            viewModelScope.launch {
                try {
                    val overview = api.mine()
                    _state.update { it.copy(overview = overview) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(error = loadError(e.apiErrorCode())) }
                } finally {
                    _state.update { it.copy(loading = false) }
                }
            }
        }
    }
