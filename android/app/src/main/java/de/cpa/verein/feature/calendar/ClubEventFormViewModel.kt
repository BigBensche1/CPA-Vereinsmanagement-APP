package de.cpa.verein.feature.calendar

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.R
import de.cpa.verein.core.network.ClubCalendarApi
import de.cpa.verein.core.network.apiErrorCode
import de.cpa.verein.feature.time.clubToday
import de.cpa.verein.feature.time.loadError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

/** New club date ([eventId] null) or change one. */
@Serializable
data class ClubEventFormRoute(
    val eventId: String? = null,
)

enum class ClubFormResult { SAVED, DELETED }

data class ClubEventFormUiState(
    val isEdit: Boolean = false,
    val input: ClubEventInput = ClubEventInput(),
    val loaded: Boolean = true,
    val loading: Boolean = false,
    val saving: Boolean = false,
    @param:StringRes val error: Int? = null,
    val result: ClubFormResult? = null,
)

@HiltViewModel
class ClubEventFormViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val api: ClubCalendarApi,
    ) : ViewModel() {
        private val eventId = savedStateHandle.toRoute<ClubEventFormRoute>().eventId
        private val mutableState =
            MutableStateFlow(
                ClubEventFormUiState(
                    isEdit = eventId != null,
                    input = ClubEventInput(date = clubToday()),
                    loaded = eventId == null,
                ),
            )
        val state: StateFlow<ClubEventFormUiState> = mutableState.asStateFlow()

        init {
            load()
        }

        fun load() {
            val id = eventId ?: return
            mutableState.update { it.copy(loading = true) }
            perform(onError = ::loadError) {
                val event = api.event(id)
                mutableState.update { it.copy(input = ClubEventInput.from(event), loaded = true) }
            }
        }

        fun update(change: (ClubEventInput) -> ClubEventInput) =
            mutableState.update { it.copy(input = change(it.input), error = null) }

        fun save() {
            val input = mutableState.value.input
            input.error()?.let { error ->
                mutableState.update { it.copy(error = error) }
                return
            }
            perform(saving = true) {
                val body = input.toRequest()
                if (eventId == null) api.create(body) else api.update(eventId, body)
                mutableState.update { it.copy(result = ClubFormResult.SAVED) }
            }
        }

        fun delete() {
            val id = eventId ?: return
            perform(saving = true) {
                api.delete(id)
                mutableState.update { it.copy(result = ClubFormResult.DELETED) }
            }
        }

        private fun perform(
            saving: Boolean = false,
            onError: (String?) -> Int = ::saveError,
            block: suspend () -> Unit,
        ) {
            if (mutableState.value.saving) return
            mutableState.update { it.copy(saving = saving, error = null) }
            viewModelScope.launch {
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutableState.update { it.copy(error = onError(e.apiErrorCode())) }
                } finally {
                    mutableState.update { it.copy(loading = false, saving = false) }
                }
            }
        }
    }

@StringRes
private fun saveError(code: String?): Int =
    when (code) {
        "VALIDATION" -> R.string.club_form_error_end
        "NOT_FOUND" -> R.string.club_form_error_gone
        else -> loadError(code)
    }
