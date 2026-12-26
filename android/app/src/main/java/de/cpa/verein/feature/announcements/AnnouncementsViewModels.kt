package de.cpa.verein.feature.announcements

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.core.network.AnnouncementDto
import de.cpa.verein.core.network.AnnouncementsApi
import de.cpa.verein.core.network.apiErrorCode
import de.cpa.verein.feature.time.loadError
import de.cpa.verein.feature.tokens.LoadViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable
object AnnouncementsRoute

@Serializable
data class AnnouncementRoute(
    val postId: String,
)

/** The loaded pages of the list; [items] is null until the first page arrived. */
data class AnnouncementsUiState(
    val items: List<AnnouncementDto>? = null,
    val nextPage: Int? = null,
    val loading: Boolean = false,
    @param:StringRes val error: Int? = null,
)

/**
 * Informationen list (SPEC-announcements story 1). After the first page is shown, the list is
 * marked as seen, which resets the home badge; the "Neu" marks of this visit stay.
 */
@HiltViewModel
class AnnouncementsViewModel
    @Inject
    constructor(
        private val api: AnnouncementsApi,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(AnnouncementsUiState())
        val state: StateFlow<AnnouncementsUiState> = mutableState.asStateFlow()
        private var job: Job? = null

        fun reload() = load(page = 0)

        fun loadMore() {
            val next = mutableState.value.nextPage ?: return
            if (!mutableState.value.loading) load(next)
        }

        private fun load(page: Int) {
            mutableState.update { it.copy(loading = true, error = null) }
            job?.cancel()
            job =
                viewModelScope.launch {
                    try {
                        val result = api.list(page)
                        mutableState.update {
                            val before = if (page == 0) emptyList() else it.items.orEmpty()
                            it.copy(items = before + result.items, nextPage = result.nextPage, loading = false)
                        }
                        if (page == 0) api.markSeen()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        mutableState.update { it.copy(loading = false, error = loadError(e.apiErrorCode())) }
                    }
                }
        }
    }

/** One post. */
@HiltViewModel
class AnnouncementViewModel
    @Inject
    constructor(
        api: AnnouncementsApi,
        savedStateHandle: SavedStateHandle,
    ) : LoadViewModel<AnnouncementDto>({ api.post(savedStateHandle.toRoute<AnnouncementRoute>().postId) })

/** Number of new posts for the home tile; 0 when it can't be loaded (the badge just stays away). */
@HiltViewModel
class UnreadAnnouncementsViewModel
    @Inject
    constructor(
        private val api: AnnouncementsApi,
    ) : ViewModel() {
        private val mutableCount = MutableStateFlow(0)
        val count: StateFlow<Int> = mutableCount.asStateFlow()

        fun reload() {
            viewModelScope.launch {
                try {
                    mutableCount.value = api.unreadCount().count
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    mutableCount.value = 0
                }
            }
        }
    }
