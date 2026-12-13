package de.cpa.verein.feature.inventory

import de.cpa.verein.R
import de.cpa.verein.core.network.ApiErrorDetail
import de.cpa.verein.core.network.MyReservationDto
import de.cpa.verein.core.network.PackingLineDto
import de.cpa.verein.core.network.PackingListDto
import de.cpa.verein.core.network.PackingMemberDto
import de.cpa.verein.core.network.ReservableItemDto
import de.cpa.verein.core.network.ReservationGameDto
import de.cpa.verein.core.network.ReserveLineDto
import de.cpa.verein.core.network.ReservedItemDto
import org.junit.Assert.assertEquals
import org.junit.Test

class ReservationFormatTest {
    private fun item(
        id: String,
        free: Int,
        mine: Int? = null,
        category: String = "Waffen",
    ) = ReservableItemDto(
        id = id,
        itemNo = "G-$id",
        name = "Artikel $id",
        categoryName = category,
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
    fun changedLinesSendOnlyWhatDiffersFromMyReservation() {
        val items = listOf(item("a", free = 1, mine = 2), item("b", free = 3), item("c", free = 3, mine = 1))
        val picked = mapOf("a" to 2, "b" to 1, "c" to 0)
        assertEquals(listOf(ReserveLineDto("b", 1), ReserveLineDto("c", 0)), changedLines(items, picked))
        assertEquals(emptyList<ReserveLineDto>(), changedLines(items, emptyMap()))
    }

    @Test
    fun pickedTotalsUseMyQuantityForUntouchedItems() {
        val items = listOf(item("a", free = 1, mine = 2), item("b", free = 3))
        assertEquals(ReservedTotals(3, 4500), pickedTotals(items, mapOf("b" to 1)))
        assertEquals(ReservedTotals(0, 0), pickedTotals(items, mapOf("a" to 0)))
    }

    @Test
    fun failedItemNameComesFromTheServerMessagePrefix() {
        assertEquals("M4 Mietwaffe", failedItemName(ApiErrorDetail("NOT_ENOUGH_AVAILABLE", "M4 Mietwaffe: not enough")))
        assertEquals(null, failedItemName(ApiErrorDetail("OFFLINE", "")))
        assertEquals(null, failedItemName(ApiErrorDetail("VALIDATION", "invalid body")))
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
    fun groupsKeepTheServerOrder() {
        val items =
            listOf(item("a", 1), item("b", 1), item("c", 1, category = "Masken"), item("d", 1, category = "Masken"))
        val groups = groupReservable(items)
        assertEquals(listOf("Waffen", "Masken"), groups.map { it.first })
        assertEquals(listOf("c", "d"), groups[1].second.map { it.id })
    }

    @Test
    fun myTotalsSumUnitsAndFees() {
        val items = listOf(item("a", 1, mine = 2), item("b", 3), item("c", 0, mine = 1))
        assertEquals(ReservedTotals(units = 3, lendingCents = 4500), myReservationTotals(items))
        assertEquals(ReservedTotals(0, 0), myReservationTotals(listOf(item("b", 3))))
    }

    @Test
    fun packingListIsSummedUpPerPerson() {
        val gun = ReservedItemDto("i1", "G-01", "M4", 1500)
        val mask = ReservedItemDto("i2", "S-01", "Maske", 200)
        val list =
            PackingListDto(
                ReservationGameDto("g1", "2026-12-13T09:00:00Z", "Wald"),
                listOf(
                    PackingLineDto(
                        gun,
                        3,
                        listOf(PackingMemberDto("r1", "m2", "ben", 2), PackingMemberDto("r2", "m1", "Anna", 1)),
                    ),
                    PackingLineDto(mask, 2, listOf(PackingMemberDto("r3", "m2", "ben", 2))),
                ),
            )
        val persons = summarizeByPerson(list)
        assertEquals(listOf("Anna", "ben"), persons.map { it.displayName })
        assertEquals(listOf("r1", "r3"), persons[1].lines.map { it.reservationId })
        assertEquals(4, persons[1].units)
        assertEquals(3400, persons[1].lendingCents)
        assertEquals(1500, persons[0].lendingCents)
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
