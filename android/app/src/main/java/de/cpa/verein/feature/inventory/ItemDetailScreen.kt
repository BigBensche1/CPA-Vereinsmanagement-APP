package de.cpa.verein.feature.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.ItemDto
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.ErrorState
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

@Composable
fun ItemDetailScreen(
    onBack: () -> Unit,
    tokens: TokenChipState?,
    onEdit: (() -> Unit)? = null,
    canReserve: Boolean = false,
    viewModel: ItemDetailViewModel = hiltViewModel(),
    reserveViewModel: ReserveViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val action by viewModel.action.collectAsStateWithLifecycle()
    val availability by reserveViewModel.state.collectAsStateWithLifecycle()
    val reserveAction by reserveViewModel.action.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.reload()
        if (canReserve) reserveViewModel.reload()
    }
    LaunchedEffect(action.deleted) { if (action.deleted) onBack() }
    ItemDetailContent(
        state = state,
        onBack = onBack,
        onRetry = viewModel::reload,
        tokens = tokens,
        admin =
            onEdit?.let {
                ItemAdmin(
                    action = action,
                    onEdit = it,
                    onMove = viewModel::move,
                    onAdjust = viewModel::adjust,
                    onSetArchived = viewModel::setArchived,
                    onDelete = viewModel::delete,
                    onClearError = viewModel::clearError,
                )
            },
        reserve =
            if (canReserve) {
                ReserveUi(
                    availability = availability,
                    action = reserveAction,
                    onReserve = reserveViewModel::reserve,
                    onCancel = reserveViewModel::cancel,
                    onClearError = reserveViewModel::clearError,
                )
            } else {
                null
            },
    )
}

/** One item: all fields, the quantities per status and the notes (SPEC-inventory story 3). */
@Composable
fun ItemDetailContent(
    state: LoadUiState<ItemDto>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    tokens: TokenChipState? = null,
    admin: ItemAdmin? = null,
    reserve: ReserveUi? = null,
) {
    val shown = state.data
    var dialog by rememberSaveable { mutableStateOf<ItemDialog?>(null) }
    var reserving by rememberSaveable { mutableStateOf(false) }
    CpaScaffold(
        title = shown?.name ?: stringResource(R.string.inventory_item),
        tokens = tokens,
        onBack = onBack,
        actions = {
            if (admin != null && shown != null) {
                IconButton(onClick = admin.onEdit, modifier = Modifier.testTag("item_edit")) {
                    Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.item_form_edit))
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.loading && shown != null) LinearProgressIndicator(Modifier.fillMaxWidth())
            when {
                shown == null && state.error != null -> {
                    ErrorState(stringResource(state.error), onRetry = onRetry)
                }

                shown == null -> {
                    LoadingState()
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.testTag("item_detail"),
                        contentPadding = PaddingValues(CpaDimens.ScreenPadding),
                        verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
                    ) {
                        item(key = "head") {
                            CpaListTile(title = shown.name, subtitle = shown.category.name) {
                                if (shown.archived) ArchivedBadge()
                                DetailRow(stringResource(R.string.inventory_item_no), shown.itemNo, "item_no")
                                shown.joule?.let {
                                    DetailRow(stringResource(R.string.inventory_joule), formatJoule(it), "item_joule")
                                }
                                DetailRow(
                                    stringResource(R.string.inventory_value),
                                    formatEuro(shown.valueCents),
                                    "item_value",
                                )
                                DetailRow(
                                    stringResource(R.string.inventory_lending_price),
                                    lendingPriceText(shown),
                                    "item_price",
                                )
                            }
                        }
                        item(key = "quantities") {
                            val q = shown.quantities
                            CpaListTile(
                                title = stringResource(R.string.inventory_quantities),
                                modifier = Modifier.testTag("quantities"),
                            ) {
                                AvailabilityText(shown)
                                DetailRow(
                                    stringResource(R.string.inventory_in_stock),
                                    q.inStock.toString(),
                                    "qty_in_stock",
                                )
                                DetailRow(
                                    stringResource(R.string.inventory_internal),
                                    q.internal.toString(),
                                    "qty_internal",
                                )
                                DetailRow(
                                    stringResource(R.string.inventory_reserved),
                                    q.reserved.toString(),
                                    "qty_reserved",
                                )
                                DetailRow(
                                    stringResource(R.string.inventory_deducted),
                                    q.deducted.toString(),
                                    "qty_deducted",
                                )
                                DetailRow(
                                    stringResource(R.string.inventory_total),
                                    q.total.toString(),
                                    "qty_total",
                                    bold = true,
                                )
                            }
                        }
                        if (reserve != null && !shown.archived) {
                            item(key = "reserve") {
                                ReserveSection(reserve, onOpenDialog = { reserving = true })
                            }
                        }
                        if (admin != null) {
                            item(key = "admin") {
                                ItemAdminSection(shown, admin) {
                                    admin.onClearError()
                                    dialog = it
                                }
                            }
                        }
                        shown.notes?.let { notes ->
                            item(key = "notes") {
                                CpaListTile(
                                    title = stringResource(R.string.inventory_notes),
                                    modifier = Modifier.testTag("notes"),
                                ) {
                                    Text(notes, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    val current = dialog
    if (admin != null && shown != null && current != null) {
        ItemAdminDialog(current, shown, admin, onClose = { dialog = null })
    }
    val games = reserve?.availability?.data?.games
    if (reserving && reserve != null && shown != null && !games.isNullOrEmpty()) {
        ReserveDialog(
            itemName = shown.name,
            games = games,
            lendingPriceCents = shown.lendingPriceCents,
            action = reserve.action,
            onDismiss = { reserving = false },
            onConfirm = { gameId, quantity, signUpFirst ->
                reserve.onReserve(gameId, quantity, signUpFirst) { reserving = false }
            },
        )
    }
}

/** "Label ........ value" inside a detail tile. */
@Composable
private fun DetailRow(
    label: String,
    value: String,
    tag: String,
    bold: Boolean = false,
) {
    Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else null,
            modifier = Modifier.testTag(tag),
        )
    }
}
