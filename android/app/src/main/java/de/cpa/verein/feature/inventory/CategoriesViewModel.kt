package de.cpa.verein.feature.inventory

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.R
import de.cpa.verein.core.network.CategoryDto
import de.cpa.verein.core.network.CategoryPatch
import de.cpa.verein.core.network.CategoryRequest
import de.cpa.verein.core.network.InventoryApi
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

/** Longest category name the API accepts. */
const val CATEGORY_NAME_MAX = 40

@Serializable
object CategoriesRoute

data class CategoriesUiState(
    val categories: List<CategoryDto> = emptyList(),
    val loading: Boolean = true,
    val busy: Boolean = false,
    @StringRes val error: Int? = null,
)

/** Vorstand: maintains the stock categories (SPEC-inventory decision 2). */
@HiltViewModel
class CategoriesViewModel
    @Inject
    constructor(
        private val api: InventoryApi,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(CategoriesUiState())
        val state: StateFlow<CategoriesUiState> = mutableState.asStateFlow()

        init {
            perform { }
        }

        fun reload() = perform { }

        /** Returns false (and shows why) when the name is empty, so the dialog stays open. */
        fun add(
            name: String,
            isWeapon: Boolean,
        ): Boolean {
            if (name.isBlank()) {
                mutableState.update { it.copy(error = R.string.categories_error_name) }
                return false
            }
            perform { api.createCategory(CategoryRequest(name.trim(), isWeapon)) }
            return true
        }

        fun edit(
            category: CategoryDto,
            name: String,
            isWeapon: Boolean,
        ): Boolean {
            if (name.isBlank()) {
                mutableState.update { it.copy(error = R.string.categories_error_name) }
                return false
            }
            perform { api.updateCategory(category.id, CategoryPatch(name = name.trim(), isWeapon = isWeapon)) }
            return true
        }

        fun setActive(
            category: CategoryDto,
            active: Boolean,
        ) = perform { api.updateCategory(category.id, CategoryPatch(active = active)) }

        /** Swaps the category with its neighbour ([offset] -1 = up, +1 = down) and renumbers both. */
        fun move(
            category: CategoryDto,
            offset: Int,
        ) {
            val list = mutableState.value.categories
            val from = list.indexOfFirst { it.id == category.id }
            val to = from + offset
            if (from < 0 || to !in list.indices) return
            val other = list[to]
            perform {
                api.updateCategory(category.id, CategoryPatch(sortOrder = to + 1))
                api.updateCategory(other.id, CategoryPatch(sortOrder = from + 1))
            }
        }

        fun delete(category: CategoryDto) = perform { api.deleteCategory(category.id) }

        /** Runs [block], then reloads the list (also after an error, so the screen shows the truth). */
        private fun perform(block: suspend () -> Unit) {
            mutableState.update { it.copy(busy = true, error = null) }
            viewModelScope.launch {
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutableState.update { it.copy(error = inventoryErrorMessage(e.apiErrorCode())) }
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
