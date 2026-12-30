package de.cpa.verein.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.DashboardDto
import de.cpa.verein.core.network.DashboardFinancesDto
import de.cpa.verein.core.network.DashboardGameDto
import de.cpa.verein.core.network.DashboardMembersDto
import de.cpa.verein.core.network.DashboardOpenDto
import de.cpa.verein.core.network.DashboardOpenGameDto
import de.cpa.verein.core.network.DashboardTimeDto
import de.cpa.verein.feature.calendar.formatCount
import de.cpa.verein.feature.calendar.formatDateTime
import de.cpa.verein.feature.calendar.formatGameDay
import de.cpa.verein.feature.finances.formatMoney
import de.cpa.verein.feature.time.YearSwitch
import de.cpa.verein.feature.time.YearUiState
import de.cpa.verein.feature.time.formatMinutes
import de.cpa.verein.feature.time.formatMonth
import de.cpa.verein.ui.components.CpaAction
import de.cpa.verein.ui.components.CpaActionMenu
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.EmptyState
import de.cpa.verein.ui.components.ErrorState
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.components.tileBrush
import de.cpa.verein.ui.theme.CpaDimens
import java.time.YearMonth

@Composable
fun DashboardScreen(
    onBack: () -> Unit,
    onOpen: (DashboardLink) -> Unit,
    tokens: TokenChipState?,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val hidden by viewModel.hidden.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reload() }
    DashboardContent(
        state = state,
        onBack = onBack,
        onYear = viewModel::showYear,
        onRetry = viewModel::reload,
        onOpen = onOpen,
        tokens = tokens,
        hidden = hidden,
        onSetHidden = viewModel::setHidden,
    )
}

/** Vorstand: the club's important numbers on one screen (SPEC-vorstand-dashboard). */
@Composable
fun DashboardContent(
    state: YearUiState<DashboardDto>,
    onBack: () -> Unit,
    onYear: (Int) -> Unit,
    onRetry: () -> Unit,
    onOpen: (DashboardLink) -> Unit,
    tokens: TokenChipState? = null,
    hidden: Set<String> = emptySet(),
    onSetHidden: (DashboardSection, Boolean) -> Unit = { _, _ -> },
) {
    CpaScaffold(
        title = stringResource(R.string.dashboard_title),
        tokens = tokens,
        onBack = onBack,
        actions = { HiddenSectionsMenu(hidden, onShow = { onSetHidden(it, false) }) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.loading && state.data != null) LinearProgressIndicator(Modifier.fillMaxWidth())
            val data = state.data
            when {
                data == null && state.error != null -> ErrorState(stringResource(state.error), onRetry = onRetry)
                data == null -> LoadingState()
                else -> DashboardList(data, state, onYear, onOpen, hidden, onSetHidden)
            }
        }
    }
}

@Composable
private fun DashboardList(
    data: DashboardDto,
    state: YearUiState<DashboardDto>,
    onYear: (Int) -> Unit,
    onOpen: (DashboardLink) -> Unit,
    hidden: Set<String>,
    onSetHidden: (DashboardSection, Boolean) -> Unit,
) {
    val hideLabel = stringResource(R.string.dashboard_hide)
    LazyColumn(
        contentPadding = PaddingValues(CpaDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
        modifier = Modifier.testTag("dashboard_list"),
    ) {
        item { YearSwitch(state.year, state.currentYear, onYear) }
        if (DashboardSection.entries.all { it.id in hidden }) {
            item { EmptyState(stringResource(R.string.dashboard_all_hidden)) }
        }
        for (section in DashboardSection.entries) {
            if (section.id in hidden) continue
            // "Offene Punkte" hides when nothing is open; a failed section still shows its error.
            if (section == DashboardSection.OPEN && data.open?.isEmpty == true) continue
            item(key = section.id) {
                SectionTile(
                    section,
                    failed = data.failed(section),
                    onClick = sectionLink(section, data)?.let { { onOpen(it) } },
                    menu = {
                        CpaActionMenu(
                            listOf(
                                CpaAction(
                                    hideLabel,
                                    tag = "dashboard_hide_${section.id}",
                                ) { onSetHidden(section, true) },
                            ),
                            tag = "dashboard_menu_${section.id}",
                        )
                    },
                ) {
                    when (section) {
                        DashboardSection.FINANCES -> data.finances?.let { FinancesBody(it, data.year) }
                        DashboardSection.OPEN -> data.open?.let { OpenBody(it, onOpen) }
                        DashboardSection.NEXT_GAME -> NextGameBody(data.nextGame)
                        DashboardSection.TIME -> data.time?.let { TimeBody(it, data.year, onOpen) }
                        DashboardSection.MEMBERS -> data.members?.let { MembersBody(it, data.year) }
                    }
                }
            }
        }
    }
}

/** A tap on the whole tile; sections whose lines lead to different screens have none. */
private fun sectionLink(
    section: DashboardSection,
    data: DashboardDto,
): DashboardLink? =
    when (section) {
        DashboardSection.FINANCES -> DashboardLink.Finances
        DashboardSection.NEXT_GAME -> data.nextGame?.let { DashboardLink.Game(it.id) }
        DashboardSection.MEMBERS -> DashboardLink.Members
        DashboardSection.OPEN, DashboardSection.TIME -> null
    }

private fun sectionTitle(section: DashboardSection): Int =
    when (section) {
        DashboardSection.FINANCES -> R.string.dashboard_finances
        DashboardSection.OPEN -> R.string.dashboard_open
        DashboardSection.NEXT_GAME -> R.string.dashboard_next_game
        DashboardSection.TIME -> R.string.dashboard_time
        DashboardSection.MEMBERS -> R.string.dashboard_members
    }

/** One section as a tile: title, then its lines, or the error when it failed on the server. */
@Composable
internal fun SectionTile(
    section: DashboardSection,
    failed: Boolean,
    onClick: (() -> Unit)?,
    menu: @Composable RowScope.() -> Unit = {},
    body: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag("dashboard_${section.id}")
                .then(if (onClick != null && !failed) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Column(
            Modifier.background(tileBrush()).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(sectionTitle(section)),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                menu()
            }
            Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (failed) {
                    Text(
                        stringResource(R.string.dashboard_section_failed),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("dashboard_${section.id}_failed"),
                    )
                } else {
                    body()
                }
            }
        }
    }
}

/** "Label ........ value" line; [onClick] makes the line itself a button. */
@Composable
private fun ValueLine(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = Color.Unspecified,
    strong: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .then(if (onClick != null) Modifier.clickable(onClick = onClick).heightIn(min = 40.dp) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            style = if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
            color = valueColor,
            maxLines = 1,
        )
    }
}

/** The top-bar ⋮ with the hidden sections under "Ausgeblendet"; a tap shows a section again. */
@Composable
private fun HiddenSectionsMenu(
    hidden: Set<String>,
    onShow: (DashboardSection) -> Unit,
) {
    val sections = DashboardSection.entries.filter { it.id in hidden }
    if (sections.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag("dashboard_hidden_menu")) {
            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.action_more))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.dashboard_hidden), style = MaterialTheme.typography.labelLarge) },
                onClick = {},
                enabled = false,
            )
            for (section in sections) {
                DropdownMenuItem(
                    text = { Text(stringResource(sectionTitle(section))) },
                    onClick = {
                        open = false
                        onShow(section)
                    },
                    modifier = Modifier.testTag("dashboard_show_${section.id}"),
                )
            }
        }
    }
}

@Composable
private fun SubHeader(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun moneyColor(cents: Long): Color = if (cents < 0) MaterialTheme.colorScheme.error else Color.Unspecified

@Composable
internal fun ColumnScope.FinancesBody(
    finances: DashboardFinancesDto,
    year: Int,
) {
    val b = finances.balances
    ValueLine(
        stringResource(R.string.finance_vereinskonto),
        formatMoney(b.vereinskontoCents),
        valueColor = moneyColor(b.vereinskontoCents),
    )
    ValueLine(
        stringResource(R.string.finance_barkasse),
        formatMoney(b.barkasseCents),
        valueColor = moneyColor(b.barkasseCents),
    )
    ValueLine(
        stringResource(R.string.dashboard_total),
        formatMoney(b.totalCents),
        valueColor = moneyColor(b.totalCents),
        strong = true,
        modifier = Modifier.testTag("dashboard_total"),
    )
    val month = finances.currentMonth
    SubHeader(formatMonth(YearMonth.parse(month.month)))
    ValueLine(stringResource(R.string.finance_kind_income), "+${formatMoney(month.incomeCents)}")
    ValueLine(stringResource(R.string.finance_kind_expense), formatMoney(-month.expenseCents))
    SubHeader(stringResource(R.string.dashboard_chart_title, year))
    MonthBars(finances.months)
    if (finances.topExpenses.isNotEmpty()) {
        SubHeader(stringResource(R.string.dashboard_top_expenses))
        for (category in finances.topExpenses) ValueLine(category.name, formatMoney(category.cents))
    }
}

@Composable
private fun OpenBody(
    open: DashboardOpenDto,
    onOpen: (DashboardLink) -> Unit,
) {
    for (day in open.unbookedGameDays) {
        OpenLine("unbooked", R.string.dashboard_open_unbooked, day, formatMoney(day.openCents ?: 0)) {
            onOpen(DashboardLink.Finances)
        }
    }
    for (day in open.gearOut) {
        OpenLine(
            "gear",
            R.string.dashboard_open_gear_out,
            day,
            stringResource(
                R.string.dashboard_pieces,
                day.quantity ?: 0,
            ),
        ) {
            onOpen(DashboardLink.GameDay(day.gameId))
        }
    }
    for (day in open.unpaidGameDays) {
        OpenLine("unpaid", R.string.dashboard_open_unpaid, day, formatMoney(day.openCents ?: 0)) {
            onOpen(DashboardLink.GameDay(day.gameId))
        }
    }
    if (open.inRepair.items > 0) {
        ValueLine(
            stringResource(R.string.dashboard_open_repair, open.inRepair.items),
            stringResource(R.string.dashboard_pieces, open.inRepair.quantity),
            modifier = Modifier.testTag("dashboard_open_repair"),
            onClick = { onOpen(DashboardLink.Stock) },
        )
    }
}

@Composable
private fun OpenLine(
    kind: String,
    label: Int,
    day: DashboardOpenGameDto,
    value: String,
    onClick: () -> Unit,
) {
    ValueLine(
        stringResource(label, formatGameDay(day.startsAt), day.fieldName),
        value,
        valueColor = MaterialTheme.colorScheme.primary,
        modifier = Modifier.testTag("dashboard_open_${kind}_${day.gameId}"),
        onClick = onClick,
    )
}

@Composable
private fun NextGameBody(game: DashboardGameDto?) {
    if (game == null) {
        Text(stringResource(R.string.dashboard_no_next_game), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Text(formatDateTime(game.startsAt), style = MaterialTheme.typography.bodyLarge)
    Text(
        game.fieldName,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    ValueLine(
        stringResource(R.string.dashboard_signups),
        formatCount(game.persons, game.maxPlayers),
        modifier = Modifier.testTag("dashboard_signups"),
    )
    ValueLine(stringResource(R.string.dashboard_reserved), stringResource(R.string.dashboard_pieces, game.reserved))
}

@Composable
private fun TimeBody(
    time: DashboardTimeDto,
    year: Int,
    onOpen: (DashboardLink) -> Unit,
) {
    ValueLine(stringResource(R.string.dashboard_hours_month), formatMinutes(time.monthMinutes))
    ValueLine(
        stringResource(R.string.dashboard_hours_year, year),
        formatMinutes(time.yearMinutes),
        strong = true,
        modifier = Modifier.testTag("dashboard_hours_year"),
        onClick = { onOpen(DashboardLink.Hours) },
    )
    if (time.top.isNotEmpty()) {
        SubHeader(stringResource(R.string.dashboard_top_hours))
        time.top.forEachIndexed { i, member ->
            ValueLine(
                "${i + 1}. ${member.displayName}",
                formatMinutes(member.minutes),
                onClick = { onOpen(DashboardLink.Hours) },
            )
        }
    }
    SubHeader(stringResource(R.string.dashboard_tokens))
    ValueLine(
        stringResource(R.string.dashboard_tokens_line, time.tokens.earned, time.tokens.spent),
        stringResource(R.string.dashboard_tokens_open, time.tokens.balance),
        modifier = Modifier.testTag("dashboard_tokens"),
        onClick = { onOpen(DashboardLink.Tokens) },
    )
}

@Composable
private fun MembersBody(
    members: DashboardMembersDto,
    year: Int,
) {
    ValueLine(stringResource(R.string.dashboard_members_active), members.active.toString(), strong = true)
    ValueLine(stringResource(R.string.dashboard_members_invited), members.invited.toString())
    ValueLine(stringResource(R.string.dashboard_members_guests), members.guests.toString())
    ValueLine(
        stringResource(R.string.dashboard_members_new, year),
        members.newThisYear.toString(),
        modifier = Modifier.testTag("dashboard_members_new"),
    )
}
