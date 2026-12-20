package de.cpa.verein.feature.calendar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

/** SPEC-club-calendar story 3: the Vorstand's form with kind and colour. */
class ClubEventFormTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun kindSetsColourAndSaveSendsTheChoice() {
        var saved: ClubEventInput? = null
        compose.setContent {
            CpaVereinTheme {
                var state by remember {
                    mutableStateOf(ClubEventFormUiState(input = ClubEventInput(date = LocalDate.of(2026, 12, 20))))
                }
                ClubEventFormContent(
                    state = state,
                    onBack = {},
                    onChange = { change -> state = state.copy(input = change(state.input)) },
                    onSave = {
                        val error = state.input.error()
                        if (error == null) saved = state.input else state = state.copy(error = error)
                    },
                    onDelete = {},
                )
            }
        }
        compose.onNodeWithTag("club_form_save").performScrollTo().performClick()
        compose.onNodeWithTag("club_form_error").assertIsDisplayed()

        compose.onNodeWithTag("club_form_title").performScrollTo().performTextInput("Weihnachtsfeier")
        compose.onNodeWithTag("club_kind_FEIER").performClick()
        compose.onNodeWithTag("club_color_YELLOW").assertIsSelected()
        compose.onNodeWithTag("club_color_RED").performClick()
        compose.onNodeWithTag("club_color_RED").assertIsSelected()
        compose.onNodeWithTag("club_form_vorstand_only").performScrollTo().performClick()
        compose.onNodeWithTag("club_form_save").performScrollTo().performClick()
        assertEquals("Weihnachtsfeier", saved?.title)
        assertEquals(ClubKind.FEIER, saved?.kind)
        assertEquals(ClubColor.RED, saved?.color)
        assertEquals(true, saved?.vorstandOnly)
        compose.onNodeWithTag("club_form_delete").assertDoesNotExist()
    }
}
