package de.cpa.verein.feature.time

import de.cpa.verein.R
import de.cpa.verein.core.network.ActivityDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class EntryValidationTest {
    private val today = LocalDate.of(2026, 12, 9)
    private val platzpflege = ActivityDto("a", "Platzpflege", noteRequired = false)
    private val sonstiges = ActivityDto("s", "Sonstiges", noteRequired = true)

    private fun check(
        date: LocalDate = today,
        minutes: Int = 60,
        activity: ActivityDto? = platzpflege,
        note: String = "",
        vorstand: Boolean = false,
    ) = validateEntry(date, minutes, activity, note, today, vorstand)

    @Test
    fun acceptsValidEntriesIncludingTheFirstDayOfTheWindow() {
        assertNull(check())
        assertNull(check(date = LocalDate.of(2026, 10, 9)))
        assertNull(check(minutes = 15))
        assertNull(check(minutes = 1440))
        assertNull(check(activity = sonstiges, note = "Vereinsheim"))
    }

    @Test
    fun rejectsFutureDatesForEveryone() {
        assertEquals(R.string.time_error_future, check(date = today.plusDays(1)))
        assertEquals(R.string.time_error_future, check(date = today.plusDays(1), vorstand = true))
    }

    @Test
    fun limitsMembersToTwoMonthsButNotTheVorstand() {
        assertEquals(R.string.time_error_window, check(date = LocalDate.of(2026, 10, 8)))
        assertNull(check(date = LocalDate.of(2025, 1, 1), vorstand = true))
    }

    @Test
    fun clampsTheWindowAtMonthEnds() {
        assertEquals(LocalDate.of(2026, 10, 31), earliestDay(LocalDate.of(2026, 12, 31), canWriteAll = false))
        assertEquals(LocalDate.of(2026, 2, 28), earliestDay(LocalDate.of(2026, 4, 30), canWriteAll = false))
        assertNull(earliestDay(today, canWriteAll = true))
    }

    @Test
    fun checksDurationActivityAndNote() {
        assertEquals(R.string.time_error_min, check(minutes = 0))
        assertEquals(R.string.time_error_max, check(minutes = 1455))
        assertEquals(R.string.time_error_activity, check(activity = null))
        assertEquals(R.string.time_error_note, check(activity = sonstiges, note = "  "))
    }

    @Test
    fun mapsApiErrorCodes() {
        assertEquals(R.string.time_error_locked, entryErrorMessage("ENTRY_LOCKED"))
        assertEquals(R.string.error_offline, entryErrorMessage("OFFLINE"))
        assertEquals(R.string.error_unexpected, entryErrorMessage("HTTP_500"))
    }
}

class ActivityErrorsTest {
    @Test
    fun mapsActivityErrorCodes() {
        assertEquals(R.string.activities_error_exists, activityErrorMessage("ACTIVITY_EXISTS"))
        assertEquals(R.string.activities_error_in_use, activityErrorMessage("ACTIVITY_IN_USE"))
        assertEquals(R.string.error_unexpected, activityErrorMessage(null))
    }
}
