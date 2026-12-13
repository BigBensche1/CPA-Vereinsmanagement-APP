package de.cpa.verein.feature.finances

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.GameDayPayerDto
import de.cpa.verein.core.network.GameDaySplitRequest
import de.cpa.verein.core.network.GameDaySuggestionDto
import de.cpa.verein.feature.tokens.formatBookingDay

/**
 * "Spieltag 14.12.2026 buchen": per part (game fees, lending fees) how much goes to the Barkasse
 * and how much to the Vereinskonto. Parts with nothing open are left out (SPEC-gameday-split).
 */
@Composable
fun GameDaySplitDialog(
    suggestion: GameDaySuggestionDto,
    onDismiss: () -> Unit,
    onBook: (GameDaySplitRequest) -> Unit,
) {
    var input by remember(suggestion) { mutableStateOf(GameDaySplitInput.of(suggestion)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.finance_split_title, formatBookingDay(suggestion.startsAt))) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (input.gameFees.totalCents > 0) {
                    PartFields(R.string.finance_gameday_game_fees, input.gameFees, "split_game") {
                        input = input.copy(gameFees = it)
                    }
                }
                if (input.lendingFees.totalCents > 0) {
                    PartFields(R.string.finance_gameday_lending_fees, input.lendingFees, "split_lending") {
                        input = input.copy(lendingFees = it)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onBook(input.toRequest()) },
                enabled = input.isValid,
                modifier = Modifier.testTag("split_book"),
            ) { Text(stringResource(R.string.finance_split_book)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun PartFields(
    title: Int,
    part: PartSplitInput,
    tag: String,
    onChange: (PartSplitInput) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(title, formatMoney(part.totalCents)),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoneyField(R.string.finance_barkasse, part.barkasse, "${tag}_barkasse", Modifier.weight(1f)) {
                onChange(part.withBarkasse(it))
            }
            MoneyField(
                R.string.finance_vereinskonto,
                part.vereinskonto,
                "${tag}_vereinskonto",
                Modifier.weight(1f),
            ) { onChange(part.withVereinskonto(it)) }
        }
        if (!part.isValid) {
            Text(
                stringResource(R.string.finance_split_invalid, formatMoney(part.totalCents)),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("${tag}_error"),
            )
        }
    }
}

@Composable
private fun MoneyField(
    label: Int,
    value: String,
    tag: String,
    modifier: Modifier,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(10)) },
        label = { Text(stringResource(label)) },
        suffix = { Text("€") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier.testTag(tag),
    )
}

/** What the "Wer hat bezahlt?" pop-up shows; [payers] is null while loading. */
data class PayersView(
    val gameId: String,
    val day: String,
    val payers: List<GameDayPayerDto>? = null,
    val error: Int? = null,
)

/** "Wer hat bezahlt?": each member's paid game fee (incl. guests) and lending fees, and the totals. */
@Composable
fun GameDayPayersDialog(
    view: PayersView,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.finance_payers_title, view.day)) },
        text = {
            val payers = view.payers
            when {
                view.error != null -> {
                    Text(stringResource(view.error), color = MaterialTheme.colorScheme.error)
                }

                payers == null -> {
                    CircularProgressIndicator(Modifier.testTag("payers_loading"))
                }

                payers.isEmpty() -> {
                    Text(stringResource(R.string.finance_payers_empty))
                }

                else -> {
                    Column(
                        Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        payers.forEach { p ->
                            Column(Modifier.testTag("payers_row_${p.memberId}")) {
                                Text(p.name, fontWeight = FontWeight.Bold)
                                Text(
                                    stringResource(
                                        R.string.finance_payers_line,
                                        formatMoney(p.gameFeeCents),
                                        formatMoney(p.lendingFeeCents),
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        Text(
                            stringResource(
                                R.string.finance_payers_total,
                                formatMoney(payers.sumOf { it.gameFeeCents }),
                                formatMoney(payers.sumOf { it.lendingFeeCents }),
                            ),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("payers_total"),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.finance_payers_close)) } },
    )
}
