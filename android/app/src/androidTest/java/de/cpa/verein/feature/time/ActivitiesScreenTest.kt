package de.cpa.verein.feature.time

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import de.cpa.verein.core.network.ActivityDto
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ActivitiesScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val activities =
        listOf(
            ActivityDto("p", "Platzpflege", noteRequired = false, active = true, sortOrder = 1, inUse = true),
            // Two items only: the CI emulator is small and a LazyColumn doesn't compose off-screen rows.
            ActivityDto("g", "Grillen", noteRequired = true, active = false, sortOrder = 2, inUse = false),
        )

    private val calls = mutableListOf<String>()

    private fun show() =
        compose.setContent {
            CpaVereinTheme {
                ActivitiesContent(
                    state = ActivitiesUiState(activities, loading = false),
                    onBack = {},
                    onAdd = { name, note ->
                        calls += "add $name $note"
                        true
                    },
                    onEdit = { a, name, note ->
                        calls += "edit ${a.id} $name $note"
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
        compose.onNodeWithText("Notiz Pflicht · deaktiviert").assertIsDisplayed()
        compose.onNodeWithTag("activity_delete_Platzpflege").assertDoesNotExist()
        compose.onNodeWithTag("activity_delete_Grillen").performClick()
        compose.onNodeWithTag("activities_delete_confirm").performClick()
        assertEquals(listOf("delete g"), calls)
    }

    @Test
    fun movesAndTogglesActivities() {
        show()
        compose.onNodeWithTag("activity_up_Platzpflege").assertIsNotEnabled()
        compose.onNodeWithTag("activity_down_Platzpflege").performClick()
        compose.onNodeWithTag("activity_toggle_Grillen").performClick()
        assertEquals(listOf("move p 1", "active g true"), calls)
    }

    @Test
    fun addsANewActivityWithRequiredNote() {
        show()
        compose.onNodeWithTag("activities_add").performClick()
        compose.onNodeWithTag("activity_name").performTextInput("Grillen und Feiern")
        compose.onNodeWithTag("activity_note_required").performClick()
        compose.onNodeWithTag("activity_save").performClick()
        assertEquals(listOf("add Grillen und Feiern true"), calls)
    }
}
