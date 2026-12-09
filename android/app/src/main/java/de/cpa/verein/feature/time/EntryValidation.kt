package de.cpa.verein.feature.time

import androidx.annotation.StringRes
import de.cpa.verein.R
import de.cpa.verein.core.network.ActivityDto
import java.time.LocalDate

/** Months back a member may still log or change hours (SPEC-time-tracking, decision 2). */
const val MEMBER_WINDOW_MONTHS = 2L

/** First day a member may book; the Vorstand ([canWriteAll]) has no limit. */
fun earliestDay(
    today: LocalDate,
    canWriteAll: Boolean,
): LocalDate? = if (canWriteAll) null else today.minusMonths(MEMBER_WINDOW_MONTHS)

/** The same rules as the API, checked before saving; returns the message to show, or null. */
@StringRes
fun validateEntry(
    date: LocalDate,
    minutes: Int,
    activity: ActivityDto?,
    note: String,
    today: LocalDate,
    canWriteAll: Boolean,
): Int? =
    when {
        date.isAfter(today) -> R.string.time_error_future
        earliestDay(today, canWriteAll)?.let { date.isBefore(it) } == true -> R.string.time_error_window
        minutes < 15 -> R.string.time_error_min
        minutes > 24 * 60 -> R.string.time_error_max
        activity == null -> R.string.time_error_activity
        activity.noteRequired && note.isBlank() -> R.string.time_error_note
        else -> null
    }

/** German message for an API error code of a time-tracking call. */
@StringRes
fun entryErrorMessage(code: String?): Int =
    when (code) {
        "DATE_IN_FUTURE" -> R.string.time_error_future
        "DATE_OUTSIDE_WINDOW" -> R.string.time_error_window
        "ENTRY_LOCKED" -> R.string.time_error_locked
        "ACTIVITY_INACTIVE" -> R.string.time_error_activity
        "NOTE_REQUIRED" -> R.string.time_error_note
        "NOT_FOUND" -> R.string.time_error_not_found
        "VALIDATION" -> R.string.error_validation
        "OFFLINE" -> R.string.error_offline
        else -> R.string.error_unexpected
    }
