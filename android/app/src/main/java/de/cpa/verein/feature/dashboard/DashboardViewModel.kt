package de.cpa.verein.feature.dashboard

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.core.network.DashboardApi
import de.cpa.verein.core.network.DashboardDto
import de.cpa.verein.feature.time.YearViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable
object DashboardRoute

/** Where a tap on the dashboard leads; the app's navigation maps it to a screen. */
sealed interface DashboardLink {
    data object Finances : DashboardLink

    data object Stock : DashboardLink

    data object Hours : DashboardLink

    data object Tokens : DashboardLink

    data object Members : DashboardLink

    data class Game(
        val id: String,
    ) : DashboardLink

    data class GameDay(
        val gameId: String,
    ) : DashboardLink
}

/** The sections of the dashboard, in screen order; [id] is also the name the API uses in `failed`. */
enum class DashboardSection(
    val id: String,
) {
    FINANCES("finances"),
    OPEN("open"),
    NEXT_GAME("nextGame"),
    TIME("time"),
    MEMBERS("members"),
}

/** Whether [section] failed on the server (its data is then null). */
fun DashboardDto.failed(section: DashboardSection): Boolean = section.id in failed

@HiltViewModel
class DashboardViewModel
    @Inject
    constructor(
        api: DashboardApi,
        private val prefs: DashboardPrefs,
    ) : YearViewModel<DashboardDto>({ year -> api.dashboard(year) }) {
        /** Hidden sections, by [DashboardSection.id]. */
        val hidden: StateFlow<Set<String>> = prefs.hidden.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

        fun setHidden(
            section: DashboardSection,
            hidden: Boolean,
        ) {
            viewModelScope.launch { prefs.setHidden(section, hidden) }
        }
    }
