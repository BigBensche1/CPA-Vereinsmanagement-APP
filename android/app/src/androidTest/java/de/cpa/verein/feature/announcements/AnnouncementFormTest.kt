package de.cpa.verein.feature.announcements

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

/** SPEC-announcements stories 4 and 5: the Vorstand form. */
class AnnouncementFormTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(
        initial: AnnouncementFormUiState,
        onSave: (AnnouncementInput) -> Unit = {},
        onDelete: () -> Unit = {},
    ) = compose.setContent {
        CpaVereinTheme {
            var state by remember { mutableStateOf(initial) }
            AnnouncementFormContent(
                state = state,
                onBack = {},
                onChange = { change -> state = state.copy(input = change(state.input)) },
                onSave = { onSave(state.input) },
                onDelete = onDelete,
            )
        }
    }

    @Test
    fun newPostPreselectsMitgliedAndCollectsInput() {
        var saved: AnnouncementInput? = null
        show(AnnouncementFormUiState(), onSave = { saved = it })
        compose.onNodeWithTag("info_audience_MITGLIED").assertIsSelected()
        compose.onNodeWithTag("info_form_title").performTextInput("Training")
        compose.onNodeWithTag("info_form_body").performTextInput("Fällt aus")
        compose.onNodeWithTag("info_audience_GAST").performClick()
        compose
            .onNodeWithTag("info_form_pinned")
            .assertIsOff()
            .performClick()
            .assertIsOn()
        compose.onNodeWithTag("info_form_delete").assertDoesNotExist()
        compose.onNodeWithTag("info_form_save").performScrollTo().performClick()
        assertEquals("Training", saved?.title)
        assertEquals(setOf(Audience.MITGLIED, Audience.GAST), saved?.audience)
        assertEquals(true, saved?.pinned)
    }

    @Test
    fun editShowsErrorAndDeletesAfterConfirm() {
        var deleted = 0
        val input = AnnouncementInput("T", "B", setOf(Audience.VORSTAND), false, LocalDate.of(2027, 1, 31))
        show(
            AnnouncementFormUiState(isEdit = true, input = input, error = de.cpa.verein.R.string.info_form_error_past),
            onDelete = { deleted++ },
        )
        compose.onNodeWithTag("info_form_until").assertTextContains("SO 31.01.2027")
        compose.onNodeWithTag("info_form_error").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("info_form_delete").performScrollTo().performClick()
        compose.onNodeWithTag("info_form_confirm").performClick()
        assertEquals(1, deleted)
    }
}
