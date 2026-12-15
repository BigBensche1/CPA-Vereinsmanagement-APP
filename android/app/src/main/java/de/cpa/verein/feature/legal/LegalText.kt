package de.cpa.verein.feature.legal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.LegalVersionDto
import de.cpa.verein.feature.calendar.formatDateTime

/**
 * A legal text with the simple formatting the Vorstand can type: "# " starts a heading, "- " a
 * list item, "**bold**" lines are bold; everything else is a paragraph. Links stay plain text.
 */
@Composable
fun LegalText(
    text: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        text.lines().forEach { raw ->
            val line = raw.trimEnd()
            when {
                line.isBlank() -> {
                    Unit
                }

                line.startsWith("#") -> {
                    Text(
                        line.trimStart('#').trim(),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }

                line.startsWith("- ") || line.startsWith("* ") -> {
                    Text("•  " + line.drop(2), style = MaterialTheme.typography.bodyMedium)
                }

                line.startsWith("**") && line.endsWith("**") && line.length > 4 -> {
                    Text(
                        line.removeSurrounding("**"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }

                else -> {
                    Text(line, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** "Stand: 15.12.2026 10:00" under a text, or "Noch nicht verfügbar". */
@Composable
fun LegalVersionLine(version: LegalVersionDto?) {
    Text(
        version?.let { stringResource(R.string.legal_version, formatDateTime(it.publishedAt)) }
            ?: stringResource(R.string.legal_not_available),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** One document to read; [version] null shows "Noch nicht verfügbar". */
@Composable
fun LegalDocDialog(
    doc: LegalDoc,
    version: LegalVersionDto?,
    onDismiss: () -> Unit,
    loading: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("legal_doc_${doc.key}"),
        title = { Text(stringResource(doc.title)) },
        text = {
            Column(
                Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!loading) LegalVersionLine(version)
                if (version != null) LegalText(version.text)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("legal_doc_close")) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}
