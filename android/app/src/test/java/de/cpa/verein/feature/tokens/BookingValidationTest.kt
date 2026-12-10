package de.cpa.verein.feature.tokens

import de.cpa.verein.R
import de.cpa.verein.core.network.BookingDto
import de.cpa.verein.core.network.BookingRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookingValidationTest {
    @Test
    fun `amount must be 1 to 10000 and a reason is required`() {
        for (amount in listOf("", "0", "10001", "abc")) {
            assertEquals(
                BookingCheck.Invalid(R.string.tokens_error_amount),
                checkBooking(BookingKind.SPEND, amount, negative = false, reason = "x"),
            )
        }
        assertEquals(
            BookingCheck.Invalid(R.string.tokens_error_reason),
            checkBooking(BookingKind.SPEND, "2", negative = false, reason = "  "),
        )
    }

    @Test
    fun `spend and bonus are sent positive, a correction carries the chosen sign`() {
        assertEquals(
            BookingCheck.Ok(BookingRequest("spend", 2, "Leihgebühr")),
            checkBooking(BookingKind.SPEND, " 2 ", negative = true, reason = " Leihgebühr "),
        )
        assertEquals(
            BookingCheck.Ok(BookingRequest("bonus", 3, "Helfer")),
            checkBooking(BookingKind.BONUS, "3", negative = true, reason = "Helfer"),
        )
        assertEquals(
            BookingCheck.Ok(BookingRequest("correction", -1, "Tippfehler")),
            checkBooking(BookingKind.CORRECTION, "1", negative = true, reason = "Tippfehler"),
        )
        assertEquals(
            BookingCheck.Ok(BookingRequest("correction", 1, "Nachtrag")),
            checkBooking(BookingKind.CORRECTION, "1", negative = false, reason = "Nachtrag"),
        )
    }

    @Test
    fun `Kassenwart books spends only and cancels spends only`() {
        assertEquals(listOf(BookingKind.SPEND), bookableKinds(canBookAll = false))
        assertEquals(BookingKind.entries, bookableKinds(canBookAll = true))
        val spend = BookingDto("1", "spend", -1, "x", "2026-12-01T00:00:00Z")
        val bonus = BookingDto("2", "bonus", 1, "x", "2026-12-01T00:00:00Z")
        assertTrue(canCancel(spend, canBookAll = false))
        assertFalse(canCancel(bonus, canBookAll = false))
        assertTrue(canCancel(bonus, canBookAll = true))
        assertFalse(canCancel(spend.copy(cancelledAt = "2026-12-02T00:00:00Z"), canBookAll = true))
    }

    @Test
    fun `server errors map to German messages`() {
        assertEquals(R.string.tokens_error_insufficient, bookingError("INSUFFICIENT_TOKENS"))
        assertEquals(R.string.tokens_error_cancelled, bookingError("BOOKING_CANCELLED"))
        assertEquals(R.string.error_offline, bookingError("OFFLINE"))
        assertEquals(R.string.error_unexpected, bookingError(null))
    }
}
