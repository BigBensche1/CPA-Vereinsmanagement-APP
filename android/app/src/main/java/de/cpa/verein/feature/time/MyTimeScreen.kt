package de.cpa.verein.feature.time

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.TimeEntryDto
import de.cpa.verein.core.network.TimeSummaryDto
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.EmptyState
import de.cpa.verein.ui.components.ErrorState
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.Tile
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens
import java.util.Locale

@Composable
fun MyTimeScreen(
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onOpenEntry: (TimeEntryDto) -> Unit,
    tokens: TokenChipState?,
    onOpenOverview: (() -> Unit)? = null,
    onOpenActivities: (() -> Unit)? = null,
    viewModel: MyTimeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Also reloads after coming back from the entry form.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reload() }
    MyTimeContent(
        state = state,
        onBack = onBack,
        onYear = viewModel::showYear,
        onRetry = viewModel::reload,
        tokens = tokens,
        onAdd = onAdd,
        onOpenEntry = onOpenEntry,
        onOpenOverview = onOpenOverview,
        onOpenActivities = onOpenActivities,
    )
}

/** "Meine Stunden": totals, a year switch and the member's entries grouped by month. */
@Composable
fun MyTimeContent(
    state: MyTimeUiState,
    onBack: () -> Unit,
    onYear: (Int) -> Unit,
    onRetry: () -> Unit,
    tokens: TokenChipState? = null,
    onAdd: (() -> Unit)? = null,
    onOpenEntry: ((TimeEntryDto) -> Unit)? = null,
    onOpenOverview: (() -> Unit)? = null,
    onOpenActivities: (() -> Unit)? = null,
) {
    CpaScaffold(
        title = stringResource(R.string.tile_time),
        tokens = tokens,
        onBack = onBack,
        floatingActionButton = {
            if (onAdd != null) {
                ExtendedFloatingActionButton(
                    onClick = onAdd,
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                    text = { Text(stringResource(R.string.time_add)) },
                    modifier = Modifier.testTag("time_add"),
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.loading && state.summary != null) LinearProgressIndicator(Modifier.fillMaxWidth())
            when {
                state.loading && state.summary == null -> {
                    LoadingState()
                }

                state.error != null && state.summary == null -> {
                    ErrorState(stringResource(state.error), onRetry = onRetry)
                }

                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(CpaDimens.ScreenPadding),
                        verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
                    ) {
                        if (onOpenOverview != null) {
                            item { VorstandTiles(onOpenOverview, onOpenActivities) }
                        }
                        state.summary?.let { item { SummaryTile(it) } }
                        item { YearSwitch(state.year, state.currentYear, onYear) }
                        state.error?.let { error ->
                            item {
                                Text(stringResource(error), color = MaterialTheme.colorScheme.error)
                            }
                        }
                        entryList(state.entries, emptyText = R.string.time_empty, onOpen = onOpenEntry)
                    }
                }
            }
        }
    }
}

/** Vorstand only: entry points to everyone's hours and the activity list. */
@Composable
private fun VorstandTiles(
    onOpenOverview: () -> Unit,
    onOpenActivities: (() -> Unit)?,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap)) {
        Tile(
            title = stringResource(R.string.time_overview_title),
            icon = R.drawable.ic_group,
            onClick = onOpenOverview,
            modifier = Modifier.weight(1f).testTag("time_open_overview"),
        )
        Tile(
            title = stringResource(R.string.time_activities_title),
            icon = R.drawable.ic_checklist,
            onClick = onOpenActivities,
            modifier = Modifier.weight(1f).testTag("time_open_activities"),
        )
    }
}

@Composable
private fun SummaryTile(summary: TimeSummaryDto) {
    CpaListTile(title = stringResource(R.string.time_summary_title)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap)) {
            Stat(
                R.string.time_this_month,
                formatMinutes(summary.monthMinutes),
                "time_summary_month",
                Modifier.weight(1f),
            )
            Stat(R.string.time_this_year, formatMinutes(summary.yearMinutes), "time_summary_year", Modifier.weight(1f))
        }
    }
}

@Composable
private fun Stat(
    label: Int,
    value: String,
    tag: String,
    modifier: Modifier,
) {
    Column(modifier) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // Smaller than a headline and one line, so "120 Std 45 Min" fits half of a 320dp screen.
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            modifier = Modifier.testTag(tag),
        )
    }
}

@Composable
internal fun YearSwitch(
    year: Int,
    currentYear: Int,
    onYear: (Int) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onYear(year - 1) }, modifier = Modifier.testTag("time_prev_year")) {
            Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.time_prev_year))
        }
        Text(
            year.toString(),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f).testTag("time_year"),
            textAlign = TextAlign.Center,
        )
        IconButton(
            onClick = { onYear(year + 1) },
            enabled = year < currentYear,
            modifier = Modifier.testTag("time_next_year"),
        ) {
            Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.time_next_year))
        }
    }
}

/** Month headers and entry tiles; shared by the member's own list and the Vorstand's member view. */
internal fun LazyListScope.entryList(
    entries: List<TimeEntryDto>,
    emptyText: Int,
    onOpen: ((TimeEntryDto) -> Unit)? = null,
) {
    if (entries.isEmpty()) {
        item { EmptyState(stringResource(emptyText), Modifier.padding(top = 32.dp)) }
        return
    }
    groupByMonth(entries).forEach { (month, monthEntries) ->
        item(key = "month_$month") {
            Text(
                formatMonth(month).uppercase(Locale.GERMANY),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp).testTag("time_month_$month"),
            )
        }
        items(monthEntries, key = { it.id }) { entry -> EntryTile(entry, onOpen) }
    }
}

@Composable
private fun EntryTile(
    entry: TimeEntryDto,
    onOpen: ((TimeEntryDto) -> Unit)?,
) {
    CpaListTile(
        title = "${formatMinutes(entry.minutes)} · ${entry.activityName}",
        subtitle = listOfNotNull(formatDay(entry.workDate), entry.note).joinToString(" · "),
        onClick = if (entry.editable) onOpen?.let { { it(entry) } } else null,
        modifier = Modifier.testTag("time_entry_${entry.id}"),
        trailing = {
            if (!entry.editable) {
                Icon(
                    painterResource(R.drawable.ic_lock),
                    contentDescription = stringResource(R.string.time_locked),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    ) {
        val by = entry.updatedByName ?: entry.createdByName
        if (by != null) {
            Text(
                stringResource(R.string.time_entered_by, by),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
