package de.cpa.verein.feature.finances

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cpa.verein.R
import de.cpa.verein.feature.time.formatDay
import de.cpa.verein.ui.components.CpaButton
import de.cpa.verein.ui.components.CpaFilterChip
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.ErrorState
import de.cpa.verein.ui.components.LoadingState
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun BookingFormScreen(
    onDone: () -> Unit,
    tokens: TokenChipState?,
    viewModel: BookingFormViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) { if (state.saved) onDone() }
    BookingFormContent(
        state = state,
        onBack = onDone,
        onChange = viewModel::update,
        onSave = viewModel::save,
        onRetry = viewModel::load,
        tokens = tokens,
    )
}

/** The booking form; fields follow the type (category for Einnahme/Ausgabe, direction for Umbuchung). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookingFormContent(
    state: BookingFormUiState,
    onBack: () -> Unit,
    onChange: ((BookingInput) -> BookingInput) -> Unit,
    onSave: () -> Unit,
    onRetry: () -> Unit,
    tokens: TokenChipState? = null,
) {
    CpaScaffold(title = stringResource(R.string.finance_new_booking), tokens = tokens, onBack = onBack) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                !state.loaded && state.error != null -> {
                    ErrorState(stringResource(state.error), onRetry = onRetry)
                }

                !state.loaded -> {
                    LoadingState()
                }

                else -> {
                    val input = state.input
                    Column(
                        Modifier.verticalScroll(rememberScrollState()).padding(CpaDimens.ScreenPadding),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FieldLabel(R.string.finance_field_kind)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (kind in FINANCE_KINDS) {
                                CpaFilterChip(
                                    selected = input.kind == kind,
                                    label = stringResource(singularKindLabel(kind)),
                                    onClick = { onChange { it.copy(kind = kind) } },
                                    modifier = Modifier.testTag("booking_kind_$kind"),
                                )
                            }
                        }
                        FieldLabel(
                            if (input.kind ==
                                "TRANSFER"
                            ) {
                                R.string.finance_field_from
                            } else {
                                R.string.finance_field_account
                            },
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (account in listOf(VEREINSKONTO, BARKASSE)) {
                                CpaFilterChip(
                                    selected = input.account == account,
                                    label = stringResource(accountLabel(account)),
                                    onClick = { onChange { it.copy(account = account) } },
                                    modifier = Modifier.testTag("booking_account_$account"),
                                )
                            }
                        }
                        if (input.kind == "TRANSFER") {
                            Text(
                                stringResource(
                                    R.string.finance_transfer_to,
                                    stringResource(accountLabel(input.toAccount)),
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.testTag("booking_to_account"),
                            )
                        }
                        OutlinedTextField(
                            value = input.amount,
                            onValueChange = { value -> onChange { it.copy(amount = value.take(12)) } },
                            label = { Text(stringResource(R.string.finance_field_amount)) },
                            suffix = { Text("€") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth().testTag("booking_amount"),
                        )
                        DateField(input.date, state.today) { day -> onChange { it.copy(date = day) } }
                        if (input.needsCategory) {
                            CategoryField(state, onChange)
                        }
                        OutlinedTextField(
                            value = input.note,
                            onValueChange = { value -> onChange { it.copy(note = value.take(NOTE_MAX)) } },
                            label = { Text(stringResource(R.string.finance_field_note)) },
                            modifier = Modifier.fillMaxWidth().testTag("booking_note"),
                        )
                        state.error?.let {
                            Text(
                                stringResource(it),
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("booking_error"),
                            )
                        }
                        CpaButton(
                            onClick = onSave,
                            enabled = !state.saving,
                            modifier = Modifier.fillMaxWidth().testTag("booking_save"),
                        ) { Text(stringResource(R.string.action_save)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FieldLabel(label: Int) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun CategoryField(
    state: BookingFormUiState,
    onChange: ((BookingInput) -> BookingInput) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val options = state.categories.filter { it.type == state.input.kind }
    val selected = options.firstOrNull { it.id == state.input.categoryId }
    FieldLabel(R.string.finance_category)
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().testTag("booking_category")) {
            Text(selected?.name ?: stringResource(R.string.finance_choose_category))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (category in options) {
                DropdownMenuItem(
                    text = { Text(category.name) },
                    onClick = {
                        open = false
                        onChange { it.copy(categoryId = category.id) }
                    },
                    modifier = Modifier.testTag("booking_category_${category.id}"),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(
    date: LocalDate,
    today: LocalDate,
    onDate: (LocalDate) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    FieldLabel(R.string.finance_field_date)
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().testTag("booking_date")) {
        Text(formatDay(date.toString()))
    }
    if (open) {
        val picker =
            rememberDatePickerState(
                initialSelectedDateMillis = date.toUtcMillis(),
                selectableDates =
                    object : SelectableDates {
                        override fun isSelectableDate(utcTimeMillis: Long) = !utcTimeMillis.toUtcDate().isAfter(today)

                        override fun isSelectableYear(year: Int) = year <= today.year
                    },
            )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let { onDate(it.toUtcDate()) }
                    open = false
                }) { Text(stringResource(R.string.action_done)) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(state = picker) }
    }
}

private fun LocalDate.toUtcMillis() = atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

private fun Long.toUtcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
