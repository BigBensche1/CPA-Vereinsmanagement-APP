package de.cpa.verein.feature.finances

import de.cpa.verein.core.network.GameDaySplitRequest
import de.cpa.verein.core.network.GameDaySuggestionDto
import de.cpa.verein.core.network.PartSplitDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameDaySplitTest {
    private val suggestion = GameDaySuggestionDto("g1", "2026-12-14T09:00:00Z", "Waldfeld", 18000, 6500)

    @Test
    fun startsWithEverythingInTheBarkasse() {
        val input = GameDaySplitInput.of(suggestion)
        assertEquals(PartSplitInput(18000, "180,00", "0,00"), input.gameFees)
        assertTrue(input.isValid)
        assertEquals(
            GameDaySplitRequest(PartSplitDto(18000, 0), PartSplitDto(6500, 0)),
            input.toRequest(),
        )
    }

    @Test
    fun typingOneAccountFillsTheOtherWithTheRest() {
        val part = PartSplitInput.allCash(18000).withBarkasse("120")
        assertEquals("60,00", part.vereinskonto)
        assertEquals(PartSplitDto(12000, 6000), part.toDto())
        assertEquals("180,00", part.withVereinskonto("0").barkasse)
        assertEquals("0,50", PartSplitInput.allCash(18000).withVereinskonto("179,5").barkasse)
    }

    @Test
    fun anAmountAboveTheTotalOrNotANumberIsInvalid() {
        val tooMuch = PartSplitInput.allCash(18000).withBarkasse("200")
        assertEquals("0,00", tooMuch.vereinskonto) // left as it was
        assertFalse(tooMuch.isValid)
        assertFalse(PartSplitInput.allCash(18000).withBarkasse("abc").isValid)
        assertFalse(PartSplitInput(18000, "100", "70").isValid)
    }

    @Test
    fun anEmptyPartIsZeroAndValid() {
        val part = PartSplitInput.allCash(0)
        assertTrue(part.isValid)
        assertEquals(PartSplitDto(0, 0), part.toDto())
    }

    @Test
    fun formatsCentsForTheFields() {
        assertEquals("0,05", centsToInput(5))
        assertEquals("1234,50", centsToInput(123450))
    }
}
