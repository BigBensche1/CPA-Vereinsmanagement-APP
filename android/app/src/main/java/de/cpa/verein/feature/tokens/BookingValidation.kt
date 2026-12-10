package de.cpa.verein.feature.tokens

import androidx.annotation.StringRes
import de.cpa.verein.R
import de.cpa.verein.core.network.BookingRequest

const val MAX_BOOKING_AMOUNT = 10_000
const val MAX_REASON_LENGTH = 200

enum class BookingKind(
    val api: String,
    @StringRes val label: Int,
) {
    SPEND("spend", R.string.tokens_kind_spend),
    BONUS("bonus", R.string.tokens_kind_bonus),
    CORRECTION("correction", R.string.tokens_kind_correction),
}

/** Kinds the current user may book: the Kassenwart only spends, the Vorstand everything. */
fun bookableKinds(canBookAll: Boolean): List<BookingKind> =
    if (canBookAll) BookingKind.entries else listOf(BookingKind.SPEND)

sealed interface BookingCheck {
    data class Ok(
        val request: BookingRequest,
    ) : BookingCheck

    data class Invalid(
        @StringRes val error: Int,
    ) : BookingCheck
}

/**
 * Checks the dialog input. [amountText] is the number of tokens (always positive); [negative]
 * only matters for corrections ("Abzug").
 */
fun checkBooking(
    kind: BookingKind,
    amountText: String,
    negative: Boolean,
    reason: String,
): BookingCheck {
    val amount = amountText.trim().toIntOrNull()
    return when {
        amount == null || amount < 1 || amount > MAX_BOOKING_AMOUNT -> {
            BookingCheck.Invalid(R.string.tokens_error_amount)
        }

        reason.isBlank() -> {
            BookingCheck.Invalid(R.string.tokens_error_reason)
        }

        else -> {
            val signed = if (kind == BookingKind.CORRECTION && negative) -amount else amount
            BookingCheck.Ok(BookingRequest(kind.api, signed, reason.trim().take(MAX_REASON_LENGTH)))
        }
    }
}

@StringRes
fun bookingError(code: String?): Int =
    when (code) {
        "INSUFFICIENT_TOKENS" -> R.string.tokens_error_insufficient
        "BOOKING_CANCELLED" -> R.string.tokens_error_cancelled
        "FORBIDDEN" -> R.string.tokens_error_forbidden
        "OFFLINE" -> R.string.error_offline
        else -> R.string.error_unexpected
    }
