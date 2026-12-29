package de.cpa.verein.feature.tokens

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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.BookingDto
import de.cpa.verein.core.network.MonthMinutesDto
import de.cpa.verein.core.network.TokenOverviewDto
import de.cpa.verein.feature.time.formatMinutes
import de.cpa.verein.feature.time.formatMonth
import de.cpa.verein.feature.time.pointsLabel
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.EmptyState
import de.cpa.verein.ui.components.ErrorState
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.PokerChip
import de.cpa.verein.ui.components.Tile
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens
import kotlin.math.roundToInt

@Composable
fun TokensScreen(
    onBack: () -> Unit,
    tokens: TokenChipState?,
    onOpenOverview: (() -> Unit)? = null,
    viewModel: TokensViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reload() }
    TokensContent(
        state = state,
        onBack = onBack,
        onRetry = viewModel::reload,
        tokens = tokens,
        onOpenOverview = onOpenOverview,
    )
}

/** "Meine CPA Tokens": balance, earned/spent, the next token, bookings and hours per month. */
@Composable
fun TokensContent(
    state: TokensUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    tokens: TokenChipState? = null,
    onOpenOverview: (() -> Unit)? = null,
) {
    CpaScaffold(title = stringResource(R.string.tokens_title), tokens = tokens, onBack = onBack) { padding ->
        LoadedList(state, padding, onRetry) { overview ->
            tokenOverview(
                overview,
                header = {
                    if (onOpenOverview != null) {
                        Tile(
                            title = stringResource(R.string.tokens_overview_title),
                            icon = R.drawable.ic_group,
                            onClick = onOpenOverview,
                            modifier = Modifier.fillMaxWidth().testTag("tokens_open_overview"),
                        )
                    }
                },
            )
        }
    }
}

/** Loading, error, or the loaded data as a lazy list (with a thin progress bar while reloading). */
@Composable
internal fun <T : Any> LoadedList(
    state: LoadUiState<T>,
    padding: PaddingValues,
    onRetry: () -> Unit,
    bottomSpace: Dp = 0.dp,
    content: LazyListScope.(T) -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(padding)) {
        val data = state.data
        if (state.loading && data != null) LinearProgressIndicator(Modifier.fillMaxWidth())
        when {
            data == null && state.error != null -> {
                ErrorState(stringResource(state.error), onRetry = onRetry)
            }

            data == null -> {
                LoadingState()
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.testTag("tokens_list"),
                    contentPadding =
                        PaddingValues(
                            start = CpaDimens.ScreenPadding,
                            top = CpaDimens.ScreenPadding,
                            end = CpaDimens.ScreenPadding,
                            bottom = CpaDimens.ScreenPadding + bottomSpace,
                        ),
                    verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
                ) {
                    content(data)
                }
            }
        }
    }
}

/**
 * Balance, totals, next token, bookings and hours per month. Shared by "Meine CPA Tokens" and the
 * member detail for Vorstand/Kassenwart. [header] goes on top; [bookingAction] is shown on active bookings.
 */
internal fun LazyListScope.tokenOverview(
    overview: TokenOverviewDto,
    header: @Composable () -> Unit = {},
    bookingAction: (@Composable (BookingDto) -> Unit)? = null,
) {
    item(key = "header") { header() }
    item { BalanceHeader(overview) }
    item { Totals(overview) }
    item {
        Text(
            stringResource(R.string.tokens_rule),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    item { SectionTitle(R.string.tokens_bookings) }
    if (overview.bookings.isEmpty()) {
        item {
            Text(
                stringResource(R.string.tokens_bookings_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("tokens_bookings_empty"),
            )
        }
    }
    items(overview.bookings, key = { it.id }) { BookingTile(it, bookingAction) }
    val months = overview.months
    if (!months.isNullOrEmpty()) {
        item { SectionTitle(R.string.tokens_months) }
        items(months, key = { "month_${it.month}" }) { MonthTile(it) }
    } else if (months != null && overview.bookings.isEmpty()) {
        item { EmptyState(stringResource(R.string.tokens_empty), Modifier.padding(top = 16.dp)) }
    }
}

@Composable
private fun BalanceHeader(overview: TokenOverviewDto) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        PokerChip(size = 96.dp)
        Text(
            overview.balance.toString(),
            style = MaterialTheme.typography.displayMedium,
            color =
                if (overview.balance <
                    0
                ) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onBackground
                },
            modifier = Modifier.testTag("tokens_balance"),
        )
        Text(stringResource(R.string.tokens_unit), style = MaterialTheme.typography.titleMedium)
        overview.pointsToNextToken?.let {
            Text(
                stringResource(R.string.tokens_next, pointsLabel((it * 1000).roundToInt())),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp).testTag("tokens_next"),
            )
        }
    }
}

@Composable
private fun Totals(overview: TokenOverviewDto) {
    CpaListTile(title = stringResource(R.string.tokens_unit)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap)) {
            Stat(R.string.tokens_earned, overview.earned.toString(), "tokens_earned", Modifier.weight(1f))
            Stat(R.string.tokens_spent, overview.spent.toString(), "tokens_spent", Modifier.weight(1f))
            if (overview.adjustments != 0) {
                Stat(
                    R.string.tokens_adjustments,
                    formatTokenAmount(overview.adjustments),
                    "tokens_adjustments",
                    Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
internal fun Stat(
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
        Text(
            value,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.testTag(tag),
        )
    }
}

@Composable
private fun SectionTitle(text: Int) {
    Text(
        stringResource(text).uppercase(),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun BookingTile(
    booking: BookingDto,
    action: (@Composable (BookingDto) -> Unit)?,
) {
    val cancelled = booking.cancelledAt != null
    val subtitle =
        listOfNotNull(
            formatBookingDay(booking.createdAt),
            booking.createdByName?.let { stringResource(R.string.tokens_booked_by, it) },
        ).joinToString(" · ")
    CpaListTile(
        title = "${formatTokenAmount(booking.amount)} · ${stringResource(bookingKindLabel(booking.kind))}",
        subtitle = subtitle,
        modifier = Modifier.testTag("tokens_booking_${booking.id}"),
        trailing = { if (!cancelled && action != null) action(booking) },
    ) {
        Text(
            booking.reason,
            style = MaterialTheme.typography.bodyMedium,
            textDecoration = if (cancelled) TextDecoration.LineThrough else null,
        )
        if (cancelled) {
            Text(
                booking.cancelledByName?.let { stringResource(R.string.tokens_cancelled_by, it) }
                    ?: stringResource(R.string.tokens_cancelled),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("tokens_cancelled_${booking.id}"),
            )
        }
    }
}

@Composable
private fun MonthTile(month: MonthMinutesDto) {
    CpaListTile(
        title = formatMonth(parseMonth(month.month)),
        modifier = Modifier.testTag("tokens_month_${month.month}"),
        trailing = {
            Text(
                formatMinutes(month.minutes),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        },
    )
}
