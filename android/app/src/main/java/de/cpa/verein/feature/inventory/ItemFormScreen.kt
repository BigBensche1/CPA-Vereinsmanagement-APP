package de.cpa.verein.feature.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import de.cpa.verein.ui.components.CpaButton
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

@Composable
fun ItemFormScreen(
    onBack: () -> Unit,
    tokens: TokenChipState?,
    viewModel: ItemFormViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) { if (state.saved) onBack() }
    ItemFormContent(
        state = state,
        onBack = onBack,
        onChange = viewModel::update,
        onSave = viewModel::save,
        onRetry = viewModel::load,
        tokens = tokens,
    )
}

/** Vorstand: add or change a stock item (SPEC-inventory stories 4 and 5). */
@Composable
fun ItemFormContent(
    state: ItemFormUiState,
    onBack: () -> Unit,
    onChange: ((ItemInput) -> ItemInput) -> Unit,
    onSave: () -> Unit,
    onRetry: () -> Unit = {},
    tokens: TokenChipState? = null,
) {
    val input = state.input
    CpaScaffold(
        title = stringResource(if (state.isEdit) R.string.item_form_edit else R.string.item_form_new),
        tokens = tokens,
        onBack = onBack,
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.saving || state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(CpaDimens.ScreenPadding).testTag("item_form"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CategoryChooser(state, onChange)
                OutlinedTextField(
                    value = input.itemNo,
                    onValueChange = { text -> onChange { it.copy(itemNo = text.take(ITEM_NO_MAX)) } },
                    label = { Text(stringResource(R.string.inventory_item_no)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("item_form_item_no"),
                )
                OutlinedTextField(
                    value = input.name,
                    onValueChange = { text -> onChange { it.copy(name = text.take(ITEM_NAME_MAX)) } },
                    label = { Text(stringResource(R.string.item_form_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("item_form_name"),
                )
                if (state.category?.isWeapon == true) {
                    NumberField(input.joule, R.string.item_form_joule, "item_form_joule") { text ->
                        onChange { it.copy(joule = text.take(5)) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap)) {
                    Box(Modifier.weight(1f)) {
                        NumberField(input.value, R.string.item_form_value, "item_form_value") { text ->
                            onChange { it.copy(value = text.take(8)) }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        NumberField(input.lendingPrice, R.string.item_form_price, "item_form_price") { text ->
                            onChange { it.copy(lendingPrice = text.take(8)) }
                        }
                    }
                }
                Text(
                    stringResource(R.string.item_form_price_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!state.isEdit) {
                    NumberField(
                        input.quantity,
                        R.string.item_form_quantity,
                        "item_form_quantity",
                        decimal = false,
                    ) { text ->
                        onChange { it.copy(quantity = text.filter(Char::isDigit).take(4)) }
                    }
                }
                OutlinedTextField(
                    value = input.notes,
                    onValueChange = { text -> onChange { it.copy(notes = text.take(ITEM_NOTES_MAX)) } },
                    label = { Text(stringResource(R.string.inventory_notes)) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("item_form_notes"),
                )
                state.error?.let {
                    Text(
                        stringResource(it),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("item_form_error"),
                    )
                }
                if (!state.loaded && !state.loading) {
                    TextButton(onClick = onRetry, modifier = Modifier.testTag("item_form_retry")) {
                        Text(stringResource(R.string.action_retry))
                    }
                }
                CpaButton(
                    onClick = onSave,
                    enabled = !state.saving && state.loaded,
                    modifier = Modifier.fillMaxWidth().testTag("item_form_save"),
                ) { Text(stringResource(R.string.action_save)) }
            }
        }
    }
}

@Composable
private fun NumberField(
    value: String,
    label: Int,
    tag: String,
    decimal: Boolean = true,
    onValue: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}

@Composable
private fun CategoryChooser(
    state: ItemFormUiState,
    onChange: ((ItemInput) -> ItemInput) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            onClick = { open = true },
            enabled = state.categories.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().testTag("item_form_category"),
        ) { Text(state.category?.name ?: stringResource(R.string.item_form_category_choose)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            state.categories.forEach { category ->
                DropdownMenuItem(
                    text = { Text(category.name) },
                    onClick = {
                        // Joule only exists in weapon categories: clear it when leaving one.
                        onChange { it.copy(categoryId = category.id, joule = if (category.isWeapon) it.joule else "") }
                        open = false
                    },
                    modifier = Modifier.testTag("item_form_category_${category.id}"),
                )
            }
        }
    }
}
