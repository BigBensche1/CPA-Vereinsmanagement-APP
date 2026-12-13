package de.cpa.verein.feature.calendar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import de.cpa.verein.core.network.GameDayClosedDto
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.core.network.GameFieldDto
import de.cpa.verein.core.network.MySignupDto
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class GameCalendarTest {
    @get:Rule
    val compose = createComposeRule()

    private val field = GameFieldDto("f1", "Waldgelände", "Achleiten 10, 4381 St. Nikola", "Parken beim Hof")
    private val game =
        GameDto(
            id = "g1",
            startsAt = "2026-12-12T09:00:00.000Z",
            endsAt = "2026-12-12T15:00:00.000Z",
            field = field,
            signedUpCount = 18,
            maxPlayers = 24,
            priceCents = 1250,
            mySignup = MySignupDto(2),
            notes = "Mittagessen inklusive",
        )
    private val cancelled =
        GameDto(
            id = "g2",
            startsAt = "2026-12-21T09:00:00.000Z",
            field = field,
            signedUpCount = 0,
            cancelled = true,
            signupOpen = false,
        )

    @Test
    fun listShowsGamesAndOpensOne() {
        val opened = mutableListOf<GameDto>()
        val past = mutableListOf<Boolean>()
        compose.setContent {
            CpaVereinTheme {
                GameCalendarContent(
                    GameListUiState(games = LoadUiState(data = listOf(game, cancelled), loading = false)),
                    onBack = {},
                    onRetry = {},
                    onShowPast = { past += it },
                    onOpenGame = { opened += it },
                )
            }
        }
        compose.onNodeWithText("SA 12.12.2026").assertIsDisplayed()
        compose.onNodeWithTag("game_count_g1", useUnmergedTree = true).assertTextContains("18 / 24 angemeldet")
        compose.onNodeWithText("10:00 – 16:00 Uhr").assertIsDisplayed()
        compose.onNodeWithText("12,50 €").assertIsDisplayed()
        compose.onNodeWithText("Du bist dabei (+2)").assertIsDisplayed()
        compose.onNodeWithTag("calendar_list").performScrollToNode(hasTestTag("game_g2"))
        compose.onNodeWithTag("badge_cancelled", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("game_g1").performClick()
        assertEquals(listOf(game), opened)
        compose.onNodeWithTag("calendar_past").performClick()
        assertEquals(listOf(true), past)
    }

    @Test
    fun emptyAndPastStates() {
        compose.setContent {
            CpaVereinTheme {
                GameCalendarContent(
                    GameListUiState(past = true, games = LoadUiState(data = emptyList(), loading = false)),
                    onBack = {},
                    onRetry = {},
                    onShowPast = {},
                    onOpenGame = {},
                )
            }
        }
        compose.onNodeWithText("Noch keine vergangenen Spiele.").assertIsDisplayed()
    }

    @Test
    fun detailShowsFieldDeadlineNotesAndOpensMap() {
        val maps = mutableListOf<String>()
        compose.setContent {
            CpaVereinTheme {
                GameDetailContent(LoadUiState(data = game, loading = false), onBack = {}, onRetry = {}, onOpenMap = {
                    maps +=
                        it
                })
            }
        }
        compose.onNodeWithText("Achleiten 10, 4381 St. Nikola").assertIsDisplayed()
        compose.onNodeWithTag("game_deadline").assertTextEquals("Anmeldeschluss: SA 12.12.2026, 10:00 Uhr")
        compose.onNodeWithTag("game_detail").performScrollToNode(hasTestTag("game_notes"))
        compose.onNodeWithText("Mittagessen inklusive").assertIsDisplayed()
        compose.onNodeWithTag("game_detail").performScrollToNode(hasTestTag("game_field"))
        compose.onNodeWithContentDescription("Karte", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("game_open_map", useUnmergedTree = true).performClick()
        assertEquals(listOf("Achleiten 10, 4381 St. Nikola"), maps)
    }

    @Test
    fun closedGameDayShowsMarkerInListAndDetail() {
        val closed = game.copy(gameDayClosed = GameDayClosedDto(at = "2026-12-12T17:30:00.000Z", by = "Benji"))
        var detail by mutableStateOf(false)
        compose.setContent {
            CpaVereinTheme {
                if (detail) {
                    GameDetailContent(LoadUiState(data = closed, loading = false), onBack = {}, onRetry = {})
                } else {
                    GameCalendarContent(
                        GameListUiState(games = LoadUiState(data = listOf(closed, cancelled), loading = false)),
                        onBack = {},
                        onRetry = {},
                        onShowPast = {},
                        onOpenGame = {},
                    )
                }
            }
        }
        compose.onNodeWithTag("badge_gameday_closed", useUnmergedTree = true).assertIsDisplayed()
        detail = true
        compose
            .onNodeWithTag("game_closed_by", useUnmergedTree = true)
            .assertTextEquals("Abgeschlossen von Benji, SA 12.12.2026, 18:30 Uhr")
    }
}
