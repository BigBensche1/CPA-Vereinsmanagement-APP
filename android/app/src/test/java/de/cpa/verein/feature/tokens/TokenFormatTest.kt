package de.cpa.verein.feature.tokens

import de.cpa.verein.R
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.YearMonth

class TokenFormatTest {
    @Test
    fun `amounts carry a sign`() {
        assertEquals("+3", formatTokenAmount(3))
        assertEquals("−2", formatTokenAmount(-2))
        assertEquals("0", formatTokenAmount(0))
    }

    @Test
    fun `booking day follows Vienna`() {
        assertEquals("10.12.2026", formatBookingDay("2026-12-10T12:00:00.000Z"))
        // 23:30 UTC on 31.12. is already New Year in Vienna.
        assertEquals("01.01.2027", formatBookingDay("2026-12-31T23:30:00.000Z"))
    }

    @Test
    fun `months and kinds`() {
        assertEquals(YearMonth.of(2026, 11), parseMonth("2026-11"))
        assertEquals(R.string.tokens_kind_spend, bookingKindLabel("spend"))
        assertEquals(R.string.tokens_kind_bonus, bookingKindLabel("bonus"))
        assertEquals(R.string.tokens_kind_correction, bookingKindLabel("correction"))
    }
}
