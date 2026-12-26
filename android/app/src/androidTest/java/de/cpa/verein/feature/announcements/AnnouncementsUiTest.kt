package de.cpa.verein.feature.announcements

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import de.cpa.verein.core.network.AnnouncementDto
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** SPEC-announcements: Informationen list and detail. */
class AnnouncementsUiTest {
    @get:Rule
    val compose = createComposeRule()

    private fun post(
        id: String,
        title: String,
        pinned: Boolean = false,
        isNew: Boolean = false,
        expired: Boolean = false,
        audience: List<String> = listOf("MITGLIED"),
    ) = AnnouncementDto(
        id = id,
        title = title,
        body = "Training fällt aus.\nMehr auf https://cpa.example",
        audience = audience,
        pinned = pinned,
        visibleUntil = "2026-12-31",
        authorName = "Benji",
        createdAt = "2026-12-22T10:00:00Z",
        expired = expired,
        isNew = isNew,
    )

    private fun showList(
        items: List<AnnouncementDto>,
        showAudience: Boolean,
        nextPage: Int? = null,
        onOpen: (AnnouncementDto) -> Unit = {},
        onLoadMore: () -> Unit = {},
    ) = compose.setContent {
        CpaVereinTheme {
            AnnouncementsContent(
                state = AnnouncementsUiState(items = items, nextPage = nextPage),
                onBack = {},
                onRetry = {},
                onLoadMore = onLoadMore,
                onOpen = onOpen,
                showAudience = showAudience,
            )
        }
    }

    @Test
    fun memberSeesPinnedAndNewMarksButNoAudienceOrWriteButton() {
        val opened = mutableListOf<String>()
        showList(listOf(post("p1", "Wichtig", pinned = true), post("p2", "Neu da", isNew = true)), false, onOpen = {
            opened += it.id
        })
        compose.onNodeWithTag("info_pinned_p1", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("info_new_p2", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("info_new_p1", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("info_audience_p1", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("info_new_post").assertDoesNotExist()
        compose.onNodeWithTag("info_post_p2").performClick()
        assertEquals(listOf("p2"), opened)
    }

    @Test
    fun vorstandSeesAudienceAndExpiredSection() {
        var more = 0
        showList(
            listOf(post("p1", "Für alle", audience = listOf("GAST", "MITGLIED")), post("p9", "Alt", expired = true)),
            true,
            nextPage = 1,
            onLoadMore = { more++ },
        )
        compose
            .onNodeWithTag("info_audience_p1", useUnmergedTree = true)
            .assertTextContains("Für: Mitglieder + Gäste")
        compose.onNodeWithTag("info_expired_header").assertIsDisplayed()
        compose.onNodeWithTag("info_post_p9").assertIsDisplayed()
        compose.onNodeWithTag("info_more").performClick()
        assertEquals(1, more)
    }

    @Test
    fun emptyListSaysSo() {
        showList(emptyList(), false)
        compose.onNodeWithTag("state_empty").assertExists()
    }

    @Test
    fun detailShowsTextAuthorAndEditedMark() {
        compose.setContent {
            CpaVereinTheme {
                AnnouncementDetailContent(
                    state = LoadUiState(data = post("p1", "Training").copy(editedAt = "2026-12-22T11:00:00Z")),
                    onBack = {},
                    onRetry = {},
                    showAudience = true,
                )
            }
        }
        compose.onNodeWithTag("info_body").assertTextContains("https://cpa.example", substring = true)
        compose.onNodeWithTag("info_meta").assertTextContains("DI 22.12.2026 · von Benji · bearbeitet")
        compose.onNodeWithTag("info_detail_until").assertTextContains("Anzeigen bis DO 31.12.2026")
    }
}
