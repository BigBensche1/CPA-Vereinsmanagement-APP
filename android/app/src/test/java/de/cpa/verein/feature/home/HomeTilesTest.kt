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
            "announcements.read",
            "helpbox.submit",
            "inventory.read",
        )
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
        assertEquals(listOf("calendar", "time", "inventory", "profile", "announcements", "helpbox"), ids(mitglied))
    }

    @Test
    fun kassenwartAlsoSeesFinance() {
        assertEquals(
            listOf("calendar", "time", "inventory", "finance", "profile", "announcements", "helpbox"),
            ids(kassenwart),
        )
    }

    @Test
    fun vorstandSeesAllNine() {
        assertEquals(HOME_TILES.map { it.id }, ids(vorstand))
        assertEquals(9, ids(vorstand).size)
    }

    @Test
    fun workingTilesComeBeforeComingSoonForEveryRole() {
        for (permissions in listOf(mitglied, kassenwart, vorstand)) {
            val tiles = visibleTiles(permissions)
            val firstSoon = tiles.indexOfFirst { it.destination == null }
            assertTrue(tiles.drop(firstSoon).all { it.destination == null })
        }
    }

    @Test
    fun allRolesTogetherSeeEveryTileOnce() {
        assertEquals(HOME_TILES.map { it.id }, ids(mitglied + kassenwart + vorstand))
    }

    @Test
    fun noPermissionsNoTiles() {
        assertEquals(emptyList<String>(), ids(emptySet()))
    }

    @Test
    fun onlyBuiltModulesCanBeOpened() {
        assertEquals(
            listOf("calendar", "time", "inventory", "finance", "members", "profile"),
            HOME_TILES.filter { it.destination != null }.map { it.id },
        )
    }
}
