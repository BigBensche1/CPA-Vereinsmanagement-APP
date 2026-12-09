package de.cpa.verein.feature.time

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import de.cpa.verein.core.network.TimeEntryDto
import de.cpa.verein.core.network.TimeSummaryDto
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MyTimeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val entries =
        listOf(
            TimeEntryDto("e1", "m", "2026-12-05", 135, "a", "Platzpflege", note = "Hecke", editable = true),
            TimeEntryDto(
                "e2",
                "m",
                "2026-09-01",
                60,
                "a",
                "Spieltag-Orga",
                editable = false,
                createdByName = "Benji",
            ),
        )

    private fun show(
        state: MyTimeUiState,
        onYear: (Int) -> Unit = {},
    ) = compose.setContent {
        CpaVereinTheme { MyTimeContent(state, onBack = {}, onYear = onYear, onRetry = {}) }
    }

    @Test
    fun showsTotalsAndEntriesGroupedByMonth() {
        show(MyTimeUiState(2026, 2026, TimeSummaryDto(135, 195, 195), entries, loading = false))
        compose.onNodeWithTag("time_summary_month").assertTextEquals("2 Std 15 Min")
        compose.onNodeWithTag("time_summary_year").assertTextEquals("3 Std 15 Min")
        compose.onNodeWithTag("time_month_2026-12").assertIsDisplayed()
        compose.onNodeWithText("2 Std 15 Min · Platzpflege").assertIsDisplayed()
        compose.onNodeWithText("05.12.2026 · Hecke").assertIsDisplayed()
    }

    @Test
    fun marksLockedEntriesAndWhoEnteredThem() {
        show(MyTimeUiState(2026, 2026, TimeSummaryDto(0, 0, 0), entries, loading = false))
        compose.onNodeWithText("eingetragen von Benji").assertIsDisplayed()
        compose.onNodeWithContentDescription("Älter als 2 Monate, nicht mehr änderbar").assertIsDisplayed()
    }

    @Test
    fun showsEmptyStateAndSwitchesYears() {
        val years = mutableListOf<Int>()
        show(MyTimeUiState(2026, 2026, TimeSummaryDto(0, 0, 0), emptyList(), loading = false)) { years += it }
        compose.onNodeWithTag("state_empty").assertIsDisplayed()
        compose.onNodeWithTag("time_next_year").assertIsNotEnabled()
        compose.onNodeWithTag("time_prev_year").performClick()
        assertEquals(listOf(2025), years)
    }

    @Test
    fun showsErrorWithRetryWhenNothingLoaded() {
        show(MyTimeUiState(2026, 2026, loading = false, error = de.cpa.verein.R.string.error_offline))
        compose.onNodeWithTag("state_error").assertIsDisplayed()
    }
}
