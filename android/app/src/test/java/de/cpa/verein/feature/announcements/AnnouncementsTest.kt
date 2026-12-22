package de.cpa.verein.feature.announcements

import org.junit.Assert.assertEquals
import org.junit.Test

class AnnouncementsTest {
    @Test
    fun audienceKeepsPickerOrderAndSkipsUnknownRoles() {
        assertEquals(listOf(Audience.MITGLIED, Audience.GAST), Audience.of(listOf("GAST", "ADMIN", "MITGLIED")))
    }

    @Test
    fun datesAreShownInVienna() {
        // 23:30 UTC on 21.12. is already Tuesday 22.12. in Vienna.
        assertEquals("DI 22.12.2026", formatPostDay("2026-12-21T23:30:00Z"))
        assertEquals("DO 31.12.2026", formatUntil("2026-12-31"))
    }

    @Test
    fun previewFlattensLinesAndCuts() {
        assertEquals("Erste Zeile zweite Zeile", preview("Erste Zeile\n\nzweite   Zeile"))
        assertEquals("abcde…", preview("abcdefghij", max = 5))
        assertEquals("kurz", preview("kurz", max = 5))
    }

    @Test
    fun findsLinksWithoutTrailingPunctuation() {
        val text = "Infos auf https://cpa.example/spiel?id=1. Oder (http://a.at)!"
        val links = findLinks(text).map { text.substring(it) }
        assertEquals(listOf("https://cpa.example/spiel?id=1", "http://a.at"), links)
        assertEquals(emptyList<IntRange>(), findLinks("Kein Link, nur www ohne Schema"))
    }
}
