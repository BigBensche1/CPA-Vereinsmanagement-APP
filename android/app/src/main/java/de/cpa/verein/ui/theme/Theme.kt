package de.cpa.verein.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

internal val CpaColorScheme =
    darkColorScheme(
        primary = CpaRed,
        onPrimary = CpaOffWhite,
        primaryContainer = CpaDarkRed,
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
        outline = CpaSmokeLight,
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
