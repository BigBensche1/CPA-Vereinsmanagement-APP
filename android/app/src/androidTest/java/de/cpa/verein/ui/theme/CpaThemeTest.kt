package de.cpa.verein.ui.theme

import android.content.res.Configuration
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextStyle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CpaThemeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun staysDarkEvenWhenThePhoneIsInLightMode() {
        var background = Color.Unspecified
        var primary = Color.Unspecified
        var heading = TextStyle.Default
        compose.setContent {
            val light =
                Configuration(LocalConfiguration.current).apply {
                    uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_NO
                }
            CompositionLocalProvider(LocalConfiguration provides light) {
                CpaVereinTheme {
                    background = MaterialTheme.colorScheme.background
                    primary = MaterialTheme.colorScheme.primary
                    heading = MaterialTheme.typography.headlineMedium
                }
            }
        }
        compose.runOnIdle {
            assertEquals(CpaBlack, background)
            assertEquals(CpaRed, primary)
            assertEquals(Oswald, heading.fontFamily)
        }
    }
}
