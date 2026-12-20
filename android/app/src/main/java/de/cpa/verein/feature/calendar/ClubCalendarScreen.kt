package de.cpa.verein.feature.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.AgendaItemDto
import de.cpa.verein.ui.components.CpaFilterChip
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.EmptyState
import de.cpa.verein.ui.components.ErrorState
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

@Composable
fun ClubCalendarScreen(
    onBack: () -> Unit,
    onOpenItem: (AgendaItemDto) -> Unit,
    tokens: TokenChipState?,
    onNewEvent: (() -> Unit)? = null,
    viewModel: ClubCalendarViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reload() }
    ClubCalendarContent(
        state = state,
        onBack = onBack,
        onRetry = viewModel::reload,
        onShowPast = viewModel::showPast,
        onOpenItem = onOpenItem,
        tokens = tokens,
        onNewEvent = onNewEvent,
    )
}

/** Vereinskalender list (SPEC-club-calendar story 1b): club dates and games, games with the CPA logo. */
@Composable
fun ClubCalendarContent(
    state: ClubListUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onShowPast: (Boolean) -> Unit,
    onOpenItem: (AgendaItemDto) -> Unit,
    tokens: TokenChipState? = null,
    onNewEvent: (() -> Unit)? = null,
) {
    CpaScaffold(
        title = stringResource(R.string.club_title),
        tokens = tokens,
        onBack = onBack,
        floatingActionButton = {
            if (onNewEvent != null) {
                ExtendedFloatingActionButton(
                    onClick = onNewEvent,
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                    text = { Text(stringResource(R.string.club_new_event)) },
                    modifier = Modifier.testTag("club_new_event"),
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val items = state.items.data
            if (state.items.loading && items != null) {
                LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize().testTag("club_list"),
                contentPadding =
                    PaddingValues(
                        start = CpaDimens.ScreenPadding,
                        top = CpaDimens.ScreenPadding,
                        end = CpaDimens.ScreenPadding,
                        bottom = CpaDimens.FabClearance,
                    ),
                verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
            ) {
                item(key = "chips") {
                    Row(horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap)) {
                        CpaFilterChip(
                            selected = !state.past,
                            label = stringResource(R.string.calendar_upcoming),
                            onClick = { onShowPast(false) },
                            modifier = Modifier.testTag("club_upcoming"),
                        )
                        CpaFilterChip(
                            selected = state.past,
                            label = stringResource(R.string.calendar_past),
                            onClick = { onShowPast(true) },
                            modifier = Modifier.testTag("club_past"),
                        )
                    }
                }
                val error = state.items.error
                when {
                    items == null && error != null -> {
                        item { ErrorState(stringResource(error), onRetry = onRetry) }
                    }

                    items == null -> {
                        item { LoadingState() }
                    }

                    items.isEmpty() -> {
                        item { EmptyState(stringResource(R.string.club_empty)) }
                    }

                    else -> {
                        items(
                            items,
                            key = { "${it.type}-${it.id}" },
                        ) { AgendaTile(it, onClick = { onOpenItem(it) }) }
                    }
                }
            }
        }
    }
}
