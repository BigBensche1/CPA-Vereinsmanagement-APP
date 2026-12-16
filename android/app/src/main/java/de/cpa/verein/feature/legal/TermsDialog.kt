package de.cpa.verein.feature.legal

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.LegalOverviewDto

/**
 * The accept step before an own sign-up or reservation (SPEC-legal story 3). [required] is true
 * while the current AGB + Datenschutz are not accepted; [onAccept] records it and then runs the
 * action that was waiting.
 */
data class TermsUi(
    val overview: LegalOverviewDto?,
    val busy: Boolean,
    @param:StringRes val error: Int?,
    val onAccept: (onDone: () -> Unit) -> Unit,
) {
    val required: Boolean get() = overview?.acceptanceRequired == true
}

@Composable
fun TermsAcceptDialog(
    terms: TermsUi,
    onDismiss: () -> Unit,
    onAccepted: () -> Unit,
) {
    var checked by remember { mutableStateOf(false) }
    val overview = terms.overview
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("terms_dialog"),
        title = { Text(stringResource(R.string.terms_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(
                    Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(LegalDoc.AGB, LegalDoc.DATENSCHUTZ).forEach { doc ->
                        val version = overview?.current(doc.key) ?: return@forEach
                        Text(stringResource(doc.title), style = MaterialTheme.typography.titleMedium)
                        LegalVersionLine(version)
                        LegalText(version.text)
                        HorizontalDivider()
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { checked = it },
                        modifier = Modifier.testTag("terms_check"),
                    )
                    Text(stringResource(R.string.terms_check), style = MaterialTheme.typography.bodyMedium)
                }
                terms.error?.let {
                    Text(
                        stringResource(it),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("terms_error"),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { terms.onAccept(onAccepted) },
                enabled = checked && !terms.busy && overview != null,
                modifier = Modifier.testTag("terms_accept"),
            ) { Text(stringResource(R.string.terms_accept)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
