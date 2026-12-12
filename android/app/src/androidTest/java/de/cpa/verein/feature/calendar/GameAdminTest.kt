package de.cpa.verein.feature.calendar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import de.cpa.verein.core.network.FieldDto
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.core.network.GameFieldDto
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.components.assertLastItemAboveFab
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class GameAdminTest {
    @get:Rule
    val compose = createComposeRule()

    private val wald = FieldDto("f1", "Waldgelände", "Achleiten 10, 4381 St. Nikola", inUse = true)
    private val halle = FieldDto("f2", "Halle Nord", "Industriestraße 5", active = false)
    private val game =
        GameDto(
            id = "g1",
            startsAt = "2026-12-12T09:00:00.000Z",
            field = GameFieldDto("f1", "Waldgelände", "Achleiten 10, 4381 St. Nikola"),
            signedUpCount = 3,
        )
    private val list = GameListUiState(games = LoadUiState(data = listOf(game), loading = false))

    @Test
    fun mitgliedSeesNoVorstandControls() {
        compose.setContent {
            CpaVereinTheme {
                GameCalendarContent(list, onBack = {}, onRetry = {}, onShowPast = {}, onOpenGame = {})
            }
        }
        compose.onNodeWithTag("calendar_new_game").assertDoesNotExist()
        compose.onNodeWithTag("calendar_fields").assertDoesNotExist()
    }

    @Test
    fun mitgliedCannotEditAGame() {
        compose.setContent {
            CpaVereinTheme { GameDetailContent(LoadUiState(data = game, loading = false), onBack = {}, onRetry = {}) }
        }
        compose.onNodeWithTag("game_edit").assertDoesNotExist()
    }

    @Test
    fun vorstandOpensFormFieldsAndEdit() {
        val opened = mutableListOf<String>()
        compose.setContent {
            CpaVereinTheme {
                GameCalendarContent(
                    list,
                    onBack = {},
                    onRetry = {},
                    onShowPast = {},
                    onOpenGame = {},
                    onNewGame = { opened += "new" },
                    onOpenFields = { opened += "fields" },
                )
            }
        }
        compose.onNodeWithTag("calendar_new_game").performClick()
        compose.onNodeWithTag("calendar_fields").performClick()
        assertEquals(listOf("new", "fields"), opened)
    }

    @Test
    fun vorstandCreatesAGame() {
        var state by mutableStateOf(
            GameFormUiState(
                isEdit = false,
                input = GameInput(date = LocalDate.of(2026, 12, 12)),
                fields = listOf(wald),
                loading = false,
                loaded = true,
            ),
        )
        var saved = 0
        compose.setContent {
            CpaVereinTheme {
                GameFormContent(
                    state = state,
                    onBack = {},
                    onChange = { change -> state = state.copy(input = change(state.input)) },
                    onSave = { saved++ },
                    onSetCancelled = {},
                    onDelete = {},
                    onOpenFields = {},
                )
            }
        }
        compose.onNodeWithText("SA 12.12.2026").assertIsDisplayed()
        compose.onNodeWithTag("game_form_field").performClick()
        compose.onNodeWithTag("game_form_field_f1").performClick()
        compose.onNodeWithTag("game_form_price").performScrollTo().performTextInput("12,5")
        compose.onNodeWithTag("game_form_max").performTextInput("24")
        compose.onNodeWithTag("game_form_delete").assertDoesNotExist()
        compose.onNodeWithTag("game_form_save").performScrollTo().performClick()
        assertEquals(1, saved)
        assertEquals("f1", state.input.fieldId)
        assertEquals("12,5", state.input.price)
        assertEquals("24", state.input.maxPlayers)
    }

    @Test
    fun gameWithSignupsCanOnlyBeCancelled() {
        val cancelled = mutableListOf<Boolean>()
        compose.setContent {
            CpaVereinTheme {
                GameFormContent(
                    state =
                        GameFormUiState(
                            isEdit = true,
                            input = game.toInput(),
                            fields = listOf(wald),
                            signedUpCount = 3,
                            loading = false,
                            loaded = true,
                        ),
                    onBack = {},
                    onChange = {},
                    onSave = {},
                    onSetCancelled = { cancelled += it },
                    onDelete = {},
                    onOpenFields = {},
                )
            }
        }
        compose.onNodeWithTag("game_form_delete").assertDoesNotExist()
        compose.onNodeWithTag("game_form_delete_hint").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("game_form_cancel").performScrollTo().performClick()
        compose.onNodeWithTag("game_form_confirm").performClick()
        assertEquals(listOf(true), cancelled)
    }

    @Test
    fun fieldsAddAndOnlyUnusedCanBeDeleted() {
        val added = mutableListOf<FieldInput>()
        val activated = mutableListOf<Pair<String, Boolean>>()
        compose.setContent {
            CpaVereinTheme {
                FieldsContent(
                    state = FieldsUiState(fields = listOf(wald, halle), loading = false),
                    onBack = {},
                    onAdd = {
                        added += it
                        true
                    },
                    onEdit = { _, _ -> true },
                    onSetActive = { f, a -> activated += f.id to a },
                    onDelete = {},
                )
            }
        }
        compose.onNodeWithText("Industriestraße 5 · deaktiviert").assertIsDisplayed()
        compose.onNodeWithTag("field_actions_Halle Nord", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("field_delete_Halle Nord").assertExists()
        compose.onNodeWithTag("field_toggle_Halle Nord").performClick()
        compose.onNodeWithTag("field_actions_Waldgelände", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("field_delete_Waldgelände").assertDoesNotExist()
        compose.onNodeWithTag("field_toggle_Waldgelände").performClick()
        compose.onNodeWithTag("field_toggle_Waldgelände_dismiss").performClick()
        compose.onNodeWithTag("fields_add").performClick()
        compose.onNodeWithTag("field_name").performTextInput("Steinbruch")
        compose.onNodeWithTag("field_address").performTextInput("Am Bruch 1")
        compose.onNodeWithTag("field_save").performClick()
        assertEquals(listOf(FieldInput("Steinbruch", "Am Bruch 1", "")), added)
        compose.onNodeWithTag("field_name").assertDoesNotExist()
        assertEquals(listOf("f2" to true), activated)

        // Tapping a field edits it.
        compose.onNodeWithTag("field_Waldgelände").performClick()
        compose.onNodeWithTag("field_name").assertIsDisplayed()
    }

    @Test
    fun lastFieldStaysAboveTheButton() {
        val many = (1..10).map { FieldDto("x$it", "Feld $it", "Straße $it") }
        compose.setContent {
            CpaVereinTheme {
                FieldsContent(
                    state = FieldsUiState(fields = many, loading = false),
                    onBack = {},
                    onAdd = { true },
                    onEdit = { _, _ -> true },
                    onSetActive = { _, _ -> },
                    onDelete = {},
                )
            }
        }
        compose.assertLastItemAboveFab("fields_list", many.lastIndex, "field_Feld 10", "fields_add")
    }
}
