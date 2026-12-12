package de.cpa.verein.feature.inventory

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.PackingLineDto
import de.cpa.verein.core.network.PackingMemberDto
import de.cpa.verein.ui.components.CpaAction
import de.cpa.verein.ui.components.CpaActionMenu
import de.cpa.verein.ui.components.CpaConfirm
import de.cpa.verein.ui.components.CpaListTile

/** One item: "3 Stück" on the title line, then each member with their quantity. */
@Composable
internal fun PackingLineTile(
    line: PackingLineDto,
    busy: Boolean,
    onEdit: (PackingMemberDto) -> Unit,
    onCancel: (PackingMemberDto) -> Unit,
) {
    CpaListTile(
        title = line.item.name,
        subtitle = line.item.itemNo,
        modifier = Modifier.testTag("packing_item_${line.item.id}"),
        trailing = {
            UnitsText(
                line.total,
                Modifier.align(Alignment.Top).testTag("packing_item_total_${line.item.id}"),
            )
        },
    ) {
        Column {
            for (m in line.members) {
                ReservationActionLine(
                    text = stringResource(R.string.packing_member, m.displayName, m.quantity),
                    tagPrefix = "packing",
                    id = m.reservationId,
                    busy = busy,
                    onEdit = { onEdit(m) },
                    cancelText =
                        stringResource(
                            R.string.packing_cancel_text,
                            m.displayName,
                            m.quantity,
                            line.item.name,
                        ),
                    onCancel = { onCancel(m) },
                )
            }
        }
    }
}

/** One member: "3 Stück" on the title line, each item with its quantity, and the member's lending fee. */
@Composable
internal fun PersonTile(
    person: PersonSummary,
    busy: Boolean,
    onEdit: (PersonLine) -> Unit,
    onCancel: (PersonLine) -> Unit,
) {
    CpaListTile(
        title = person.displayName,
        subtitle = lendingText(person.lendingCents),
        modifier = Modifier.testTag("packing_person_${person.memberId}"),
        trailing = {
            UnitsText(person.units, Modifier.align(Alignment.Top).testTag("packing_person_total_${person.memberId}"))
        },
    ) {
        Column {
            for (l in person.lines) {
                ReservationActionLine(
                    text = stringResource(R.string.reservation_mine, l.quantity, l.item.name),
                    tagPrefix = "packing",
                    id = l.reservationId,
                    busy = busy,
                    onEdit = { onEdit(l) },
                    cancelText =
                        stringResource(R.string.packing_cancel_text, person.displayName, l.quantity, l.item.name),
                    onCancel = { onCancel(l) },
                )
            }
        }
    }
}

@Composable
private fun UnitsText(
    units: Int,
    modifier: Modifier,
) {
    Text(
        stringResource(R.string.packing_total_units, units),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = modifier,
    )
}

/**
 * One reservation line (SPEC-ui-polish C): tapping it opens "Ändern" when [onEdit] is set, and
 * Stornieren sits in a ⋮ menu and asks first when [onCancel] is set. Tags: `{prefix}_edit_{id}`,
 * `{prefix}_actions_{id}`, `{prefix}_cancel_{id}` (+ `_confirm`).
 */
@Composable
internal fun ReservationActionLine(
    text: String,
    tagPrefix: String,
    id: String,
    busy: Boolean,
    onEdit: (() -> Unit)?,
    cancelText: String,
    onCancel: (() -> Unit)?,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("${tagPrefix}_line_$id"),
    ) {
        val textModifier =
            if (onEdit != null) {
                Modifier.clickable(enabled = !busy, onClick = onEdit).testTag("${tagPrefix}_edit_$id")
            } else {
                Modifier
            }
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).then(textModifier).padding(vertical = 12.dp),
        )
        if (onCancel != null) {
            CpaActionMenu(
                actions =
                    listOf(
                        CpaAction(
                            label = stringResource(R.string.reservation_cancel),
                            tag = "${tagPrefix}_cancel_$id",
                            destructive = true,
                            confirm =
                                CpaConfirm(
                                    title = stringResource(R.string.reservation_cancel_title),
                                    text = cancelText,
                                    confirmLabel = stringResource(R.string.reservation_cancel),
                                ),
                            onClick = onCancel,
                        ),
                    ),
                enabled = !busy,
                tag = "${tagPrefix}_actions_$id",
            )
        }
    }
}
