package de.cpa.verein.feature.tokens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import de.cpa.verein.core.network.MemberTokensDto
import de.cpa.verein.core.network.TokenBalancesDto
import de.cpa.verein.core.network.TokenOverviewDto
import de.cpa.verein.core.network.TokenTotalsDto
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TokenOverviewTest {
    @get:Rule
    val compose = createComposeRule()

    private val mine = TokenOverviewDto(1, 0, 0, 1, emptyList(), 180, 10.0, emptyList())

    @Test
    fun overviewTileOnlyWithPermission() {
        var opened = false
        compose.setContent {
            CpaVereinTheme {
                TokensContent(TokensUiState(data = mine, loading = false), {}, {}, onOpenOverview = { opened = true })
            }
        }
        compose.onNodeWithTag("tokens_open_overview").performClick()
        assertTrue(opened)
    }

    @Test
    fun mitgliedHasNoOverviewTile() {
        compose.setContent { CpaVereinTheme { TokensContent(TokensUiState(data = mine, loading = false), {}, {}) } }
        compose.onNodeWithTag("tokens_open_overview").assertDoesNotExist()
    }

    @Test
    fun overviewShowsTotalsAndOpensMember() {
        val anna = MemberTokensDto("1", "Anna", "active", 3, 1, 0, 2)
        var opened: MemberTokensDto? = null
        compose.setContent {
            CpaVereinTheme {
                TokenOverviewContent(
                    LoadUiState(data = TokenBalancesDto(TokenTotalsDto(3, 1, 2), listOf(anna)), loading = false),
                    onBack = {},
                    onRetry = {},
                    onOpenMember = { opened = it },
                )
            }
        }
        compose.onNodeWithTag("tokens_total_balance").assertTextEquals("2")
        compose.onNodeWithTag("tokens_member_1").assertIsDisplayed().performClick()
        assertEquals(anna, opened)
    }

    @Test
    fun memberDetailWithoutHoursShowsNoMonths() {
        // What the Kassenwart gets: tokens, but no hours.
        val forKasse = TokenOverviewDto(earned = 2, spent = 0, adjustments = 0, balance = 2, bookings = emptyList())
        compose.setContent {
            CpaVereinTheme { MemberTokensContent("Anna", TokensUiState(data = forKasse, loading = false), {}, {}) }
        }
        compose.onNodeWithTag("tokens_balance").assertTextEquals("2")
        compose.onNodeWithTag("tokens_next").assertDoesNotExist()
    }
}
