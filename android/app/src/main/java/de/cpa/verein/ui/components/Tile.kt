package de.cpa.verein.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.ui.theme.CpaDimens
import de.cpa.verein.ui.theme.brand
import java.util.Locale

private const val DIMMED_ALPHA = 0.45f

/** Charcoal-to-smoke background shared by all tiles, like the smoke on the CPA flyer. */
@Composable
fun tileBrush(): Brush =
    Brush.linearGradient(
        listOf(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.surfaceContainerHigh),
    )

/** Thin red line on the left edge of a tile (flyer accent). */
@Composable
private fun RedAccent(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxHeight()
            .padding(vertical = 12.dp)
            .width(3.dp)
            .background(MaterialTheme.colorScheme.brand),
    )
}

/**
 * A square start-page tile. With [onClick] null the tile is dimmed, shows "Bald verfügbar" and
 * cannot be opened (module not built yet).
 */
@Composable
fun Tile(
    title: String,
    @DrawableRes icon: Int,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    /** Red count in the top corner (e.g. new Informationen); hidden when 0. */
    badge: Int = 0,
    badgeDescription: String? = null,
) {
    val enabled = onClick != null
    Surface(
        onClick = onClick ?: {},
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier =
            modifier
                .aspectRatio(1f)
                .semantics { if (!enabled) disabled() },
    ) {
        Box(Modifier.fillMaxSize().background(tileBrush()).alpha(if (enabled) 1f else DIMMED_ALPHA)) {
            RedAccent(Modifier.align(Alignment.CenterStart))
            Column(
                Modifier.padding(16.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.brand,
                    modifier = Modifier.size(36.dp),
                )
                Box(Modifier.weight(1f))
                Text(
                    text = title.uppercase(Locale.GERMANY),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val secondLine = if (enabled) subtitle else stringResource(R.string.tile_coming_soon)
                if (secondLine != null) {
                    Text(
                        text = secondLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("tile_subtitle"),
                    )
                }
            }
            if (badge > 0 && enabled) {
                TileBadge(badge, badgeDescription, Modifier.align(Alignment.TopEnd).padding(12.dp))
            }
        }
    }
}

/** Red circle with a count, "99+" above 99. */
@Composable
private fun TileBadge(
    count: Int,
    description: String?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .sizeIn(minWidth = 24.dp, minHeight = 24.dp)
            .background(MaterialTheme.colorScheme.brand, CircleShape)
            .padding(horizontal = 6.dp)
            .semantics { if (description != null) contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (count > MAX_BADGE) "$MAX_BADGE+" else "$count",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("tile_badge"),
        )
    }
}

private const val MAX_BADGE = 99

/** 2-column tile grid with the CPA spacing (8 dp gaps, 16 dp screen padding). */
@Composable
fun TileGrid(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(CpaDimens.ScreenPadding),
    content: LazyGridScope.() -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
        verticalArrangement = Arrangement.spacedBy(CpaDimens.TileGap),
        content = content,
    )
}
