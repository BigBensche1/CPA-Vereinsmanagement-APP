package de.cpa.verein.feature.calendar

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.AgendaItemDto
import de.cpa.verein.ui.components.CpaListTile

/** Coloured dot for a club date, or the CPA logo for a game (SPEC-calendar decision 5). */
@Composable
fun AgendaMarker(
    item: AgendaItemDto,
    size: Dp = 20.dp,
) {
    if (item.isGame) {
        Image(
            painterResource(R.drawable.cpa_logo),
            contentDescription = stringResource(R.string.club_game),
            modifier = Modifier.size(size).testTag("agenda_cpa_${item.id}"),
        )
    } else {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Box(Modifier.size(size * 0.6f).background(ClubColor.of(item.color).color, CircleShape))
        }
    }
}

/** Title of an entry: the club date's title, or "Spiel · Waldgelände". */
@Composable
fun agendaTitle(item: AgendaItemDto): String =
    if (item.isGame) {
        stringResource(R.string.club_game_title, item.fieldName.orEmpty())
    } else {
        item.title.orEmpty()
    }

/** One entry in the Vereinskalender list: date header, marker, title, time and place. */
@Composable
fun AgendaTile(
    item: AgendaItemDto,
    onClick: () -> Unit,
) {
    val allDay = stringResource(R.string.club_all_day)
    val details =
        listOfNotNull(
            item.timeLine(allDay),
            if (item.isGame) null else stringResource(ClubKind.of(item.kind).label),
            item.place,
            if (item.cancelled) stringResource(R.string.calendar_cancelled) else null,
            if (item.vorstandOnly) stringResource(R.string.club_vorstand_only) else null,
        ).joinToString(" · ")
    CpaListTile(
        title = formatGameDay(item.startsAt),
        onClick = onClick,
        modifier = Modifier.testTag("agenda_${item.id}"),
        trailing = { AgendaMarker(item, 28.dp) },
        extra = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    agendaTitle(item),
                    style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (item.cancelled) TextDecoration.LineThrough else null,
                )
                Text(
                    details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

/** Compact row under the month grid. */
@Composable
fun AgendaRow(
    item: AgendaItemDto,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AgendaMarker(item, 18.dp)
        Column {
            Text(
                agendaTitle(item),
                style = MaterialTheme.typography.bodyMedium,
                textDecoration = if (item.cancelled) TextDecoration.LineThrough else null,
            )
            Text(
                item.timeLine(stringResource(R.string.club_all_day)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
