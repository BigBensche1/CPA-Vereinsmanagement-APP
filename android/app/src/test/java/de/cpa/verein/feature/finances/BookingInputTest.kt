package de.cpa.verein.feature.finances

import de.cpa.verein.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class BookingInputTest {
    private val today = LocalDate.of(2026, 12, 13)
    private val valid = BookingInput(kind = "EXPENSE", amount = "12,50", date = today, categoryId = "c1")

    @Test
    fun parsesEuroAmounts() {
        assertEquals(25000L, parseMoneyCents("250"))
        assertEquals(1250L, parseMoneyCents("12,5"))
        assertEquals(1250L, parseMoneyCents(" 12.50 "))
        assertEquals(99_999_999L, parseMoneyCents("999999,99"))
        assertNull(parseMoneyCents(""))
        assertNull(parseMoneyCents("12,345"))
        assertNull(parseMoneyCents("1000000"))
        assertNull(parseMoneyCents("-5"))
    }

    @Test
    fun validatesLikeTheApi() {
        assertNull(validateBooking(valid, today))
        assertEquals(R.string.finance_error_amount, validateBooking(valid.copy(amount = "0"), today))
        assertEquals(R.string.finance_error_amount, validateBooking(valid.copy(amount = "abc"), today))
        assertEquals(R.string.finance_error_future, validateBooking(valid.copy(date = today.plusDays(1)), today))
        assertEquals(R.string.finance_error_category, validateBooking(valid.copy(categoryId = null), today))
        assertNull(validateBooking(valid.copy(kind = "TRANSFER", categoryId = null), today))
        assertNull(validateBooking(valid.copy(kind = "OPENING", categoryId = null), today))
    }

    @Test
    fun buildsKindSpecificRequests() {
        val expense = valid.copy(note = "  Pizza ").toRequest()
        assertEquals("EXPENSE", expense.kind)
        assertEquals(1250L, expense.amountCents)
        assertEquals("2026-12-13", expense.bookedOn)
        assertEquals("c1", expense.categoryId)
        assertEquals("Pizza", expense.note)
        assertNull(expense.toAccount)

        val transfer = valid.copy(kind = "TRANSFER", account = BARKASSE, note = "").toRequest()
        assertEquals(VEREINSKONTO, transfer.toAccount)
        assertNull(transfer.categoryId)
        assertNull(transfer.note)

        assertEquals(BARKASSE, valid.copy(account = VEREINSKONTO).toAccount)
    }
}
