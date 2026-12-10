package de.cpa.verein.feature.tokens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import de.cpa.verein.core.network.BookingDto
import de.cpa.verein.core.network.BookingRequest
import de.cpa.verein.core.network.TokenOverviewDto
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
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
        // Scroll to the very end, as a user would: the extra bottom space lifts the last booking above "Buchen".
        compose.onNodeWithTag("tokens_list").performTouchInput { swipeUp() }
        compose.onNodeWithTag("tokens_cancel_s1", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("booking_cancel_confirm").performClick()
        assertEquals(listOf(spend), cancelled)
    }
}
