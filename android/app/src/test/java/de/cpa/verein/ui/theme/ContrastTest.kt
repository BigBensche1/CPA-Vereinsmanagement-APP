package de.cpa.verein.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * WCAG 2.1 contrast of the text/background pairs the app uses (SPEC-ui-polish A). Fails below
 * 4.5:1 for text and 3:1 for decoration, so a later colour change can't make screens unreadable.
 */
class ContrastTest {
    private val scheme = CpaColorScheme

    private fun channel(c: Float): Double = if (c <= 0.03928f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    private fun luminance(color: Color): Double =
        0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)

    private fun contrast(
        a: Color,
        b: Color,
    ): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun assertContrast(
        name: String,
        text: Color,
        background: Color,
        minimum: Double = 4.5,
    ) {
        val ratio = contrast(text, background)
        assertTrue("$name: %.2f:1 is below %.1f:1".format(ratio, minimum), ratio >= minimum)
    }

    // Tiles are a gradient from surfaceContainer to surfaceContainerHigh; dialogs use the latter.
    private val tileBackgrounds = listOf(scheme.surfaceContainer, scheme.surfaceContainerHigh)

    @Test
    fun tileTextIsReadable() {
        for (bg in tileBackgrounds) {
            assertContrast("title on tile", scheme.onSurface, bg)
            assertContrast("subtitle on tile", scheme.onSurfaceVariant, bg)
            assertContrast("red text on tile", scheme.primary, bg)
            assertContrast("error on tile", scheme.error, bg)
        }
    }

    @Test
    fun screenTextIsReadable() {
        assertContrast("text on background", scheme.onBackground, scheme.background)
        assertContrast("red text on background", scheme.primary, scheme.background)
        assertContrast("muted text on background", scheme.onSurfaceVariant, scheme.background)
    }

    @Test
    fun filledRedAreasAreReadable() {
        assertContrast("date bar, badge, button, FAB", scheme.onPrimaryContainer, scheme.primaryContainer)
        assertContrast("checkbox mark", scheme.onPrimary, scheme.primary)
    }

    @Test
    fun borrowerStatusLabelsAreReadable() {
        assertContrast("status offen", scheme.onPrimaryContainer, scheme.statusOpen)
        assertContrast("status ausgegeben", scheme.onPrimaryContainer, scheme.statusOut)
        assertContrast("status fertig", scheme.onPrimaryContainer, scheme.statusDone)
    }

    @Test
    fun bordersAndDecorationAreVisible() {
        for (bg in tileBackgrounds) {
            assertContrast("outline on tile", scheme.outline, bg, minimum = 3.0)
        }
        assertContrast("brand red on background", scheme.brand, scheme.background, minimum = 3.0)
        assertContrast("brand red icon on tile", scheme.brand, scheme.surfaceContainer, minimum = 3.0)
    }
}
