package de.cpa.verein.feature.time

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.R
import de.cpa.verein.core.network.ActivityDto
import de.cpa.verein.core.network.ActivityPatch
import de.cpa.verein.core.network.ActivityRequest
import de.cpa.verein.core.network.PointSettingsDto
import de.cpa.verein.core.network.TimeApi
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
object ActivitiesRoute

data class ActivitiesUiState(
    val activities: List<ActivityDto> = emptyList(),
    /** Points × 1000 per recruited member; null until loaded. */
    val recruitPointsMilli: Int? = null,
    val loading: Boolean = true,
    val busy: Boolean = false,
    @StringRes val error: Int? = null,
)

/** Vorstand: maintains the activity list members choose from (SPEC-time-tracking, decision 1). */
@HiltViewModel
class ActivitiesViewModel
    @Inject
    constructor(
        private val api: TimeApi,
    ) : ViewModel() {
        private val _state = MutableStateFlow(ActivitiesUiState())
        val state: StateFlow<ActivitiesUiState> = _state.asStateFlow()

        init {
            perform { }
        }

        fun reload() = perform { }

        /** Returns false (and shows why) when the input is invalid, so the dialog stays open. */
        fun add(form: ActivityForm): Boolean {
            val valid = validate(form) ?: return false
            perform {
                api.createActivity(
                    ActivityRequest(
                        valid.name,
                        valid.noteRequired,
                        valid.mode.name,
                        valid.pointsMilli,
                        valid.minMinutes,
                    ),
                )
            }
            return true
        }

        fun edit(
            activity: ActivityDto,
            form: ActivityForm,
        ): Boolean {
            val valid = validate(form) ?: return false
            perform {
                api.updateActivity(
                    activity.id,
                    ActivityPatch(
                        name = valid.name,
                        noteRequired = valid.noteRequired,
                        pointsMode = valid.mode.name,
                        pointsMilli = valid.pointsMilli,
                        minMinutes = valid.minMinutes,
                    ),
                )
            }
            return true
        }

        /** Recruiting points per new member ("Angeworben von"); false keeps the dialog open. */
        fun setRecruitPoints(text: String): Boolean {
            val milli = parsePoints(text)
            if (milli == null) {
                _state.update { it.copy(error = R.string.activities_error_points) }
                return false
            }
            perform { api.setPointSettings(PointSettingsDto(milli)) }
            return true
        }

        private fun validate(form: ActivityForm): ValidActivity? {
            val result = form.validate()
            result.error?.let { error -> _state.update { it.copy(error = error) } }
            return result.valid
        }

        fun setActive(
            activity: ActivityDto,
            active: Boolean,
        ) = perform { api.updateActivity(activity.id, ActivityPatch(active = active)) }

        /** Swaps the activity with its neighbour ([offset] -1 = up, +1 = down) and renumbers both. */
        fun move(
            activity: ActivityDto,
            offset: Int,
        ) {
            val list = _state.value.activities
            val from = list.indexOfFirst { it.id == activity.id }
            val to = from + offset
            if (from < 0 || to !in list.indices) return
            val other = list[to]
            perform {
                api.updateActivity(activity.id, ActivityPatch(sortOrder = to + 1))
                api.updateActivity(other.id, ActivityPatch(sortOrder = from + 1))
            }
        }

        fun delete(activity: ActivityDto) = perform { api.deleteActivity(activity.id) }

        fun dismissError() = _state.update { it.copy(error = null) }

        /** Runs [block], then reloads the list (also after an error, so the screen shows the truth). */
        private fun perform(block: suspend () -> Unit) {
            _state.update { it.copy(busy = true, error = null) }
            viewModelScope.launch {
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(error = activityErrorMessage(e.apiErrorCode())) }
                }
                try {
                    val list = api.activities(all = true)
                    val settings = api.pointSettings()
                    _state.update { it.copy(activities = list, recruitPointsMilli = settings.recruitPointsMilli) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(error = it.error ?: loadError(e.apiErrorCode())) }
                } finally {
                    _state.update { it.copy(loading = false, busy = false) }
                }
            }
        }
    }

@StringRes
fun activityErrorMessage(code: String?): Int =
    when (code) {
        "ACTIVITY_EXISTS" -> R.string.activities_error_exists
        "ACTIVITY_IN_USE" -> R.string.activities_error_in_use
        "VALIDATION" -> R.string.error_validation
        "OFFLINE" -> R.string.error_offline
        else -> R.string.error_unexpected
    }
