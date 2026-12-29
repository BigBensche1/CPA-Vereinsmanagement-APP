package de.cpa.verein.feature.tokens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import de.cpa.verein.core.network.BookingDto
import de.cpa.verein.core.network.MeResponse
import de.cpa.verein.core.network.MonthMinutesDto
import de.cpa.verein.core.network.TokenOverviewDto
import de.cpa.verein.feature.home.HomeContent
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TokensScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun homeShowsBalanceChipThatOpensTokens() {
        var opened = false
        val me = MeResponse("1", "a@cpa.example", "Anna", listOf("MITGLIED"), listOf("profile.own"), tokenBalance = 15)
        compose.setContent {
            CpaVereinTheme { HomeContent(me, onOpen = {}, tokens = TokenChipState(me.tokenBalance) { opened = true }) }
        }
        compose.onNodeWithContentDescription("CPA Tokens: 15").assertIsDisplayed().performClick()
        assertTrue(opened)
    }

    private val overview =
        TokenOverviewDto(
            earned = 3,
            spent = 2,
            adjustments = 0,
            balance = 1,
            bookings =
                listOf(
                    BookingDto("b1", "spend", -2, "Leihgebühr Spieltag", "2026-12-06T10:00:00Z", "Benji"),
                    BookingDto(
                        "b2",
                        "spend",
                        -1,
                        "Getränke",
                        "2026-12-01T10:00:00Z",
                        "Benji",
                        cancelledAt = "2026-12-02T10:00:00Z",
                        cancelledByName = "Benji",
                    ),
                ),
            totalMinutes = 600,
            pointsToNextToken = 7.5,
            months = listOf(MonthMinutesDto("2026-12", 420), MonthMinutesDto("2026-11", 180)),
        )

    @Test
    fun tokenScreenShowsBalanceBookingsAndMonths() {
        var back = false
        compose.setContent {
            CpaVereinTheme {
                TokensContent(
                    TokensUiState(data = overview, loading = false),
                    onBack = { back = true },
                    onRetry = {},
                )
            }
        }
        compose.onNodeWithTag("tokens_balance").assertTextEquals("1")
        compose.onNodeWithTag("tokens_earned").assertTextEquals("3")
        compose.onNodeWithTag("tokens_spent").assertTextEquals("2")
        compose.onNodeWithTag("tokens_next").assertTextEquals("Noch 7,5 Punkte bis zum nächsten Token")
        compose.onNodeWithTag("tokens_booking_b1").assertIsDisplayed()
        compose.onNodeWithTag("tokens_cancelled_b2", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("tokens_list").performScrollToNode(hasTestTag("tokens_month_2026-11"))
        compose.onNodeWithTag("tokens_month_2026-11").assertIsDisplayed()
        compose.onNodeWithContentDescription("Zurück").performClick()
        assertTrue(back)
    }

    @Test
    fun tokenScreenWithoutHoursShowsHint() {
        val empty = TokenOverviewDto(0, 0, 0, 0, emptyList(), 0, 10.0, emptyList())
        compose.setContent {
            CpaVereinTheme {
                TokensContent(
                    TokensUiState(data = empty, loading = false),
                    onBack = {},
                    onRetry = {},
                )
            }
        }
        compose.onNodeWithTag("tokens_balance").assertTextEquals("0")
        compose.onNodeWithTag("tokens_bookings_empty").assertExists()
        compose.onNodeWithText("Noch 10 Punkte bis zum nächsten Token").assertExists()
    }
}
