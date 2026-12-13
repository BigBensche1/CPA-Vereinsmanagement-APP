package de.cpa.verein.feature.finances

import de.cpa.verein.core.network.FinanceBookingDto
import org.junit.Assert.assertEquals
import org.junit.Test

class FinanceFormatTest {
    private fun booking(
        kind: String,
        cents: Long,
    ) = FinanceBookingDto("1", kind, BARKASSE, amountCents = cents, bookedOn = "2026-12-01")

    @Test
    fun formatsMoneyWithCentsThousandsAndMinus() {
        assertEquals("0,00 €", formatMoney(0))
        assertEquals("12,50 €", formatMoney(1250))
        assertEquals("1.234,56 €", formatMoney(123456))
        assertEquals("−1.234,56 €", formatMoney(-123456))
        assertEquals("−0,05 €", formatMoney(-5))
        assertEquals("999.999,99 €", formatMoney(99_999_999))
    }

    @Test
    fun signsBookingAmountsByKind() {
        assertEquals("+25,00 €", formatBookingAmount(booking("INCOME", 2500)))
        assertEquals("−25,00 €", formatBookingAmount(booking("EXPENSE", 2500)))
        assertEquals("25,00 €", formatBookingAmount(booking("TRANSFER", 2500)))
        assertEquals("25,00 €", formatBookingAmount(booking("OPENING", 2500)))
    }
}
