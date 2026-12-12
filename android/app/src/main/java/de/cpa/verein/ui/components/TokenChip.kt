package de.cpa.verein.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.ui.theme.brand

private const val EDGE_SEGMENTS = 8

/**
 * A CPA Token as a poker chip: black body, red and white edge marks, CPA logo in the middle
 * (CAPABILITY-MAP decision 19).
 */
@Composable
fun PokerChip(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
) {
    val red = MaterialTheme.colorScheme.brand
    val white = MaterialTheme.colorScheme.onBackground
    val black = MaterialTheme.colorScheme.background
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val ring = this.size.minDimension * 0.14f
            drawCircle(black)
            val inset = ring / 2
            val arcSize = Size(this.size.width - ring, this.size.height - ring)
            val sweep = 360f / (EDGE_SEGMENTS * 2)
            repeat(EDGE_SEGMENTS * 2) { i ->
                drawArc(
                    color = if (i % 2 == 0) red else white,
                    startAngle = i * sweep,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = ring),
                )
            }
            drawCircle(Color.White.copy(alpha = 0.15f), radius = this.size.minDimension * 0.34f, style = Stroke(1f))
        }
        Image(
            painter = painterResource(R.drawable.cpa_logo),
            contentDescription = null,
            modifier = Modifier.size(size * 0.62f).clip(CircleShape),
        )
    }
}

/** Token balance shown top right in every [CpaScaffold]. Tapping opens the token overview. */
@Composable
fun TokenChip(
    balance: Int,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.cd_token_balance, balance)
    Row(
        modifier =
            modifier
                .clip(MaterialTheme.shapes.small)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .clearAndSetSemantics {
                    contentDescription = description
                    if (onClick != null) role = Role.Button
                }.testTag("token_chip"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PokerChip()
        Text(balance.toString(), style = MaterialTheme.typography.titleMedium)
    }
}
