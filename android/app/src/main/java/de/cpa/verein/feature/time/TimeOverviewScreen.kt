package de.cpa.verein.feature.time

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.MemberHoursDto
import de.cpa.verein.core.network.TimeEntryDto
import de.cpa.verein.core.network.TimeOverviewDto
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.ErrorState
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

@Composable
fun TimeOverviewScreen(
    onBack: () -> Unit,
    onOpenMember: (MemberHoursDto) -> Unit,
    tokens: TokenChipState?,
    viewModel: TimeOverviewViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reload() }
    TimeOverviewContent(state, onBack, viewModel::showYear, viewModel::reload, onOpenMember, tokens)
}

/** Vorstand: everyone's hours for a year, most hours first, with the club total. */
@Composable
fun TimeOverviewContent(
    state: YearUiState<TimeOverviewDto>,
    onBack: () -> Unit,
    onYear: (Int) -> Unit,
    onRetry: () -> Unit,
    onOpenMember: (MemberHoursDto) -> Unit,
    tokens: TokenChipState? = null,
) {
    CpaScaffold(title = stringResource(R.string.time_overview_title), tokens = tokens, onBack = onBack) { padding ->
        YearList(state, padding, onYear, onRetry) { overview ->
            item {
                CpaListTile(
                    title = stringResource(R.string.time_club_total),
                    trailing = {
                        Text(
                            formatMinutes(overview.totalMinutes),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            modifier = Modifier.testTag("time_club_total"),
                        )
                    },
                )
            }
            items(overview.members, key = { it.memberId }) { member ->
                CpaListTile(
                    title = member.displayName,
                    subtitle =
                        listOfNotNull(
                            stringResource(R.string.time_this_month_value, formatMinutes(member.monthMinutes)),
                            if (member.status == "deactivated") stringResource(R.string.status_deactivated) else null,
                        ).joinToString(" · "),
                    onClick = { onOpenMember(member) },
                    modifier = Modifier.testTag("time_member_${member.memberId}"),
                    trailing = {
                        Text(formatMinutes(member.yearMinutes), style = MaterialTheme.typography.titleMedium)
                    },
                )
            }
        }
    }
}

@Composable
fun MemberTimeScreen(
    onBack: () -> Unit,
    onAdd: (MemberTimeRoute) -> Unit,
    onOpenEntry: (TimeEntryDto, MemberTimeRoute) -> Unit,
    tokens: TokenChipState?,
    viewModel: MemberTimeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reload() }
    MemberTimeContent(
        memberName = viewModel.route.memberName,
        state = state,
        onBack = onBack,
        onYear = viewModel::showYear,
        onRetry = viewModel::reload,
        onAdd = { onAdd(viewModel.route) },
        onOpenEntry = { onOpenEntry(it, viewModel.route) },
        tokens = tokens,
    )
}

/** Vorstand: one member's entries of a year; every entry can be corrected, new ones added. */
@Composable
fun MemberTimeContent(
    memberName: String,
    state: YearUiState<List<TimeEntryDto>>,
    onBack: () -> Unit,
    onYear: (Int) -> Unit,
    onRetry: () -> Unit,
    onAdd: () -> Unit,
    onOpenEntry: (TimeEntryDto) -> Unit,
    tokens: TokenChipState? = null,
) {
    CpaScaffold(
        title = memberName,
        tokens = tokens,
        onBack = onBack,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                text = { Text(stringResource(R.string.time_add)) },
                modifier = Modifier.testTag("time_add"),
            )
        },
    ) { padding ->
        YearList(state, padding, onYear, onRetry) { entries ->
            item {
                CpaListTile(
                    title = stringResource(R.string.time_year_total, state.year),
                    trailing = {
                        Text(
                            formatMinutes(entries.sumOf { it.minutes }),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            modifier = Modifier.testTag("time_member_total"),
                        )
                    },
                )
            }
            entryList(entries, emptyText = R.string.time_member_empty, onOpen = onOpenEntry)
        }
    }
}

/** Loading/error handling, year switch and the list body shared by the Vorstand screens. */
@Composable
private fun <T> YearList(
    state: YearUiState<T>,
    padding: PaddingValues,
    onYear: (Int) -> Unit,
    onRetry: () -> Unit,
    body: LazyListScope.(T) -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(padding)) {
        if (state.loading && state.data != null) LinearProgressIndicator(Modifier.fillMaxWidth())
        val data = state.data
        when {
            data == null && state.error != null -> {
                ErrorState(stringResource(state.error), onRetry = onRetry)
            }

            data == null -> {
                LoadingState()
            }

            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(CpaDimens.ScreenPadding),
                    verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
                ) {
                    item { YearSwitch(state.year, state.currentYear, onYear) }
                    body(data)
                }
            }
        }
    }
}
