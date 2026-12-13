package de.cpa.verein.feature.calendar

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.core.network.GameFieldDto
import de.cpa.verein.core.network.GameRolesDto
import de.cpa.verein.core.network.PickerMemberDto
import de.cpa.verein.core.network.RoleHolderDto
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class GameRolesTest {
    @get:Rule
    val compose = createComposeRule()

    private val roles =
        GameRolesDto(
            orga = listOf(RoleHolderDto("m1", "Anna Berger")),
            aufbau = listOf(RoleHolderDto("m1", "Anna Berger"), RoleHolderDto("m2", "Max Muster")),
        )
    private val game =
        GameDto(
            "g1",
            "2026-12-14T09:00:00.000Z",
            GameFieldDto("f1", "Waldgelände", "Achleiten 10"),
            signedUpCount = 4,
            roles = roles,
            rolesEditable = true,
        )
    private val members =
        listOf(
            PickerMemberDto("m1", "Anna Berger"),
            PickerMemberDto("m2", "Max Muster"),
            PickerMemberDto("m3", "Vera Vorstand"),
        )

    private fun show(
        game: GameDto,
        saved: MutableList<Pair<GameRole, List<String>>> = mutableListOf(),
        loads: MutableList<Unit> = mutableListOf(),
    ) = compose.setContent {
        CpaVereinTheme {
            GameDetailContent(
                LoadUiState(data = game, loading = false),
                onBack = {},
                onRetry = {},
                roles =
                    RolesUi(
                        state = RolesUiState(members = members),
                        onLoadMembers = { loads += Unit },
                        onSave = { role, ids, done ->
                            saved += role to ids
                            done()
                        },
                        onClearError = {},
                    ),
            )
        }
    }

    private fun scrollToRoles() = compose.onNodeWithTag("game_detail").performScrollToNode(hasTestTag("roles_tile"))

    @Test
    fun showsNamesPerJobOrStillOpen() {
        show(game)
        scrollToRoles()
        compose.onNodeWithTag("roles_names_orga", useUnmergedTree = true).assertTextEquals("Anna Berger")
        compose.onNodeWithTag("roles_names_leitung", useUnmergedTree = true).assertTextEquals("Noch offen")
        compose
            .onNodeWithTag("roles_names_aufbau", useUnmergedTree = true)
            .assertTextEquals("Anna Berger, Max Muster")
    }

    @Test
    fun memberPicksSeveralPeopleForAJob() {
        val saved = mutableListOf<Pair<GameRole, List<String>>>()
        val loads = mutableListOf<Unit>()
        show(game, saved, loads)
        scrollToRoles()
        compose.onNodeWithTag("roles_row_leitung", useUnmergedTree = true).performClick()
        assertEquals(1, loads.size)
        compose.onNodeWithText("Leitung: wer übernimmt?").assertIsDisplayed()
        compose.onNodeWithTag("roles_pick_m2").performClick()
        compose.onNodeWithTag("roles_pick_m3").performClick()
        compose.onNodeWithTag("roles_save").performClick()
        assertEquals(listOf(GameRole.LEITUNG to listOf("m2", "m3")), saved)
        compose.onNodeWithTag("roles_save").assertDoesNotExist()
    }

    @Test
    fun untickingRemovesSomeone() {
        val saved = mutableListOf<Pair<GameRole, List<String>>>()
        show(game, saved)
        scrollToRoles()
        compose.onNodeWithTag("roles_row_aufbau", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("roles_pick_m1").performClick()
        compose.onNodeWithTag("roles_save").performClick()
        assertEquals(listOf(GameRole.AUFBAU to listOf("m2")), saved)
    }

    @Test
    fun closedGameDayCannotBeEdited() {
        show(game.copy(rolesEditable = false))
        scrollToRoles()
        compose.onNodeWithText("Spieltag abgeschlossen, keine Änderungen mehr").assertIsDisplayed()
        compose.onNodeWithTag("roles_row_orga", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("roles_save").assertDoesNotExist()
    }
}
