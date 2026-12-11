package de.cpa.verein.feature.inventory

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.core.network.CategoryDto
import de.cpa.verein.core.network.InventoryApi
import de.cpa.verein.core.network.apiErrorCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

/** Vorstand: new item without [itemId], else edits that item. */
@Serializable
data class ItemFormRoute(
    val itemId: String? = null,
)

data class ItemFormUiState(
    val isEdit: Boolean,
    val input: ItemInput = ItemInput(),
    val categories: List<CategoryDto> = emptyList(),
    val loading: Boolean = true,
    /** False until categories (and the item to edit) arrived; saving is off before that. */
    val loaded: Boolean = false,
    val saving: Boolean = false,
    @StringRes val error: Int? = null,
    val saved: Boolean = false,
) {
    val category: CategoryDto? get() = categories.firstOrNull { it.id == input.categoryId }
}

@HiltViewModel
class ItemFormViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val api: InventoryApi,
    ) : ViewModel() {
        private val itemId = savedStateHandle.toRoute<ItemFormRoute>().itemId
        private val mutableState = MutableStateFlow(ItemFormUiState(isEdit = itemId != null))
        val state: StateFlow<ItemFormUiState> = mutableState.asStateFlow()

        init {
            load()
        }

        fun load() {
            mutableState.update { it.copy(loading = true) }
            perform {
                var categories = api.categories()
                if (itemId != null) {
                    val item = api.item(itemId)
                    // An item may stay in a category that was deactivated since; offer it for this item only.
                    if (categories.none { it.id == item.category.id }) {
                        categories =
                            categories +
                            CategoryDto(
                                item.category.id,
                                item.category.name,
                                item.category.isWeapon,
                                active = false,
                            )
                    }
                    mutableState.update { it.copy(input = item.toInput()) }
                }
                mutableState.update { it.copy(categories = categories, loaded = true) }
            }
        }

        fun update(change: (ItemInput) -> ItemInput) =
            mutableState.update { it.copy(input = change(it.input), error = null) }

        fun save() {
            val s = mutableState.value
            validateItem(s.input, s.category?.isWeapon == true, isEdit = itemId != null)?.let { error ->
                mutableState.update { it.copy(error = error) }
                return
            }
            val body = s.input.toJson(isEdit = itemId != null)
            perform(saving = true) {
                if (itemId == null) api.createItem(body) else api.updateItem(itemId, body)
                mutableState.update { it.copy(saved = true) }
            }
        }

        private fun perform(
            saving: Boolean = false,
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
                    mutableState.update { it.copy(error = inventoryErrorMessage(e.apiErrorCode())) }
                } finally {
                    mutableState.update { it.copy(loading = false, saving = false) }
                }
            }
        }
    }
