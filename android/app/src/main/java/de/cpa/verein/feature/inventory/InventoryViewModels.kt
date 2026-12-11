package de.cpa.verein.feature.inventory

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.core.network.CategoryDto
import de.cpa.verein.core.network.InventoryApi
import de.cpa.verein.core.network.ItemDto
import de.cpa.verein.core.network.apiErrorCode
import de.cpa.verein.feature.time.loadError
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.feature.tokens.LoadViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable
object StockListRoute

@Serializable
data class ItemDetailRoute(
    val itemId: String,
)

/** Stock list with the search text, the chosen category ([categoryId] null = all) and the chips. */
data class StockListUiState(
    val query: String = "",
    val categoryId: String? = null,
    val categories: List<CategoryDto> = emptyList(),
    val items: LoadUiState<List<ItemDto>> = LoadUiState(),
)

/** Wait after the last key before searching, so typing doesn't send a request per letter. */
private const val SEARCH_DELAY_MS = 300L

@HiltViewModel
class StockListViewModel
    @Inject
    constructor(
        private val api: InventoryApi,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(StockListUiState())
        val state: StateFlow<StockListUiState> = mutableState.asStateFlow()
        private var loading: Job? = null

        fun setQuery(query: String) {
            mutableState.update { it.copy(query = query) }
            load(SEARCH_DELAY_MS)
        }

        fun setCategory(categoryId: String?) {
            if (categoryId == state.value.categoryId) return
            mutableState.update { it.copy(categoryId = categoryId) }
            load()
        }

        fun reload() = load()

        private fun load(delayMs: Long = 0) {
            mutableState.update { it.copy(items = it.items.copy(loading = true, error = null)) }
            loading?.cancel()
            loading =
                viewModelScope.launch {
                    delay(delayMs)
                    val current = state.value
                    try {
                        val categories = if (current.categories.isEmpty()) api.categories() else current.categories
                        val items = api.items(current.categoryId, current.query.trim().ifEmpty { null })
                        mutableState.update {
                            it.copy(categories = categories, items = it.items.copy(data = items, loading = false))
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        mutableState.update {
                            it.copy(items = it.items.copy(error = loadError(e.apiErrorCode()), loading = false))
                        }
                    }
                }
        }
    }

@HiltViewModel
class ItemDetailViewModel
    @Inject
    constructor(
        api: InventoryApi,
        savedStateHandle: SavedStateHandle,
    ) : LoadViewModel<ItemDto>({ api.item(savedStateHandle.toRoute<ItemDetailRoute>().itemId) })
