package de.cpa.verein.feature.calendar

import de.cpa.verein.R
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.core.network.GameFieldDto
import de.cpa.verein.core.network.MySignupDto
import org.junit.Assert.assertEquals
import org.junit.Test

class SignupStateTest {
    private fun game(
        count: Int,
        max: Int?,
        mine: Int? = null,
    ) = GameDto(
        "g",
        "2026-12-14T09:00:00Z",
        GameFieldDto("f", "Wald", "Weg 1"),
        signedUpCount = count,
        maxPlayers = max,
        mySignup = mine?.let { MySignupDto(it) },
    )

    @Test
    fun `no maximum allows ten guests`() {
        assertEquals(10, maxGuestsFor(game(50, null)))
    }

    @Test
    fun `guests are limited by the free places`() {
        assertEquals(5, maxGuestsFor(game(18, 24)))
        assertEquals(0, maxGuestsFor(game(23, 24)))
        assertEquals(-1, maxGuestsFor(game(24, 24)))
        assertEquals(10, maxGuestsFor(game(0, 100)))
    }

    @Test
    fun `my own places are freed when changing`() {
        // 18 of 24 taken, 3 of them mine (me + 2 guests): 9 places for me → up to 8 guests.
        assertEquals(8, maxGuestsFor(game(18, 24, mine = 2)))
        assertEquals(2, maxGuestsFor(game(24, 24, mine = 2)))
    }

    @Test
    fun `server errors map to German messages`() {
        assertEquals(R.string.calendar_error_full, signupError("GAME_FULL"))
        assertEquals(R.string.calendar_error_closed, signupError("SIGNUP_CLOSED"))
        assertEquals(R.string.calendar_error_cancelled, signupError("GAME_CANCELLED"))
        assertEquals(R.string.error_offline, signupError("OFFLINE"))
        assertEquals(R.string.error_unexpected, signupError("WHATEVER"))
    }
}
