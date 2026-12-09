package de.cpa.verein.feature.time

import de.cpa.verein.core.network.TimeEntryDto
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** The club's time zone: all days and months follow Vienna, like the backend. */
val CLUB_ZONE: ZoneId = ZoneId.of("Europe/Vienna")

fun clubToday(): LocalDate = LocalDate.now(CLUB_ZONE)

/** "2 Std 15 Min", "45 Min", "3 Std", "0 Std". */
fun formatMinutes(minutes: Int): String {
    val hours = minutes / 60
    val rest = minutes % 60
    return when {
        hours == 0 && rest == 0 -> "0 Std"
        hours == 0 -> "$rest Min"
        rest == 0 -> "$hours Std"
        else -> "$hours Std $rest Min"
    }
}

private val DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy")

/** "2026-12-01" → "01.12.2026". */
fun formatDay(isoDate: String): String = LocalDate.parse(isoDate).format(DAY)

/** "Dezember 2026". */
fun formatMonth(month: YearMonth): String =
    month.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.GERMAN) + " " + month.year

/** Entries (newest first) grouped by month, keeping their order. */
fun groupByMonth(entries: List<TimeEntryDto>): List<Pair<YearMonth, List<TimeEntryDto>>> =
    entries
        .groupBy { YearMonth.from(LocalDate.parse(it.workDate)) }
        .toList()
