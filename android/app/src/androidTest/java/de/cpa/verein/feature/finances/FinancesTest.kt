package de.cpa.verein.feature.finances

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import de.cpa.verein.core.network.FinanceBalancesDto
import de.cpa.verein.core.network.FinanceBookingDto
import de.cpa.verein.core.network.FinanceCategoryDto
import de.cpa.verein.core.network.FinanceSummaryDto
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.YearMonth

class FinancesTest {
    @get:Rule
    val compose = createComposeRule()

    private val spende = FinanceCategoryDto("c1", "INCOME", "Spende", 1, true)
    private val miete = FinanceCategoryDto("c2", "EXPENSE", "Spielfeldmiete", 1, true)
    private val income =
        FinanceBookingDto(
            "b1",
            "INCOME",
            BARKASSE,
            amountCents = 2500,
            bookedOn = "2026-12-05",
            categoryId = "c1",
            categoryName = "Spende",
            note = "Danke Max",
        )
    private val cancelled =
        FinanceBookingDto(
            "b2",
            "EXPENSE",
            VEREINSKONTO,
            amountCents = 30000,
            bookedOn = "2026-12-02",
            categoryId = "c2",
            categoryName = "Spielfeldmiete",
            cancelledAt = "2026-12-03T10:00:00Z",
            cancelledByName = "Karl Kassa",
        )
    private val transfer =
        FinanceBookingDto(
            "b3",
            "TRANSFER",
            BARKASSE,
            toAccount = VEREINSKONTO,
            amountCents = 4000,
            bookedOn = "2026-12-01",
        )
    private val data =
        FinancesData(
            FinanceSummaryDto(FinanceBalancesDto(-1234, 3500), incomeCents = 2500, expenseCents = 0),
            listOf(income, cancelled, transfer),
            listOf(spende, miete),
        )

    private fun show(
        filter: FinanceFilter = FinanceFilter(),
        bookings: FinancesData = data,
        filters: MutableList<FinanceFilter> = mutableListOf(),
    ) = compose.setContent {
        CpaVereinTheme {
            FinancesContent(
                state = FinancesUiState(filter = filter, data = bookings, loading = false),
                onBack = {},
                onRetry = {},
                onFilter = { filters += it },
                currentMonth = YearMonth.of(2026, 12),
            )
        }
    }

    private fun scrollTo(tag: String) = compose.onNodeWithTag("finance_list").performScrollToNode(hasTestTag(tag))

    @Test
    fun showsBalancesNegativeAndSums() {
        show()
        compose
            .onNodeWithTag(
                "finance_balance_VEREINSKONTO_amount",
                useUnmergedTree = true,
            ).assertTextEquals("−12,34 €")
        compose.onNodeWithTag("finance_balance_BARKASSE_amount", useUnmergedTree = true).assertTextEquals("35,00 €")
        compose.onNodeWithTag("finance_sum_income").assertTextEquals("+25,00 €")
        compose.onNodeWithTag("finance_sum_net").assertTextEquals("25,00 €")
    }

    @Test
    fun listsBookingsWithCancelledMarker() {
        show()
        scrollTo("finance_booking_b1")
        compose.onNodeWithText("+25,00 € · Spende", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("05.12.2026 · Barkasse", useUnmergedTree = true).assertIsDisplayed()
        scrollTo("finance_booking_b2")
        compose
            .onNodeWithTag(
                "finance_cancelled_b2",
                useUnmergedTree = true,
            ).assertTextEquals("Storniert von Karl Kassa")
        scrollTo("finance_booking_b3")
        compose.onNodeWithText("40,00 € · Umbuchung", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("01.12.2026 · Barkasse → Vereinskonto", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun balanceTileTogglesTheAccountFilter() {
        val filters = mutableListOf<FinanceFilter>()
        show(filters = filters)
        compose.onNodeWithTag("finance_balance_BARKASSE").performClick()
        assertEquals(FinanceFilter(account = BARKASSE), filters.last())
    }

    @Test
    fun selectedAccountIsMarkedAndTapClearsIt() {
        val filters = mutableListOf<FinanceFilter>()
        show(filter = FinanceFilter(account = BARKASSE), filters = filters)
        compose.onNodeWithTag("finance_balance_BARKASSE").assertIsSelected()
        compose.onNodeWithTag("finance_balance_BARKASSE").performClick()
        assertEquals(FinanceFilter(), filters.last())
    }

    @Test
    fun categoryChipOnlyForIncomeOrExpense() {
        val filters = mutableListOf<FinanceFilter>()
        show(filters = filters)
        compose.onNodeWithTag("finance_category").assertDoesNotExist()
        compose.onNodeWithTag("finance_kind_INCOME").performClick()
        assertEquals(FinanceFilter(kind = "INCOME"), filters.last())
    }

    @Test
    fun picksACategoryOfTheSelectedType() {
        val filters = mutableListOf<FinanceFilter>()
        show(filter = FinanceFilter(kind = "INCOME"), filters = filters)
        compose.onNodeWithTag("finance_category").performClick()
        compose.onNodeWithTag("finance_category_c2").assertDoesNotExist()
        compose.onNodeWithTag("finance_category_c1").performClick()
        assertEquals(FinanceFilter(kind = "INCOME", categoryId = "c1"), filters.last())
    }

    @Test
    fun monthChipStartsAtTheCurrentMonthAndStepsBack() {
        val filters = mutableListOf<FinanceFilter>()
        show(filters = filters)
        compose.onNodeWithTag("finance_month").performClick()
        assertEquals(FinanceFilter(month = YearMonth.of(2026, 12)), filters.last())
    }

    @Test
    fun cannotStepIntoTheFuture() {
        val filters = mutableListOf<FinanceFilter>()
        show(filter = FinanceFilter(month = YearMonth.of(2026, 12)), filters = filters)
        compose.onNodeWithTag("finance_next_month").assertIsNotEnabled()
        compose.onNodeWithTag("finance_prev_month").performClick()
        assertEquals(FinanceFilter(month = YearMonth.of(2026, 11)), filters.last())
    }

    @Test
    fun emptyFilterSaysSo() {
        show(filter = FinanceFilter(kind = "OPENING"), bookings = data.copy(bookings = emptyList()))
        scrollTo("state_empty")
        compose.onNodeWithText("Keine Buchungen für diesen Filter.").assertIsDisplayed()
    }
}
