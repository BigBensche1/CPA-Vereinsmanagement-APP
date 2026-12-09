package de.cpa.verein.feature.time

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.cpa.verein.R
import de.cpa.verein.core.network.ActivityDto
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class TimeEntryFormTest {
    @get:Rule
    val compose = createComposeRule()

    private val activities =
        listOf(
            ActivityDto("a", "Platzpflege", noteRequired = false),
            ActivityDto("s", "Sonstiges", noteRequired = true),
        )

    private fun state(
        isEdit: Boolean = false,
        activityId: String? = "a",
        error: Int? = null,
    ) = EntryFormUiState(
        isEdit = isEdit,
        canWriteAll = false,
        today = LocalDate.of(2026, 12, 9),
        date = LocalDate.of(2026, 12, 1),
        minutes = 90,
        activityId = activityId,
        note = "",
        activities = activities,
        loading = false,
        error = error,
    )

    @Test
    fun durationChipsAndHourButtonsChangeTheMinutes() {
        var minutes by mutableStateOf(90)
        compose.setContent {
            CpaVereinTheme {
                TimeEntryFormContent(
                    state = state().copy(minutes = minutes),
                    onBack = {},
                    onDate = {},
                    onMinutes = { minutes = it },
                    onActivity = {},
                    onNote = {},
                    onSave = {},
                    onDelete = {},
                )
            }
        }
        compose.onNodeWithTag("time_duration_total").assertTextEquals("1 Std 30 Min")
        compose.onNodeWithTag("time_quarter_45").performClick()
        assertEquals(105, minutes)
        compose.onNodeWithTag("time_hours_plus").performClick()
        assertEquals(165, minutes)
        compose.onNodeWithTag("time_duration_total").assertTextEquals("2 Std 45 Min")
    }

    @Test
    fun showsDateActivityAndRequiredNoteHint() {
        compose.setContent {
            CpaVereinTheme {
                TimeEntryFormContent(state(activityId = "s"), {}, {}, {}, {}, {}, {}, {})
            }
        }
        compose.onNodeWithText("01.12.2026").assertIsDisplayed()
        compose.onNodeWithText("Sonstiges").assertIsDisplayed()
        compose.onNodeWithText("Notiz (Pflicht)").assertIsDisplayed()
    }

    @Test
    fun choosesAnActivityFromTheList() {
        var chosen: String? = null
        compose.setContent {
            CpaVereinTheme {
                TimeEntryFormContent(state(activityId = null), {}, {}, {}, { chosen = it }, {}, {}, {})
            }
        }
        compose.onNodeWithTag("time_activity").performClick()
        compose.onNodeWithTag("time_activity_s").performClick()
        assertEquals("s", chosen)
    }

    @Test
    fun savesAndShowsErrors() {
        var saved = false
        compose.setContent {
            CpaVereinTheme {
                TimeEntryFormContent(
                    state(error = R.string.time_error_window),
                    {},
                    {},
                    {},
                    {},
                    {},
                    { saved = true },
                    {},
                )
            }
        }
        compose
            .onNodeWithTag("time_form_error")
            .performScrollTo()
            .assertTextEquals("Einträge sind nur für die letzten 2 Monate möglich.")
        compose.onNodeWithTag("time_save").performScrollTo().performClick()
        assertTrue(saved)
    }

    @Test
    fun deleteAsksForConfirmationInEditMode() {
        var deleted = false
        compose.setContent {
            CpaVereinTheme {
                TimeEntryFormContent(state(isEdit = true), {}, {}, {}, {}, {}, {}, { deleted = true })
            }
        }
        compose.onNodeWithTag("time_delete").performScrollTo().performClick()
        assertEquals(false, deleted)
        compose.onNodeWithTag("time_delete_confirm").performClick()
        assertTrue(deleted)
    }
}
