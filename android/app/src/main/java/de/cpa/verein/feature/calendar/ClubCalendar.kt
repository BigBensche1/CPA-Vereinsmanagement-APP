package de.cpa.verein.feature.calendar

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import de.cpa.verein.R
import de.cpa.verein.core.network.AgendaItemDto
import de.cpa.verein.feature.time.CLUB_ZONE
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Marker colours the Vorstand picks for a club date (SPEC-club-calendar decision 3), readable on dark. */
enum class ClubColor(
    val key: String,
    val color: Color,
    @param:StringRes val label: Int,
) {
    RED("RED", Color(0xFFFF6B70), R.string.club_color_red),
    ORANGE("ORANGE", Color(0xFFFFA24C), R.string.club_color_orange),
    YELLOW("YELLOW", Color(0xFFF2D04B), R.string.club_color_yellow),
    GREEN("GREEN", Color(0xFF6FD07A), R.string.club_color_green),
    TEAL("TEAL", Color(0xFF4FD1C5), R.string.club_color_teal),
    BLUE("BLUE", Color(0xFF6FA8FF), R.string.club_color_blue),
    PURPLE("PURPLE", Color(0xFFC08CFF), R.string.club_color_purple),
    GREY("GREY", Color(0xFFAEA49D), R.string.club_color_grey),
    ;

    companion object {
        fun of(key: String?): ClubColor = entries.firstOrNull { it.key == key } ?: GREY
    }
}

/** Kinds of club dates; each suggests a colour for new dates. */
enum class ClubKind(
    val key: String,
    @param:StringRes val label: Int,
    val defaultColor: ClubColor,
) {
    VERSAMMLUNG("VERSAMMLUNG", R.string.club_kind_versammlung, ClubColor.BLUE),
    SITZUNG("SITZUNG", R.string.club_kind_sitzung, ClubColor.PURPLE),
    FEIER("FEIER", R.string.club_kind_feier, ClubColor.YELLOW),
    TRAINING("TRAINING", R.string.club_kind_training, ClubColor.GREEN),
    SONSTIGES("SONSTIGES", R.string.club_kind_sonstiges, ClubColor.GREY),
    ;

    companion object {
        fun of(key: String?): ClubKind = entries.firstOrNull { it.key == key } ?: SONSTIGES
    }
}

/** First instant of [month] and of the month after, in Vienna, as ISO strings for the agenda call. */
fun monthRange(month: YearMonth): Pair<String, String> =
    month
        .atDay(1)
        .atStartOfDay(CLUB_ZONE)
        .toInstant()
        .toString() to
        month
            .plusMonths(1)
            .atDay(1)
            .atStartOfDay(CLUB_ZONE)
            .toInstant()
            .toString()

/**
 * Cells of a month grid, weeks starting on Monday: leading nulls for the days before the 1st, then
 * every day of the month, then trailing nulls to complete the last week.
 */
fun monthCells(month: YearMonth): List<LocalDate?> {
    val lead = month.atDay(1).dayOfWeek.value - DayOfWeek.MONDAY.value
    val days = (1..month.lengthOfMonth()).map { month.atDay(it) }
    val trail = (7 - (lead + days.size) % 7) % 7
    return List(lead) { null } + days + List(trail) { null }
}

/** Days (Vienna) an agenda entry covers; a multi-day date covers each day up to its end. */
fun AgendaItemDto.days(): List<LocalDate> {
    val first = clubTime(startsAt).toLocalDate()
    val last = endsAt?.let { clubTime(it).toLocalDate() }?.takeIf { it.isAfter(first) } ?: first
    // An all-day date ending exactly at midnight ends the day before.
    val end =
        if (allDay && endsAt != null && clubTime(endsAt).toLocalTime().toSecondOfDay() == 0 &&
            last.isAfter(first)
        ) {
            last.minusDays(1)
        } else {
            last
        }
    return (0..ChronoUnit.DAYS.between(first, end)).map { first.plusDays(it) }
}

/** Entries per day of [month], in agenda order. */
fun itemsByDay(
    items: List<AgendaItemDto>,
    month: YearMonth,
): Map<LocalDate, List<AgendaItemDto>> {
    val result = linkedMapOf<LocalDate, MutableList<AgendaItemDto>>()
    for (item in items) {
        for (day in item.days()) {
            if (YearMonth.from(day) == month) result.getOrPut(day) { mutableListOf() } += item
        }
    }
    return result
}

/** "Juni 2026" style month title. */
fun formatMonth(month: YearMonth): String = "${MONTHS[month.monthValue - 1]} ${month.year}"

private val MONTHS =
    listOf(
        "Jänner",
        "Februar",
        "März",
        "April",
        "Mai",
        "Juni",
        "Juli",
        "August",
        "September",
        "Oktober",
        "November",
        "Dezember",
    )

/** Time line of an agenda entry: "ganztägig", "18:00 Uhr" or "18:00 – 20:00 Uhr". */
fun AgendaItemDto.timeLine(allDayLabel: String): String = if (allDay) allDayLabel else formatGameTimes(startsAt, endsAt)
