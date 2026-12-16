package de.cpa.verein.feature.members

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.GuestCodeDto
import de.cpa.verein.feature.calendar.formatDateTime
import de.cpa.verein.ui.components.CpaAction
import de.cpa.verein.ui.components.CpaActionMenu
import de.cpa.verein.ui.components.CpaConfirm
import de.cpa.verein.ui.components.LoadingState

/**
 * Gast-Codes (SPEC-guest-role story 2): create a code for several guests, see how often each was
 * used and until when it works, end it early. The plain code shows only once, right after creating.
 */
@Composable
fun GuestCodesDialog(
    codes: List<GuestCodeDto>?,
    busy: Boolean,
    error: String?,
    onCreate: (maxUses: Int, days: Int) -> Boolean,
    onRevoke: (GuestCodeDto) -> Unit,
    onDismiss: () -> Unit,
) {
    var maxUses by remember { mutableStateOf("20") }
    var days by remember { mutableStateOf("30") }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("guest_codes"),
        title = { Text(stringResource(R.string.guest_codes_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.guest_codes_hint), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = maxUses,
                        onValueChange = { maxUses = it.filter(Char::isDigit).take(3) },
                        label = { Text(stringResource(R.string.guest_codes_max_uses)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f).testTag("guest_codes_max_uses"),
                    )
                    OutlinedTextField(
                        value = days,
                        onValueChange = { days = it.filter(Char::isDigit).take(2) },
                        label = { Text(stringResource(R.string.guest_codes_days)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f).testTag("guest_codes_days"),
                    )
                }
                TextButton(
                    onClick = { onCreate(maxUses.toIntOrNull() ?: 0, days.toIntOrNull() ?: 0) },
                    enabled = !busy,
                    modifier = Modifier.testTag("guest_codes_create"),
                ) { Text(stringResource(R.string.guest_codes_create)) }
                if (error != null) {
                    Text(
                        error,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("guest_codes_error"),
                    )
                }
                when {
                    codes == null -> {
                        LoadingState()
                    }

                    codes.isEmpty() -> {
                        Text(
                            stringResource(R.string.guest_codes_empty),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("guest_codes_empty"),
                        )
                    }

                    else -> {
                        LazyColumn(Modifier.heightIn(max = 240.dp)) {
                            items(codes, key = { it.id }) { code -> GuestCodeRow(code, busy, onRevoke) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("guest_codes_close")) {
                Text(stringResource(R.string.action_done))
            }
        },
    )
}

@Composable
private fun GuestCodeRow(
    code: GuestCodeDto,
    busy: Boolean,
    onRevoke: (GuestCodeDto) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().testTag("guest_code_${code.id}"),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.guest_codes_used, code.usedCount, code.maxUses),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                when {
                    code.revokedAt != null -> stringResource(R.string.guest_codes_ended)
                    !code.active -> stringResource(R.string.guest_codes_inactive)
                    else -> stringResource(R.string.guest_codes_valid_until, formatDateTime(code.expiresAt))
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (code.active) {
            CpaActionMenu(
                listOf(
                    CpaAction(
                        label = stringResource(R.string.guest_codes_end),
                        tag = "guest_code_end",
                        destructive = true,
                        confirm =
                            CpaConfirm(
                                title = stringResource(R.string.guest_codes_end_title),
                                text = stringResource(R.string.guest_codes_end_text),
                                confirmLabel = stringResource(R.string.guest_codes_end),
                            ),
                    ) { onRevoke(code) },
                ),
                enabled = !busy,
                tag = "guest_code_actions_${code.id}",
            )
        }
    }
}

/** The new guest code, once, with a share button (like the invite code). */
@Composable
fun NewGuestCodeDialog(
    code: GuestCodeDto,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val plain = code.code.orEmpty()
    val shareText = stringResource(R.string.guest_codes_share_text, plain, formatDateTime(code.expiresAt))
    val shareTitle = stringResource(R.string.members_share)
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.guest_codes_new_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    plain,
                    style = MaterialTheme.typography.displaySmall,
                    modifier = Modifier.testTag("guest_code_shown"),
                )
                Text(stringResource(R.string.guest_codes_once, code.maxUses, formatDateTime(code.expiresAt)))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText)
                context.startActivity(Intent.createChooser(send, shareTitle))
            }) { Text(shareTitle) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("guest_code_done")) {
                Text(stringResource(R.string.action_done))
            }
        },
    )
}
