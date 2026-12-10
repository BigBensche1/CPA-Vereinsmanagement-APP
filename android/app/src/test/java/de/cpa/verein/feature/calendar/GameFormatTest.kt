package de.cpa.verein.feature.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GameFormatTest {
    @Test
    fun `game day with German weekday in Vienna time`() {
        assertEquals("SA 14.12.2026", formatGameDay("2026-12-14T09:00:00.000Z"))
        // 23:30 UTC on Saturday is already Sunday in Vienna.
        assertEquals("SO 15.12.2026", formatGameDay("2026-12-14T23:30:00.000Z"))
    }

    @Test
    fun `times with and without end, across DST`() {
        assertEquals("10:00 Uhr", formatGameTimes("2026-12-14T09:00:00.000Z", null))
        assertEquals("10:00 – 16:00 Uhr", formatGameTimes("2026-12-14T09:00:00.000Z", "2026-12-14T15:00:00.000Z"))
        // Summer time: UTC+2.
        assertEquals("10:00 Uhr", formatGameTimes("2027-04-03T08:00:00.000Z", null))
        assertEquals("FR 13.12.2026, 18:00 Uhr", formatDateTime("2026-12-13T17:00:00.000Z"))
    }

    @Test
    fun `prices in euros`() {
        assertEquals("15 €", formatPrice(1500))
        assertEquals("12,50 €", formatPrice(1250))
        assertEquals("0,05 €", formatPrice(5))
        assertNull(formatPrice(0))
    }

    @Test
    fun `counts with and without maximum`() {
        assertEquals("18 / 24", formatCount(18, 24))
        assertEquals("18", formatCount(18, null))
    }
}
