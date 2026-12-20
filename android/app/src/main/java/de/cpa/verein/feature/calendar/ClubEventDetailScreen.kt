package de.cpa.verein.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.AgendaItemDto
import de.cpa.verein.core.network.ClubEventDto
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.ErrorState
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.components.tileBrush
import de.cpa.verein.ui.theme.CpaDimens
import de.cpa.verein.ui.theme.brand

@Composable
fun ClubEventDetailScreen(
    onBack: () -> Unit,
    tokens: TokenChipState?,
    onOpenMap: (String) -> Unit,
    actions: @Composable (ClubEventDto) -> Unit = {},
    viewModel: ClubEventViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reload() }
    ClubEventDetailContent(state, onBack, viewModel::reload, tokens, onOpenMap, actions)
}

/** One club date: colour, kind, date and time, place with "Karte", description. */
@Composable
fun ClubEventDetailContent(
    state: LoadUiState<ClubEventDto>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    tokens: TokenChipState? = null,
    onOpenMap: (String) -> Unit = {},
    actions: @Composable (ClubEventDto) -> Unit = {},
) {
    val event = state.data
    CpaScaffold(
        title = event?.title ?: stringResource(R.string.club_title),
        tokens = tokens,
        onBack = onBack,
        actions = { if (event != null) actions(event) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                event == null && state.error != null -> ErrorState(stringResource(state.error), onRetry = onRetry)
                event == null -> LoadingState()
                else -> ClubEventBody(event, onOpenMap)
            }
        }
    }
}

@Composable
private fun ClubEventBody(
    event: ClubEventDto,
    onOpenMap: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(CpaDimens.ScreenPadding)
            .testTag("club_event_detail"),
        verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(tileBrush(), MaterialTheme.shapes.medium)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                formatGameDay(event.startsAt),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onPrimaryContainer,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .size(
                            12.dp,
                        ).background(ClubColor.of(event.color).color, CircleShape)
                        .testTag("club_event_color"),
                )
                Text(stringResource(ClubKind.of(event.kind).label), style = MaterialTheme.typography.bodyMedium)
                if (event.vorstandOnly) {
                    Text(
                        stringResource(R.string.club_vorstand_only),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.brand,
                        modifier = Modifier.testTag("club_event_vorstand_only"),
                    )
                }
            }
            Text(
                if (event.allDay) {
                    clubDateSpan(event, stringResource(R.string.club_all_day))
                } else {
                    formatGameTimes(event.startsAt, event.endsAt)
                },
                style = MaterialTheme.typography.bodyLarge,
            )
            event.place?.let { place ->
                Text(place, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { onOpenMap(place) }, modifier = Modifier.testTag("club_event_map")) {
                    Text(stringResource(R.string.calendar_open_map))
                }
            }
        }
        event.description?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("club_event_description"))
        }
    }
}

/** "ganztägig", or "ganztägig, bis MO 14.12.2026" for several days. */
fun clubDateSpan(
    event: ClubEventDto,
    allDay: String,
): String {
    val last =
        AgendaItemDto(
            type = AgendaItemDto.TYPE_EVENT,
            id = event.id,
            startsAt = event.startsAt,
            endsAt = event.endsAt,
            allDay = true,
        ).days().last()
    val first = clubTime(event.startsAt).toLocalDate()
    return if (last == first) allDay else "$allDay, bis ${formatDate(last)}"
}
