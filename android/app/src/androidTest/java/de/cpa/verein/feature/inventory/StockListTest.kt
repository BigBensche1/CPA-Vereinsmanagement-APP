package de.cpa.verein.feature.inventory

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import de.cpa.verein.core.network.CategoryDto
import de.cpa.verein.core.network.ItemCategoryDto
import de.cpa.verein.core.network.ItemDto
import de.cpa.verein.core.network.QuantitiesDto
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class StockListTest {
    @get:Rule
    val compose = createComposeRule()

    private val weapons = ItemCategoryDto("c1", "Waffen", isWeapon = true)
    private val masks = ItemCategoryDto("c2", "Schutzausrüstung")
    private val gun =
        ItemDto(
            id = "i1",
            itemNo = "G-01",
            name = "M4 Mietwaffe",
            category = weapons,
            quantities = QuantitiesDto(inStock = 1, internal = 1, total = 2),
            valueCents = 25000,
            lendingPriceCents = 1500,
            joule = 1.14,
            notes = "Akku liegt im Koffer",
        )
    private val mask =
        ItemDto(
            id = "i2",
            itemNo = "S-01",
            name = "Vollmaske",
            category = masks,
            quantities = QuantitiesDto(inStock = 0, internal = 2, total = 2),
            valueCents = 4000,
        )
    private val categories = listOf(CategoryDto("c1", "Waffen", isWeapon = true), CategoryDto("c2", "Schutzausrüstung"))

    @Test
    fun listShowsSectionsAndItemsAndFilters() {
        val opened = mutableListOf<ItemDto>()
        val chosen = mutableListOf<String?>()
        val typed = mutableListOf<String>()
        compose.setContent {
            CpaVereinTheme {
                StockListContent(
                    StockListUiState(categories = categories, items = LoadUiState(listOf(gun, mask), loading = false)),
                    onBack = {},
                    onRetry = {},
                    onQueryChange = { typed += it },
                    onCategory = { chosen += it },
                    onOpenItem = { opened += it },
                )
            }
        }
        compose.onNodeWithTag("stock_section_c1", useUnmergedTree = true).assertTextEquals("Waffen")
        compose.onNodeWithText("M4 Mietwaffe").assertIsDisplayed()
        compose.onNodeWithText("G-01 · 1,14 J").assertIsDisplayed()
        compose.onNodeWithText("Wert 250 € · Leihe 15 €").assertIsDisplayed()
        compose.onNodeWithTag("item_available_i1", useUnmergedTree = true).assertTextEquals("1 von 2 verfügbar")
        compose.onNodeWithTag("stock_list").performScrollToNode(hasTestTag("item_i2"))
        compose.onNodeWithText("Wert 40 € · Leihe kostenlos").assertIsDisplayed()
        compose.onNodeWithTag("item_available_i2", useUnmergedTree = true).assertTextEquals("0 von 2 verfügbar")
        compose.onNodeWithTag("item_i2").performClick()
        assertEquals(listOf(mask), opened)
        compose.onNodeWithTag("stock_list").performScrollToNode(hasTestTag("stock_chips"))
        compose.onNodeWithTag("stock_chip_c2").performClick()
        compose.onNodeWithTag("stock_chip_all").performClick()
        assertEquals(listOf("c2", null), chosen)
        compose.onNodeWithTag("stock_search").performTextInput("mask")
        assertEquals(listOf("mask"), typed)
    }

    @Test
    fun emptyStatesDependOnFilter() {
        compose.setContent {
            CpaVereinTheme {
                StockListContent(
                    StockListUiState(query = "xyz", items = LoadUiState(emptyList(), loading = false)),
                    onBack = {},
                    onRetry = {},
                    onQueryChange = {},
                    onCategory = {},
                    onOpenItem = {},
                )
            }
        }
        compose.onNodeWithText("Keine passenden Artikel.").assertIsDisplayed()
    }

    @Test
    fun detailShowsAllFieldsAndQuantities() {
        compose.setContent {
            CpaVereinTheme { ItemDetailContent(LoadUiState(gun, loading = false), onBack = {}, onRetry = {}) }
        }
        compose.onNodeWithTag("item_no", useUnmergedTree = true).assertTextEquals("G-01")
        compose.onNodeWithTag("item_joule", useUnmergedTree = true).assertTextEquals("1,14 J")
        compose.onNodeWithTag("item_value", useUnmergedTree = true).assertTextEquals("250 €")
        compose.onNodeWithTag("item_price", useUnmergedTree = true).assertTextEquals("15 €")
        compose.onNodeWithTag("item_detail").performScrollToNode(hasTestTag("quantities"))
        compose.onNodeWithTag("qty_in_stock", useUnmergedTree = true).assertTextEquals("1")
        compose.onNodeWithTag("qty_internal", useUnmergedTree = true).assertTextEquals("1")
        compose.onNodeWithTag("qty_total", useUnmergedTree = true).assertTextEquals("2")
        compose.onNodeWithTag("item_detail").performScrollToNode(hasTestTag("notes"))
        compose.onNodeWithText("Akku liegt im Koffer").assertIsDisplayed()
        compose.onNodeWithTag("item_edit").assertDoesNotExist()
    }
}
