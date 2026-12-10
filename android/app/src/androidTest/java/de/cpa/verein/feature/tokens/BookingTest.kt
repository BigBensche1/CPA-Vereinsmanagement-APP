package de.cpa.verein.feature.tokens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
import de.cpa.verein.core.network.BookingDto
import de.cpa.verein.core.network.BookingRequest
import de.cpa.verein.core.network.TokenOverviewDto
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class BookingTest {
    @get:Rule
    val compose = createComposeRule()

    private val spend = BookingDto("s1", "spend", -1, "Getränke", "2026-12-01T10:00:00Z", "Benji")
    private val bonus = BookingDto("b1", "bonus", 2, "Helfer", "2026-12-02T10:00:00Z", "Benji")
    private val overview = TokenOverviewDto(3, 1, 2, 4, listOf(bonus, spend))

    private fun show(
        canBookAll: Boolean,
        booked: MutableList<BookingRequest> = mutableListOf(),
        cancelled: MutableList<BookingDto> = mutableListOf(),
    ) {
        compose.setContent {
            CpaVereinTheme {
                MemberTokensContent(
                    memberName = "Anna",
                    state = TokensUiState(data = overview, loading = false),
                    onBack = {},
                    onRetry = {},
                    canBookAll = canBookAll,
                    onBook = { request, done ->
                        booked += request
                        done()
                    },
                    onCancel = { cancelled += it },
                )
            }
        }
    }

    @Test
    fun kassenwartBooksASpend() {
        val booked = mutableListOf<BookingRequest>()
        show(canBookAll = false, booked = booked)
        compose.onNodeWithTag("tokens_book").performClick()
        compose.onNodeWithTag("booking_kind_bonus").assertDoesNotExist()
        compose.onNodeWithTag("booking_save").performClick()
        compose.onNodeWithTag("booking_error").assertIsDisplayed()
        compose.onNodeWithTag("booking_amount").performTextInput("2")
        compose.onNodeWithTag("booking_reason").performTextInput("Leihgebühr")
        compose.onNodeWithTag("booking_save").performClick()
        assertEquals(listOf(BookingRequest("spend", 2, "Leihgebühr")), booked)
        compose.onNodeWithTag("booking_save").assertDoesNotExist()
    }

    @Test
    fun vorstandBooksANegativeCorrection() {
        val booked = mutableListOf<BookingRequest>()
        show(canBookAll = true, booked = booked)
        compose.onNodeWithTag("tokens_book").performClick()
        compose.onNodeWithTag("booking_kind_correction").performClick()
        compose.onNodeWithTag("booking_minus").performClick()
        compose.onNodeWithTag("booking_amount").performTextInput("1")
        compose.onNodeWithTag("booking_reason").performTextInput("Tippfehler")
        compose.onNodeWithTag("booking_save").performClick()
        assertEquals(listOf(BookingRequest("correction", -1, "Tippfehler")), booked)
    }

    @Test
    fun kassenwartCancelsSpendsButNotBonus() {
        val cancelled = mutableListOf<BookingDto>()
        show(canBookAll = false, cancelled = cancelled)
        compose.onNodeWithTag("tokens_list").performScrollToNode(hasTestTag("tokens_booking_b1"))
        compose.onNodeWithTag("tokens_booking_b1").assertIsDisplayed()
        compose.onNodeWithTag("tokens_cancel_b1", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("tokens_list").performScrollToNode(hasTestTag("tokens_booking_s1"))
        compose.onNodeWithTag("tokens_cancel_s1", useUnmergedTree = true).performClick()
        val roots = compose.onAllNodes(isRoot(), useUnmergedTree = true)
        val bounds =
            listOf("tokens_cancel_s1", "tokens_book", "tokens_list", "tokens_booking_s1").joinToString { tag ->
                val n = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
                "$tag=${n.map { it.boundsInRoot }}"
            }
        val dump =
            "roots=${roots.fetchSemanticsNodes().size} $bounds\n" +
                (0 until roots.fetchSemanticsNodes().size).joinToString("\n") { roots[it].printToString(maxDepth = 3) }
        assertTrue(dump, compose.onAllNodesWithTag("booking_cancel_confirm").fetchSemanticsNodes().isNotEmpty())
        compose.onNodeWithTag("booking_cancel_confirm").performClick()
        assertEquals(listOf(spend), cancelled)
    }
}
