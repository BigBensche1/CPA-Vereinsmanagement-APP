package de.cpa.verein.feature.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeTilesTest {
    // Mirrors backend/src/permissions.ts (ROLE_PERMISSIONS).
    private val mitglied =
        setOf(
            "profile.own",
            "time.own.read",
            "time.own.write",
            "tokens.own.read",
            "calendar.read",
            "calendar.help",
            "announcements.read",
            "helpbox.submit",
            "inventory.read",
            "inventory.reserve",
        )
    private val gast = setOf("profile.own", "calendar.read", "inventory.reserve", "announcements.read")
    private val kassenwart = mitglied + setOf("finance.read", "finance.write")
    private val vorstand =
        mitglied +
            setOf(
                "time.all.read",
                "calendar.write",
                "announcements.write",
                "helpbox.review",
                "finance.read",
                "inventory.write",
                "members.manage",
                "dashboard.view",
            )

    private fun ids(permissions: Set<String>) = visibleTiles(permissions).map { it.id }

    @Test
    fun mitgliedSeesSixTiles() {
        assertEquals(listOf("calendar", "announcements", "time", "inventory", "profile", "helpbox"), ids(mitglied))
    }

    @Test
    fun kassenwartAlsoSeesFinance() {
        assertEquals(
            listOf("calendar", "announcements", "time", "inventory", "finance", "profile", "helpbox"),
            ids(kassenwart),
        )
    }

    @Test
    fun vorstandSeesAllNine() {
        assertEquals(HOME_TILES.map { it.id } - "my_gear", ids(vorstand))
        assertEquals(9, ids(vorstand).size)
    }

    @Test
    fun gastSeesGamesInformationenOwnGearAndProfileOnly() {
        assertEquals(listOf("calendar", "announcements", "my_gear", "profile"), ids(gast))
    }

    @Test
    fun workingTilesComeBeforeComingSoonForEveryRole() {
        for (permissions in listOf(mitglied, kassenwart, vorstand, gast)) {
            val tiles = visibleTiles(permissions)
            val firstSoon = tiles.indexOfFirst { it.destination == null }
            if (firstSoon < 0) continue // guests see no "coming soon" tiles
            assertTrue(tiles.drop(firstSoon).all { it.destination == null })
        }
    }

    @Test
    fun allRolesTogetherSeeEveryTileOnce() {
        // "Meine Reservierungen" is only a tile for those without the Bestand (guests).
        assertEquals(HOME_TILES.map { it.id } - "my_gear", ids(mitglied + kassenwart + vorstand))
    }

    @Test
    fun noPermissionsNoTiles() {
        assertEquals(emptyList<String>(), ids(emptySet()))
    }

    @Test
    fun onlyBuiltModulesCanBeOpened() {
        assertEquals(
            listOf(
                "calendar",
                "announcements",
                "time",
                "inventory",
                "my_gear",
                "finance",
                "members",
                "profile",
                "dashboard",
            ),
            HOME_TILES.filter { it.destination != null }.map { it.id },
        )
    }
}
