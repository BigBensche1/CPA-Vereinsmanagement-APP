package de.cpa.verein.feature.gameday

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.BorrowerDto
import de.cpa.verein.core.network.BorrowerItemDto
import de.cpa.verein.core.network.GameDayDto
import de.cpa.verein.feature.calendar.closedByText
import de.cpa.verein.feature.calendar.formatDateTime
import de.cpa.verein.feature.inventory.formatEuro
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.theme.CpaDimens
import de.cpa.verein.ui.theme.statusDone
import de.cpa.verein.ui.theme.statusOpen
import de.cpa.verein.ui.theme.statusOut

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
    val closedBy = day.game.gameDayClosed
    val status =
        if (closedBy != null) {
            closedByText(closedBy)
        } else if (day.closed) {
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

/** Status label of a borrower tile: word plus colour (SPEC-game-day-payments story 3). */
@Composable
fun borrowerStatus(status: String): Pair<String, Color> =
    when (status) {
        "done" -> stringResource(R.string.gameday_status_done) to MaterialTheme.colorScheme.statusDone
        "out" -> stringResource(R.string.gameday_status_out) to MaterialTheme.colorScheme.statusOut
        else -> stringResource(R.string.gameday_status_open) to MaterialTheme.colorScheme.statusOpen
    }

/** One borrower as a small tile (3 or more per row): status label, name and total to pay. */
@Composable
fun BorrowerTile(
    borrower: BorrowerDto,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val (word, color) = borrowerStatus(borrower.status)
    Surface(
        onClick = onClick ?: {},
        enabled = onClick != null,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.testTag("borrower_${borrower.memberId}"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                word,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(color)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .testTag("borrower_status_${borrower.memberId}"),
            )
            Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
                Text(
                    borrower.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (borrower.guest) {
                    Text(
                        stringResource(R.string.role_gast),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("borrower_guest_${borrower.memberId}"),
                    )
                }
                Text(
                    if (borrower.feeCents == 0) {
                        stringResource(R.string.gameday_free)
                    } else {
                        formatEuro(borrower.feeCents)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("borrower_total_${borrower.memberId}"),
                )
            }
        }
    }
}

/** Tiles per row: at least 3, more on wider screens (tiles about 96 dp wide). */
@Composable
fun borrowerColumns(): Int {
    val width = LocalConfiguration.current.screenWidthDp.dp - CpaDimens.ScreenPadding * 2
    return maxOf(3, ((width + CpaDimens.TileGap) / (96.dp + CpaDimens.TileGap)).toInt())
}

/** One row of borrower tiles, all the same height; short rows keep the tile width. */
@Composable
fun BorrowerRow(
    row: List<BorrowerDto>,
    columns: Int,
    onOpen: ((memberId: String) -> Unit)?,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
    ) {
        row.forEach { b ->
            BorrowerTile(
                b,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = onOpen?.let { open -> { open(b.memberId) } },
            )
        }
        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
    }
}
