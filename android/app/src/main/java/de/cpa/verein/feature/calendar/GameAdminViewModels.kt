package de.cpa.verein.feature.calendar

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.R
import de.cpa.verein.core.network.CalendarApi
import de.cpa.verein.core.network.FieldDto
import de.cpa.verein.core.network.FieldPatch
import de.cpa.verein.core.network.FieldRequest
import de.cpa.verein.core.network.apiErrorCode
import de.cpa.verein.feature.time.clubToday
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject

/** Vorstand: new game without [gameId], else edits that game. */
@Serializable
data class GameFormRoute(
    val gameId: String? = null,
)

@Serializable
object FieldsRoute

/** How the form ended: back to the list after a delete, else back where it came from. */
enum class GameFormResult { SAVED, DELETED }

data class GameFormUiState(
    val isEdit: Boolean,
    val input: GameInput,
    val fields: List<FieldDto> = emptyList(),
    val cancelled: Boolean = false,
    val signedUpCount: Int = 0,
    val loading: Boolean = true,
    /** False until fields (and the game to edit) arrived; saving is off before that. */
    val loaded: Boolean = false,
    val saving: Boolean = false,
    @StringRes val error: Int? = null,
    val result: GameFormResult? = null,
) {
    val field: FieldDto? get() = fields.firstOrNull { it.id == input.fieldId }
    val canDelete: Boolean get() = isEdit && signedUpCount == 0
}

@HiltViewModel
class GameFormViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val api: CalendarApi,
    ) : ViewModel() {
        private val gameId = savedStateHandle.toRoute<GameFormRoute>().gameId
        private val mutableState =
            MutableStateFlow(GameFormUiState(isEdit = gameId != null, input = GameInput(date = clubToday())))
        val state: StateFlow<GameFormUiState> = mutableState.asStateFlow()

        init {
            load()
        }

        fun load() {
            mutableState.update { it.copy(loading = true) }
            perform {
                var fields = api.fields()
                if (gameId != null) {
                    val game = api.game(gameId)
                    // A game may stay on a field that was deactivated since; offer it for this game only.
                    if (fields.none { it.id == game.field.id }) {
                        fields = fields + FieldDto(game.field.id, game.field.name, game.field.address, active = false)
                    }
                    mutableState.update {
                        it.copy(input = game.toInput(), cancelled = game.cancelled, signedUpCount = game.signedUpCount)
                    }
                }
                mutableState.update { it.copy(fields = fields, loaded = true) }
            }
        }

        fun update(change: (GameInput) -> GameInput) =
            mutableState.update { it.copy(input = change(it.input), error = null) }

        fun save() {
            val s = mutableState.value
            validateGame(s.input)?.let { error ->
                mutableState.update { it.copy(error = error) }
                return
            }
            val body = s.input.toJson(isEdit = gameId != null)
            perform(saving = true) {
                if (gameId == null) api.createGame(body) else api.updateGame(gameId, body)
                mutableState.update { it.copy(result = GameFormResult.SAVED) }
            }
        }

        /** "Spiel absagen", or takes a cancellation back. */
        fun setCancelled(cancelled: Boolean) {
            val id = gameId ?: return
            perform(saving = true) {
                api.updateGame(id, buildJsonObject { put("cancelled", cancelled) })
                mutableState.update { it.copy(result = GameFormResult.SAVED) }
            }
        }

        fun delete() {
            val id = gameId ?: return
            perform(saving = true) {
                api.deleteGame(id)
                mutableState.update { it.copy(result = GameFormResult.DELETED) }
            }
        }

        private fun perform(
            saving: Boolean = false,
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
                    mutableState.update { it.copy(error = gameErrorMessage(e.apiErrorCode())) }
                } finally {
                    mutableState.update { it.copy(loading = false, saving = false) }
                }
            }
        }
    }

data class FieldsUiState(
    val fields: List<FieldDto> = emptyList(),
    val loading: Boolean = true,
    val busy: Boolean = false,
    @StringRes val error: Int? = null,
)

/** What the field dialog returns. */
data class FieldInput(
    val name: String,
    val address: String,
    val notes: String,
)

/** Vorstand: "Spielfelder verwalten" — the fields the game form offers. */
@HiltViewModel
class FieldsViewModel
    @Inject
    constructor(
        private val api: CalendarApi,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(FieldsUiState())
        val state: StateFlow<FieldsUiState> = mutableState.asStateFlow()

        init {
            perform { }
        }

        fun reload() = perform { }

        /** Returns false (and shows why) when name or address is empty, so the dialog stays open. */
        fun add(input: FieldInput): Boolean {
            if (!isComplete(input)) return false
            perform {
                api.createField(
                    FieldRequest(input.name.trim(), input.address.trim(), input.notes.trim().ifEmpty { null }),
                )
            }
            return true
        }

        fun edit(
            field: FieldDto,
            input: FieldInput,
        ): Boolean {
            if (!isComplete(input)) return false
            // Notes "" clears them on the server.
            perform {
                api.updateField(field.id, FieldPatch(input.name.trim(), input.address.trim(), input.notes.trim()))
            }
            return true
        }

        fun setActive(
            field: FieldDto,
            active: Boolean,
        ) = perform { api.updateField(field.id, FieldPatch(active = active)) }

        fun delete(field: FieldDto) = perform { api.deleteField(field.id) }

        fun dismissError() = mutableState.update { it.copy(error = null) }

        private fun isComplete(input: FieldInput): Boolean {
            if (input.name.isNotBlank() && input.address.isNotBlank()) return true
            mutableState.update { it.copy(error = R.string.fields_error_required) }
            return false
        }

        /** Runs [block], then reloads the list (also after an error, so the screen shows the truth). */
        private fun perform(block: suspend () -> Unit) {
            mutableState.update { it.copy(busy = true, error = null) }
            viewModelScope.launch {
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutableState.update { it.copy(error = gameErrorMessage(e.apiErrorCode())) }
                }
                try {
                    val list = api.fields(all = true)
                    mutableState.update { it.copy(fields = list) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutableState.update { it.copy(error = it.error ?: gameErrorMessage(e.apiErrorCode())) }
                } finally {
                    mutableState.update { it.copy(loading = false, busy = false) }
                }
            }
        }
    }
