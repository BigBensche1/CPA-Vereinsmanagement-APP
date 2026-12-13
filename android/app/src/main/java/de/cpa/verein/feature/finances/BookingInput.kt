package de.cpa.verein.feature.finances

import androidx.annotation.StringRes
import de.cpa.verein.R
import de.cpa.verein.core.network.FinanceBookingRequest
import java.time.LocalDate

const val NOTE_MAX = 500
private const val AMOUNT_MAX_CENTS = 99_999_999L
private val MONEY = Regex("""^(\d{1,6})(?:[,.](\d{1,2}))?$""")

/** "250" → 25000, "12,5" → 1250, "0,99" → 99, up to 999 999,99 €; null for "" or no amount. */
fun parseMoneyCents(text: String): Long? {
    val match = MONEY.matchEntire(text.trim().replace(" ", "")) ?: return null
    return match.groupValues[1].toLong() * 100 + match.groupValues[2].padEnd(2, '0').toLong()
}

/** What the booking form holds; [account] is the "from" account for a transfer. */
data class BookingInput(
    val kind: String = "EXPENSE",
    val account: String = BARKASSE,
    val amount: String = "",
    val date: LocalDate,
    val categoryId: String? = null,
    val note: String = "",
) {
    val needsCategory get() = kind == "INCOME" || kind == "EXPENSE"

    /** A transfer always goes to the other account: there are only two. */
    val toAccount get() = if (account == BARKASSE) VEREINSKONTO else BARKASSE
}

/** The same rules as the API, checked before saving; the message to show, or null. */
@StringRes
fun validateBooking(
    input: BookingInput,
    today: LocalDate,
): Int? {
    val cents = parseMoneyCents(input.amount)
    return when {
        cents == null || cents < 1 || cents > AMOUNT_MAX_CENTS -> R.string.finance_error_amount
        input.date.isAfter(today) -> R.string.finance_error_future
        input.needsCategory && input.categoryId == null -> R.string.finance_error_category
        input.note.trim().length > NOTE_MAX -> R.string.error_validation
        else -> null
    }
}

/** The request for a valid [input] (call [validateBooking] first). */
fun BookingInput.toRequest(): FinanceBookingRequest =
    FinanceBookingRequest(
        kind = kind,
        account = account,
        toAccount = if (kind == "TRANSFER") toAccount else null,
        amountCents = parseMoneyCents(amount) ?: 0,
        bookedOn = date.toString(),
        categoryId = if (needsCategory) categoryId else null,
        note = note.trim().ifEmpty { null },
    )

/** German message for an API error code of a finance call. */
@StringRes
fun financeError(code: String?): Int =
    when (code) {
        "FUTURE_DATE" -> R.string.finance_error_future
        "CATEGORY_INACTIVE" -> R.string.finance_error_category_inactive
        "CATEGORY_WRONG_TYPE", "VALIDATION" -> R.string.error_validation
        "ALREADY_CANCELLED" -> R.string.finance_error_already_cancelled
        "GAMEDAY_BOOKED" -> R.string.finance_error_gameday_booked
        "GAMEDAY_NOT_CLOSED" -> R.string.finance_error_gameday_open
        "SPLIT_MISMATCH" -> R.string.finance_error_split_mismatch
        "CATEGORY_EXISTS" -> R.string.finance_error_category_exists
        "CATEGORY_IN_USE" -> R.string.finance_error_category_in_use
        "SYSTEM_CATEGORY" -> R.string.finance_error_system_category
        "NOT_FOUND" -> R.string.finance_error_not_found
        "OFFLINE" -> R.string.error_offline
        else -> R.string.error_unexpected
    }
