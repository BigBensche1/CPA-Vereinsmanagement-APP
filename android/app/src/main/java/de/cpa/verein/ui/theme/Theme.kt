package de.cpa.verein.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

internal val CpaColorScheme =
    darkColorScheme(
        // primary is used for text (text buttons, red values, radio buttons): the light text red.
        primary = CpaTextRed,
        onPrimary = CpaBlack,
        // Filled red areas with off-white text: buttons, FAB, date bars, badges.
        primaryContainer = CpaBarRed,
        onPrimaryContainer = CpaOffWhite,
        secondary = CpaSmokeLight,
        onSecondary = CpaOffWhite,
        secondaryContainer = CpaSmoke,
        onSecondaryContainer = CpaOffWhite,
        tertiary = CpaMuted,
        onTertiary = CpaBlack,
        background = CpaBlack,
        onBackground = CpaOffWhite,
        surface = CpaBlack,
        onSurface = CpaOffWhite,
        surfaceVariant = CpaCharcoal,
        onSurfaceVariant = CpaMuted,
        surfaceContainerLowest = CpaBlack,
        surfaceContainerLow = CpaCharcoal,
        surfaceContainer = CpaCharcoal,
        surfaceContainerHigh = CpaSmoke,
        surfaceContainerHighest = CpaSmokeLight,
        // Borders of outlined buttons and text fields must be visible on the tiles.
        outline = CpaMuted,
        outlineVariant = CpaSmoke,
        error = CpaErrorRed,
        onError = CpaBlack,
    )

private val CpaShapes =
    Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(CpaDimens.TileCorner),
        large = RoundedCornerShape(16.dp),
        extraLarge = RoundedCornerShape(24.dp),
    )

/**
 * The flyer red for decoration only (tile icons, accent bars, the poker chip, the calendar
 * headline): never for text, which uses [ColorScheme.primary].
 */
val ColorScheme.brand: Color get() = CpaRed

/** Filled status labels on borrower tiles; text on them is [ColorScheme.onPrimaryContainer]. */
val ColorScheme.statusOpen: Color get() = CpaBarRed
val ColorScheme.statusOut: Color get() = CpaStatusOrange
val ColorScheme.statusDone: Color get() = CpaStatusGreen

/** The CPA look: always dark, whatever the phone's light/dark setting (CAPABILITY-MAP decision 13). */
@Composable
fun CpaVereinTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CpaColorScheme,
        typography = CpaTypography,
        shapes = CpaShapes,
        content = content,
    )
}
