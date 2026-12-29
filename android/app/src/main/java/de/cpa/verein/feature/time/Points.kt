package de.cpa.verein.feature.time

import java.math.BigDecimal
import java.math.RoundingMode

/** How an activity earns points (SPEC-token-points); the names match the API. */
enum class PointsMode { NONE, FLAT, PER_HOUR }

fun pointsModeOf(value: String): PointsMode = PointsMode.entries.firstOrNull { it.name == value } ?: PointsMode.NONE

/** Milli-points as German text without trailing zeros: 100 → "0,1", 2000 → "2", 2500 → "2,5". */
fun formatPoints(milli: Int): String =
    BigDecimal(milli)
        .movePointLeft(3)
        .stripTrailingZeros()
        .toPlainString()
        .replace('.', ',')

/** Points as sent by the API (e.g. 7.5) as German text: "7,5". */
fun formatPoints(points: Double): String =
    formatPoints(BigDecimal(points).setScale(3, RoundingMode.HALF_UP).movePointRight(3).toInt())

/** "2,5" or "2.5" → 2500; null when empty, not a number, more than 3 decimals or outside 0–1000. */
fun parsePoints(text: String): Int? {
    val value = text.trim().replace(',', '.').toBigDecimalOrNull() ?: return null
    if (value.signum() < 0 || value > BigDecimal(1000) || value.stripTrailingZeros().scale() > 3) return null
    return value.movePointRight(3).toInt()
}

/**
 * Minimum duration in hours ("3", "2,5") → minutes. Empty means no minimum (Result null); a
 * value that isn't a multiple of 15 minutes between 15 min and 24 h is invalid (returns false).
 */
fun parseMinHours(text: String): Result<Int?> {
    if (text.isBlank()) return Result.success(null)
    val hours = text.trim().replace(',', '.').toBigDecimalOrNull() ?: return Result.failure(IllegalArgumentException())
    val minutes = hours.multiply(BigDecimal(60))
    val whole = minutes.stripTrailingZeros().scale() <= 0
    val value = if (whole) minutes.toInt() else -1
    return if (value in 15..1440 &&
        value % 15 == 0
    ) {
        Result.success(value)
    } else {
        Result.failure(IllegalArgumentException())
    }
}

/** 180 → "3", 150 → "2,5", for the minimum-duration field. */
fun formatHours(minutes: Int): String = formatPoints(minutes * 1000 / 60)
