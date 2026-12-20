package de.cpa.verein.feature.calendar

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import de.cpa.verein.core.network.AgendaItemDto
import de.cpa.verein.feature.home.MonthCalendarTile
import de.cpa.verein.feature.home.MonthCalendarUi
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** SPEC-club-calendar: month tile on home and the Vereinskalender list. */
class ClubCalendarUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val game = AgendaItemDto(AgendaItemDto.TYPE_GAME, "g1", "2026-12-14T09:00:00Z", fieldName = "Waldgelände")
    private val jhv =
        AgendaItemDto(
            AgendaItemDto.TYPE_EVENT,
            "e1",
            "2026-12-12T18:00:00Z",
            title = "Jahreshauptversammlung",
            kind = "VERSAMMLUNG",
            color = "BLUE",
        )

    @Test
    fun monthTileMarksGamesAndListsTheTappedDay() {
        val opened = mutableListOf<String>()
        var moved = 0
        compose.setContent {
            CpaVereinTheme {
                MonthCalendarTile(
                    MonthCalendarUi(
                        state =
                            MonthCalendarUiState(
                                month = YearMonth.of(2026, 12),
                                items = LoadUiState(data = listOf(jhv, game), loading = false),
                            ),
                        onPrevious = { moved-- },
                        onNext = { moved++ },
                        onOpenItem = { opened += it.id },
                        onOpenAll = { opened += "all" },
                    ),
                    today = LocalDate.of(2026, 12, 10),
                )
            }
        }
        compose.onNodeWithTag("month_title").assertTextEquals("DEZEMBER 2026")
        compose.onNodeWithTag("month_game_2026-12-14", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("month_day_empty").assertIsDisplayed() // today has nothing
        compose.onNodeWithTag("month_day_2026-12-12").performClick()
        compose.onNodeWithText("Jahreshauptversammlung").assertIsDisplayed()
        compose.onNodeWithTag("month_item_e1").performClick()
        compose.onNodeWithTag("month_day_2026-12-14").performClick()
        compose.onNodeWithTag("month_item_g1").performClick()
        compose.onNodeWithTag("month_next").performClick()
        compose.onNodeWithTag("month_all").performClick()
        assertEquals(listOf("e1", "g1", "all"), opened)
        assertEquals(1, moved)
    }

    @Test
    fun listShowsGamesWithTheCpaLogo() {
        val opened = mutableListOf<String>()
        compose.setContent {
            CpaVereinTheme {
                ClubCalendarContent(
                    state = ClubListUiState(items = LoadUiState(data = listOf(jhv, game), loading = false)),
                    onBack = {},
                    onRetry = {},
                    onShowPast = {},
                    onOpenItem = { opened += it.id },
                )
            }
        }
        compose.onNodeWithTag("agenda_cpa_g1", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("agenda_cpa_e1", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Spiel · Waldgelände", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("agenda_e1").performClick()
        assertEquals(listOf("e1"), opened)
        compose.onNodeWithTag("club_new_event").assertDoesNotExist()
    }
}
