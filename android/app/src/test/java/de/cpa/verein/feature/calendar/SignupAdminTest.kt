package de.cpa.verein.feature.calendar

import de.cpa.verein.core.network.GameDto
import de.cpa.verein.core.network.GameFieldDto
import de.cpa.verein.core.network.MemberDto
import de.cpa.verein.core.network.SignupDto
import org.junit.Assert.assertEquals
import org.junit.Test

class SignupAdminTest {
    private fun member(
        id: String,
        name: String,
        status: String = "active",
    ) = MemberDto(id, "$id@example.org", name, status, listOf("mitglied"))

    @Test
    fun `picker offers active members not signed up yet, A to Z`() {
        val members =
            listOf(
                member("m1", "bernd"),
                member("m2", "Anna"),
                member("m3", "Carla", status = "deactivated"),
                member("m4", "Dora", status = "invited"),
                member("m5", "Emil"),
            )
        val signups = listOf(SignupDto("m5", "Emil", 0))
        assertEquals(listOf("m2", "m1"), pickableMembers(members, signups).map { it.id })
    }

    @Test
    fun `guests for another member free that member's own places first`() {
        val game =
            GameDto(
                id = "g1",
                startsAt = "2026-12-12T09:00:00.000Z",
                field = GameFieldDto("f1", "Wald", "Achleiten 10"),
                signedUpCount = 10,
                maxPlayers = 12,
            )
        // A new member: 2 places left → themself + 1 guest.
        assertEquals(1, maxGuestsFor(game, null))
        // A member already there with 3 guests frees 4 places: 6 places → 5 guests.
        assertEquals(5, maxGuestsFor(game, 3))
    }
}
