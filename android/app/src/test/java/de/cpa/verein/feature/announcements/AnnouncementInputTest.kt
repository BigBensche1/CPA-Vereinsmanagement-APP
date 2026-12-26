package de.cpa.verein.feature.announcements

import de.cpa.verein.R
import de.cpa.verein.core.network.AnnouncementDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class AnnouncementInputTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val valid = AnnouncementInput(title = " Training ", body = "Fällt aus ", until = today)

    @Test
    fun mitgliedIsPreselectedAndTogglesWork() {
        val input = AnnouncementInput()
        assertEquals(setOf(Audience.MITGLIED), input.audience)
        assertEquals(setOf(Audience.MITGLIED, Audience.GAST), input.toggle(Audience.GAST).audience)
        assertEquals(emptySet<Audience>(), input.toggle(Audience.MITGLIED).audience)
    }

    @Test
    fun errorsInFormOrder() {
        assertEquals(R.string.info_form_error_title, valid.copy(title = " ").error(today))
        assertEquals(R.string.info_form_error_body, valid.copy(body = "").error(today))
        assertEquals(R.string.info_form_error_audience, valid.copy(audience = emptySet()).error(today))
        assertEquals(R.string.info_form_error_until, valid.copy(until = null).error(today))
        assertEquals(R.string.info_form_error_past, valid.copy(until = today.minusDays(1)).error(today))
        assertNull(valid.error(today))
    }

    @Test
    fun requestIsTrimmedWithRolesInPickerOrder() {
        val request = valid.copy(audience = setOf(Audience.GAST, Audience.MITGLIED), pinned = true).toRequest()
        assertEquals("Training", request.title)
        assertEquals("Fällt aus", request.body)
        assertEquals(listOf("MITGLIED", "GAST"), request.audience)
        assertEquals("2026-12-22", request.visibleUntil)
        assertEquals(true, request.pinned)
    }

    @Test
    fun editStartsFromThePost() {
        val post =
            AnnouncementDto(
                id = "p1",
                title = "T",
                body = "B",
                audience = listOf("KASSENWART"),
                pinned = true,
                visibleUntil = "2027-01-31",
                createdAt = "2026-12-22T10:00:00Z",
            )
        assertEquals(
            AnnouncementInput("T", "B", setOf(Audience.KASSENWART), true, LocalDate.of(2027, 1, 31)),
            AnnouncementInput.from(post),
        )
    }
}
