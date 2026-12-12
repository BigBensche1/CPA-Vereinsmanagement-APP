package de.cpa.verein.feature.gameday

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import de.cpa.verein.R
import de.cpa.verein.ui.components.CpaButton

/** A PIN has 4 to 6 digits (SPEC-game-day). */
fun isValidPin(pin: String) = pin.length in 4..6 && pin.all { it.isDigit() }

/**
 * Asks for the day PIN: to unlock the hand-out (helpers) or to set it (Vorstand). The PIN is hidden
 * and only sent, never kept.
 */
@Composable
fun PinDialog(
    @StringRes title: Int,
    @StringRes text: Int,
    @StringRes confirmLabel: Int,
    saving: Boolean,
    @StringRes error: Int?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var pin by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("pin_dialog"),
        title = { Text(stringResource(title)) },
        text = {
            Column {
                Text(stringResource(text), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = pin,
                    onValueChange = { value -> pin = value.filter { it.isDigit() }.take(6) },
                    label = { Text(stringResource(R.string.gameday_pin_label)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    isError = error != null,
                    modifier = Modifier.fillMaxWidth().testTag("pin_input"),
                )
                if (error != null) {
                    Text(
                        stringResource(error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("pin_error"),
                    )
                }
            }
        },
        confirmButton = {
            CpaButton(
                onClick = { onConfirm(pin) },
                enabled = isValidPin(pin) && !saving,
                modifier = Modifier.testTag("pin_ok"),
            ) {
                Text(stringResource(confirmLabel))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("pin_cancel")) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
