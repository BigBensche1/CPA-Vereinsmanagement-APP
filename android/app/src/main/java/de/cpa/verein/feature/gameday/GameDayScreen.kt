package de.cpa.verein.feature.gameday

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.GameDayDto
import de.cpa.verein.core.network.ItemDto
import de.cpa.verein.core.network.ReturnRequest
import de.cpa.verein.feature.calendar.GameTile
import de.cpa.verein.feature.calendar.formatGameDay
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.components.CpaAction
import de.cpa.verein.ui.components.CpaActionMenu
import de.cpa.verein.ui.components.CpaButton
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.ErrorState
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

@Composable
fun GameDayScreen(
    onBack: () -> Unit,
    tokens: TokenChipState?,
    isVorstand: Boolean,
    viewModel: GameDayViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val action by viewModel.action.collectAsStateWithLifecycle()
    val items by viewModel.items.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reload() }
    GameDayContent(
        state = state,
        action = action,
        isVorstand = isVorstand,
        onBack = onBack,
        onRetry = viewModel::reload,
        onUnlock = viewModel::unlock,
        onSetPin = viewModel::setPin,
        onReopen = viewModel::reopen,
        onClearError = viewModel::clearError,
        tokens = tokens,
        recording =
            GameDayRecording(
                items = items,
                onLoadItems = viewModel::loadItems,
                onHandOut = viewModel::handOut,
                onUndo = viewModel::undoHandOut,
                onReturn = viewModel::giveBack,
                onPaid = viewModel::setPaid,
                onGamePaid = viewModel::setGamePaid,
                onClose = viewModel::close,
            ),
    )
}

/** Hand-out, return, "bezahlt" and close (SPEC-game-day); null shows the game day read-only. */
data class GameDayRecording(
    val items: List<ItemDto>?,
    val onLoadItems: () -> Unit,
    val onHandOut: (memberId: String, itemId: String, quantity: Int, onDone: () -> Unit) -> Unit,
    val onUndo: (lendingId: String) -> Unit,
    val onReturn: (lendingId: String, back: ReturnRequest, onDone: () -> Unit) -> Unit,
    val onPaid: (memberId: String, itemId: String?, paid: Boolean) -> Unit,
    val onGamePaid: (memberId: String, paid: Boolean) -> Unit,
    val onClose: (onDone: () -> Unit) -> Unit,
)

/** Which PIN dialog is open. */
private enum class PinMode { UNLOCK, SET }

/**
 * The game-day screen (SPEC-game-day): the game's header for everyone; with the day PIN, or as
 * Vorstand ([isVorstand]), one tile per borrower. The Vorstand sets the PIN and reopens via ⋮.
 */
@Composable
fun GameDayContent(
    state: LoadUiState<GameDayDto>,
    action: GameDayActionState,
    isVorstand: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onUnlock: (pin: String, onDone: () -> Unit) -> Unit,
    onSetPin: (pin: String, onDone: () -> Unit) -> Unit,
    onReopen: () -> Unit,
    onClearError: () -> Unit = {},
    tokens: TokenChipState? = null,
    recording: GameDayRecording? = null,
) {
    val day = state.data
    var pinMode by rememberSaveable { mutableStateOf<PinMode?>(null) }
    val dialogs = remember { RecordingDialogState() }
    // PIN holders until the close; the Vorstand also afterwards (SPEC-game-day story 9).
    val canRecord = recording != null && day != null && day.unlocked && (!day.closed || isVorstand)
    val openPin = { mode: PinMode ->
        onClearError()
        pinMode = mode
    }
    CpaScaffold(
        title = day?.let { formatGameDay(it.game.startsAt) } ?: stringResource(R.string.gameday_title),
        tokens = tokens,
        onBack = onBack,
        actions = {
            if (isVorstand && day != null) {
                CpaActionMenu(vorstandActions(day, onSetPin = { openPin(PinMode.SET) }, onReopen), tag = "gameday_menu")
            }
        },
        floatingActionButton = {
            if (canRecord) {
                ExtendedFloatingActionButton(
                    onClick = {
                        onClearError()
                        recording?.onLoadItems?.invoke()
                        dialogs.handOut = HandOutDraft()
                    },
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                    text = { Text(stringResource(R.string.gameday_handout_title)) },
                    modifier = Modifier.testTag("gameday_handout"),
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.loading && day != null) LinearProgressIndicator(Modifier.fillMaxWidth())
            when {
                day == null && state.error != null -> {
                    ErrorState(stringResource(state.error), onRetry = onRetry)
                }

                day == null -> {
                    LoadingState()
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.testTag("gameday"),
                        contentPadding =
                            PaddingValues(
                                start = CpaDimens.ScreenPadding,
                                top = CpaDimens.ScreenPadding,
                                end = CpaDimens.ScreenPadding,
                                bottom = if (canRecord) CpaDimens.FabClearance else CpaDimens.ScreenPadding,
                            ),
                        verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
                    ) {
                        item(key = "game") { GameTile(day.game, onClick = null) }
                        item(key = "status") { GameDayStatusTile(day, showPinMissing = isVorstand) }
                        action.error?.takeIf { pinMode == null && !dialogs.anyOpen }?.let { error ->
                            item(key = "error") {
                                Text(
                                    stringResource(error),
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.testTag("gameday_error"),
                                )
                            }
                        }
                        if (day.unlocked) {
                            borrowers(
                                day,
                                onOpen =
                                    if (canRecord) {
                                        { memberId ->
                                            onClearError()
                                            dialogs.borrower = memberId
                                        }
                                    } else {
                                        null
                                    },
                            )
                            if (canRecord && !day.closed && recording != null) {
                                item(key = "close") {
                                    CloseSection(day, saving = action.saving, onClose = recording.onClose)
                                }
                            }
                        } else {
                            item(key = "locked") { LockedSection(day, onUnlock = { openPin(PinMode.UNLOCK) }) }
                        }
                    }
                }
            }
        }
    }
    when (pinMode) {
        PinMode.UNLOCK -> {
            PinDialog(
                title = R.string.gameday_unlock_title,
                text = R.string.gameday_unlock_text,
                confirmLabel = R.string.gameday_unlock_ok,
                saving = action.saving,
                error = action.error,
                onDismiss = { pinMode = null },
                onConfirm = { pin -> onUnlock(pin) { pinMode = null } },
            )
        }

        PinMode.SET -> {
            PinDialog(
                title = R.string.gameday_set_pin_title,
                text = R.string.gameday_set_pin_text,
                confirmLabel = R.string.gameday_set_pin_ok,
                saving = action.saving,
                error = action.error,
                onDismiss = { pinMode = null },
                onConfirm = { pin -> onSetPin(pin) { pinMode = null } },
            )
        }

        null -> {
            Unit
        }
    }
    if (canRecord && day != null && recording != null) {
        RecordingDialogs(day, action, recording, dialogs, onClearError)
    }
}

@Composable
private fun vorstandActions(
    day: GameDayDto,
    onSetPin: () -> Unit,
    onReopen: () -> Unit,
): List<CpaAction> =
    if (day.closed) {
        listOf(CpaAction(stringResource(R.string.gameday_reopen), "gameday_reopen", onClick = onReopen))
    } else {
        val label = if (day.pinSet) R.string.gameday_change_pin else R.string.gameday_set_pin
        listOf(CpaAction(stringResource(label), "gameday_set_pin", onClick = onSetPin))
    }

/** Without access: "Ausgabe verwalten" when the PIN can be entered, else why not. */
@Composable
private fun LockedSection(
    day: GameDayDto,
    onUnlock: () -> Unit,
) {
    val hint =
        when {
            day.closed -> null
            !day.pinSet -> R.string.gameday_hint_no_pin
            !day.isGameDay -> R.string.gameday_hint_not_yet
            else -> null
        }
    when {
        hint != null -> {
            Text(
                stringResource(hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("gameday_hint"),
            )
        }

        !day.closed -> {
            CpaButton(onClick = onUnlock, modifier = Modifier.fillMaxWidth().testTag("gameday_unlock")) {
                Text(stringResource(R.string.gameday_manage))
            }
        }
    }
}

private fun LazyListScope.borrowers(
    day: GameDayDto,
    onOpen: ((memberId: String) -> Unit)?,
) {
    val borrowers = day.borrowers.orEmpty()
    item(key = "borrowers_title") {
        Text(
            stringResource(R.string.gameday_borrowers),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.testTag("gameday_borrowers"),
        )
    }
    if (borrowers.isEmpty()) {
        item(key = "borrowers_empty") {
            Text(
                stringResource(R.string.gameday_borrowers_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    item(key = "borrowers_grid") {
        val columns = borrowerColumns()
        Column(verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap)) {
            borrowers.chunked(columns).forEach { row -> BorrowerRow(row, columns, onOpen) }
        }
    }
}
