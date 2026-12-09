package de.cpa.verein.feature.time

import de.cpa.verein.core.network.TimeEntryDto
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.YearMonth

class TimeFormatTest {
    @Test
    fun formatsMinutesAsHoursAndMinutes() {
        assertEquals("0 Std", formatMinutes(0))
        assertEquals("45 Min", formatMinutes(45))
        assertEquals("3 Std", formatMinutes(180))
        assertEquals("2 Std 15 Min", formatMinutes(135))
        assertEquals("24 Std", formatMinutes(1440))
    }

    @Test
    fun formatsDaysAndMonthsInGerman() {
        assertEquals("01.12.2026", formatDay("2026-12-01"))
        assertEquals("Dezember 2026", formatMonth(YearMonth.of(2026, 12)))
        assertEquals("März 2027", formatMonth(YearMonth.of(2027, 3)))
    }

    @Test
    fun groupsEntriesByMonthKeepingOrder() {
        fun entry(
            id: String,
            date: String,
        ) = TimeEntryDto(id, "m", date, 60, "a", "Platzpflege", editable = true)
        val groups = groupByMonth(listOf(entry("1", "2026-12-05"), entry("2", "2026-12-01"), entry("3", "2026-11-30")))
        assertEquals(listOf(YearMonth.of(2026, 12), YearMonth.of(2026, 11)), groups.map { it.first })
        assertEquals(listOf("1", "2"), groups[0].second.map { it.id })
    }
}
