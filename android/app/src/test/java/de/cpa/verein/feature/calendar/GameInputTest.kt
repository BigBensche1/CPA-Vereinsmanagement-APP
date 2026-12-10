package de.cpa.verein.feature.calendar

import de.cpa.verein.R
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.core.network.GameFieldDto
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class GameInputTest {
    private val saturday = LocalDate.of(2026, 12, 12)
    private val valid = GameInput(fieldId = "f1", date = saturday)

    @Test
    fun `prices in euros and cents`() {
        assertEquals(1500, parsePriceCents("15"))
        assertEquals(1250, parsePriceCents("12,5"))
        assertEquals(1250, parsePriceCents("12.50"))
        assertEquals(5, parsePriceCents("0,05"))
        assertEquals(99999, parsePriceCents("999,99"))
        assertNull(parsePriceCents(""))
        assertNull(parsePriceCents("1000"))
        assertNull(parsePriceCents("12,505"))
        assertNull(parsePriceCents("zwölf"))
        assertEquals("12,50", priceText(1250))
        assertEquals("15", priceText(1500))
        assertEquals("", priceText(null))
    }

    @Test
    fun `validation matches the API rules`() {
        assertNull(validateGame(valid))
        assertEquals(R.string.game_form_error_field, validateGame(valid.copy(fieldId = null)))
        assertEquals(R.string.game_form_error_price, validateGame(valid.copy(price = "12,505")))
        assertEquals(R.string.game_form_error_max_players, validateGame(valid.copy(maxPlayers = "0")))
        assertEquals(R.string.game_form_error_max_players, validateGame(valid.copy(maxPlayers = "501")))
        assertNull(validateGame(valid.copy(maxPlayers = "24", price = "15")))
        assertEquals(R.string.game_form_error_end, validateGame(valid.copy(end = LocalTime.of(10, 0))))
        assertNull(validateGame(valid.copy(end = LocalTime.of(16, 0))))
        // Deadline: up to the start, not after it.
        assertNull(validateGame(valid.copy(deadlineDate = saturday, deadlineTime = LocalTime.of(10, 0))))
        assertEquals(
            R.string.game_form_error_deadline,
            validateGame(valid.copy(deadlineDate = saturday, deadlineTime = LocalTime.of(10, 1))),
        )
    }

    @Test
    fun `a new game leaves out empty values, in club time`() {
        val json = valid.copy(notes = "  ").toJson(isEdit = false)
        assertEquals(setOf("fieldId", "startsAt"), json.keys)
        assertEquals(JsonPrimitive("2026-12-12T10:00:00+01:00"), json["startsAt"])
        // Summer time in Vienna is UTC+2.
        val summer = valid.copy(date = LocalDate.of(2027, 4, 3)).toJson(isEdit = false)
        assertEquals(JsonPrimitive("2027-04-03T10:00:00+02:00"), summer["startsAt"])
    }

    @Test
    fun `a change sends cleared values as null`() {
        val full =
            valid.copy(
                end = LocalTime.of(16, 0),
                price = "12,5",
                maxPlayers = "24",
                deadlineDate = saturday.minusDays(1),
                notes = " Mittagessen ",
            )
        val json = full.toJson(isEdit = false)
        assertEquals(JsonPrimitive("2026-12-12T16:00:00+01:00"), json["endsAt"])
        assertEquals(JsonPrimitive(1250), json["priceCents"])
        assertEquals(JsonPrimitive(24), json["maxPlayers"])
        assertEquals(JsonPrimitive("2026-12-11T18:00:00+01:00"), json["signupDeadline"])
        assertEquals(JsonPrimitive("Mittagessen"), json["notes"])

        val cleared = valid.toJson(isEdit = true)
        listOf("endsAt", "priceCents", "maxPlayers", "signupDeadline", "notes").forEach {
            assertEquals(it, JsonNull, cleared[it])
        }
        assertFalse(cleared.containsKey("cancelled"))
    }

    @Test
    fun `editing prefills the form in club time`() {
        val game =
            GameDto(
                id = "g1",
                startsAt = "2026-12-12T09:00:00.000Z",
                endsAt = "2026-12-12T15:00:00.000Z",
                field = GameFieldDto("f1", "Wald", "Achleiten 10"),
                signedUpCount = 3,
                priceCents = 1250,
                maxPlayers = 24,
                signupDeadline = "2026-12-11T17:00:00.000Z",
                notes = "Mittagessen",
            )
        assertEquals(
            GameInput(
                fieldId = "f1",
                date = saturday,
                start = LocalTime.of(10, 0),
                end = LocalTime.of(16, 0),
                price = "12,50",
                maxPlayers = "24",
                deadlineDate = saturday.minusDays(1),
                deadlineTime = LocalTime.of(18, 0),
                notes = "Mittagessen",
            ),
            game.toInput(),
        )
    }
}
