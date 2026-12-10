package de.cpa.verein.feature.tokens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.BookingDto
import de.cpa.verein.core.network.BookingRequest

/** Book a spend (Kassenwart, Vorstand) or a bonus/correction (Vorstand) for [memberName]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookingDialog(
    memberName: String,
    canBookAll: Boolean,
    saving: Boolean,
    serverError: Int?,
    onDismiss: () -> Unit,
    onBook: (BookingRequest) -> Unit,
) {
    val kinds = bookableKinds(canBookAll)
    var kind by remember { mutableStateOf(BookingKind.SPEND) }
    var amount by remember { mutableStateOf("") }
    var negative by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<Int?>(null) }
    val error = inputError ?: serverError
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tokens_book_title, memberName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (kinds.size > 1) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        kinds.forEach { k ->
                            FilterChip(
                                selected = kind == k,
                                onClick = { kind = k },
                                label = { Text(stringResource(k.label)) },
                                modifier = Modifier.testTag("booking_kind_${k.api}"),
                            )
                        }
                    }
                }
                if (kind == BookingKind.CORRECTION) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !negative,
                            onClick = { negative = false },
                            label = { Text(stringResource(R.string.tokens_correction_plus)) },
                            modifier = Modifier.testTag("booking_plus"),
                        )
                        FilterChip(
                            selected = negative,
                            onClick = { negative = true },
                            label = { Text(stringResource(R.string.tokens_correction_minus)) },
                            modifier = Modifier.testTag("booking_minus"),
                        )
                    }
                }
                OutlinedTextField(
                    value = amount,
                    onValueChange = { value -> amount = value.filter { it.isDigit() }.take(5) },
                    label = { Text(stringResource(R.string.tokens_amount)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.testTag("booking_amount"),
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it.take(MAX_REASON_LENGTH) },
                    label = { Text(stringResource(R.string.tokens_reason)) },
                    placeholder = { Text(stringResource(R.string.tokens_reason_hint)) },
                    modifier = Modifier.testTag("booking_reason"),
                )
                if (error != null) {
                    Text(
                        stringResource(error),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("booking_error"),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving,
                onClick = {
                    when (val check = checkBooking(kind, amount, negative, reason)) {
                        is BookingCheck.Invalid -> {
                            inputError = check.error
                        }

                        is BookingCheck.Ok -> {
                            inputError = null
                            onBook(check.request)
                        }
                    }
                },
                modifier = Modifier.testTag("booking_save"),
            ) { Text(stringResource(R.string.tokens_book)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Confirmation before cancelling a booking. */
@Composable
fun CancelBookingDialog(
    booking: BookingDto,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(stringResource(R.string.tokens_cancel_confirm, booking.reason)) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("booking_cancel_confirm")) {
                Text(stringResource(R.string.tokens_cancel_booking))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.tokens_keep)) } },
    )
}

/** Whether the current user may cancel this booking: spends with tokens.spend.write, others Vorstand. */
fun canCancel(
    booking: BookingDto,
    canBookAll: Boolean,
): Boolean = booking.cancelledAt == null && (canBookAll || booking.kind == "spend")
