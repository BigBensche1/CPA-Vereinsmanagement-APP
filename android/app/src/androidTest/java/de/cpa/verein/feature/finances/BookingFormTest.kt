package de.cpa.verein.feature.finances

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import de.cpa.verein.core.network.FinanceCategoryDto
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class BookingFormTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 13)
    private val categories =
        listOf(
            FinanceCategoryDto("c1", "INCOME", "Spende", 1, true),
            FinanceCategoryDto("c2", "EXPENSE", "Verpflegung", 1, true),
        )

    /** Runs the form against a local state, like the view model does; returns the last input saved. */
    private fun show(): () -> BookingInput? {
        var saved: BookingInput? = null
        compose.setContent {
            var state by remember {
                mutableStateOf(
                    BookingFormUiState(today = today, categories = categories, loaded = true),
                )
            }
            CpaVereinTheme {
                BookingFormContent(
                    state = state,
                    onBack = {},
                    onChange = { change ->
                        val next = change(state.input)
                        val keep = categories.any { it.id == next.categoryId && it.type == next.kind }
                        state = state.copy(input = if (keep) next else next.copy(categoryId = null), error = null)
                    },
                    onSave = {
                        val error = validateBooking(state.input, today)
                        if (error != null) state = state.copy(error = error) else saved = state.input
                    },
                    onRetry = {},
                )
            }
        }
        return { saved }
    }

    @Test
    fun expenseNeedsAmountAndCategory() {
        val saved = show()
        compose.onNodeWithTag("booking_save").performScrollTo().performClick()
        compose.onNodeWithTag("booking_error").assertIsDisplayed()
        compose.onNodeWithTag("booking_amount").performTextInput("12,50")
        compose.onNodeWithTag("booking_category").performScrollTo().performClick()
        compose.onNodeWithTag("booking_category_c1").assertDoesNotExist()
        compose.onNodeWithTag("booking_category_c2").performClick()
        compose.onNodeWithTag("booking_save").performScrollTo().performClick()
        assertEquals(BookingInput(kind = "EXPENSE", amount = "12,50", date = today, categoryId = "c2"), saved())
    }

    @Test
    fun transferHasNoCategoryAndShowsTheTarget() {
        val saved = show()
        compose.onNodeWithTag("booking_kind_TRANSFER").performClick()
        compose.onNodeWithTag("booking_category").assertDoesNotExist()
        compose.onNodeWithTag("booking_to_account").assertTextEquals("Nach: Vereinskonto")
        compose.onNodeWithTag("booking_account_VEREINSKONTO").performClick()
        compose.onNodeWithTag("booking_to_account").assertTextEquals("Nach: Barkasse")
        compose.onNodeWithTag("booking_amount").performTextInput("100")
        compose.onNodeWithTag("booking_save").performScrollTo().performClick()
        assertEquals("TRANSFER", saved()?.kind)
        assertEquals(BARKASSE, saved()?.toAccount)
    }

    @Test
    fun switchingTypeDropsTheCategory() {
        val saved = show()
        compose.onNodeWithTag("booking_category").performScrollTo().performClick()
        compose.onNodeWithTag("booking_category_c2").performClick()
        compose.onNodeWithTag("booking_kind_INCOME").performScrollTo().performClick()
        compose.onNodeWithTag("booking_amount").performTextInput("5")
        compose.onNodeWithTag("booking_save").performScrollTo().performClick()
        compose.onNodeWithTag("booking_error").assertTextEquals("Bitte eine Kategorie wählen.")
        assertEquals(null, saved())
    }
}
