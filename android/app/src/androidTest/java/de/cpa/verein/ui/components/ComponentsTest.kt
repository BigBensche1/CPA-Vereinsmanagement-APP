package de.cpa.verein.ui.components

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.assertTopPositionInRootIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import de.cpa.verein.R
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ComponentsTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun dimmedTile_showsComingSoonAndCannotBeOpened() {
        compose.setContent {
            CpaVereinTheme { Tile("Spielkalender", R.drawable.ic_arrow_back, onClick = null) }
        }
        compose.onNodeWithText("SPIELKALENDER").assertIsDisplayed()
        compose.onNodeWithText("Bald verfügbar").assertIsDisplayed()
        compose.onNodeWithText("Bald verfügbar").assertIsNotEnabled()
    }

    @Test
    fun enabledTile_opensOnTap() {
        var clicks = 0
        compose.setContent {
            CpaVereinTheme { Tile("Mitglieder", R.drawable.ic_arrow_back, onClick = { clicks++ }) }
        }
        compose
            .onNodeWithText("MITGLIEDER")
            .assertIsEnabled()
            .assertHasClickAction()
            .performClick()
        assertEquals(1, clicks)
        compose.onNodeWithText("Bald verfügbar").assertDoesNotExist()
    }

    @Test
    fun tokenChip_showsBalanceAndOpensOverview() {
        var opened = false
        compose.setContent { CpaVereinTheme { TokenChip(balance = 25, onClick = { opened = true }) } }
        compose.onNodeWithContentDescription("CPA Tokens: 25").assertIsDisplayed().performClick()
        assertTrue(opened)
    }

    @Test
    fun scaffold_showsUppercaseTitleBackAndTokenChip() {
        var back = false
        compose.setContent {
            CpaVereinTheme {
                CpaScaffold(title = "Mein Profil", tokens = TokenChipState(0, null), onBack = { back = true }) {}
            }
        }
        compose.onNodeWithText("MEIN PROFIL").assertIsDisplayed()
        compose.onNodeWithContentDescription("CPA Tokens: 0").assertIsDisplayed()
        compose.onNodeWithContentDescription("Zurück").performClick()
        assertTrue(back)
    }

    @Test
    fun tileGrid_uses8dpGapsAnd16dpPadding() {
        compose.setContent {
            CpaVereinTheme {
                TileGrid(Modifier.width(300.dp)) {
                    items(
                        4,
                    ) { i -> Tile("T$i", R.drawable.ic_arrow_back, onClick = {}, modifier = Modifier.testTag("t$i")) }
                }
            }
        }
        // 300 wide (fits the 320 dp CI emulator) - 2 * 16 padding - 8 gap = 260 → two 130 dp tiles.
        compose.onNodeWithTag("t0").assertLeftPositionInRootIsEqualTo(16.dp).assertTopPositionInRootIsEqualTo(16.dp)
        compose.onNodeWithTag("t1").assertLeftPositionInRootIsEqualTo(154.dp)
        compose.onNodeWithTag("t2").assertTopPositionInRootIsEqualTo(154.dp).assertHeightIsEqualTo(130.dp)
    }

    @Test
    fun errorState_offersRetry() {
        var retried = false
        compose.setContent { CpaVereinTheme { ErrorState("Keine Verbindung", onRetry = { retried = true }) } }
        compose.onNodeWithText("Erneut versuchen").performClick()
        assertTrue(retried)
    }

    @Test
    fun actionMenu_runsPlainActionsAndConfirmsDestructiveOnes() {
        val calls = mutableListOf<String>()
        compose.setContent {
            CpaVereinTheme {
                CpaActionMenu(
                    listOf(
                        CpaAction("Rollen", "a_roles") { calls += "roles" },
                        CpaAction(
                            "Deaktivieren",
                            "a_deactivate",
                            destructive = true,
                            confirm =
                                CpaConfirm(
                                    "Deaktivieren?",
                                    "Anna kann sich nicht mehr anmelden.",
                                    "Deaktivieren",
                                ),
                        ) { calls += "deactivate" },
                    ),
                )
            }
        }
        compose.onNodeWithContentDescription("Aktionen").performClick()
        compose.onNodeWithTag("a_roles").performClick()
        assertEquals(listOf("roles"), calls)

        compose.onNodeWithContentDescription("Aktionen").performClick()
        compose.onNodeWithTag("a_deactivate").performClick()
        compose.onNodeWithText("Anna kann sich nicht mehr anmelden.").assertIsDisplayed()
        compose.onNodeWithTag("a_deactivate_dismiss").performClick()
        assertEquals(listOf("roles"), calls)

        compose.onNodeWithContentDescription("Aktionen").performClick()
        compose.onNodeWithTag("a_deactivate").performClick()
        compose.onNodeWithTag("a_deactivate_confirm").performClick()
        assertEquals(listOf("roles", "deactivate"), calls)
    }

    @Test
    fun loadingState_isAnnouncedForScreenReaders() {
        compose.setContent { CpaVereinTheme { LoadingState() } }
        compose.onNodeWithContentDescription("Wird geladen").assertExists()
    }

    @Test
    fun scaffold_showsAMessageOnceAsSnackbar() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CpaVereinTheme { CpaScaffold(title = "Test", tokens = null, message = "Gespeichert") {} }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Gespeichert").assertExists()
    }
}
