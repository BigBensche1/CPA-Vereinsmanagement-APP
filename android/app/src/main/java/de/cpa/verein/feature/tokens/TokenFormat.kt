package de.cpa.verein.feature.tokens

import androidx.annotation.StringRes
import de.cpa.verein.R
import de.cpa.verein.feature.time.CLUB_ZONE
import java.time.Instant
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/** "+3", "−2" (typographic minus), "0". */
fun formatTokenAmount(amount: Int): String =
    when {
        amount > 0 -> "+$amount"
        amount < 0 -> "−${-amount}"
        else -> "0"
    }

private val BOOKING_DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(CLUB_ZONE)

/** ISO instant from the API → Vienna day, e.g. "10.12.2026". */
fun formatBookingDay(isoInstant: String): String = BOOKING_DAY.format(Instant.parse(isoInstant))

/** "2026-12" → YearMonth. */
fun parseMonth(month: String): YearMonth = YearMonth.parse(month)

@StringRes
fun bookingKindLabel(kind: String): Int =
    when (kind) {
        "spend" -> R.string.tokens_kind_spend
        "bonus" -> R.string.tokens_kind_bonus
        else -> R.string.tokens_kind_correction
    }
