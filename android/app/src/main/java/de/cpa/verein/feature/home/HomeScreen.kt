package de.cpa.verein.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.MeResponse
import de.cpa.verein.ui.components.CpaScaffold
import de.cpa.verein.ui.components.Tile
import de.cpa.verein.ui.components.TileGrid
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaDimens

/** Start page: logo, greeting and the tiles the member's permissions allow. */
@Composable
fun HomeContent(
    me: MeResponse,
    onOpen: (HomeDestination) -> Unit,
    tokens: TokenChipState? = null,
    calendar: MonthCalendarUi? = null,
    /** New Informationen, shown as a red count on that tile (SPEC-announcements decision 3). */
    newAnnouncements: Int = 0,
) {
    val roleNames =
        me.roles.map { role ->
            when (role) {
                "VORSTAND" -> stringResource(R.string.role_vorstand)
                "KASSENWART" -> stringResource(R.string.role_kassenwart)
                "GAST" -> stringResource(R.string.role_gast)
                else -> stringResource(R.string.role_mitglied)
            }
        }
    CpaScaffold(
        title = stringResource(R.string.app_name),
        tokens = tokens,
        navigationIcon = {
            Image(
                painter = painterResource(R.drawable.cpa_logo),
                contentDescription = stringResource(R.string.cd_cpa_logo),
                modifier = Modifier.padding(start = 12.dp).size(40.dp),
            )
        },
    ) { padding ->
        TileGrid(Modifier.padding(padding).testTag("home_grid")) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(bottom = CpaDimens.TileGap)) {
                    Text(
                        stringResource(R.string.home_greeting, me.displayName),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        stringResource(R.string.home_roles, roleNames.joinToString(", ")),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("home_roles"),
                    )
                }
            }
            // Vereinskalender month tile, full width at the top (SPEC-club-calendar decision 4).
            if (calendar != null) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "month") { MonthCalendarTile(calendar) }
            }
            items(visibleTiles(me.permissions), key = { it.id }) { tile ->
                Tile(
                    title = stringResource(tile.title),
                    icon = tile.icon,
                    onClick = tile.destination?.let { destination -> { onOpen(destination) } },
                    modifier = Modifier.testTag("tile_${tile.id}"),
                    badge = if (tile.destination == HomeDestination.ANNOUNCEMENTS) newAnnouncements else 0,
                    badgeDescription =
                        pluralStringResource(
                            R.plurals.info_badge_cd,
                            newAnnouncements,
                            newAnnouncements,
                        ),
                )
            }
        }
    }
}
