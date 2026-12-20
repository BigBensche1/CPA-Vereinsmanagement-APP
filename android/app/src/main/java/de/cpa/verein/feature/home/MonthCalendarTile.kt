package de.cpa.verein.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.AgendaItemDto
import de.cpa.verein.feature.calendar.AgendaRow
import de.cpa.verein.feature.calendar.ClubColor
import de.cpa.verein.feature.calendar.MonthCalendarUiState
import de.cpa.verein.feature.calendar.formatDate
import de.cpa.verein.feature.calendar.formatMonth
import de.cpa.verein.feature.calendar.itemsByDay
import de.cpa.verein.feature.calendar.monthCells
import de.cpa.verein.feature.time.clubToday
import de.cpa.verein.ui.components.tileBrush
import de.cpa.verein.ui.theme.brand
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

private val WEEKDAY_LETTERS = listOf("MO", "DI", "MI", "DO", "FR", "SA", "SO")
private const val MAX_DOTS = 3

/** What the home screen needs to draw the month tile. */
data class MonthCalendarUi(
    val state: MonthCalendarUiState,
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
    val onOpenItem: (AgendaItemDto) -> Unit,
    val onOpenAll: () -> Unit,
)

/**
 * Double-width home tile (SPEC-club-calendar decision 4): the month as a grid. Game days have
 * their number in a red circle, club dates add dots in their colour. Tapping a day lists its dates.
 */
@Composable
fun MonthCalendarTile(
    ui: MonthCalendarUi,
    modifier: Modifier = Modifier,
    today: LocalDate = clubToday(),
) {
    val month = ui.state.month
    val items =
        ui.state.items.data
            .orEmpty()
    val byDay = itemsByDay(items, month)
    var selected by rememberSaveable(month) {
        mutableStateOf(if (YearMonth.from(today) == month) today.toString() else null)
    }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.fillMaxWidth().testTag("month_tile"),
    ) {
        Column(Modifier.background(tileBrush()).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = ui.onPrevious, modifier = Modifier.testTag("month_prev")) {
                    Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.club_month_prev))
                }
                Text(
                    formatMonth(month).uppercase(Locale.GERMANY),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).testTag("month_title"),
                )
                IconButton(onClick = ui.onNext, modifier = Modifier.testTag("month_next")) {
                    Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.club_month_next))
                }
            }
            if (ui.state.items.loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
            }
            ui.state.items.error?.let {
                Text(
                    stringResource(it),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(Modifier.fillMaxWidth()) {
                WEEKDAY_LETTERS.forEach {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            monthCells(month).chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { day ->
                        Box(Modifier.weight(1f).aspectRatio(1.15f), contentAlignment = Alignment.Center) {
                            if (day != null) {
                                DayCell(
                                    day = day,
                                    items = byDay[day].orEmpty(),
                                    isToday = day == today,
                                    isSelected = day.toString() == selected,
                                    onClick = { selected = day.toString() },
                                )
                            }
                        }
                    }
                }
            }
            val day = selected?.let(LocalDate::parse)
            val dayItems = day?.let { byDay[it] }.orEmpty()
            if (day != null) {
                Text(
                    formatDate(day),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 8.dp),
                )
                if (dayItems.isEmpty()) {
                    Text(
                        stringResource(R.string.club_day_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("month_day_empty"),
                    )
                }
                dayItems.forEach { item ->
                    AgendaRow(
                        item,
                        Modifier.fillMaxWidth().clickable { ui.onOpenItem(item) }.testTag("month_item_${item.id}"),
                    )
                }
            }
            TextButton(
                onClick = ui.onOpenAll,
                modifier = Modifier.align(Alignment.End).testTag("month_all"),
            ) { Text(stringResource(R.string.club_all_dates)) }
        }
    }
}

@Composable
private fun DayCell(
    day: LocalDate,
    items: List<AgendaItemDto>,
    isToday: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val game = items.any { it.isGame && !it.cancelled }
    val dots =
        items
            .filterNot { it.isGame }
            .map { ClubColor.of(it.color).color }
            .distinct()
            .take(MAX_DOTS)
    val label =
        buildString {
            append(day.dayOfMonth)
            if (game) append(", Spiel")
            if (dots.isNotEmpty()) append(", ${items.count { !it.isGame }} Termin(e)")
        }
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .then(
                if (isSelected) {
                    Modifier.background(
                        colors.surfaceContainerHighest,
                        MaterialTheme.shapes.small,
                    )
                } else {
                    Modifier
                },
            ).semantics { contentDescription = label }
            .testTag("month_day_$day"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(26.dp)
                .then(if (game) Modifier.background(colors.brand, CircleShape) else Modifier)
                .then(if (isToday && !game) Modifier.border(1.dp, colors.onSurface, CircleShape) else Modifier)
                .then(if (game) Modifier.testTag("month_game_$day") else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "${day.dayOfMonth}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (isToday) FontWeight.Bold else null,
                color = if (game) colors.onPrimaryContainer else colors.onSurface,
            )
        }
        Row(Modifier.height(6.dp).padding(top = 1.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            dots.forEach { Box(Modifier.size(5.dp).background(it, CircleShape)) }
        }
    }
}
