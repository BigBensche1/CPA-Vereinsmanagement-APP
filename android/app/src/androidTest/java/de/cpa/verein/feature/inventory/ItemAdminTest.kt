package de.cpa.verein.feature.inventory

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import de.cpa.verein.R
import de.cpa.verein.core.network.CategoryDto
import de.cpa.verein.core.network.ItemCategoryDto
import de.cpa.verein.core.network.ItemDto
import de.cpa.verein.core.network.QuantitiesDto
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ItemAdminTest {
    @get:Rule
    val compose = createComposeRule()

    private val categories = listOf(CategoryDto("c1", "Waffen", isWeapon = true), CategoryDto("c2", "Schutzausrüstung"))
    private val gun =
        ItemDto(
            "i1",
            "G-01",
            "M4 Mietwaffe",
            ItemCategoryDto("c1", "Waffen", true),
            QuantitiesDto(inStock = 3, total = 3),
            valueCents = 25000,
            lendingPriceCents = 1500,
            joule = 1.14,
        )

    @Test
    fun vorstandCreatesAnItem() {
        var state by mutableStateOf(
            ItemFormUiState(isEdit = false, categories = categories, loading = false, loaded = true),
        )
        var saves = 0
        compose.setContent {
            CpaVereinTheme {
                ItemFormContent(
                    state = state,
                    onBack = {},
                    onChange = { change -> state = state.copy(input = change(state.input)) },
                    onSave = { saves++ },
                )
            }
        }
        compose.onNodeWithTag("item_form_joule").assertDoesNotExist()
        compose.onNodeWithTag("item_form_category").performClick()
        compose.onNodeWithTag("item_form_category_c1").performClick()
        compose.onNodeWithTag("item_form_item_no").performTextInput("G-07")
        compose.onNodeWithTag("item_form_name").performTextInput("G36 Mietwaffe")
        compose.onNodeWithTag("item_form_joule").performTextInput("1,2")
        compose.onNodeWithTag("item_form_value").performTextInput("300")
        compose.onNodeWithTag("item_form_price").performTextInput("15")
        compose.onNodeWithTag("item_form_quantity").performScrollTo().performTextClearance()
        compose.onNodeWithTag("item_form_quantity").performTextInput("2")
        compose.onNodeWithTag("item_form_save").performScrollTo().performClick()
        assertEquals(1, saves)
        assertEquals(
            ItemInput("c1", "G-07", "G36 Mietwaffe", joule = "1,2", value = "300", lendingPrice = "15", quantity = "2"),
            state.input,
        )
        assertEquals(null, validateItem(state.input, isWeapon = true, isEdit = false))
        // Leaving the weapon category clears joule and hides the field.
        compose.onNodeWithTag("item_form_category").performScrollTo().performClick()
        compose.onNodeWithTag("item_form_category_c2").performClick()
        compose.onNodeWithTag("item_form_joule").assertDoesNotExist()
        assertEquals("", state.input.joule)
    }

    @Test
    fun vorstandMovesOneUnitToInternal() {
        val moves = mutableListOf<Triple<String, String, Int>>()
        var edits = 0
        compose.setContent {
            CpaVereinTheme {
                ItemDetailContent(
                    LoadUiState(gun, loading = false),
                    onBack = {},
                    onRetry = {},
                    admin =
                        ItemAdmin(
                            action = ItemActionUiState(),
                            onEdit = { edits++ },
                            onMove = { from, to, quantity, done ->
                                moves += Triple(from, to, quantity)
                                done()
                            },
                            onAdjust = { _, _ -> },
                            onSetArchived = {},
                            onDelete = {},
                        ),
                )
            }
        }
        compose.onNodeWithTag("item_edit").performClick()
        assertEquals(1, edits)
        compose.onNodeWithTag("item_detail").performScrollToNode(hasTestTag("item_move"))
        compose.onNodeWithTag("item_move").performClick()
        compose.onNodeWithTag("item_dialog_hint").assertTextEquals("Höchstens 3 Stück.")
        compose.onNodeWithTag("item_dialog_quantity").performTextClearance()
        compose.onNodeWithTag("item_dialog_quantity").performTextInput("4")
        compose.onNodeWithTag("item_dialog_confirm").assertIsNotEnabled()
        compose.onNodeWithTag("item_dialog_quantity").performTextClearance()
        compose.onNodeWithTag("item_dialog_quantity").performTextInput("1")
        compose.onNodeWithTag("item_dialog_confirm").performClick()
        assertEquals(listOf(Triple("in_stock", "internal", 1)), moves)
        compose.onNodeWithTag("item_dialog_quantity").assertDoesNotExist()
    }

    @Test
    fun writeOffKeepsOneUnitAndErrorsShow() {
        val deltas = mutableListOf<Int>()
        compose.setContent {
            CpaVereinTheme {
                ItemDetailContent(
                    LoadUiState(gun, loading = false),
                    onBack = {},
                    onRetry = {},
                    admin =
                        ItemAdmin(
                            action = ItemActionUiState(error = R.string.item_error_in_use),
                            onEdit = {},
                            onMove = { _, _, _, _ -> },
                            onAdjust = { delta, _ -> deltas += delta },
                            onSetArchived = {},
                            onDelete = {},
                        ),
                )
            }
        }
        compose.onNodeWithTag("item_detail").performScrollToNode(hasTestTag("item_admin_error"))
        compose.onNodeWithTag("item_admin_error", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("item_adjust").performClick()
        compose.onNodeWithTag("item_adjust_remove").performClick()
        compose.onNodeWithTag("item_dialog_hint").assertTextEquals("Höchstens 2 Stück, eines muss bleiben.")
        compose.onNodeWithTag("item_dialog_quantity").performTextClearance()
        compose.onNodeWithTag("item_dialog_quantity").performTextInput("2")
        compose.onNodeWithTag("item_dialog_confirm").performClick()
        assertEquals(listOf(-2), deltas)
    }

    @Test
    fun deleteIsInTheMenuAndAsksFirst() {
        var deletes = 0
        compose.setContent {
            CpaVereinTheme {
                ItemDetailContent(
                    LoadUiState(gun, loading = false),
                    onBack = {},
                    onRetry = {},
                    admin =
                        ItemAdmin(
                            action = ItemActionUiState(),
                            onEdit = {},
                            onMove = { _, _, _, _ -> },
                            onAdjust = { _, _ -> },
                            onSetArchived = {},
                            onDelete = { deletes++ },
                        ),
                )
            }
        }
        compose.onNodeWithTag("item_detail").performScrollToNode(hasTestTag("item_admin"))
        compose.onNodeWithTag("item_actions").performClick()
        compose.onNodeWithTag("item_delete").performClick()
        compose.onNodeWithTag("item_delete_dismiss").performClick()
        assertEquals(0, deletes)
        compose.onNodeWithTag("item_actions").performClick()
        compose.onNodeWithTag("item_delete").performClick()
        compose.onNodeWithTag("item_delete_confirm").performClick()
        assertEquals(1, deletes)
    }

    @Test
    fun memberSeesNoAdminControls() {
        compose.setContent {
            CpaVereinTheme { ItemDetailContent(LoadUiState(gun, loading = false), onBack = {}, onRetry = {}) }
        }
        compose.onNodeWithTag("item_no", useUnmergedTree = true).assertTextEquals("G-01")
        compose.onNodeWithTag("item_edit").assertDoesNotExist()
        compose.onNodeWithTag("item_admin").assertDoesNotExist()
    }

    @Test
    fun stockListShowsFabAndArchivedOnlyForVorstand() {
        val archived = mutableListOf<Boolean>()
        var news = 0
        compose.setContent {
            CpaVereinTheme {
                StockListContent(
                    StockListUiState(
                        showArchived = true,
                        items = LoadUiState(listOf(gun.copy(archived = true)), loading = false),
                    ),
                    onBack = {},
                    onRetry = {},
                    onQueryChange = {},
                    onCategory = {},
                    onOpenItem = {},
                    onNewItem = { news++ },
                    onShowArchived = { archived += it },
                )
            }
        }
        compose.onNodeWithTag("badge_archived", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("stock_show_archived").performClick()
        assertEquals(listOf(false), archived)
        compose.onNodeWithTag("stock_new_item").performClick()
        assertEquals(1, news)
    }
}
