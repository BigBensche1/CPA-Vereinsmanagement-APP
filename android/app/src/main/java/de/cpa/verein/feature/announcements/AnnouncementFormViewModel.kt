package de.cpa.verein.feature.announcements

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.R
import de.cpa.verein.core.network.AnnouncementsApi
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

/** New post ([postId] null) or change one. */
@Serializable
data class AnnouncementFormRoute(
    val postId: String? = null,
)

enum class AnnouncementFormResult { SAVED, DELETED }

data class AnnouncementFormUiState(
    val isEdit: Boolean = false,
    val input: AnnouncementInput = AnnouncementInput(),
    val loaded: Boolean = true,
    val loading: Boolean = false,
    val saving: Boolean = false,
    @param:StringRes val error: Int? = null,
    val result: AnnouncementFormResult? = null,
)

/** Vorstand: write, change or delete a post (SPEC-announcements stories 4 and 5). */
@HiltViewModel
class AnnouncementFormViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val api: AnnouncementsApi,
    ) : ViewModel() {
        private val postId = savedStateHandle.toRoute<AnnouncementFormRoute>().postId
        private val mutableState =
            MutableStateFlow(AnnouncementFormUiState(isEdit = postId != null, loaded = postId == null))
        val state: StateFlow<AnnouncementFormUiState> = mutableState.asStateFlow()

        init {
            load()
        }

        fun load() {
            val id = postId ?: return
            mutableState.update { it.copy(loading = true) }
            perform(onError = ::loadError) {
                val post = api.post(id)
                mutableState.update { it.copy(input = AnnouncementInput.from(post), loaded = true) }
            }
        }

        fun update(change: (AnnouncementInput) -> AnnouncementInput) =
            mutableState.update { it.copy(input = change(it.input), error = null) }

        fun save() {
            val input = mutableState.value.input
            input.error(clubToday())?.let { error ->
                mutableState.update { it.copy(error = error) }
                return
            }
            perform(saving = true) {
                val body = input.toRequest()
                if (postId == null) api.create(body) else api.update(postId, body)
                mutableState.update { it.copy(result = AnnouncementFormResult.SAVED) }
            }
        }

        fun delete() {
            val id = postId ?: return
            perform(saving = true) {
                api.delete(id)
                mutableState.update { it.copy(result = AnnouncementFormResult.DELETED) }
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
        "VALIDATION" -> R.string.info_form_error_invalid
        "NOT_FOUND" -> R.string.info_form_error_gone
        else -> loadError(code)
    }
