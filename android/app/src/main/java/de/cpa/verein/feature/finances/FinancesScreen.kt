package de.cpa.verein.feature.finances

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.FinanceBookingDto
import de.cpa.verein.core.network.FinanceCategoryDto
import de.cpa.verein.core.network.GameDaySplitRequest
import de.cpa.verein.core.network.GameDaySuggestionDto
import de.cpa.verein.feature.time.CLUB_ZONE
import de.cpa.verein.feature.time.formatDay
import de.cpa.verein.feature.time.formatMonth
import de.cpa.verein.feature.tokens.formatBookingDay
import de.cpa.verein.ui.components.CpaAction
import de.cpa.verein.ui.components.CpaActionMenu
import de.cpa.verein.ui.components.CpaButton
import de.cpa.verein.ui.components.CpaConfirm
import de.cpa.verein.ui.components.CpaFilterChip
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.EmptyState
import de.cpa.verein.ui.components.ErrorState
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens
import java.time.YearMonth

@Composable
fun FinancesScreen(
    onBack: () -> Unit,
    tokens: TokenChipState?,
    onNewBooking: (() -> Unit)?,
    onOpenCategories: () -> Unit,
    viewModel: FinancesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reload() }
    FinancesContent(
        state = state,
        onBack = onBack,
        onRetry = viewModel::reload,
        onFilter = viewModel::setFilter,
        tokens = tokens,
        actions = onNewBooking?.let { FinanceActions(it, viewModel::cancel, viewModel::bookGameDay, onOpenCategories) },
        onMessageShown = viewModel::messageShown,
        onShowPayers = viewModel::showPayers,
        onHidePayers = viewModel::hidePayers,
    )
}

/** What the Kassenwart can do on the overview; null for the read-only Vorstand. */
data class FinanceActions(
    val onNewBooking: () -> Unit,
    val onCancel: (FinanceBookingDto) -> Unit,
    val onBookGameDay: (GameDaySuggestionDto, GameDaySplitRequest) -> Unit,
    val onOpenCategories: () -> Unit = {},
)

/**
 * "Finanzen": the two balance tiles (tap one to filter by that account), type/category/month
 * filters, the sums for the filter and the bookings, newest first. Read-only for the Vorstand.
 */
@Composable
fun FinancesContent(
    state: FinancesUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onFilter: (FinanceFilter) -> Unit,
    tokens: TokenChipState? = null,
    actions: FinanceActions? = null,
    onMessageShown: () -> Unit = {},
    currentMonth: YearMonth = YearMonth.now(CLUB_ZONE),
    onShowPayers: (gameId: String, day: String) -> Unit = { _, _ -> },
    onHidePayers: () -> Unit = {},
) {
    var splitFor by remember { mutableStateOf<GameDaySuggestionDto?>(null) }
    splitFor?.let { suggestion ->
        if (actions != null) {
            GameDaySplitDialog(suggestion, onDismiss = { splitFor = null }) {
                splitFor = null
                actions.onBookGameDay(suggestion, it)
            }
        }
    }
    state.payers?.let { GameDayPayersDialog(it, onDismiss = onHidePayers) }
    CpaScaffold(
        title = stringResource(R.string.finance_title),
        tokens = tokens,
        onBack = onBack,
        message = state.message?.let { stringResource(it) },
        onMessageShown = onMessageShown,
        actions = {
            if (actions != null) {
                CpaActionMenu(
                    listOf(
                        CpaAction(stringResource(R.string.finance_categories_title), "finance_open_categories") {
                            actions.onOpenCategories()
                        },
                    ),
                    tag = "finance_menu",
                )
            }
        },
        floatingActionButton = {
            if (actions != null) {
                ExtendedFloatingActionButton(
                    onClick = actions.onNewBooking,
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                    text = { Text(stringResource(R.string.finance_new_booking)) },
                    modifier = Modifier.testTag("finance_new_booking"),
                )
            }
        },
    ) { padding ->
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
                        modifier = Modifier.testTag("finance_list"),
                        // Room for the FAB below the last tile (SPEC-ui-polish).
                        contentPadding =
                            PaddingValues(
                                start = CpaDimens.ScreenPadding,
                                top = CpaDimens.ScreenPadding,
                                end = CpaDimens.ScreenPadding,
                                bottom = if (actions != null) CpaDimens.FabClearance else CpaDimens.ScreenPadding,
                            ),
                        verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
                    ) {
                        state.error?.let { error ->
                            item { Text(stringResource(error), color = MaterialTheme.colorScheme.error) }
                        }
                        item {
                            BalanceTiles(
                                data.summary.balances.vereinskonto,
                                data.summary.balances.barkasse,
                                state.filter,
                            ) {
                                onFilter(state.filter.copy(account = if (state.filter.account == it) null else it))
                            }
                        }
                        items(data.suggestions, key = { "s_${it.gameId}" }) { suggestion ->
                            val day = formatBookingDay(suggestion.startsAt)
                            GameDaySuggestionTile(
                                suggestion,
                                enabled = !state.busy,
                                onOpen = { onShowPayers(suggestion.gameId, day) },
                                onBook = actions?.let { { splitFor = suggestion } },
                            )
                        }
                        item { KindChips(state.filter, onFilter) }
                        item { CategoryAndMonth(state.filter, data.categories, currentMonth, onFilter) }
                        item { SumsTile(data.summary.incomeCents, data.summary.expenseCents) }
                        bookingList(
                            data.bookings,
                            filtered = state.filter.isActive,
                            onCancel = actions?.onCancel,
                            busy = state.busy,
                            onOpenGame = onShowPayers,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BalanceTiles(
    vereinskonto: Long,
    barkasse: Long,
    filter: FinanceFilter,
    onAccount: (String) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap)) {
        BalanceTile(VEREINSKONTO, vereinskonto, filter.account == VEREINSKONTO, {
            onAccount(VEREINSKONTO)
        }, Modifier.weight(1f))
        BalanceTile(BARKASSE, barkasse, filter.account == BARKASSE, { onAccount(BARKASSE) }, Modifier.weight(1f))
    }
}

/** One account with its balance; red when negative. Selected (outlined) while it filters the list. */
@Composable
private fun BalanceTile(
    account: String,
    cents: Long,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceContainer,
        contentColor = colors.onSurface,
        border = if (selected) BorderStroke(2.dp, colors.primary) else null,
        modifier = modifier.semantics { this.selected = selected }.testTag("finance_balance_$account"),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(accountLabel(account)),
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant,
            )
            Text(
                formatMoney(cents),
                style = MaterialTheme.typography.titleLarge,
                color = if (cents < 0) colors.error else colors.onSurface,
                modifier = Modifier.testTag("finance_balance_${account}_amount"),
            )
        }
    }
}

@Composable
private fun KindChips(
    filter: FinanceFilter,
    onFilter: (FinanceFilter) -> Unit,
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (kind in FINANCE_KINDS) {
            CpaFilterChip(
                selected = filter.kind == kind,
                label = stringResource(kindLabel(kind)),
                onClick = { onFilter(filter.copy(kind = if (filter.kind == kind) null else kind)) },
                modifier = Modifier.testTag("finance_kind_$kind"),
            )
        }
    }
}

/** Category (only for Einnahmen/Ausgaben) and month; the month chip switches the month filter on or off. */
@Composable
private fun CategoryAndMonth(
    filter: FinanceFilter,
    categories: List<FinanceCategoryDto>,
    currentMonth: YearMonth,
    onFilter: (FinanceFilter) -> Unit,
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ofKind = categories.filter { it.type == filter.kind }
        if (ofKind.isNotEmpty()) CategoryChip(filter, ofKind, onFilter)
        val month = filter.month
        CpaFilterChip(
            selected = month != null,
            label = month?.let(::formatMonth) ?: stringResource(R.string.finance_month),
            onClick = { onFilter(filter.copy(month = if (month == null) currentMonth else null)) },
            modifier = Modifier.testTag("finance_month"),
        )
        if (month != null) {
            IconButton(
                onClick = { onFilter(filter.copy(month = month.minusMonths(1))) },
                modifier = Modifier.testTag("finance_prev_month"),
            ) {
                Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.finance_prev_month))
            }
            IconButton(
                onClick = { onFilter(filter.copy(month = month.plusMonths(1))) },
                enabled = month < currentMonth,
                modifier = Modifier.testTag("finance_next_month"),
            ) {
                Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.finance_next_month))
            }
        }
    }
}

@Composable
private fun CategoryChip(
    filter: FinanceFilter,
    categories: List<FinanceCategoryDto>,
    onFilter: (FinanceFilter) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val selected = categories.firstOrNull { it.id == filter.categoryId }
    Box {
        CpaFilterChip(
            selected = selected != null,
            label = selected?.name ?: stringResource(R.string.finance_category),
            onClick = { open = true },
            modifier = Modifier.testTag("finance_category"),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.finance_category_all)) },
                onClick = {
                    open = false
                    onFilter(filter.copy(categoryId = null))
                },
                modifier = Modifier.testTag("finance_category_all"),
            )
            for (category in categories) {
                DropdownMenuItem(
                    text = { Text(category.name) },
                    onClick = {
                        open = false
                        onFilter(filter.copy(categoryId = category.id))
                    },
                    modifier = Modifier.testTag("finance_category_${category.id}"),
                )
            }
        }
    }
}

/** Einnahmen, Ausgaben and their difference for the current filter (cancelled bookings left out). */
@Composable
private fun SumsTile(
    incomeCents: Long,
    expenseCents: Long,
) {
    CpaListTile(
        title = stringResource(R.string.finance_sums),
        modifier = Modifier.testTag("finance_sums"),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SumColumn(R.string.finance_kind_income, "+${formatMoney(incomeCents)}", "finance_sum_income")
            SumColumn(R.string.finance_kind_expense, formatMoney(-expenseCents), "finance_sum_expense")
            SumColumn(R.string.finance_sum_net, formatMoney(incomeCents - expenseCents), "finance_sum_net")
        }
    }
}

@Composable
private fun SumColumn(
    label: Int,
    value: String,
    tag: String,
) {
    Column {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag(tag))
    }
}

private fun LazyListScope.bookingList(
    bookings: List<FinanceBookingDto>,
    filtered: Boolean,
    onCancel: ((FinanceBookingDto) -> Unit)?,
    busy: Boolean,
    onOpenGame: (gameId: String, day: String) -> Unit,
) {
    if (bookings.isEmpty()) {
        item {
            EmptyState(
                stringResource(if (filtered) R.string.finance_empty_filtered else R.string.finance_empty),
            )
        }
    }
    items(bookings, key = { it.id }) { booking ->
        val day = formatDay(booking.bookedOn)
        BookingTile(
            booking,
            onCancel = if (booking.cancelledAt == null) onCancel else null,
            busy = busy,
            onOpen = booking.gameId?.let { gameId -> { onOpenGame(gameId, day) } },
        )
    }
}

/** One booking: amount and category (or type), date and account, note; struck through when cancelled. */
@Composable
internal fun BookingTile(
    booking: FinanceBookingDto,
    onCancel: ((FinanceBookingDto) -> Unit)? = null,
    busy: Boolean = false,
    onOpen: (() -> Unit)? = null,
) {
    val cancelled = booking.cancelledAt != null
    val what = booking.categoryName ?: stringResource(kindLabel(booking.kind))
    val accounts =
        if (booking.toAccount != null) {
            "${stringResource(accountLabel(booking.account))} → ${stringResource(accountLabel(booking.toAccount))}"
        } else {
            stringResource(accountLabel(booking.account))
        }
    CpaListTile(
        title = "${formatBookingAmount(booking)} · $what",
        subtitle = "${formatDay(booking.bookedOn)} · $accounts",
        modifier = Modifier.testTag("finance_booking_${booking.id}"),
        onClick = onOpen,
        trailing = {
            if (onCancel != null) {
                CpaActionMenu(
                    actions =
                        listOf(
                            CpaAction(
                                label = stringResource(R.string.finance_cancel),
                                tag = "finance_cancel_${booking.id}",
                                destructive = true,
                                confirm =
                                    CpaConfirm(
                                        title = stringResource(R.string.finance_cancel_title),
                                        text =
                                            stringResource(
                                                R.string.finance_cancel_text,
                                                formatBookingAmount(booking),
                                                what,
                                            ),
                                        confirmLabel = stringResource(R.string.finance_cancel),
                                    ),
                                onClick = { onCancel(booking) },
                            ),
                        ),
                    enabled = !busy,
                    tag = "finance_actions_${booking.id}",
                )
            }
        },
    ) {
        val decoration = if (cancelled) TextDecoration.LineThrough else null
        booking.note?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, textDecoration = decoration)
        }
        if (cancelled) {
            Text(
                booking.cancelledByName?.let { stringResource(R.string.finance_cancelled_by, it) }
                    ?: stringResource(R.string.finance_cancelled),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("finance_cancelled_${booking.id}"),
            )
        }
    }
}

/**
 * A closed game day with paid fees not fully booked yet. Tapping it shows who paid what;
 * "Buchen" (Kassenwart only, [onBook] null for the Vorstand) opens the split dialog.
 */
@Composable
private fun GameDaySuggestionTile(
    suggestion: GameDaySuggestionDto,
    enabled: Boolean,
    onOpen: () -> Unit,
    onBook: (() -> Unit)?,
) {
    CpaListTile(
        title = stringResource(R.string.finance_gameday_title, formatBookingDay(suggestion.startsAt)),
        subtitle = suggestion.fieldName,
        modifier = Modifier.testTag("finance_suggestion_${suggestion.gameId}"),
        onClick = onOpen,
    ) {
        if (suggestion.gameFeesCents > 0) {
            Text(stringResource(R.string.finance_gameday_game_fees, formatMoney(suggestion.gameFeesCents)))
        }
        if (suggestion.lendingFeesCents > 0) {
            Text(stringResource(R.string.finance_gameday_lending_fees, formatMoney(suggestion.lendingFeesCents)))
        }
        if (onBook != null) {
            CpaButton(
                onClick = onBook,
                enabled = enabled,
                modifier = Modifier.padding(top = 4.dp).testTag("finance_suggestion_book_${suggestion.gameId}"),
            ) { Text(stringResource(R.string.finance_gameday_book)) }
        }
    }
}
