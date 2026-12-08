package de.cpa.verein.feature.start

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.core.network.VereinApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface StartUiState {
    data object Checking : StartUiState

    data object Connected : StartUiState

    data object Error : StartUiState
}

/** Placeholder start screen: checks that the app can reach the API. Replaced by login in Task 7. */
@HiltViewModel
class StartViewModel
    @Inject
    constructor(
        private val api: VereinApi,
    ) : ViewModel() {
        private val _state = MutableStateFlow<StartUiState>(StartUiState.Checking)
        val state: StateFlow<StartUiState> = _state.asStateFlow()

        init {
            check()
        }

        fun check() {
            _state.value = StartUiState.Checking
            viewModelScope.launch {
                _state.value =
                    try {
                        if (api.health().ok) StartUiState.Connected else StartUiState.Error
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        StartUiState.Error
                    }
            }
        }
    }
