package de.cpa.verein.feature.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.DashboardMonthDto
import de.cpa.verein.feature.finances.formatMoney
import de.cpa.verein.feature.time.formatMonth
import java.time.YearMonth

/** Bar heights as a share (0..1) of the year's largest month, income and expense on one scale. */
data class BarHeights(
    val income: Float,
    val expense: Float,
)

/** Scales [months] to the largest single value; all zero when the year has no bookings. */
fun barHeights(months: List<DashboardMonthDto>): List<BarHeights> {
    val max = months.maxOfOrNull { maxOf(it.incomeCents, it.expenseCents) } ?: 0L
    if (max <= 0L) return months.map { BarHeights(0f, 0f) }
    return months.map { BarHeights(it.incomeCents.toFloat() / max, it.expenseCents.toFloat() / max) }
}

private val MONTH_LETTERS = listOf("J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D")

/**
 * Einnahmen (off-white) and Ausgaben (red) per month as 12 pairs of bars, drawn on a Canvas.
 * TalkBack reads every month with both amounts.
 */
@Composable
fun MonthBars(
    months: List<DashboardMonthDto>,
    modifier: Modifier = Modifier,
) {
    val income = MaterialTheme.colorScheme.onSurface
    val expense = MaterialTheme.colorScheme.primary
    val axis = MaterialTheme.colorScheme.outlineVariant
    val incomeLabel = stringResource(R.string.finance_kind_income)
    val expenseLabel = stringResource(R.string.finance_kind_expense)
    val description =
        months.joinToString("; ") {
            "${formatMonth(YearMonth.parse(it.month))}: $incomeLabel ${formatMoney(it.incomeCents)}, " +
                "$expenseLabel ${formatMoney(it.expenseCents)}"
        }
    val heights = barHeights(months)
    Column(
        modifier.fillMaxWidth().testTag("dashboard_chart").semantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            val group = size.width / heights.size.coerceAtLeast(1)
            val bar = group * 0.3f
            val gap = group * 0.08f
            val radius = CornerRadius(bar / 3, bar / 3)

            fun drawBar(
                x: Float,
                share: Float,
                color: Color,
            ) {
                if (share <= 0f) return
                // At least 2 px, so a small month is still visible next to a big one.
                val h = (size.height * share).coerceAtLeast(2f)
                drawRoundRect(color, Offset(x, size.height - h), Size(bar, h), radius)
            }
            heights.forEachIndexed { i, h ->
                val start = i * group + (group - 2 * bar - gap) / 2
                drawBar(start, h.income, income)
                drawBar(start + bar + gap, h.expense, expense)
            }
            drawLine(axis, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
        }
        Row(Modifier.fillMaxWidth()) {
            for (i in months.indices) {
                Text(
                    MONTH_LETTERS.getOrElse(i) { "" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Legend(income, incomeLabel)
            Legend(expense, expenseLabel)
        }
    }
}

@Composable
private fun Legend(
    color: Color,
    label: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).background(color, RoundedCornerShape(2.dp)))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}
