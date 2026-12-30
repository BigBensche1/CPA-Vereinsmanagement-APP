package de.cpa.verein.feature.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import de.cpa.verein.core.network.MeResponse
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HomeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val mitglied =
        listOf(
            "profile.own",
            "time.own.read",
            "calendar.read",
            "announcements.read",
            "helpbox.submit",
            "inventory.read",
        )
    private val vorstand = mitglied + listOf("dashboard.view", "finance.read", "members.manage")

    private fun show(
        roles: List<String>,
        permissions: List<String>,
        newAnnouncements: Int = 0,
        onOpen: (HomeDestination) -> Unit = {},
    ) = compose.setContent {
        CpaVereinTheme {
            HomeContent(
                MeResponse("1", "anna@cpa.example", "Anna", roles, permissions),
                onOpen = onOpen,
                newAnnouncements = newAnnouncements,
            )
        }
    }

    private fun scrollTo(tag: String) = compose.onNodeWithTag("home_grid").performScrollToNode(hasTestTag(tag))

    @Test
    fun mitglied_seesNoVorstandOrKassenwartTiles() {
        show(listOf("MITGLIED"), mitglied)
        compose.onNodeWithText("Hallo, Anna").assertIsDisplayed()
        compose.onNodeWithTag("home_roles").assertTextContains("Rollen: Mitglied")
        compose.onNodeWithTag("tile_dashboard").assertDoesNotExist()
        compose.onNodeWithTag("tile_finance").assertDoesNotExist()
        compose.onNodeWithTag("tile_members").assertDoesNotExist()
        scrollTo("tile_profile")
        compose.onNodeWithTag("tile_profile").assertIsDisplayed()
    }

    @Test
    fun vorstand_seesComingSoonLastAndOpensMembers() {
        val opened = mutableListOf<HomeDestination>()
        show(listOf("MITGLIED", "VORSTAND"), vorstand) { opened += it }
        compose.onNodeWithTag("tile_calendar").assertIsDisplayed()
        scrollTo("tile_helpbox")
        compose.onNodeWithTag("tile_helpbox").assertIsDisplayed().assertIsNotEnabled()
        scrollTo("tile_members")
        compose.onNodeWithTag("tile_members").performClick()
        scrollTo("tile_profile")
        compose.onNodeWithTag("tile_profile").performClick()
        scrollTo("tile_dashboard")
        compose.onNodeWithTag("tile_dashboard").performClick()
        assertEquals(listOf(HomeDestination.MEMBERS, HomeDestination.PROFILE, HomeDestination.DASHBOARD), opened)
    }

    @Test
    fun mitglied_opensMeineStunden() {
        val opened = mutableListOf<HomeDestination>()
        show(listOf("MITGLIED"), mitglied) { opened += it }
        scrollTo("tile_time")
        compose.onNodeWithTag("tile_time").performClick()
        assertEquals(listOf(HomeDestination.TIME), opened)
    }

    @Test
    fun dimmedTile_doesNothingOnTap() {
        val opened = mutableListOf<HomeDestination>()
        show(listOf("MITGLIED"), mitglied) { opened += it }
        scrollTo("tile_helpbox")
        compose.onNodeWithTag("tile_helpbox").performClick()
        assertEquals(emptyList<HomeDestination>(), opened)
    }

    @Test
    fun informationenTile_showsNewCountAndOpens() {
        val opened = mutableListOf<HomeDestination>()
        show(listOf("MITGLIED"), mitglied, newAnnouncements = 3) { opened += it }
        compose.onNodeWithTag("tile_badge", useUnmergedTree = true).assertIsDisplayed().assertTextContains("3")
        compose.onNodeWithTag("tile_announcements").performClick()
        assertEquals(listOf(HomeDestination.ANNOUNCEMENTS), opened)
    }

    @Test
    fun informationenTile_noBadgeWithoutNews() {
        show(listOf("MITGLIED"), mitglied)
        compose.onNodeWithTag("tile_badge", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun mitglied_opensSpielkalender() {
        val opened = mutableListOf<HomeDestination>()
        show(listOf("MITGLIED"), mitglied) { opened += it }
        compose.onNodeWithTag("tile_calendar").performClick()
        assertEquals(listOf(HomeDestination.CALENDAR), opened)
    }

    @Test
    fun mitglied_opensBestand() {
        val opened = mutableListOf<HomeDestination>()
        show(listOf("MITGLIED"), mitglied) { opened += it }
        scrollTo("tile_inventory")
        compose.onNodeWithTag("tile_inventory").performClick()
        assertEquals(listOf(HomeDestination.INVENTORY), opened)
    }

    @Test
    fun gast_seesGamesOwnGearAndProfile() {
        val opened = mutableListOf<HomeDestination>()
        show(listOf("GAST"), listOf("profile.own", "calendar.read", "inventory.reserve")) { opened += it }
        compose.onNodeWithTag("home_roles").assertTextContains("Rollen: Gast")
        compose.onNodeWithTag("tile_time").assertDoesNotExist()
        compose.onNodeWithTag("tile_inventory").assertDoesNotExist()
        compose.onNodeWithTag("tile_my_gear").performClick()
        assertEquals(listOf(HomeDestination.MY_GEAR), opened)
    }
}
