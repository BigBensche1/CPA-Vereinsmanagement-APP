package de.cpa.verein.feature.time

import de.cpa.verein.R
import de.cpa.verein.core.network.ActivityDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PointsTest {
    @Test
    fun formatsPointsInGerman() {
        assertEquals("0,1", formatPoints(100))
        assertEquals("2", formatPoints(2000))
        assertEquals("2,5", formatPoints(2500))
        assertEquals("0", formatPoints(0))
        assertEquals("7,5", formatPoints(7.5))
        assertEquals("10", formatPoints(10.0))
    }

    @Test
    fun parsesPointsWithCommaOrDot() {
        assertEquals(100, parsePoints("0,1"))
        assertEquals(2500, parsePoints(" 2.5 "))
        assertEquals(5000, parsePoints("5"))
        assertEquals(1_000_000, parsePoints("1000"))
        assertNull(parsePoints(""))
        assertNull(parsePoints("-1"))
        assertNull(parsePoints("0,0001"))
        assertNull(parsePoints("1001"))
        assertNull(parsePoints("abc"))
    }

    @Test
    fun parsesTheMinimumDurationInHours() {
        assertEquals(null, parseMinHours("").getOrThrow())
        assertEquals(180, parseMinHours("3").getOrThrow())
        assertEquals(150, parseMinHours("2,5").getOrThrow())
        assertEquals(15, parseMinHours("0.25").getOrThrow())
        assertTrue(parseMinHours("0,1").isFailure)
        assertTrue(parseMinHours("25").isFailure)
        assertTrue(parseMinHours("x").isFailure)
        assertEquals("3", formatHours(180))
        assertEquals("2,5", formatHours(150))
    }

    @Test
    fun validatesTheActivityForm() {
        assertEquals(R.string.activities_error_name, ActivityForm(" ").validate().error)
        assertEquals(
            ValidActivity("Orga", false, PointsMode.FLAT, 2000, null),
            ActivityForm("Orga ", mode = PointsMode.FLAT, points = "2").validate().valid,
        )
        assertEquals(
            ValidActivity("Spieltag", false, PointsMode.FLAT, 1000, 180),
            ActivityForm("Spieltag", mode = PointsMode.FLAT, points = "1", minHours = "3").validate().valid,
        )
        // Per hour ignores a leftover minimum; "Keine" ignores the points.
        assertEquals(
            ValidActivity("Dienst", false, PointsMode.PER_HOUR, 100, null),
            ActivityForm("Dienst", mode = PointsMode.PER_HOUR, points = "0,1", minHours = "3").validate().valid,
        )
        assertEquals(
            ValidActivity("X", false, PointsMode.NONE, 0, null),
            ActivityForm("X", points = "abc").validate().valid,
        )
        assertEquals(
            R.string.activities_error_points,
            ActivityForm("X", mode = PointsMode.FLAT, points = "").validate().error,
        )
        assertEquals(
            R.string.activities_error_min_hours,
            ActivityForm("X", mode = PointsMode.FLAT, points = "1", minHours = "0,1").validate().error,
        )
    }

    @Test
    fun fillsTheFormFromAnActivity() {
        val dto = ActivityDto("1", "Spieltag", false, pointsMode = "FLAT", pointsMilli = 1000, minMinutes = 180)
        assertEquals(
            ActivityForm("Spieltag", mode = PointsMode.FLAT, points = "1", minHours = "3"),
            ActivityForm.of(dto),
        )
        assertEquals(ActivityForm("X"), ActivityForm.of(ActivityDto("2", "X", false)))
    }
}
