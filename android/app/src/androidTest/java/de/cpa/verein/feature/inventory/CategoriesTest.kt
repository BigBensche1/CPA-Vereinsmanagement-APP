package de.cpa.verein.feature.inventory

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import de.cpa.verein.core.network.CategoryDto
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CategoriesTest {
    @get:Rule
    val compose = createComposeRule()

    private val weapons = CategoryDto("c1", "Waffen", isWeapon = true, sortOrder = 1, inUse = true)
    private val bbs = CategoryDto("c2", "BBs & Gas", sortOrder = 2)

    @Test
    fun vorstandAddsRenamesReordersAndDeactivates() {
        val added = mutableListOf<Pair<String, Boolean>>()
        val edited = mutableListOf<Triple<String, String, Boolean>>()
        val moved = mutableListOf<Pair<String, Int>>()
        val active = mutableListOf<Pair<String, Boolean>>()
        val deleted = mutableListOf<String>()
        compose.setContent {
            CpaVereinTheme {
                CategoriesContent(
                    CategoriesUiState(categories = listOf(weapons, bbs), loading = false),
                    onBack = {},
                    onAdd = { name, weapon ->
                        added += name to weapon
                        true
                    },
                    onEdit = { c, name, weapon ->
                        edited += Triple(c.id, name, weapon)
                        true
                    },
                    onSetActive = { c, a -> active += c.id to a },
                    onMove = { c, offset -> moved += c.id to offset },
                    onDelete = { deleted += it.id },
                )
            }
        }
        compose.onNodeWithTag("categories_add").performClick()
        compose.onNodeWithTag("category_name").performTextInput("Funk")
        compose.onNodeWithTag("category_save").performClick()
        assertEquals(listOf("Funk" to false), added)

        compose.onNodeWithTag("category_up_c1").assertIsNotEnabled()
        compose.onNodeWithTag("category_up_c2").performClick()
        assertEquals(listOf("c2" to -1), moved)

        compose.onNodeWithTag("category_toggle_c2").performClick()
        assertEquals(listOf("c2" to false), active)

        // Waffen has items: no delete; BBs & Gas can be deleted.
        compose.onNodeWithTag("category_delete_c1").assertDoesNotExist()
        compose.onNodeWithTag("category_delete_c2").performClick()
        compose.onNodeWithTag("categories_delete_confirm").performClick()
        assertEquals(listOf("c2"), deleted)

        compose.onNodeWithTag("category_edit_c1").performClick()
        compose.onNodeWithTag("category_name").performTextClearance()
        compose.onNodeWithTag("category_name").performTextInput("Mietwaffen")
        compose.onNodeWithTag("category_save").performClick()
        assertEquals(listOf(Triple("c1", "Mietwaffen", true)), edited)
    }

    @Test
    fun memberHasNoEntryToCategories() {
        compose.setContent {
            CpaVereinTheme {
                StockListContent(
                    StockListUiState(items = LoadUiState(emptyList(), loading = false)),
                    onBack = {},
                    onRetry = {},
                    onQueryChange = {},
                    onCategory = {},
                    onOpenItem = {},
                )
            }
        }
        compose.onNodeWithTag("stock_categories").assertDoesNotExist()
        compose.onNodeWithTag("stock_new_item").assertDoesNotExist()
        compose.onNodeWithTag("stock_show_archived").assertDoesNotExist()
    }
}
