package de.cpa.verein.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import de.cpa.verein.R

/** What a destructive [CpaAction] asks before it runs. */
data class CpaConfirm(
    val title: String,
    val text: String,
    val confirmLabel: String,
)

/**
 * One entry of a [CpaActionMenu]. [destructive] entries are red; with [confirm] they ask first.
 * [tag] is the test tag of the menu entry.
 */
data class CpaAction(
    val label: String,
    val tag: String,
    val destructive: Boolean = false,
    val confirm: CpaConfirm? = null,
    val onClick: () -> Unit,
)

/**
 * The ⋮ button with the rare or dangerous actions of a tile or line (SPEC-ui-polish C). The main
 * action stays a tap on the tile itself.
 */
@Composable
fun CpaActionMenu(
    actions: List<CpaAction>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tag: String = "actions",
) {
    val colors = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf<CpaAction?>(null) }
    Box(modifier) {
        IconButton(onClick = { open = true }, enabled = enabled, modifier = Modifier.testTag(tag)) {
            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.action_more))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (action in actions) {
                DropdownMenuItem(
                    text = {
                        Text(
                            action.label,
                            color = if (action.destructive) colors.error else colors.onSurface,
                        )
                    },
                    onClick = {
                        open = false
                        if (action.confirm != null) confirming = action else action.onClick()
                    },
                    modifier = Modifier.testTag(action.tag),
                )
            }
        }
    }
    confirming?.let { action ->
        val confirm = action.confirm ?: return@let
        AlertDialog(
            onDismissRequest = { confirming = null },
            title = { Text(confirm.title) },
            text = { Text(confirm.text) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = null
                        action.onClick()
                    },
                    modifier = Modifier.testTag("${action.tag}_confirm"),
                ) {
                    Text(
                        confirm.confirmLabel,
                        color = if (action.destructive) colors.error else colors.primary,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirming = null }, modifier = Modifier.testTag("${action.tag}_dismiss")) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}
