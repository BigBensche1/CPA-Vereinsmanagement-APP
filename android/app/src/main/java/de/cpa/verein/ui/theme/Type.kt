package de.cpa.verein.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import de.cpa.verein.R

/** Condensed heading font in the style of the CPA flyer (Oswald, SIL Open Font License). */
val Oswald =
    FontFamily(
        Font(R.font.oswald_medium, FontWeight.Medium),
        Font(R.font.oswald_semibold, FontWeight.SemiBold),
        Font(R.font.oswald_bold, FontWeight.Bold),
    )

private val base = Typography()

private fun TextStyle.heading(weight: FontWeight) =
    copy(fontFamily = Oswald, fontWeight = weight, letterSpacing = 0.5.sp)

/** Headings use Oswald, body text keeps the system font. */
internal val CpaTypography =
    base.copy(
        displayLarge = base.displayLarge.heading(FontWeight.Bold),
        displayMedium = base.displayMedium.heading(FontWeight.Bold),
        displaySmall = base.displaySmall.heading(FontWeight.Bold),
        headlineLarge = base.headlineLarge.heading(FontWeight.Bold),
        headlineMedium = base.headlineMedium.heading(FontWeight.Bold),
        headlineSmall = base.headlineSmall.heading(FontWeight.SemiBold),
        titleLarge = base.titleLarge.heading(FontWeight.SemiBold),
        titleMedium = base.titleMedium.heading(FontWeight.Medium),
        titleSmall = base.titleSmall.heading(FontWeight.Medium),
    )
