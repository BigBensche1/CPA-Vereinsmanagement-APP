package de.cpa.verein.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import de.cpa.verein.R

/**
 * The ⋮ entries of an entry in a Vorstand-maintained list (Tätigkeiten, Kategorien, Spielfelder):
 * Deaktivieren (asks first) or Aktivieren, and Löschen (asks first) while the entry is unused.
 * Test tags are `{kind}_toggle_{key}` and `{kind}_delete_{key}`.
 */
@Composable
fun adminListActions(
    kind: String,
    key: String,
    name: String,
    active: Boolean,
    canDelete: Boolean,
    onSetActive: (Boolean) -> Unit,
    onDelete: () -> Unit,
): List<CpaAction> {
    val toggle =
        if (active) {
            CpaAction(
                label = stringResource(R.string.admin_deactivate),
                tag = "${kind}_toggle_$key",
                destructive = true,
                confirm =
                    CpaConfirm(
                        title = stringResource(R.string.admin_deactivate_title, name),
                        text = stringResource(R.string.admin_deactivate_text),
                        confirmLabel = stringResource(R.string.admin_deactivate),
                    ),
            ) { onSetActive(false) }
        } else {
            CpaAction(stringResource(R.string.admin_activate), "${kind}_toggle_$key") { onSetActive(true) }
        }
    if (!canDelete) return listOf(toggle)
    val delete =
        CpaAction(
            label = stringResource(R.string.time_delete),
            tag = "${kind}_delete_$key",
            destructive = true,
            confirm =
                CpaConfirm(
                    title = stringResource(R.string.admin_delete_title, name),
                    text = stringResource(R.string.admin_delete_text),
                    confirmLabel = stringResource(R.string.time_delete),
                ),
            onClick = onDelete,
        )
    return listOf(toggle, delete)
}
