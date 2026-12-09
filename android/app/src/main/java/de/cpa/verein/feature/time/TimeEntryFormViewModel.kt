package de.cpa.verein.feature.time

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.core.network.ActivityDto
import de.cpa.verein.core.network.EntryRequest
import de.cpa.verein.core.network.TimeApi
import de.cpa.verein.core.network.TimeEntryDto
import de.cpa.verein.core.network.apiErrorCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.time.LocalDate
import javax.inject.Inject

/**
 * Opens the entry form. Without [entryId] it creates a new entry (for [memberId], or for oneself
 * when null); with [entryId] it edits that entry, prefilled from the other fields.
 */
@Serializable
data class EntryFormRoute(
    val canWriteAll: Boolean = false,
    val entryId: String? = null,
    val memberId: String? = null,
    val memberName: String? = null,
    val workDate: String? = null,
    val minutes: Int = 60,
    val activityId: String? = null,
    val activityName: String? = null,
    val note: String? = null,
)

data class EntryFormUiState(
    val isEdit: Boolean,
    val canWriteAll: Boolean,
    val today: LocalDate,
    val date: LocalDate,
    val minutes: Int,
    val activityId: String?,
    val note: String,
    val memberName: String? = null,
    val activities: List<ActivityDto> = emptyList(),
    val loading: Boolean = true,
    val saving: Boolean = false,
    @StringRes val error: Int? = null,
    val done: Boolean = false,
) {
    val activity: ActivityDto? get() = activities.firstOrNull { it.id == activityId }
}

@HiltViewModel
class TimeEntryFormViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val api: TimeApi,
    ) : ViewModel() {
        private val route = savedStateHandle.toRoute<EntryFormRoute>()
        private val _state =
            MutableStateFlow(
                clubToday().let { today ->
                    EntryFormUiState(
                        isEdit = route.entryId != null,
                        canWriteAll = route.canWriteAll,
                        today = today,
                        date = route.workDate?.let(LocalDate::parse) ?: today,
                        minutes = route.minutes,
                        activityId = route.activityId,
                        note = route.note.orEmpty(),
                        memberName = route.memberName,
                    )
                },
            )
        val state: StateFlow<EntryFormUiState> = _state.asStateFlow()

        init {
            loadActivities()
        }

        fun loadActivities() =
            perform {
                var list = api.activities()
                // An entry may keep an activity that was deactivated since; offer it for that entry only.
                if (route.activityId != null && list.none { it.id == route.activityId }) {
                    list = list + ActivityDto(route.activityId, route.activityName.orEmpty(), noteRequired = false)
                }
                _state.update { it.copy(activities = list) }
            }

        fun setDate(date: LocalDate) = _state.update { it.copy(date = date, error = null) }

        fun setMinutes(minutes: Int) = _state.update { it.copy(minutes = minutes.coerceIn(0, 24 * 60), error = null) }

        fun setActivity(id: String) = _state.update { it.copy(activityId = id, error = null) }

        fun setNote(note: String) = _state.update { it.copy(note = note.take(500), error = null) }

        fun save() {
            val s = _state.value
            validateEntry(s.date, s.minutes, s.activity, s.note, s.today, s.canWriteAll)?.let { error ->
                _state.update { it.copy(error = error) }
                return
            }
            val request =
                EntryRequest(
                    workDate = s.date.toString(),
                    minutes = s.minutes,
                    activityId = s.activityId!!,
                    note = s.note.trim().ifEmpty { null },
                    memberId = if (s.isEdit) null else route.memberId,
                )
            perform(saving = true) {
                if (route.entryId == null) api.createEntry(request) else api.updateEntry(route.entryId, request)
                _state.update { it.copy(done = true) }
            }
        }

        fun delete() {
            val id = route.entryId ?: return
            perform(saving = true) {
                api.deleteEntry(id)
                _state.update { it.copy(done = true) }
            }
        }

        private fun perform(
            saving: Boolean = false,
            block: suspend () -> Unit,
        ) {
            _state.update { it.copy(saving = saving || it.saving, error = null) }
            viewModelScope.launch {
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(error = entryErrorMessage(e.apiErrorCode())) }
                } finally {
                    _state.update { it.copy(loading = false, saving = false) }
                }
            }
        }
    }

/** Route that edits this entry, prefilled with its values. */
fun TimeEntryDto.toFormRoute(
    canWriteAll: Boolean,
    memberName: String? = null,
) = EntryFormRoute(
    canWriteAll = canWriteAll,
    entryId = id,
    memberName = memberName,
    workDate = workDate,
    minutes = minutes,
    activityId = activityId,
    activityName = activityName,
    note = note,
)
