package de.cpa.verein.feature.calendar

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.ErrorState
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

@Composable
fun GameDetailScreen(
    onBack: () -> Unit,
    tokens: TokenChipState?,
    viewModel: GameDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reload() }
    GameDetailContent(
        state = state,
        onBack = onBack,
        onRetry = viewModel::reload,
        tokens = tokens,
        onOpenMap = { address ->
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(address)))
            try {
                context.startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                // No maps app installed: nothing to open.
            }
        },
    )
}

/**
 * One game: where, when, price, deadline, notes and the number signed up. [actions] adds the
 * sign-up controls and, for the Vorstand, the name list below the details.
 */
@Composable
fun GameDetailContent(
    state: LoadUiState<GameDto>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    tokens: TokenChipState? = null,
    onOpenMap: (String) -> Unit = {},
    actions: LazyListScope.(GameDto) -> Unit = {},
) {
    val game = state.data
    CpaScaffold(
        title = game?.let { formatGameDay(it.startsAt) } ?: stringResource(R.string.calendar_game),
        tokens = tokens,
        onBack = onBack,
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.loading && game != null) LinearProgressIndicator(Modifier.fillMaxWidth())
            when {
                game == null && state.error != null -> {
                    ErrorState(stringResource(state.error), onRetry = onRetry)
                }

                game == null -> {
                    LoadingState()
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.testTag("game_detail"),
                        contentPadding = PaddingValues(CpaDimens.ScreenPadding),
                        verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
                    ) {
                        gameDetails(game, onOpenMap)
                        actions(game)
                    }
                }
            }
        }
    }
}

private fun LazyListScope.gameDetails(
    game: GameDto,
    onOpenMap: (String) -> Unit,
) {
    item { GameTile(game, onClick = null) }
    item {
        CpaListTile(
            title = game.field.name,
            subtitle = game.field.address,
            modifier = Modifier.testTag("game_field"),
            trailing = {
                TextButton(onClick = { onOpenMap(game.field.address) }, modifier = Modifier.testTag("game_open_map")) {
                    Text(stringResource(R.string.calendar_open_map))
                }
            },
        ) {
            game.field.notes?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
    item {
        CpaListTile(
            title = stringResource(R.string.calendar_deadline),
            subtitle = formatDateTime(game.signupDeadline ?: game.startsAt),
            modifier = Modifier.testTag("game_deadline"),
        )
    }
    game.notes?.let { notes ->
        item {
            CpaListTile(title = stringResource(R.string.calendar_notes), modifier = Modifier.testTag("game_notes")) {
                Text(
                    notes,
                    style = MaterialTheme.typography.bodyMedium,
                    textDecoration = if (game.cancelled) TextDecoration.LineThrough else null,
                )
            }
        }
    }
}
