package de.cpa.verein.feature.calendar

import de.cpa.verein.R
import de.cpa.verein.core.network.GameRolesDto
import de.cpa.verein.core.network.RoleHolderDto
import org.junit.Assert.assertEquals
import org.junit.Test

class GameRolesFormatTest {
    private val anna = RoleHolderDto("m1", "Anna")

    @Test
    fun readsHoldersPerJob() {
        val roles = GameRolesDto(orga = listOf(anna), aufbau = listOf(anna, anna.copy(memberId = "m2")))
        assertEquals(listOf(anna), roles.holders(GameRole.ORGA))
        assertEquals(emptyList<RoleHolderDto>(), roles.holders(GameRole.LEITUNG))
        assertEquals(2, roles.holders(GameRole.AUFBAU).size)
    }

    @Test
    fun mapsServerErrors() {
        assertEquals(R.string.roles_error_closed, rolesError("GAME_DAY_CLOSED"))
        assertEquals(R.string.roles_error_members, rolesError("INVALID_MEMBERS"))
        assertEquals(R.string.error_offline, rolesError("OFFLINE"))
    }

    @Test
    fun usesTheApiKeys() {
        assertEquals(listOf("orga", "leitung", "aufbau"), GameRole.entries.map { it.key })
    }
}
