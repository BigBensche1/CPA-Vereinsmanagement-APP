package de.cpa.verein.feature.calendar

import androidx.annotation.StringRes
import de.cpa.verein.R
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.feature.time.CLUB_ZONE
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** Limits shared with the API (SPEC-calendar). */
const val MAX_PLAYERS_LIMIT = 500
const val GAME_NOTES_MAX = 1000

/** Default time of a sign-up deadline when only its day is picked. */
val DEFAULT_DEADLINE_TIME: LocalTime = LocalTime.of(18, 0)

private val PRICE = Regex("""^(\d{1,3})(?:[.,](\d{1,2}))?$""")
private val INSTANT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX")

/**
 * What the Vorstand types into the game form, in club time (Europe/Vienna). Price and max. players
 * stay text until saved so half-typed values do not jump around.
 */
data class GameInput(
    val fieldId: String? = null,
    val date: LocalDate,
    val start: LocalTime = LocalTime.of(10, 0),
    val end: LocalTime? = null,
    val price: String = "",
    val maxPlayers: String = "",
    val deadlineDate: LocalDate? = null,
    val deadlineTime: LocalTime = DEFAULT_DEADLINE_TIME,
    val notes: String = "",
) {
    val startsAt: ZonedDateTime get() = ZonedDateTime.of(date, start, CLUB_ZONE)
    val endsAt: ZonedDateTime? get() = end?.let { ZonedDateTime.of(date, it, CLUB_ZONE) }
    val signupDeadline: ZonedDateTime? get() = deadlineDate?.let { ZonedDateTime.of(it, deadlineTime, CLUB_ZONE) }

    /**
     * The request body. A new game leaves out empty values; a change sends them as null, so
     * clearing e.g. the price in the form clears it on the server too.
     */
    fun toJson(isEdit: Boolean): JsonObject =
        buildJsonObject {
            put("fieldId", fieldId)
            put("startsAt", startsAt.format(INSTANT))

            fun optional(
                key: String,
                value: Any?,
            ) {
                when {
                    value is String -> put(key, value)
                    value is Int -> put(key, value)
                    isEdit -> put(key, JsonNull)
                }
            }
            optional("endsAt", endsAt?.format(INSTANT))
            optional("priceCents", parsePriceCents(price))
            optional("maxPlayers", maxPlayers.trim().toIntOrNull())
            optional("signupDeadline", signupDeadline?.format(INSTANT))
            optional("notes", notes.trim().ifEmpty { null })
        }
}

/** "15" → 1500, "12,5" → 1250, "" → null (free); null as well for text that is no price. */
fun parsePriceCents(text: String): Int? {
    val match = PRICE.matchEntire(text.trim()) ?: return null
    val euros = match.groupValues[1].toInt()
    val cents = match.groupValues[2].padEnd(2, '0').toInt()
    return euros * 100 + cents
}

/** 1250 → "12,50", 1500 → "15", null → "" (for prefilling the form). */
fun priceText(cents: Int?): String =
    when {
        cents == null || cents == 0 -> ""
        cents % 100 == 0 -> "${cents / 100}"
        else -> "${cents / 100},${(cents % 100).toString().padStart(2, '0')}"
    }

/** The same rules as the API, checked before saving; returns the message to show, or null. */
@StringRes
fun validateGame(input: GameInput): Int? {
    val max = input.maxPlayers.trim()
    return when {
        input.fieldId == null -> {
            R.string.game_form_error_field
        }

        input.price.isNotBlank() && parsePriceCents(input.price) == null -> {
            R.string.game_form_error_price
        }

        max.isNotEmpty() && max.toIntOrNull()?.let { it in 1..MAX_PLAYERS_LIMIT } != true -> {
            R.string.game_form_error_max_players
        }

        input.end != null && !input.end.isAfter(input.start) -> {
            R.string.game_form_error_end
        }

        input.signupDeadline?.isAfter(input.startsAt) == true -> {
            R.string.game_form_error_deadline
        }

        input.notes.trim().length > GAME_NOTES_MAX -> {
            R.string.error_validation
        }

        else -> {
            null
        }
    }
}

/** The form prefilled with an existing game. */
fun GameDto.toInput(): GameInput {
    val start = clubTime(startsAt)
    val deadline = signupDeadline?.let(::clubTime)
    return GameInput(
        fieldId = field.id,
        date = start.toLocalDate(),
        start = start.toLocalTime(),
        end = endsAt?.let { clubTime(it).toLocalTime() },
        price = priceText(priceCents),
        maxPlayers = maxPlayers?.toString().orEmpty(),
        deadlineDate = deadline?.toLocalDate(),
        deadlineTime = deadline?.toLocalTime() ?: DEFAULT_DEADLINE_TIME,
        notes = notes.orEmpty(),
    )
}

/** German message for an API error code of a game or field call. */
@StringRes
fun gameErrorMessage(code: String?): Int =
    when (code) {
        "FIELD_INACTIVE" -> R.string.game_form_error_field_inactive
        "INVALID_TIMES" -> R.string.game_form_error_times
        "GAME_HAS_SIGNUPS" -> R.string.game_form_error_has_signups
        "FIELD_EXISTS" -> R.string.fields_error_exists
        "FIELD_IN_USE" -> R.string.fields_error_in_use
        "NOT_FOUND" -> R.string.game_form_error_not_found
        "VALIDATION" -> R.string.error_validation
        "OFFLINE" -> R.string.error_offline
        else -> R.string.error_unexpected
    }
