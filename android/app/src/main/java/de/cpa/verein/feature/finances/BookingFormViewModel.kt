package de.cpa.verein.feature.finances

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.core.network.FinanceCategoryDto
import de.cpa.verein.core.network.FinancesApi
import de.cpa.verein.core.network.apiErrorCode
import de.cpa.verein.feature.time.clubToday
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.time.LocalDate
import javax.inject.Inject

@Serializable
object BookingFormRoute

data class BookingFormUiState(
    val today: LocalDate,
    val input: BookingInput = BookingInput(date = today),
    /** Active categories of both types. */
    val categories: List<FinanceCategoryDto> = emptyList(),
    val loaded: Boolean = false,
    val saving: Boolean = false,
    val saved: Boolean = false,
    @param:StringRes val error: Int? = null,
)

/** "+ Buchung": income, expense, transfer or opening balance (SPEC-finances stories 2, 3). */
@HiltViewModel
class BookingFormViewModel
    @Inject
    constructor(
        private val api: FinancesApi,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(BookingFormUiState(today = clubToday()))
        val state: StateFlow<BookingFormUiState> = mutableState.asStateFlow()

        init {
            load()
        }

        fun load() =
            perform {
                val categories = api.categories()
                mutableState.update { it.copy(categories = categories, loaded = true) }
            }

        fun update(change: (BookingInput) -> BookingInput) =
            mutableState.update { s ->
                val next = change(s.input)
                // A category belongs to one type: keep it only while the type matches.
                val keep = s.categories.any { it.id == next.categoryId && it.type == next.kind }
                s.copy(input = if (keep) next else next.copy(categoryId = null), error = null)
            }

        fun save() {
            val s = mutableState.value
            if (s.saving) return
            validateBooking(s.input, s.today)?.let { error ->
                mutableState.update { it.copy(error = error) }
                return
            }
            mutableState.update { it.copy(saving = true) }
            perform {
                api.book(s.input.toRequest())
                mutableState.update { it.copy(saved = true) }
            }
        }

        private fun perform(block: suspend () -> Unit) {
            viewModelScope.launch {
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutableState.update { it.copy(error = financeError(e.apiErrorCode())) }
                } finally {
                    mutableState.update { it.copy(saving = false) }
                }
            }
        }
    }
