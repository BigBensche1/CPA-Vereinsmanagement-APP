package de.cpa.verein.feature.calendar

import de.cpa.verein.R
import de.cpa.verein.core.network.ClubEventDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class ClubEventInputTest {
    private val base = ClubEventInput(title = "JHV", date = LocalDate.of(2026, 12, 12))

    @Test
    fun timedDateUsesViennaTime() {
        val r = base.copy(start = LocalTime.of(19, 0), end = LocalTime.of(21, 0)).toRequest()
        assertEquals("2026-12-12T18:00:00Z", r.startsAt)
        assertEquals("2026-12-12T20:00:00Z", r.endsAt)
        assertEquals("VERSAMMLUNG", r.kind)
        assertEquals("BLUE", r.color)
        assertNull(r.place)
    }

    @Test
    fun allDayOverSeveralDaysEndsAtMidnightAfterTheLastDay() {
        val input = base.copy(allDay = true, endDate = LocalDate.of(2026, 12, 14))
        val r = input.toRequest()
        assertEquals("2026-12-11T23:00:00Z", r.startsAt)
        assertEquals("2026-12-14T23:00:00Z", r.endsAt)
        // And back: the form shows the same days again.
        val dto = ClubEventDto("e", "JHV", r.kind, r.color, r.startsAt, r.endsAt, allDay = true)
        assertEquals(input.endDate, ClubEventInput.from(dto).endDate)
    }

    @Test
    fun validation() {
        assertEquals(R.string.club_form_error_title, base.copy(title = " ").error())
        assertEquals(R.string.club_form_error_date, base.copy(date = null).error())
        assertEquals(R.string.club_form_error_end, base.copy(end = LocalTime.of(18, 0)).error())
        assertEquals(R.string.club_form_error_end_time, base.copy(endDate = LocalDate.of(2026, 12, 13)).error())
        assertEquals(
            R.string.club_form_error_end,
            base.copy(allDay = true, endDate = LocalDate.of(2026, 12, 1)).error(),
        )
        assertNull(base.error())
    }

    @Test
    fun kindPicksItsColourUnlessChosen() {
        assertEquals(ClubColor.YELLOW, base.withKind(ClubKind.FEIER).color)
        assertEquals(ClubColor.RED, base.copy(color = ClubColor.RED).withKind(ClubKind.FEIER).color)
    }
}
