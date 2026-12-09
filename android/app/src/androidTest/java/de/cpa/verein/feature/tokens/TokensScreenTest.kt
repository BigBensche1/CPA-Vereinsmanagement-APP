package de.cpa.verein.feature.tokens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import de.cpa.verein.core.network.MeResponse
import de.cpa.verein.feature.home.HomeContent
import de.cpa.verein.ui.components.TokenChipState
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TokensScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun homeShowsBalanceChipThatOpensTokens() {
        var opened = false
        val me = MeResponse("1", "a@cpa.example", "Anna", listOf("MITGLIED"), listOf("profile.own"), tokenBalance = 15)
        compose.setContent {
            CpaVereinTheme { HomeContent(me, onOpen = {}, tokens = TokenChipState(me.tokenBalance) { opened = true }) }
        }
        compose.onNodeWithContentDescription("CPA Tokens: 15").assertIsDisplayed().performClick()
        assertTrue(opened)
    }

    @Test
    fun tokenScreenShowsBalanceAndGoesBack() {
        var back = false
        compose.setContent { CpaVereinTheme { TokensContent(balance = 15, onBack = { back = true }) } }
        compose.onNodeWithTag("tokens_balance").assertTextEquals("15")
        compose.onNodeWithContentDescription("Zurück").performClick()
        assertTrue(back)
    }
}
