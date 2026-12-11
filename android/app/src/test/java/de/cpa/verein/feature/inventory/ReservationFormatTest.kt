package de.cpa.verein.feature.inventory

import de.cpa.verein.R
import de.cpa.verein.core.network.MyReservationDto
import de.cpa.verein.core.network.ReservableItemDto
import org.junit.Assert.assertEquals
import org.junit.Test

class ReservationFormatTest {
    private fun item(
        id: String,
        free: Int,
        mine: Int? = null,
    ) = ReservableItemDto(
        id = id,
        itemNo = "G-$id",
        name = "Artikel $id",
        categoryName = "Waffen",
        lendingPriceCents = 1500,
        inStock = 3,
        free = free,
        myReservation = mine?.let { MyReservationDto("r$id", it) },
    )

    @Test
    fun reservableMaxCountsMyOwnUnits() {
        assertEquals(3, reservableMax(item("a", free = 3)))
        assertEquals(3, reservableMax(item("a", free = 1, mine = 2)))
        assertEquals(0, reservableMax(item("a", free = 0)))
    }

    @Test
    fun lendingFeeIsQuantityTimesPrice() {
        assertEquals(3000, lendingCents(2, 1500))
        assertEquals(0, lendingCents(5, 0))
    }

    @Test
    fun myReservedItemsKeepsOnlyMine() {
        val items = listOf(item("a", 1, mine = 2), item("b", 3), item("c", 0, mine = 1))
        assertEquals(listOf("a", "c"), myReservedItems(items).map { it.id })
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
