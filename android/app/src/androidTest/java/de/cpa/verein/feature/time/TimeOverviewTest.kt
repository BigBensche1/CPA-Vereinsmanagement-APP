package de.cpa.verein.feature.time

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import de.cpa.verein.core.network.MemberHoursDto
import de.cpa.verein.core.network.TimeEntryDto
import de.cpa.verein.core.network.TimeOverviewDto
import de.cpa.verein.core.network.TimeSummaryDto
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TimeOverviewTest {
    @get:Rule
    val compose = createComposeRule()

    private val overview =
        TimeOverviewDto(
            2026,
            420,
            listOf(
                MemberHoursDto("b", "Bert", "deactivated", 240, 0),
                MemberHoursDto("a", "Anna", "active", 180, 60),
            ),
        )

    @Test
    fun mitgliedSeesNoVorstandTiles() {
        compose.setContent {
            CpaVereinTheme {
                MyTimeContent(MyTimeUiState(2026, 2026, TimeSummaryDto(0, 0, 0), loading = false), {}, {}, {})
            }
        }
        compose.onNodeWithTag("time_open_overview").assertDoesNotExist()
    }

    @Test
    fun vorstandOpensTheOverviewFromMeineStunden() {
        var opened = false
        compose.setContent {
            CpaVereinTheme {
                MyTimeContent(
                    MyTimeUiState(2026, 2026, TimeSummaryDto(0, 0, 0), loading = false),
                    onBack = {},
                    onYear = {},
                    onRetry = {},
                    onOpenOverview = { opened = true },
                )
            }
        }
        compose.onNodeWithTag("time_open_activities").assertIsNotEnabled()
        compose.onNodeWithTag("time_open_overview").performClick()
        assertTrue(opened)
    }

    @Test
    fun overviewShowsClubTotalAndOpensAMember() {
        val opened = mutableListOf<String>()
        compose.setContent {
            CpaVereinTheme {
                TimeOverviewContent(YearUiState(2026, 2026, overview, loading = false), {}, {}, {}, {
                    opened +=
                        it.memberId
                })
            }
        }
        compose.onNodeWithTag("time_club_total").assertTextEquals("7 Std")
        compose.onNodeWithText("Dieser Monat: 0 Std · deaktiviert").assertIsDisplayed()
        compose.onNodeWithTag("time_member_a").performClick()
        assertEquals(listOf("a"), opened)
    }

    @Test
    fun memberDetailShowsTotalAndLetsTheVorstandAddAndEdit() {
        var added = false
        val openedEntries = mutableListOf<String>()
        val entries =
            listOf(
                TimeEntryDto("e1", "a", "2026-03-01", 120, "x", "Platzpflege", editable = true),
                TimeEntryDto("e2", "a", "2026-02-01", 60, "x", "Platzpflege", editable = true),
            )
        compose.setContent {
            CpaVereinTheme {
                MemberTimeContent(
                    memberName = "Anna",
                    state = YearUiState(2026, 2026, entries, loading = false),
                    onBack = {},
                    onYear = {},
                    onRetry = {},
                    onAdd = { added = true },
                    onOpenEntry = { openedEntries += it.id },
                )
            }
        }
        compose.onNodeWithTag("time_member_total").assertTextEquals("3 Std")
        compose.onNodeWithTag("time_entry_e2").performClick()
        compose.onNodeWithTag("time_add").performClick()
        assertEquals(listOf("e2"), openedEntries)
        assertTrue(added)
    }
}
