package de.cpa.verein.feature.calendar

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.core.network.GameDayClosedDto
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.ui.theme.brand
import de.cpa.verein.ui.theme.statusDone

/**
 * The soldier from the event flyer, fading into the background on the left and bottom. Its size
 * follows the screen width (aspect of the artwork), not a fixed dp size, so it scales with the screen.
 */
@Composable
fun FlyerBackdrop(modifier: Modifier = Modifier) {
    val background = MaterialTheme.colorScheme.background
    Image(
        painter = painterResource(R.drawable.flyer_soldier),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier =
            modifier
                .fillMaxWidth(FLYER_WIDTH_FRACTION)
                .aspectRatio(FLYER_ASPECT)
                .drawWithContent {
                    drawContent()
                    drawRect(Brush.horizontalGradient(listOf(background, Color.Transparent), endX = size.width * 0.6f))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, background), startY = size.height * 0.5f))
                    drawRect(background.copy(alpha = 0.35f))
                },
    )
}

/** Share of the screen width the flyer soldier takes, and its width / height. */
private const val FLYER_WIDTH_FRACTION = 0.55f
private const val FLYER_ASPECT = 200f / 380f

/** "AIRSOFT SPIELE" in the flyer's style: white and red, with a red bar below. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlyerHeadline(modifier: Modifier = Modifier) {
    Column(modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.calendar_headline_1), style = MaterialTheme.typography.headlineLarge)
            Text(
                stringResource(R.string.calendar_headline_2),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.brand,
            )
        }
        Box(Modifier.width(140.dp).height(4.dp).background(MaterialTheme.colorScheme.brand))
    }
}

/** Small label on a game, e.g. "Abgesagt". */
@Composable
fun GameBadge(
    text: String,
    color: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(shape = MaterialTheme.shapes.small, color = color, contentColor = contentColor, modifier = modifier) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

/** "Abgeschlossen von Benji, 13.12.2026 18:30" (or without a name if the member is gone). */
@Composable
fun closedByText(closed: GameDayClosedDto): String =
    closed.by?.let { stringResource(R.string.gameday_closed_by, it, formatDateTime(closed.at)) }
        ?: stringResource(R.string.gameday_closed_at, formatDateTime(closed.at))

/** Status labels of a game: cancelled, full, closed, and the member's own sign-up. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameBadges(game: GameDto) {
    val colors = MaterialTheme.colorScheme
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when {
            game.cancelled -> {
                GameBadge(
                    stringResource(R.string.calendar_cancelled),
                    colors.error,
                    colors.onError,
                    Modifier.testTag("badge_cancelled"),
                )
            }

            game.full -> {
                GameBadge(
                    stringResource(R.string.calendar_full),
                    colors.surfaceContainerHighest,
                    colors.onSurface,
                    Modifier.testTag("badge_full"),
                )
            }

            !game.signupOpen -> {
                GameBadge(
                    stringResource(R.string.calendar_closed),
                    colors.surfaceContainerHighest,
                    colors.onSurface,
                    Modifier.testTag("badge_closed"),
                )
            }
        }
        if (game.gameDayDone || game.gameDayClosed != null) {
            GameBadge(
                stringResource(R.string.gameday_closed),
                colors.statusDone,
                colors.onPrimaryContainer,
                Modifier.testTag("badge_gameday_closed"),
            )
        }
        game.mySignup?.let { mine ->
            val text =
                if (mine.guests == 0) {
                    stringResource(R.string.calendar_my_signup)
                } else {
                    stringResource(R.string.calendar_my_signup_guests, mine.guests)
                }
            GameBadge(text, colors.primaryContainer, colors.onPrimaryContainer, Modifier.testTag("badge_signed_up"))
        }
    }
}

/** A game in the list: the date as header, then field, time, price and how many signed up. */
@Composable
fun GameTile(
    game: GameDto,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onOpenMap: ((String) -> Unit)? = null,
) {
    val tileModifier = modifier.fillMaxWidth().testTag("game_${game.id}")
    val shape = MaterialTheme.shapes.medium
    val color = MaterialTheme.colorScheme.surfaceContainer
    val content = MaterialTheme.colorScheme.onSurface
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = shape,
            color = color,
            contentColor = content,
            modifier = tileModifier,
        ) { GameTileBody(game, onOpenMap) }
    } else {
        Surface(shape = shape, color = color, contentColor = content, modifier = tileModifier) {
            GameTileBody(game, onOpenMap)
        }
    }
}

@Composable
private fun GameTileBody(
    game: GameDto,
    onOpenMap: ((String) -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val strike = if (game.cancelled) TextDecoration.LineThrough else null
    Column {
        Text(
            formatGameDay(game.startsAt),
            style = MaterialTheme.typography.titleMedium,
            color = if (game.cancelled) colors.onSurfaceVariant else colors.onPrimaryContainer,
            textDecoration = strike,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(if (game.cancelled) colors.surfaceContainerHighest else colors.primaryContainer)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
        )
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (onOpenMap == null) {
                Text(game.field.name, style = MaterialTheme.typography.titleLarge, textDecoration = strike)
            } else {
                // Game detail: field, address and field notes live in this tile, the map button on the right.
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("game_field")) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(game.field.name, style = MaterialTheme.typography.titleLarge, textDecoration = strike)
                        Text(
                            game.field.address,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    FilledTonalIconButton(
                        onClick = { onOpenMap(game.field.address) },
                        modifier = Modifier.testTag("game_open_map"),
                    ) {
                        Icon(painterResource(R.drawable.ic_map), stringResource(R.string.calendar_open_map))
                    }
                }
                game.field.notes?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
            Text(formatGameTimes(game.startsAt, game.endsAt), style = MaterialTheme.typography.bodyMedium)
            val price = game.priceCents?.let { formatPrice(it) ?: stringResource(R.string.calendar_price_free) }
            if (price != null) {
                Text(price, style = MaterialTheme.typography.bodyMedium, color = colors.primary)
            }
            Text(
                stringResource(R.string.calendar_signed_up, formatCount(game.signedUpCount, game.maxPlayers)),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.testTag("game_count_${game.id}"),
            )
            if (onOpenMap != null) {
                Text(
                    stringResource(
                        R.string.calendar_deadline_line,
                        formatDateTime(game.signupDeadline ?: game.startsAt),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.testTag("game_deadline"),
                )
                game.gameDayClosed?.let { closed ->
                    Text(
                        closedByText(closed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.testTag("game_closed_by"),
                    )
                }
            }
            GameBadges(game)
        }
    }
}
