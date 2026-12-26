package de.cpa.verein.feature.announcements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.feature.calendar.DateButton
import de.cpa.verein.feature.calendar.FormLabel
import de.cpa.verein.feature.time.clubToday
import de.cpa.verein.ui.components.CpaButton
import de.cpa.verein.ui.components.CpaFilterChip
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

@Composable
fun AnnouncementFormScreen(
    onBack: () -> Unit,
    onDeleted: () -> Unit,
    tokens: TokenChipState?,
    viewModel: AnnouncementFormViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.result) {
        when (state.result) {
            AnnouncementFormResult.SAVED -> onBack()
            AnnouncementFormResult.DELETED -> onDeleted()
            null -> Unit
        }
    }
    AnnouncementFormContent(
        state,
        onBack,
        viewModel::update,
        viewModel::save,
        viewModel::delete,
        viewModel::load,
        tokens,
    )
}

/** Vorstand: title, text, who sees it, pin and the required "anzeigen bis" day. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnnouncementFormContent(
    state: AnnouncementFormUiState,
    onBack: () -> Unit,
    onChange: ((AnnouncementInput) -> AnnouncementInput) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onRetry: () -> Unit = {},
    tokens: TokenChipState? = null,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    val input = state.input
    CpaScaffold(
        title = stringResource(if (state.isEdit) R.string.info_form_edit else R.string.info_new_post),
        tokens = tokens,
        onBack = onBack,
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.saving || state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(CpaDimens.ScreenPadding).testTag("info_form"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = input.title,
                    onValueChange = { text -> onChange { it.copy(title = text.take(INFO_TITLE_MAX)) } },
                    label = { Text(stringResource(R.string.info_form_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("info_form_title"),
                )
                OutlinedTextField(
                    value = input.body,
                    onValueChange = { text -> onChange { it.copy(body = text.take(INFO_BODY_MAX)) } },
                    label = { Text(stringResource(R.string.info_form_body)) },
                    minLines = 5,
                    modifier = Modifier.fillMaxWidth().testTag("info_form_body"),
                )
                FormLabel(R.string.info_form_audience)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
                    verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
                ) {
                    Audience.entries.forEach { role ->
                        CpaFilterChip(
                            selected = role in input.audience,
                            label = stringResource(role.label),
                            onClick = { onChange { it.toggle(role) } },
                            modifier = Modifier.testTag("info_audience_${role.key}"),
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.info_form_pinned), modifier = Modifier.weight(1f))
                    Switch(
                        checked = input.pinned,
                        onCheckedChange = { pinned -> onChange { it.copy(pinned = pinned) } },
                        modifier = Modifier.testTag("info_form_pinned"),
                    )
                }
                FormLabel(R.string.info_form_until)
                DateButton(input.until, "info_form_until", initial = input.until ?: clubToday().plusWeeks(2)) { date ->
                    onChange { it.copy(until = date) }
                }
                state.error?.let {
                    Text(
                        stringResource(it),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("info_form_error"),
                    )
                }
                if (!state.loaded && !state.loading) {
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
                }
                CpaButton(
                    onClick = onSave,
                    enabled = !state.saving && state.loaded,
                    modifier = Modifier.fillMaxWidth().testTag("info_form_save"),
                ) { Text(stringResource(R.string.action_save)) }
                if (state.isEdit) {
                    TextButton(
                        onClick = { confirmDelete = true },
                        enabled = !state.saving && state.loaded,
                        modifier = Modifier.fillMaxWidth().testTag("info_form_delete"),
                    ) { Text(stringResource(R.string.time_delete), color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.info_form_delete_title)) },
            text = { Text(stringResource(R.string.info_form_delete_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("info_form_confirm"),
                ) { Text(stringResource(R.string.time_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
