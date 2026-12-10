package de.cpa.verein.feature.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.EmptyState
import de.cpa.verein.ui.components.ErrorState
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

@Composable
fun GameCalendarScreen(
    onBack: () -> Unit,
    onOpenGame: (GameDto) -> Unit,
    tokens: TokenChipState?,
    floatingActionButton: @Composable () -> Unit = {},
    viewModel: GameCalendarViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reload() }
    GameCalendarContent(state, onBack, viewModel::reload, viewModel::showPast, onOpenGame, tokens, floatingActionButton)
}

/** Spielkalender: flyer headline over the soldier, then one tile per game (SPEC-calendar). */
@Composable
fun GameCalendarContent(
    state: GameListUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onShowPast: (Boolean) -> Unit,
    onOpenGame: (GameDto) -> Unit,
    tokens: TokenChipState? = null,
    floatingActionButton: @Composable () -> Unit = {},
) {
    CpaScaffold(
        title = stringResource(R.string.calendar_title),
        tokens = tokens,
        onBack = onBack,
        floatingActionButton = floatingActionButton,
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            FlyerBackdrop(Modifier.align(Alignment.TopEnd))
            if (state.games.loading &&
                state.games.data != null
            ) {
                LinearProgressIndicator(Modifier.align(Alignment.TopCenter))
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize().testTag("calendar_list"),
                contentPadding = PaddingValues(CpaDimens.ScreenPadding),
                verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
            ) {
                item { FlyerHeadline() }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap)) {
                        FilterChip(
                            selected = !state.past,
                            onClick = { onShowPast(false) },
                            label = { Text(stringResource(R.string.calendar_upcoming)) },
                            modifier = Modifier.testTag("calendar_upcoming"),
                        )
                        FilterChip(
                            selected = state.past,
                            onClick = { onShowPast(true) },
                            label = { Text(stringResource(R.string.calendar_past)) },
                            modifier = Modifier.testTag("calendar_past"),
                        )
                    }
                }
                val games = state.games.data
                val error = state.games.error
                when {
                    games == null && error != null -> {
                        item { ErrorState(stringResource(error), onRetry = onRetry) }
                    }

                    games == null -> {
                        item { LoadingState() }
                    }

                    games.isEmpty() -> {
                        item {
                            EmptyState(
                                stringResource(
                                    if (state.past) R.string.calendar_empty_past else R.string.calendar_empty,
                                ),
                            )
                        }
                    }

                    else -> {
                        items(games, key = { it.id }) { game -> GameTile(game, onClick = { onOpenGame(game) }) }
                    }
                }
            }
        }
    }
}
