package de.cpa.verein.feature.time

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import de.cpa.verein.core.network.ActivityDto
import de.cpa.verein.ui.components.assertLastItemAboveFab
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ActivitiesScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val activities =
        listOf(
            ActivityDto(
                "p",
                "Platzpflege",
                noteRequired = false,
                active = true,
                sortOrder = 1,
                inUse = true,
                pointsMode = "PER_HOUR",
                pointsMilli = 100,
            ),
            // Two items only: the CI emulator is small and a LazyColumn doesn't compose off-screen rows.
            ActivityDto("g", "Grillen", noteRequired = true, active = false, sortOrder = 2, inUse = false),
        )

    private val calls = mutableListOf<String>()

    private fun show() =
        compose.setContent {
            CpaVereinTheme {
                ActivitiesContent(
                    state = ActivitiesUiState(activities, recruitPointsMilli = 5000, loading = false),
                    onBack = {},
                    onAdd = { f ->
                        calls += "add ${f.name} ${f.noteRequired} ${f.mode} ${f.points} ${f.minHours}"
                        true
                    },
                    onEdit = { a, f ->
                        calls += "edit ${a.id} ${f.name} ${f.noteRequired} ${f.mode} ${f.points}"
                        true
                    },
                    onSetRecruitPoints = {
                        calls += "recruit $it"
                        true
                    },
                    onSetActive = { a, active -> calls += "active ${a.id} $active" },
                    onMove = { a, offset -> calls += "move ${a.id} $offset" },
                    onDelete = { calls += "delete ${it.id}" },
                )
            }
        }

    @Test
    fun showsStatusAndOffersDeleteOnlyForUnusedActivities() {
        show()
        compose.onNodeWithText("Keine Punkte · Notiz Pflicht · deaktiviert").assertIsDisplayed()
        compose.onNodeWithText("0,1 Punkte pro Std").assertIsDisplayed()
        compose.onNodeWithTag("activity_actions_Grillen").performClick()
        compose.onNodeWithTag("activity_delete_Grillen").performClick()
        compose.onNodeWithText("„Grillen“ löschen?").assertIsDisplayed()
        compose.onNodeWithTag("activity_delete_Grillen_confirm").performClick()
        assertEquals(listOf("delete g"), calls)
        compose.onNodeWithTag("activity_actions_Platzpflege").performClick()
        compose.onNodeWithTag("activity_delete_Platzpflege").assertDoesNotExist()
    }

    @Test
    fun movesAndTogglesActivities() {
        show()
        compose.onNodeWithTag("activity_up_Platzpflege").assertIsNotEnabled()
        compose.onNodeWithTag("activity_down_Platzpflege").performClick()
        // Grillen is inactive: Aktivieren runs at once.
        compose.onNodeWithTag("activity_actions_Grillen").performClick()
        compose.onNodeWithTag("activity_toggle_Grillen").performClick()
        // Platzpflege is active: Deaktivieren asks first.
        compose.onNodeWithTag("activity_actions_Platzpflege").performClick()
        compose.onNodeWithTag("activity_toggle_Platzpflege").performClick()
        compose.onNodeWithTag("activity_toggle_Platzpflege_confirm").performClick()
        assertEquals(listOf("move p 1", "active g true", "active p false"), calls)
    }

    @Test
    fun tappingATileOpensTheEditDialog() {
        show()
        compose.onNodeWithTag("activity_Platzpflege").performClick()
        compose.onNodeWithTag("activity_save").performClick()
        assertEquals(listOf("edit p Platzpflege false PER_HOUR 0,1"), calls)
    }

    @Test
    fun lastActivityStaysAboveTheButton() {
        val many =
            (1..12).map {
                ActivityDto(
                    "a$it",
                    "Tätigkeit $it",
                    noteRequired = false,
                    active = true,
                    sortOrder = it,
                )
            }
        compose.setContent {
            CpaVereinTheme {
                ActivitiesContent(
                    state = ActivitiesUiState(many, loading = false),
                    onBack = {},
                    onAdd = { true },
                    onEdit = { _, _ -> true },
                    onSetActive = { _, _ -> },
                    onMove = { _, _ -> },
                    onDelete = {},
                )
            }
        }
        // Index 0 is the hint text (no recruiting tile without settings).
        compose.assertLastItemAboveFab("activities_list", many.size, "activity_Tätigkeit 12", "activities_add")
    }

    @Test
    fun addsANewActivityWithRequiredNote() {
        show()
        compose.onNodeWithTag("activities_add").performClick()
        compose.onNodeWithTag("activity_name").performTextInput("Grillen und Feiern")
        compose.onNodeWithTag("activity_note_required").performClick()
        compose.onNodeWithTag("activity_save").performClick()
        assertEquals(listOf("add Grillen und Feiern true NONE  "), calls)
    }

    @Test
    fun setsUpFlatPointsWithAMinimumDuration() {
        show()
        compose.onNodeWithTag("activities_add").performClick()
        compose.onNodeWithTag("activity_name").performTextInput("Spieltag")
        compose.onNodeWithTag("activity_min_hours").assertDoesNotExist()
        compose.onNodeWithTag("activity_mode_FLAT").performClick()
        compose.onNodeWithTag("activity_points").performTextInput("1")
        compose.onNodeWithTag("activity_min_hours").performTextInput("3")
        compose.onNodeWithTag("activity_save").performClick()
        assertEquals(listOf("add Spieltag false FLAT 1 3"), calls)
    }

    @Test
    fun editsTheRecruitingPoints() {
        show()
        compose.onNodeWithText("5 Punkte").assertIsDisplayed()
        compose.onNodeWithTag("activities_recruit").performClick()
        compose.onNodeWithTag("recruit_points").performTextClearance()
        compose.onNodeWithTag("recruit_points").performTextInput("3")
        compose.onNodeWithTag("recruit_save").performClick()
        assertEquals(listOf("recruit 3"), calls)
    }
}
