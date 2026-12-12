package de.cpa.verein.feature.gameday

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import de.cpa.verein.R
import de.cpa.verein.core.network.BorrowerDto
import de.cpa.verein.core.network.BorrowerItemDto
import de.cpa.verein.core.network.GameDayDto
import de.cpa.verein.feature.calendar.formatDateTime
import de.cpa.verein.feature.inventory.formatEuro
import de.cpa.verein.ui.components.CpaListTile

/** Units of the line handed out so far, returned or not. */
val BorrowerItemDto.handedOut: Int get() = lendings.sumOf { it.quantity }

/** Units of the line the borrower still has. */
val BorrowerItemDto.stillOut: Int get() = lendings.filter { it.returned == null }.sumOf { it.quantity }

/** Units the borrower still has, over all items. */
val BorrowerDto.stillOut: Int get() = items.sumOf { it.stillOut }

/** State of the game day: open until / closed, and who set the PIN. */
@Composable
fun GameDayStatusTile(
    day: GameDayDto,
    showPinMissing: Boolean,
) {
    val status =
        if (day.closed) {
            stringResource(R.string.gameday_closed)
        } else {
            stringResource(R.string.gameday_open_until, formatDateTime(day.closesAt))
        }
    CpaListTile(
        title = stringResource(R.string.gameday_title),
        subtitle = status,
        modifier = Modifier.testTag("gameday_status"),
    ) {
        val setBy = day.pinSetBy
        val setAt = day.pinSetAt
        when {
            setBy != null && setAt != null -> {
                Text(
                    stringResource(R.string.gameday_pin_set_by, setBy, formatDateTime(setAt)),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("gameday_pin_set_by"),
                )
            }

            showPinMissing && !day.pinSet -> {
                Text(
                    stringResource(R.string.gameday_pin_missing),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** One borrower: fee, "bezahlt" and per item what was reserved, handed out and is still out. */
@Composable
fun BorrowerTile(
    borrower: BorrowerDto,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val fee =
        if (borrower.feeCents == 0) {
            stringResource(R.string.gameday_fee_none)
        } else {
            val paid = borrower.paid
            if (paid != null) {
                stringResource(R.string.gameday_fee_paid, formatEuro(paid.amountCents))
            } else {
                stringResource(R.string.gameday_fee_open, formatEuro(borrower.feeCents))
            }
        }
    CpaListTile(
        title = borrower.displayName,
        subtitle = fee,
        onClick = onClick,
        modifier = modifier.testTag("borrower_${borrower.memberId}"),
    ) {
        borrower.items.forEach { line ->
            Text(
                itemLine(line),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun itemLine(line: BorrowerItemDto): String =
    when {
        line.handedOut == 0 -> stringResource(R.string.gameday_line_reserved, line.name, line.reserved)
        line.stillOut == 0 -> stringResource(R.string.gameday_line_back, line.name, line.handedOut)
        else -> stringResource(R.string.gameday_line_out, line.name, line.handedOut, line.stillOut)
    }
