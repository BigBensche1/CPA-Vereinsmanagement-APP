package de.cpa.verein.feature.inventory

import de.cpa.verein.R
import de.cpa.verein.core.network.GameAvailabilityDto
import de.cpa.verein.core.network.MyReservationDto
import org.junit.Assert.assertEquals
import org.junit.Test

class ReservationFormatTest {
    private fun game(
        id: String,
        free: Int,
        mine: Int? = null,
    ) = GameAvailabilityDto(
        gameId = id,
        startsAt = "2026-12-14T09:00:00Z",
        fieldName = "Waldgelände",
        reservationOpen = true,
        signedUp = true,
        free = free,
        myReservation = mine?.let { MyReservationDto("r$id", it) },
    )

    @Test
    fun reservableMaxCountsMyOwnUnits() {
        assertEquals(3, reservableMax(game("a", free = 3)))
        assertEquals(3, reservableMax(game("a", free = 1, mine = 2)))
        assertEquals(0, reservableMax(game("a", free = 0)))
    }

    @Test
    fun lendingFeeIsQuantityTimesPrice() {
        assertEquals(3000, lendingCents(2, 1500))
        assertEquals(0, lendingCents(5, 0))
    }

    @Test
    fun myReservedGamesKeepsOnlyMine() {
        val games = listOf(game("a", 1, mine = 2), game("b", 3), game("c", 0, mine = 1))
        assertEquals(listOf("a", "c"), myReservedGames(games).map { it.gameId })
    }

    @Test
    fun errorTexts() {
        assertEquals(R.string.reservation_error_not_enough, reservationErrorMessage("NOT_ENOUGH_AVAILABLE"))
        assertEquals(R.string.reservation_error_closed, reservationErrorMessage("RESERVATION_CLOSED"))
        assertEquals(R.string.reservation_error_closed, reservationErrorMessage("SIGNUP_CLOSED"))
        assertEquals(R.string.reservation_error_not_signed_up, reservationErrorMessage("NOT_SIGNED_UP"))
        assertEquals(R.string.error_offline, reservationErrorMessage("OFFLINE"))
        assertEquals(R.string.error_unexpected, reservationErrorMessage(null))
    }
}
