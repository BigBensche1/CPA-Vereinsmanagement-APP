package de.cpa.verein.feature.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.ItemDto
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.EmptyState
import de.cpa.verein.ui.components.ErrorState
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

@Composable
fun StockListScreen(
    onBack: () -> Unit,
    onOpenItem: (ItemDto) -> Unit,
    tokens: TokenChipState?,
    onNewItem: (() -> Unit)? = null,
    onOpenCategories: (() -> Unit)? = null,
    onOpenMyReservations: (() -> Unit)? = null,
    onOpenPacking: (() -> Unit)? = null,
    viewModel: StockListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reload() }
    StockListContent(
        state = state,
        onBack = onBack,
        onRetry = viewModel::reload,
        onQueryChange = viewModel::setQuery,
        onCategory = viewModel::setCategory,
        onOpenItem = onOpenItem,
        tokens = tokens,
        onNewItem = onNewItem,
        onShowArchived = if (onNewItem != null) viewModel::setShowArchived else null,
        onOpenCategories = onOpenCategories,
        onOpenMyReservations = onOpenMyReservations,
        onOpenPacking = onOpenPacking,
    )
}

/** Stock list (SPEC-inventory): search, category chips, then the items as tiles per category. */
@Composable
fun StockListContent(
    state: StockListUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onQueryChange: (String) -> Unit,
    onCategory: (String?) -> Unit,
    onOpenItem: (ItemDto) -> Unit,
    tokens: TokenChipState? = null,
    onNewItem: (() -> Unit)? = null,
    onShowArchived: ((Boolean) -> Unit)? = null,
    onOpenCategories: (() -> Unit)? = null,
    onOpenMyReservations: (() -> Unit)? = null,
    onOpenPacking: (() -> Unit)? = null,
) {
    CpaScaffold(
        title = stringResource(R.string.inventory_title),
        tokens = tokens,
        onBack = onBack,
        floatingActionButton = {
            if (onNewItem != null) {
                ExtendedFloatingActionButton(
                    onClick = onNewItem,
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                    text = { Text(stringResource(R.string.item_form_new)) },
                    modifier = Modifier.testTag("stock_new_item"),
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (state.items.loading && state.items.data != null) {
                LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize().testTag("stock_list"),
                // Room below the last item for the Vorstand's "Artikel anlegen" button.
                contentPadding =
                    PaddingValues(
                        start = CpaDimens.ScreenPadding,
                        top = CpaDimens.ScreenPadding,
                        end = CpaDimens.ScreenPadding,
                        bottom = CpaDimens.FabClearance,
                    ),
                verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
            ) {
                item(key = "search") {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = onQueryChange,
                        label = { Text(stringResource(R.string.inventory_search)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("stock_search"),
                    )
                }
                if (state.categories.isNotEmpty()) {
                    item(key = "chips") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
                            modifier = Modifier.testTag("stock_chips"),
                        ) {
                            item {
                                FilterChip(
                                    selected = state.categoryId == null,
                                    onClick = { onCategory(null) },
                                    label = { Text(stringResource(R.string.inventory_all)) },
                                    modifier = Modifier.testTag("stock_chip_all"),
                                )
                            }
                            items(state.categories, key = { it.id }) { category ->
                                FilterChip(
                                    selected = state.categoryId == category.id,
                                    onClick = { onCategory(category.id) },
                                    label = { Text(category.name) },
                                    modifier = Modifier.testTag("stock_chip_${category.id}"),
                                )
                            }
                        }
                    }
                }
                if (onOpenMyReservations != null) {
                    item(key = "my_reservations") {
                        OutlinedButton(
                            onClick = onOpenMyReservations,
                            modifier = Modifier.fillMaxWidth().testTag("stock_my_reservations"),
                        ) { Text(stringResource(R.string.reservation_my_title)) }
                    }
                }
                if (onOpenPacking != null) {
                    item(key = "packing") {
                        OutlinedButton(
                            onClick = onOpenPacking,
                            modifier = Modifier.fillMaxWidth().testTag("stock_packing"),
                        ) { Text(stringResource(R.string.packing_title)) }
                    }
                }
                if (onShowArchived != null || onOpenCategories != null) {
                    item(key = "vorstand") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (onShowArchived != null) {
                                FilterChip(
                                    selected = state.showArchived,
                                    onClick = { onShowArchived(!state.showArchived) },
                                    label = { Text(stringResource(R.string.inventory_show_archived)) },
                                    modifier = Modifier.testTag("stock_show_archived"),
                                )
                            }
                            if (onOpenCategories != null) {
                                TextButton(
                                    onClick = onOpenCategories,
                                    modifier = Modifier.testTag("stock_categories"),
                                ) {
                                    Text(stringResource(R.string.inventory_categories))
                                }
                            }
                        }
                    }
                }
                val loaded = state.items.data
                val error = state.items.error
                when {
                    loaded == null && error != null -> {
                        item { ErrorState(stringResource(error), onRetry = onRetry) }
                    }

                    loaded == null -> {
                        item { LoadingState() }
                    }

                    loaded.isEmpty() -> {
                        item {
                            val filtered = state.query.isNotBlank() || state.categoryId != null
                            EmptyState(
                                stringResource(if (filtered) R.string.inventory_no_match else R.string.inventory_empty),
                            )
                        }
                    }

                    else -> {
                        for ((category, list) in groupByCategory(loaded)) {
                            item(key = "cat_${category.id}") {
                                Text(
                                    category.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 8.dp).testTag("stock_section_${category.id}"),
                                )
                            }
                            items(list, key = { it.id }) { item -> ItemTile(item, onClick = { onOpenItem(item) }) }
                        }
                    }
                }
            }
        }
    }
}

/** An item in the list: name, item no. (and joule), value, lending price and availability. */
@Composable
fun ItemTile(
    item: ItemDto,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    CpaListTile(
        title = item.name,
        subtitle = itemSubtitle(item),
        onClick = onClick,
        modifier = modifier.testTag("item_${item.id}"),
    ) {
        Text(
            stringResource(R.string.inventory_value_price, formatEuro(item.valueCents), lendingPriceText(item)),
            style = MaterialTheme.typography.bodyMedium,
        )
        AvailabilityText(item, Modifier.testTag("item_available_${item.id}"))
        if (item.archived) ArchivedBadge()
    }
}

/** "3 von 5 verfügbar", red when nothing is in stock. */
@Composable
fun AvailabilityText(
    item: ItemDto,
    modifier: Modifier = Modifier,
) {
    val q = item.quantities
    Text(
        stringResource(R.string.inventory_available, q.inStock, q.total),
        style = MaterialTheme.typography.bodyMedium,
        color = if (q.inStock > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        modifier = modifier,
    )
}

/** Lending price per unit and game day; 0 is "kostenlos" (SPEC-inventory decision 6). */
@Composable
fun lendingPriceText(item: ItemDto): String =
    if (item.lendingPriceCents == 0) {
        stringResource(R.string.inventory_free)
    } else {
        formatEuro(item.lendingPriceCents)
    }

/** "Archiviert" label on items the Vorstand archived. */
@Composable
fun ArchivedBadge() {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("badge_archived"),
    ) {
        Text(
            stringResource(R.string.inventory_archived),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}
