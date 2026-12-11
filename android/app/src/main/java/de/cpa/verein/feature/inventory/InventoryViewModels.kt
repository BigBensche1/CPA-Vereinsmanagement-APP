package de.cpa.verein.feature.inventory

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.core.network.AdjustRequest
import de.cpa.verein.core.network.CategoryDto
import de.cpa.verein.core.network.InventoryApi
import de.cpa.verein.core.network.ItemDto
import de.cpa.verein.core.network.MoveRequest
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
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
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
    /** Vorstand: also list archived items. */
    val showArchived: Boolean = false,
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

        fun setShowArchived(show: Boolean) {
            if (show == state.value.showArchived) return
            mutableState.update { it.copy(showArchived = show) }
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
                        val items =
                            api.items(
                                current.categoryId,
                                current.query.trim().ifEmpty { null },
                                archived = if (current.showArchived) true else null,
                            )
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

/** Vorstand actions on the item detail: busy flag, last error, and whether the item was deleted. */
data class ItemActionUiState(
    val saving: Boolean = false,
    @StringRes val error: Int? = null,
    val deleted: Boolean = false,
)

@HiltViewModel
class ItemDetailViewModel
    @Inject
    constructor(
        private val api: InventoryApi,
        savedStateHandle: SavedStateHandle,
    ) : LoadViewModel<ItemDto>({ api.item(savedStateHandle.toRoute<ItemDetailRoute>().itemId) }) {
        private val itemId = savedStateHandle.toRoute<ItemDetailRoute>().itemId
        private val mutableAction = MutableStateFlow(ItemActionUiState())
        val action: StateFlow<ItemActionUiState> = mutableAction.asStateFlow()

        fun move(
            from: String,
            to: String,
            quantity: Int,
            onDone: () -> Unit,
        ) = act(onDone) { api.move(itemId, MoveRequest(from, to, quantity)) }

        fun adjust(
            delta: Int,
            onDone: () -> Unit,
        ) = act(onDone) { api.adjust(itemId, AdjustRequest(delta)) }

        fun setArchived(archived: Boolean) =
            act { api.updateItem(itemId, buildJsonObject { put("archived", archived) }) }

        fun delete() {
            act {
                api.deleteItem(itemId)
                mutableAction.update { it.copy(deleted = true) }
                null
            }
        }

        fun clearError() = mutableAction.update { it.copy(error = null) }

        /** Runs [block]; a returned item replaces the shown one, [onDone] closes the dialog. */
        private fun act(
            onDone: () -> Unit = {},
            block: suspend () -> ItemDto?,
        ) {
            if (mutableAction.value.saving) return
            mutableAction.update { it.copy(saving = true, error = null) }
            viewModelScope.launch {
                try {
                    block()?.let { item -> mutableState.update { it.copy(data = item) } }
                    onDone()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutableAction.update { it.copy(error = inventoryErrorMessage(e.apiErrorCode())) }
                } finally {
                    mutableAction.update { it.copy(saving = false) }
                }
            }
        }
    }
