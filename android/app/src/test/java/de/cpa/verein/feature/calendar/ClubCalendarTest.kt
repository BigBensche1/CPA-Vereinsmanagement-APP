package de.cpa.verein.feature.calendar

import de.cpa.verein.core.network.AgendaItemDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class ClubCalendarTest {
    @Test
    fun gridStartsOnMondayAndFillsWeeks() {
        // December 2026 starts on a Tuesday and has 31 days.
        val cells = monthCells(YearMonth.of(2026, 12))
        assertNull(cells[0])
        assertEquals(LocalDate.of(2026, 12, 1), cells[1])
        assertEquals(0, cells.size % 7)
        assertEquals(31, cells.count { it != null })
        // February 2027 starts on a Monday: no leading blanks, exactly 4 weeks.
        val feb = monthCells(YearMonth.of(2027, 2))
        assertEquals(LocalDate.of(2027, 2, 1), feb[0])
        assertEquals(28, feb.size)
    }

    @Test
    fun monthRangeUsesViennaMidnight() {
        assertEquals("2026-11-30T23:00:00Z" to "2026-12-31T23:00:00Z", monthRange(YearMonth.of(2026, 12)))
        // Summer time: UTC+2.
        assertEquals("2026-06-30T22:00:00Z", monthRange(YearMonth.of(2026, 7)).first)
    }

    private fun event(
        id: String,
        startsAt: String,
        endsAt: String? = null,
        allDay: Boolean = false,
    ) = AgendaItemDto(AgendaItemDto.TYPE_EVENT, id, startsAt, endsAt, title = id, color = "BLUE", allDay = allDay)

    @Test
    fun multiDayDatesCoverEachDayAndEvenAcrossMonths() {
        // All-day 30.11.–02.12. (Vienna), stored as midnight to midnight.
        val camp = event("camp", "2026-11-29T23:00:00Z", "2026-12-02T23:00:00Z", allDay = true)
        assertEquals(
            listOf(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 2)),
            camp.days(),
        )
        val evening = event("jhv", "2026-12-12T18:00:00Z", "2026-12-12T20:00:00Z")
        val byDay = itemsByDay(listOf(camp, evening), YearMonth.of(2026, 12))
        assertEquals(setOf(1, 2, 12), byDay.keys.map { it.dayOfMonth }.toSet())
        assertEquals(listOf("jhv"), byDay.getValue(LocalDate.of(2026, 12, 12)).map { it.id })
    }

    @Test
    fun lateEveningUtcCountsForTheViennaDay() {
        // 23:30 UTC on 31.12. is already 1 January in Vienna.
        assertEquals(listOf(LocalDate.of(2027, 1, 1)), event("nye", "2026-12-31T23:30:00Z").days())
    }

    @Test
    fun unknownKeysFallBack() {
        assertEquals(ClubColor.GREY, ClubColor.of("PINK"))
        assertEquals(ClubKind.SONSTIGES, ClubKind.of(null))
        assertEquals("Dezember 2026", formatMonth(YearMonth.of(2026, 12)))
    }
}
