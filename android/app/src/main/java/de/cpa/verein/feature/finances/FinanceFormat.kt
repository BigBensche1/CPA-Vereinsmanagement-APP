package de.cpa.verein.feature.finances

import androidx.annotation.StringRes
import de.cpa.verein.R
import de.cpa.verein.core.network.FinanceBookingDto
import java.util.Locale
import kotlin.math.abs

const val VEREINSKONTO = "VEREINSKONTO"
const val BARKASSE = "BARKASSE"

/** 25000 → "250,00 €", -123456 → "−1.234,56 €" (typographic minus); always with cents. */
fun formatMoney(cents: Long): String {
    val a = abs(cents)
    val euros = "%,d".format(Locale.GERMANY, a / 100)
    val text = "$euros,${(a % 100).toString().padStart(2, '0')} €"
    return if (cents < 0) "−$text" else text
}

/** A booking's amount as it changes the money: "+25,00 €" income, "−25,00 €" expense, else plain. */
fun formatBookingAmount(booking: FinanceBookingDto): String =
    when (booking.kind) {
        "INCOME" -> "+${formatMoney(booking.amountCents)}"
        "EXPENSE" -> formatMoney(-booking.amountCents)
        else -> formatMoney(booking.amountCents)
    }

@StringRes
fun accountLabel(account: String): Int =
    if (account ==
        BARKASSE
    ) {
        R.string.finance_barkasse
    } else {
        R.string.finance_vereinskonto
    }

@StringRes
fun kindLabel(kind: String): Int =
    when (kind) {
        "INCOME" -> R.string.finance_kind_income
        "EXPENSE" -> R.string.finance_kind_expense
        "TRANSFER" -> R.string.finance_kind_transfer
        else -> R.string.finance_kind_opening
    }

/** One booking's type, for the form: "Einnahme", "Ausgabe", "Umbuchung", "Anfangsbestand". */
@StringRes
fun singularKindLabel(kind: String): Int =
    when (kind) {
        "INCOME" -> R.string.finance_one_income
        "EXPENSE" -> R.string.finance_one_expense
        else -> kindLabel(kind)
    }

/** Filter chips for the booking type, in display order. */
val FINANCE_KINDS = listOf("INCOME", "EXPENSE", "TRANSFER", "OPENING")
