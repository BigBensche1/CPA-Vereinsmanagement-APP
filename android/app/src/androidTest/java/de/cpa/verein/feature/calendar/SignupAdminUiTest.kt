package de.cpa.verein.feature.calendar

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.core.network.GameFieldDto
import de.cpa.verein.core.network.MemberDto
import de.cpa.verein.core.network.SignupDto
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SignupAdminUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val game =
        GameDto(
            id = "g1",
            startsAt = "2026-12-12T09:00:00.000Z",
            field = GameFieldDto("f1", "Waldgelände", "Achleiten 10, 4381 St. Nikola"),
            signedUpCount = 4,
            maxPlayers = 24,
            signups = listOf(SignupDto("m1", "Anna Berger", 0), SignupDto("m2", "Bernd Huber", 2)),
        )
    private val members =
        listOf(
            MemberDto("m1", "a@example.org", "Anna Berger", "active", listOf("mitglied")),
            MemberDto("m3", "c@example.org", "Carla Moser", "active", listOf("mitglied")),
        )

    private val calls = mutableListOf<String>()
    private val admin =
        SignupAdmin(
            members = members,
            onLoadMembers = { calls += "load" },
            onSignUp = { memberId, guests, done ->
                calls += "signup $memberId $guests"
                done()
            },
            onRemove = { calls += "remove $it" },
        )

    private fun show(admin: SignupAdmin?) =
        compose.setContent {
            CpaVereinTheme {
                GameDetailContent(
                    LoadUiState(data = game, loading = false),
                    onBack = {},
                    onRetry = {},
                    onSignUp = { _, _ -> },
                    admin = admin,
                )
            }
        }

    private fun scrollTo(tag: String) = compose.onNodeWithTag("game_detail").performScrollToNode(hasTestTag(tag))

    @Test
    fun mitgliedSeesNoNames() {
        show(admin = null)
        compose.onNodeWithTag("signups_header").assertDoesNotExist()
        compose.onNodeWithText("Bernd Huber").assertDoesNotExist()
    }

    @Test
    fun vorstandSeesNamesAndChangesGuests() {
        show(admin)
        scrollTo("signups_header")
        compose.onNodeWithText("2 Mitglieder · 2 Gäste · 4 gesamt").assertIsDisplayed()
        scrollTo("signup_m2")
        compose.onNodeWithText("+2 Gäste").assertIsDisplayed()
        compose.onNodeWithTag("signup_edit_m2", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Wie viele Gäste bringt Bernd Huber mit?").assertIsDisplayed()
        compose.onNodeWithTag("signup_guests_plus").performClick()
        compose.onNodeWithTag("signup_confirm").performClick()
        assertEquals(listOf("signup m2 3"), calls)
        compose.onNodeWithTag("signup_confirm").assertDoesNotExist()
    }

    @Test
    fun vorstandSignsUpAMember() {
        show(admin)
        scrollTo("signups_header")
        compose.onNodeWithTag("signups_add_member", useUnmergedTree = true).performClick()
        // Anna is signed up already, so only Carla is offered.
        compose.onNodeWithTag("member_pick_m1").assertDoesNotExist()
        compose.onNodeWithTag("member_pick_m3").performClick()
        compose.onNodeWithTag("signup_confirm").performClick()
        assertEquals(listOf("load", "signup m3 0"), calls)
    }

    @Test
    fun vorstandRemovesASignup() {
        show(admin)
        scrollTo("signup_m1")
        compose.onNodeWithTag("signup_remove_m1", useUnmergedTree = true).performClick()
        compose
            .onNodeWithText(
                "Anna Berger vom Spiel abmelden? Gäste und Reservierungen werden mit storniert.",
            ).assertIsDisplayed()
        compose.onNodeWithTag("signup_leave_confirm").performClick()
        assertEquals(listOf("remove m1"), calls)
    }
}
