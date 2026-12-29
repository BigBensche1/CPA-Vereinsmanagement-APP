package de.cpa.verein.feature.members

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.cpa.verein.R
import de.cpa.verein.core.network.GuestCodeDto
import de.cpa.verein.core.network.MeResponse
import de.cpa.verein.core.network.MemberDto
import de.cpa.verein.feature.home.HomeContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MembersScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private fun me(vararg roles: String) =
        MeResponse(
            "1",
            "x@cpa.example",
            "X",
            listOf("MITGLIED") + roles,
            if ("VORSTAND" in roles) listOf("profile.own", "members.manage") else listOf("profile.own"),
        )

    @Test
    fun home_hidesMemberManagementForKassenwart() {
        compose.setContent { HomeContent(me = me("KASSENWART"), onOpen = {}) }
        compose.onNodeWithTag("tile_members").assertDoesNotExist()
    }

    @Test
    fun home_showsMemberManagementForVorstand() {
        compose.setContent { HomeContent(me = me("VORSTAND"), onOpen = {}) }
        compose.onNodeWithTag("tile_members").assertIsDisplayed()
    }

    @Test
    fun members_listShowsRolesAndStatus_andInviteSendsInput() {
        val invites = mutableListOf<Triple<String, String, Set<String>>>()
        val anna = MemberDto("1", "anna@cpa.example", "Anna", "invited", listOf("MITGLIED", "KASSENWART"))
        compose.setContent {
            MembersContent(
                state = MembersUiState(members = listOf(anna), loading = false),
                onBack = {},
                onInvite = { e, n, r, _ ->
                    invites += Triple(e, n, r)
                    true
                },
                onSetRoles = { _, _ -> },
                onSetActive = { _, _ -> },
                onResetCode = {},
                onDismissCode = {},
            )
        }
        compose.onNodeWithText("Mitglied, Kassenwart · eingeladen").assertIsDisplayed()
        compose.onNodeWithTag("members_invite").performClick()
        compose.onNodeWithTag("invite_name").performTextInput("Bob")
        compose.onNodeWithTag("invite_email").performTextInput("bob@cpa.example")
        compose.onNodeWithTag("role_VORSTAND").performClick()
        compose.onNodeWithTag("invite_submit").performClick()
        assertEquals(listOf(Triple("bob@cpa.example", "Bob", setOf("VORSTAND"))), invites)
    }

    @Test
    fun members_guestsAreLabelledFiltered_andGastIsInvitedAlone() {
        val invites = mutableListOf<Set<String>>()
        val anna = MemberDto("1", "anna@cpa.example", "Anna", "active", listOf("MITGLIED"))
        val gina = MemberDto("2", "gina@example.org", "Gina", "active", listOf("GAST"))
        compose.setContent {
            MembersContent(
                state = MembersUiState(members = listOf(anna, gina), loading = false),
                onBack = {},
                onInvite = { _, _, r, recruiter ->
                    assertEquals(null, recruiter)
                    invites += r
                    true
                },
                onSetRoles = { _, _ -> },
                onSetActive = { _, _ -> },
                onResetCode = {},
                onDismissCode = {},
            )
        }
        compose.onNodeWithText("Gast · aktiv").assertIsDisplayed()
        compose.onNodeWithTag("members_filter_guests").performClick()
        compose.onNodeWithTag("member_anna@cpa.example").assertDoesNotExist()
        compose.onNodeWithTag("member_gina@example.org").assertIsDisplayed()
        compose.onNodeWithTag("members_filter_members").performClick()
        compose.onNodeWithTag("member_gina@example.org").assertDoesNotExist()

        compose.onNodeWithTag("members_invite").performClick()
        compose.onNodeWithTag("invite_name").performTextInput("Gerd")
        compose.onNodeWithTag("invite_email").performTextInput("gerd@example.org")
        compose.onNodeWithTag("role_VORSTAND").performClick()
        compose.onNodeWithTag("recruiter_picker").assertExists()
        compose.onNodeWithTag("role_GAST").performClick()
        compose.onNodeWithTag("recruiter_picker").assertDoesNotExist()
        compose.onNodeWithTag("invite_submit").performClick()
        assertEquals(listOf(setOf("GAST")), invites)
    }

    @Test
    fun members_guestCodesShowUseAndCreate() {
        val created = mutableListOf<Pair<Int, Int>>()
        val code = GuestCodeDto("c1", maxUses = 20, usedCount = 3, expiresAt = "2027-01-31T10:00:00Z", active = true)
        compose.setContent {
            MembersContent(
                state = MembersUiState(loading = false, guestCodes = listOf(code)),
                onBack = {},
                onInvite = { _, _, _, _ -> true },
                onSetRoles = { _, _ -> },
                onSetActive = { _, _ -> },
                onResetCode = {},
                onDismissCode = {},
                guestCodes =
                    GuestCodeActions(
                        onOpen = {},
                        onCreate = { u, d ->
                            created += u to d
                            true
                        },
                        onRevoke = {},
                        onDismissNew = {},
                        onClose = {},
                    ),
            )
        }
        compose.onNodeWithTag("members_menu").performClick()
        compose.onNodeWithTag("members_guest_codes").performClick()
        compose.onNodeWithText("3 von 20 benutzt").assertIsDisplayed()
        compose.onNodeWithTag("guest_codes_create").performClick()
        assertEquals(listOf(20 to 30), created)
    }

    @Test
    fun members_vorstandSeesTokenBalanceAndOpensTokens() {
        val opened = mutableListOf<String>()
        val anna = MemberDto("1", "anna@cpa.example", "Anna", "active", listOf("MITGLIED"))
        compose.setContent {
            MembersContent(
                state = MembersUiState(members = listOf(anna), loading = false, tokenBalances = mapOf("1" to 7)),
                onBack = {},
                onInvite = { _, _, _, _ -> true },
                onSetRoles = { _, _ -> },
                onSetActive = { _, _ -> },
                onResetCode = {},
                onDismissCode = {},
                onOpenTokens = { opened += it.id },
            )
        }
        compose.onNodeWithTag("member_tokens_1", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("CPA Tokens: 7", useUnmergedTree = true).performClick()
        assertEquals(listOf("1"), opened)
    }

    @Test
    fun members_tileStaysCompact_andDeactivateAsksFirst() {
        val active = mutableListOf<Pair<String, Boolean>>()
        val resets = mutableListOf<String>()
        val anna =
            MemberDto("1", "anna.mustermann@cpa.example", "Anna Mustermann", "active", listOf("MITGLIED", "VORSTAND"))
        compose.setContent {
            MembersContent(
                state = MembersUiState(members = listOf(anna), loading = false, tokenBalances = mapOf("1" to 125)),
                onBack = {},
                onInvite = { _, _, _, _ -> true },
                onSetRoles = { _, _ -> },
                onSetActive = { m, a -> active += m.id to a },
                onResetCode = { resets += it.id },
                onDismissCode = {},
                onOpenTokens = {},
            )
        }
        val tile = compose.onNodeWithTag("member_anna.mustermann@cpa.example").getUnclippedBoundsInRoot()
        assertTrue("tile is ${tile.height} high", tile.height <= 120.dp)

        compose.onNodeWithTag("member_actions_1").performClick()
        compose.onNodeWithTag("member_reset_code").performClick()
        assertEquals(listOf("1"), resets)

        compose.onNodeWithTag("member_actions_1").performClick()
        compose.onNodeWithTag("member_deactivate").performClick()
        compose.onNodeWithText("Mitglied deaktivieren?").assertIsDisplayed()
        compose.onNodeWithTag("member_deactivate_dismiss").performClick()
        assertEquals(emptyList<Pair<String, Boolean>>(), active)

        compose.onNodeWithTag("member_actions_1").performClick()
        compose.onNodeWithTag("member_deactivate").performClick()
        compose.onNodeWithTag("member_deactivate_confirm").performClick()
        assertEquals(listOf("1" to false), active)
    }

    @Test
    fun members_deactivatedMemberCanBeActivatedAgain() {
        val active = mutableListOf<Pair<String, Boolean>>()
        val bob = MemberDto("2", "bob@cpa.example", "Bob", "deactivated", listOf("MITGLIED"))
        compose.setContent {
            MembersContent(
                state = MembersUiState(members = listOf(bob), loading = false),
                onBack = {},
                onInvite = { _, _, _, _ -> true },
                onSetRoles = { _, _ -> },
                onSetActive = { m, a -> active += m.id to a },
                onResetCode = {},
                onDismissCode = {},
            )
        }
        compose.onNodeWithTag("member_actions_2").performClick()
        compose.onNodeWithTag("member_reset_code").assertDoesNotExist()
        compose.onNodeWithTag("member_activate").performClick()
        assertEquals(listOf("2" to true), active)
    }

    @Test
    fun members_showsActionErrorsAsSnackbar() {
        var dismissed = false
        compose.setContent {
            MembersContent(
                state = MembersUiState(loading = false, error = R.string.members_error_last_vorstand),
                onBack = {},
                onInvite = { _, _, _, _ -> true },
                onSetRoles = { _, _ -> },
                onSetActive = { _, _ -> },
                onResetCode = {},
                onDismissCode = {},
                onDismissError = { dismissed = true },
            )
        }
        compose.onNodeWithText("Der Verein braucht", substring = true).assertIsDisplayed()
        compose.waitUntil(10_000) { dismissed }
    }

    @Test
    fun members_showsTheCodeOnce() {
        compose.setContent {
            MembersContent(
                state = MembersUiState(loading = false, shownCode = ShownCode("Bob", "ABCD2345", isReset = false)),
                onBack = {},
                onInvite = { _, _, _, _ -> true },
                onSetRoles = { _, _ -> },
                onSetActive = { _, _ -> },
                onResetCode = {},
                onDismissCode = {},
            )
        }
        compose.onNodeWithTag("shown_code").assertTextEquals("ABCD2345")
        compose.onNodeWithText("Einladung für Bob").assertIsDisplayed()
    }

    @Test
    fun members_recruiterIsPickedOnInvite_shownAndChangeable() {
        val invites = mutableListOf<String?>()
        val changes = mutableListOf<Pair<String, String?>>()
        val anna = MemberDto("1", "anna@cpa.example", "Anna", "active", listOf("MITGLIED"))
        val bob = MemberDto("2", "bob@cpa.example", "Bob", "active", listOf("MITGLIED"), recruitedBy = "1")
        val gina = MemberDto("3", "gina@example.org", "Gina", "active", listOf("GAST"))
        compose.setContent {
            MembersContent(
                state = MembersUiState(members = listOf(anna, bob, gina), loading = false),
                onBack = {},
                onInvite = { _, _, _, recruiter ->
                    invites += recruiter
                    true
                },
                onSetRoles = { _, _ -> },
                onSetActive = { _, _ -> },
                onResetCode = {},
                onDismissCode = {},
                onSetRecruiter = { m, r -> changes += m.id to r },
            )
        }
        compose.onNodeWithTag("member_recruiter_2").assertTextEquals("Angeworben von Anna")
        compose.onNodeWithTag("member_recruiter_1").assertDoesNotExist()

        compose.onNodeWithTag("members_invite").performClick()
        compose.onNodeWithTag("invite_name").performTextInput("Carl")
        compose.onNodeWithTag("invite_email").performTextInput("carl@cpa.example")
        compose.onNodeWithTag("recruiter_picker").performClick()
        // Guests can't recruit.
        compose.onNodeWithTag("recruiter_3").assertDoesNotExist()
        compose.onNodeWithTag("recruiter_2").performClick()
        compose.onNodeWithText("Angeworben von: Bob").assertIsDisplayed()
        compose.onNodeWithTag("invite_submit").performClick()
        assertEquals(listOf<String?>("2"), invites)

        compose.onNodeWithTag("member_actions_2").performClick()
        compose.onNodeWithTag("member_recruiter").performClick()
        compose.onNodeWithTag("recruiter_picker").performClick()
        // Nobody recruits themselves.
        compose.onNodeWithTag("recruiter_2").assertDoesNotExist()
        compose.onNodeWithTag("recruiter_none").performClick()
        compose.onNodeWithTag("recruiter_save").performClick()
        assertEquals(listOf<Pair<String, String?>>("2" to null), changes)

        // Guests have no "Angeworben von".
        compose.onNodeWithTag("member_actions_3").performClick()
        compose.onNodeWithTag("member_recruiter").assertDoesNotExist()
    }
}
