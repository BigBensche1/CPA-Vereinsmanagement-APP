package de.cpa.verein.feature.calendar

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.core.network.GameFieldDto
import de.cpa.verein.core.network.MySignupDto
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SignupTest {
    @get:Rule
    val compose = createComposeRule()

    private val open =
        GameDto(
            "g1",
            "2026-12-14T09:00:00.000Z",
            GameFieldDto("f1", "Waldgelände", "Achleiten 10"),
            signedUpCount = 20,
            maxPlayers = 24,
        )

    private fun show(
        game: GameDto,
        signedUp: MutableList<Int> = mutableListOf(),
        left: MutableList<Unit> = mutableListOf(),
    ) = compose.setContent {
        CpaVereinTheme {
            GameDetailContent(
                LoadUiState(data = game, loading = false),
                onBack = {},
                onRetry = {},
                onSignUp = { guests, done ->
                    signedUp += guests
                    done()
                },
                onLeave = { left += Unit },
            )
        }
    }

    @Test
    fun memberSignsUpWithGuests() {
        val signedUp = mutableListOf<Int>()
        show(open, signedUp)
        compose.onNodeWithTag("signup_join").performClick()
        compose.onNodeWithTag("signup_guests_minus").assertIsNotEnabled()
        compose.onNodeWithTag("signup_guests_plus").performClick()
        compose.onNodeWithTag("signup_guests_plus").performClick()
        compose.onNodeWithTag("signup_guests").assertTextEquals("2")
        compose.onNodeWithText("3 Plätze (du + Gäste)").assertIsDisplayed()
        compose.onNodeWithTag("signup_confirm").performClick()
        assertEquals(listOf(2), signedUp)
        compose.onNodeWithTag("signup_confirm").assertDoesNotExist()
    }

    @Test
    fun closedGameDayHidesSignUp() {
        show(open.copy(mySignup = MySignupDto(guests = 1), signupOpen = false, gameDayDone = true))
        compose.onNodeWithTag("signup_section").assertDoesNotExist()
        compose.onNodeWithTag("signup_leave").assertDoesNotExist()
        compose.onNodeWithTag("badge_gameday_closed", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun guestsStopAtTheFreePlaces() {
        show(open)
        compose.onNodeWithTag("signup_join").performClick()
        repeat(3) { compose.onNodeWithTag("signup_guests_plus").performClick() }
        compose.onNodeWithTag("signup_guests").assertTextEquals("3")
        compose.onNodeWithTag("signup_guests_plus").assertIsNotEnabled()
    }

    @Test
    fun signedUpMemberChangesGuestsAndLeaves() {
        val signedUp = mutableListOf<Int>()
        val left = mutableListOf<Unit>()
        show(open.copy(mySignup = MySignupDto(1)), signedUp, left)
        compose.onNodeWithTag("game_detail").performScrollToNode(hasTestTag("signup_section"))
        // The title does not repeat the "Du bist dabei" badge of the top tile.
        compose.onNodeWithText("Deine Anmeldung").assertIsDisplayed()
        compose.onNodeWithText("Mit 1 Gast").assertIsDisplayed()
        compose.onNodeWithTag("game_detail").performScrollToNode(hasTestTag("signup_leave"))
        compose.onNodeWithTag("signup_leave").assertIsDisplayed()
        compose.onNodeWithTag("signup_edit").performClick()
        compose.onNodeWithTag("signup_guests").assertTextEquals("1")
        compose.onNodeWithTag("signup_guests_minus").performClick()
        compose.onNodeWithTag("signup_confirm").performClick()
        assertEquals(listOf(0), signedUp)
        compose.onNodeWithTag("signup_leave").performClick()
        compose.onNodeWithTag("signup_leave_confirm").performClick()
        assertEquals(1, left.size)
    }

    @Test
    fun closedFullAndCancelledGamesShowTheReason() {
        show(open.copy(signupOpen = false))
        compose.onNodeWithTag("signup_join").assertDoesNotExist()
        compose.onNodeWithText("Die Anmeldung ist geschlossen.").assertIsDisplayed()
    }

    @Test
    fun fullGameHasNoJoin() {
        show(open.copy(signedUpCount = 24, full = true))
        compose.onNodeWithTag("signup_join").assertDoesNotExist()
        compose.onNodeWithText("Das Spiel ist ausgebucht.").assertIsDisplayed()
    }
}
