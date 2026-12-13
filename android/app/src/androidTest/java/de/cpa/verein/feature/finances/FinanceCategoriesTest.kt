package de.cpa.verein.feature.finances

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import de.cpa.verein.core.network.FinanceCategoryDto
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FinanceCategoriesTest {
    @get:Rule
    val compose = createComposeRule()

    private val beitrag = FinanceCategoryDto("i1", "INCOME", "Mitgliedsbeitrag", 1, true, inUse = true)
    private val spielgebuehr = FinanceCategoryDto("i2", "INCOME", "Spielgebühr", 2, true, systemKey = "GAME_FEE")
    private val spende = FinanceCategoryDto("i3", "INCOME", "Spende", 3, true)
    private val miete = FinanceCategoryDto("e1", "EXPENSE", "Spielfeldmiete", 1, true)
    private val all = listOf(beitrag, spielgebuehr, spende, miete)

    private class Calls {
        val added = mutableListOf<String>()
        val moved = mutableListOf<Pair<String, Int>>()
        val deleted = mutableListOf<String>()
        val types = mutableListOf<String>()
    }

    private fun show(type: String = "INCOME"): Calls {
        val calls = Calls()
        compose.setContent {
            CpaVereinTheme {
                FinanceCategoriesContent(
                    state = FinanceCategoriesUiState(type = type, categories = all, loading = false),
                    onBack = {},
                    onType = { calls.types += it },
                    actions =
                        FinanceCategoryActions(
                            onAdd = {
                                calls.added += it
                                true
                            },
                            onRename = { _, _ -> true },
                            onSetActive = { _, _ -> },
                            onMove = { c, offset -> calls.moved += c.id to offset },
                            onDelete = { calls.deleted += it.id },
                        ),
                )
            }
        }
        return calls
    }

    @Test
    fun showsOneTypeAndSwitches() {
        val calls = show()
        compose.onNodeWithTag("fin_category_i1").assertIsDisplayed()
        compose.onNodeWithTag("fin_category_e1").assertDoesNotExist()
        compose.onNodeWithTag("fin_categories_type_EXPENSE").performClick()
        assertEquals(listOf("EXPENSE"), calls.types)
    }

    @Test
    fun systemCategoryHasNoMenuButSaysWhy() {
        show()
        compose.onNodeWithTag("fin_category_actions_i2", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Für Spieltag-Einnahmen", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun usedCategoryCannotBeDeletedUnusedCan() {
        val calls = show()
        compose.onNodeWithTag("fin_category_actions_i1", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("fin_category_delete_i1").assertDoesNotExist()
        compose.onNodeWithTag("fin_category_toggle_i1").assertIsDisplayed()
        compose.onNodeWithTag("fin_category_toggle_i1").performClick()
        compose.onNodeWithText("Abbrechen").performClick()
        compose.onNodeWithTag("fin_category_actions_i3", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("fin_category_delete_i3").performClick()
        compose.onNodeWithText("Löschen").performClick()
        assertEquals(listOf("i3"), calls.deleted)
    }

    @Test
    fun reordersWithinTheList() {
        val calls = show()
        compose.onNodeWithTag("fin_category_up_i1", useUnmergedTree = true).assertIsNotEnabled()
        compose.onNodeWithTag("fin_category_down_i3", useUnmergedTree = true).assertIsNotEnabled()
        compose.onNodeWithTag("fin_category_up_i3", useUnmergedTree = true).performClick()
        assertEquals(listOf("i3" to -1), calls.moved)
    }

    @Test
    fun addsACategory() {
        val calls = show()
        compose.onNodeWithTag("fin_categories_add").performClick()
        compose.onNodeWithTag("fin_category_name").performTextInput("Sponsoring")
        compose.onNodeWithTag("fin_category_save").performClick()
        assertEquals(listOf("Sponsoring"), calls.added)
        compose.onNodeWithTag("fin_category_name").assertDoesNotExist()
    }
}
