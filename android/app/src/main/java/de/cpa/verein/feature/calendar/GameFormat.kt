package de.cpa.verein.feature.calendar

import de.cpa.verein.feature.time.CLUB_ZONE
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private val WEEKDAYS =
    mapOf(
        DayOfWeek.MONDAY to "MO",
        DayOfWeek.TUESDAY to "DI",
        DayOfWeek.WEDNESDAY to "MI",
        DayOfWeek.THURSDAY to "DO",
        DayOfWeek.FRIDAY to "FR",
        DayOfWeek.SATURDAY to "SA",
        DayOfWeek.SUNDAY to "SO",
    )
private val DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy")
private val TIME = DateTimeFormatter.ofPattern("HH:mm")

/** ISO instant from the API → the club's local time (Europe/Vienna). */
fun clubTime(isoInstant: String): ZonedDateTime = Instant.parse(isoInstant).atZone(CLUB_ZONE)

/** Game tile header, e.g. "SA 12.12.2026". */
fun formatGameDay(isoInstant: String): String = formatDate(clubTime(isoInstant).toLocalDate())

/** "SA 12.12.2026" for a day picked in the game form. */
fun formatDate(date: LocalDate): String = "${WEEKDAYS.getValue(date.dayOfWeek)} ${date.format(DAY)}"

/** "10:00 Uhr". */
fun formatTime(time: LocalTime): String = "${formatClock(time)} Uhr"

/** "10:00", for places where the label already says it is a time. */
fun formatClock(time: LocalTime): String = time.format(TIME)

/** "10:00 Uhr", or "10:00 – 16:00 Uhr" with an end. */
fun formatGameTimes(
    startsAt: String,
    endsAt: String?,
): String {
    val start = clubTime(startsAt).format(TIME)
    return if (endsAt == null) "$start Uhr" else "$start – ${clubTime(endsAt).format(TIME)} Uhr"
}

/** "FR 11.12.2026, 18:00 Uhr" (sign-up deadline). */
fun formatDateTime(isoInstant: String): String =
    "${formatGameDay(isoInstant)}, ${clubTime(isoInstant).format(TIME)} Uhr"

/** 1500 → "15 €", 1250 → "12,50 €", 0 → null (shown as free). */
fun formatPrice(cents: Int): String? {
    if (cents == 0) return null
    val euros = cents / 100
    val rest = cents % 100
    return if (rest == 0) "$euros €" else "$euros,${rest.toString().padStart(2, '0')} €"
}

/** "18 / 24" with a maximum, else "18". */
fun formatCount(
    count: Int,
    maxPlayers: Int?,
): String = if (maxPlayers == null) "$count" else "$count / $maxPlayers"
