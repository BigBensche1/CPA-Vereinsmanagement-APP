package de.cpa.verein.feature.calendar

import androidx.annotation.StringRes
import de.cpa.verein.R
import de.cpa.verein.core.network.ClubEventDto
import de.cpa.verein.core.network.ClubEventRequest
import de.cpa.verein.feature.time.CLUB_ZONE
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

const val CLUB_TITLE_MAX = 100
const val CLUB_PLACE_MAX = 200
const val CLUB_DESCRIPTION_MAX = 2000

/** What the Vorstand types into the club-date form (SPEC-club-calendar story 3). */
data class ClubEventInput(
    val title: String = "",
    val kind: ClubKind = ClubKind.VERSAMMLUNG,
    val color: ClubColor = ClubKind.VERSAMMLUNG.defaultColor,
    val date: LocalDate? = null,
    val allDay: Boolean = false,
    val start: LocalTime = LocalTime.of(19, 0),
    val end: LocalTime? = null,
    /** Last day of a date over several days; null = same day. */
    val endDate: LocalDate? = null,
    val place: String = "",
    val description: String = "",
    val vorstandOnly: Boolean = false,
) {
    /** Picking a kind also picks its colour, unless the Vorstand already chose another one. */
    fun withKind(newKind: ClubKind): ClubEventInput =
        copy(kind = newKind, color = if (color == kind.defaultColor) newKind.defaultColor else color)

    private val startsAt: ZonedDateTime?
        get() = date?.let { if (allDay) it.atStartOfDay(CLUB_ZONE) else ZonedDateTime.of(it, start, CLUB_ZONE) }

    private val endsAt: ZonedDateTime?
        get() {
            val day = date ?: return null
            return if (allDay) {
                endDate?.plusDays(1)?.atStartOfDay(CLUB_ZONE)
            } else {
                end?.let { ZonedDateTime.of(endDate ?: day, it, CLUB_ZONE) }
            }
        }

    /** First problem with the input, or null when it can be saved. */
    @StringRes
    fun error(): Int? {
        val startsAt = startsAt
        val endsAt = endsAt
        return when {
            title.isBlank() -> R.string.club_form_error_title
            startsAt == null -> R.string.club_form_error_date
            endDate != null && date != null && endDate < date -> R.string.club_form_error_end
            !allDay && endDate != null && end == null -> R.string.club_form_error_end_time
            endsAt != null && endsAt < startsAt -> R.string.club_form_error_end
            else -> null
        }
    }

    /** Request for the API; call only when [error] is null. */
    fun toRequest(): ClubEventRequest =
        ClubEventRequest(
            title = title.trim(),
            kind = kind.key,
            color = color.key,
            startsAt = startsAt!!.toInstant().toString(),
            endsAt = endsAt?.toInstant()?.toString(),
            allDay = allDay,
            place = place.trim().ifEmpty { null },
            description = description.trim().ifEmpty { null },
            vorstandOnly = vorstandOnly,
        )

    companion object {
        /** Form filled with a saved club date. */
        fun from(event: ClubEventDto): ClubEventInput {
            val start = clubTime(event.startsAt)
            val end = event.endsAt?.let(::clubTime)
            val endDate =
                when {
                    end == null -> null
                    event.allDay -> end.toLocalDate().minusDays(1).takeIf { it > start.toLocalDate() }
                    else -> end.toLocalDate().takeIf { it != start.toLocalDate() }
                }
            return ClubEventInput(
                title = event.title,
                kind = ClubKind.of(event.kind),
                color = ClubColor.of(event.color),
                date = start.toLocalDate(),
                allDay = event.allDay,
                start = if (event.allDay) LocalTime.of(19, 0) else start.toLocalTime(),
                end = if (event.allDay) null else end?.toLocalTime(),
                endDate = endDate,
                place = event.place.orEmpty(),
                description = event.description.orEmpty(),
                vorstandOnly = event.vorstandOnly,
            )
        }
    }
}
