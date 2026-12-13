package de.cpa.verein.feature.finances

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.R
import de.cpa.verein.core.network.CategoryPatch
import de.cpa.verein.core.network.FinanceCategoryDto
import de.cpa.verein.core.network.FinanceCategoryRequest
import de.cpa.verein.core.network.FinancesApi
import de.cpa.verein.core.network.apiErrorCode
import de.cpa.verein.feature.time.loadError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable
object FinanceCategoriesRoute

data class FinanceCategoriesUiState(
    /** "INCOME" or "EXPENSE": the list shown. */
    val type: String = "INCOME",
    /** Both lists, inactive ones included, in the server's order. */
    val categories: List<FinanceCategoryDto> = emptyList(),
    val loading: Boolean = true,
    val busy: Boolean = false,
    @param:StringRes val error: Int? = null,
) {
    val shown get() = categories.filter { it.type == type }
}

/** Kassenwart: maintains the income and expense categories (SPEC-finances, like Bestand). */
@HiltViewModel
class FinanceCategoriesViewModel
    @Inject
    constructor(
        private val api: FinancesApi,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(FinanceCategoriesUiState())
        val state: StateFlow<FinanceCategoriesUiState> = mutableState.asStateFlow()

        init {
            perform { }
        }

        fun reload() = perform { }

        fun showType(type: String) = mutableState.update { it.copy(type = type, error = null) }

        /** Returns false (and shows why) when the name is empty, so the dialog stays open. */
        fun add(name: String): Boolean {
            if (name.isBlank()) return nameMissing()
            val type = mutableState.value.type
            perform { api.createCategory(FinanceCategoryRequest(type, name.trim())) }
            return true
        }

        fun rename(
            category: FinanceCategoryDto,
            name: String,
        ): Boolean {
            if (name.isBlank()) return nameMissing()
            perform { api.updateCategory(category.id, CategoryPatch(name = name.trim())) }
            return true
        }

        fun setActive(
            category: FinanceCategoryDto,
            active: Boolean,
        ) = perform { api.updateCategory(category.id, CategoryPatch(active = active)) }

        /** Swaps the category with its neighbour in the shown list ([offset] -1 = up, +1 = down). */
        fun move(
            category: FinanceCategoryDto,
            offset: Int,
        ) {
            val list = mutableState.value.shown
            val from = list.indexOfFirst { it.id == category.id }
            val to = from + offset
            if (from < 0 || to !in list.indices) return
            val other = list[to]
            perform {
                api.updateCategory(category.id, CategoryPatch(sortOrder = to + 1))
                api.updateCategory(other.id, CategoryPatch(sortOrder = from + 1))
            }
        }

        fun delete(category: FinanceCategoryDto) = perform { api.deleteCategory(category.id) }

        private fun nameMissing(): Boolean {
            mutableState.update { it.copy(error = R.string.categories_error_name) }
            return false
        }

        /** Runs [block], then reloads the lists (also after an error, so the screen shows the truth). */
        private fun perform(block: suspend () -> Unit) {
            mutableState.update { it.copy(busy = true, error = null) }
            viewModelScope.launch {
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutableState.update { it.copy(error = financeError(e.apiErrorCode())) }
                }
                try {
                    val list = api.categories(all = true)
                    mutableState.update { it.copy(categories = list) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutableState.update { it.copy(error = it.error ?: loadError(e.apiErrorCode())) }
                } finally {
                    mutableState.update { it.copy(loading = false, busy = false) }
                }
            }
        }
    }
