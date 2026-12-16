package de.cpa.verein.feature.legal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.core.network.LegalStatsDto
import de.cpa.verein.feature.calendar.formatDateTime
import de.cpa.verein.ui.components.CpaAction
import de.cpa.verein.ui.components.CpaActionMenu
import de.cpa.verein.ui.components.CpaListTile
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.ErrorState
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

/** Profil → Rechtliches (SPEC-legal stories 1, 4, 5). */
@Composable
fun LegalScreen(
    onBack: () -> Unit,
    tokens: TokenChipState?,
    canWrite: Boolean,
    viewModel: LegalViewModel = hiltViewModel(),
) {
    LaunchedEffect(canWrite) { viewModel.load(canWrite) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LegalContent(
        state = state,
        onBack = onBack,
        tokens = tokens,
        onRetry = { viewModel.load(canWrite) },
        onPublish = if (canWrite) viewModel::publish else null,
        onClearError = viewModel::clearError,
    )
}

/** Three document tiles; with [onPublish] (Vorstand) each has "Bearbeiten" and the acceptance count shows. */
@Composable
fun LegalContent(
    state: LegalUiState,
    onBack: () -> Unit,
    tokens: TokenChipState? = null,
    onRetry: () -> Unit = {},
    onPublish: ((LegalDoc, String, onDone: () -> Unit) -> Unit)? = null,
    onClearError: () -> Unit = {},
) {
    var reading by rememberSaveable { mutableStateOf<LegalDoc?>(null) }
    var editing by rememberSaveable { mutableStateOf<LegalDoc?>(null) }
    var showStats by rememberSaveable { mutableStateOf(false) }
    val overview = state.overview
    CpaScaffold(title = stringResource(R.string.legal_title), tokens = tokens, onBack = onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.loading && overview != null) LinearProgressIndicator(Modifier.fillMaxWidth())
            when {
                overview == null && state.error != null -> {
                    ErrorState(stringResource(state.error), onRetry = onRetry)
                }

                overview == null -> {
                    LoadingState()
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.testTag("legal_list"),
                        contentPadding = PaddingValues(CpaDimens.ScreenPadding),
                        verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
                    ) {
                        items(LegalDoc.entries, key = { it.key }) { doc ->
                            val version = overview.current(doc.key)
                            CpaListTile(
                                title = stringResource(doc.title),
                                subtitle =
                                    version?.let {
                                        stringResource(
                                            R.string.legal_version,
                                            formatDateTime(it.publishedAt),
                                        )
                                    }
                                        ?: stringResource(R.string.legal_not_available),
                                onClick = { reading = doc },
                                modifier = Modifier.testTag("legal_tile_${doc.key}"),
                                trailing = {
                                    if (onPublish != null) {
                                        CpaActionMenu(
                                            listOf(
                                                CpaAction(
                                                    label = stringResource(R.string.legal_edit),
                                                    tag = "legal_edit_${doc.key}",
                                                ) {
                                                    onClearError()
                                                    editing = doc
                                                },
                                            ),
                                            tag = "legal_menu_${doc.key}",
                                        )
                                    }
                                },
                            )
                        }
                        val stats = state.stats
                        if (onPublish != null && stats != null) {
                            item(key = "stats") {
                                CpaListTile(
                                    title = stringResource(R.string.legal_stats_title),
                                    subtitle =
                                        stringResource(R.string.legal_stats_count, stats.acceptedCurrent, stats.active),
                                    onClick = { showStats = true },
                                    modifier = Modifier.testTag("legal_stats"),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    reading?.let { doc ->
        LegalDocDialog(doc, overview?.current(doc.key), onDismiss = { reading = null })
    }
    val edit = editing
    if (edit != null && onPublish != null) {
        LegalEditDialog(
            doc = edit,
            initial = overview?.current(edit.key)?.text.orEmpty(),
            busy = state.busy,
            error = state.error,
            onDismiss = { editing = null },
            onPublish = { text -> onPublish(edit, text) { editing = null } },
        )
    }
    val stats = state.stats
    if (showStats && stats != null) LegalStatsDialog(stats, onDismiss = { showStats = false })
}

/**
 * Vorstand edits a text and publishes it as a new version. For AGB and Datenschutz a second step
 * warns that everyone has to accept again.
 */
@Composable
fun LegalEditDialog(
    doc: LegalDoc,
    initial: String,
    busy: Boolean,
    error: Int?,
    onDismiss: () -> Unit,
    onPublish: (String) -> Unit,
) {
    var text by rememberSaveable(doc) { mutableStateOf(initial) }
    var confirming by remember { mutableStateOf(false) }
    val needsAcceptance = doc != LegalDoc.IMPRESSUM
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("legal_edit_dialog"),
        title = { Text(stringResource(R.string.legal_edit_title, stringResource(doc.title))) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.legal_edit_hint), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 360.dp).testTag("legal_text"),
                )
                if (confirming) {
                    Text(
                        stringResource(R.string.legal_publish_warning),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("legal_publish_warning"),
                    )
                }
                error?.let {
                    Text(
                        stringResource(it),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("legal_error"),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (needsAcceptance && !confirming) confirming = true else onPublish(text) },
                enabled = !busy && text.isNotBlank(),
                modifier = Modifier.testTag("legal_publish"),
            ) {
                Text(
                    stringResource(if (confirming) R.string.legal_publish_confirm else R.string.legal_publish),
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Who accepted the current AGB + Datenschutz, and when. */
@Composable
fun LegalStatsDialog(
    stats: LegalStatsDto,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("legal_stats_dialog"),
        title = { Text(stringResource(R.string.legal_stats_count, stats.acceptedCurrent, stats.active)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(stats.members, key = { it.memberId }) { m ->
                    Column {
                        Text(m.displayName, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            when {
                                m.acceptedCurrent && m.acceptedAt != null -> {
                                    stringResource(R.string.legal_accepted_at, formatDateTime(m.acceptedAt))
                                }

                                m.acceptedAt != null -> {
                                    stringResource(R.string.legal_accepted_old, formatDateTime(m.acceptedAt))
                                }

                                else -> {
                                    stringResource(R.string.legal_not_accepted)
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color =
                                if (m.acceptedCurrent) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } },
    )
}
