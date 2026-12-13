package de.cpa.verein.feature.finances

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import de.cpa.verein.core.network.FinanceBalancesDto
import de.cpa.verein.core.network.FinanceBookingDto
import de.cpa.verein.core.network.FinanceCategoryDto
import de.cpa.verein.core.network.FinanceSummaryDto
import de.cpa.verein.core.network.GameDayPayerDto
import de.cpa.verein.core.network.GameDaySplitRequest
import de.cpa.verein.core.network.GameDaySuggestionDto
import de.cpa.verein.core.network.PartSplitDto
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
        actions: FinanceActions? = null,
        payers: PayersView? = null,
        opened: MutableList<Pair<String, String>> = mutableListOf(),
    ) = compose.setContent {
        CpaVereinTheme {
            FinancesContent(
                state = FinancesUiState(filter = filter, data = bookings, loading = false, payers = payers),
                onBack = {},
                onRetry = {},
                onFilter = { filters += it },
                actions = actions,
                currentMonth = YearMonth.of(2026, 12),
                onShowPayers = { id, day -> opened += id to day },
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

    private val suggestion = GameDaySuggestionDto("g1", "2026-12-14T09:00:00Z", "Waldfeld", 18000, 6500)

    @Test
    fun vorstandSeesNoBookingActions() {
        show(bookings = data.copy(suggestions = listOf(suggestion)))
        compose.onNodeWithTag("finance_new_booking").assertDoesNotExist()
        scrollTo("finance_suggestion_g1")
        compose.onNodeWithTag("finance_suggestion_book_g1", useUnmergedTree = true).assertDoesNotExist()
        scrollTo("finance_booking_b1")
        compose.onNodeWithTag("finance_actions_b1", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun kassenwartCancelsAfterConfirming() {
        val cancelled = mutableListOf<FinanceBookingDto>()
        var opened = 0
        show(actions = FinanceActions({ opened++ }, { cancelled += it }, { _, _ -> }))
        compose.onNodeWithTag("finance_new_booking").performClick()
        assertEquals(1, opened)
        scrollTo("finance_booking_b1")
        compose.onNodeWithTag("finance_actions_b1", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("finance_cancel_b1").performClick()
        compose.onNodeWithText("Buchung stornieren?").assertIsDisplayed()
        compose.onNodeWithText("Stornieren").performClick()
        assertEquals(listOf(income), cancelled)
        // Already cancelled bookings have no menu.
        scrollTo("finance_booking_b2")
        compose.onNodeWithTag("finance_actions_b2", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun kassenwartSplitsAGameDayBetweenTheAccounts() {
        val booked = mutableListOf<Pair<GameDaySuggestionDto, GameDaySplitRequest>>()
        show(
            bookings = data.copy(suggestions = listOf(suggestion)),
            actions = FinanceActions({}, {}, { s, split -> booked += s to split }),
        )
        scrollTo("finance_suggestion_g1")
        compose.onNodeWithText("Spieltag 14.12.2026", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Spielgebühren 180,00 €", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Leihgebühren 65,00 €", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("finance_suggestion_book_g1", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("split_game_barkasse").performTextReplacement("120")
        compose.onNodeWithTag("split_game_vereinskonto").assertTextContains("60,00")
        compose.onNodeWithTag("split_book").performClick()
        assertEquals(
            listOf(suggestion to GameDaySplitRequest(PartSplitDto(12000, 6000), PartSplitDto(6500, 0))),
            booked,
        )
    }

    @Test
    fun splitAboveTheTotalCannotBeBooked() {
        show(
            bookings = data.copy(suggestions = listOf(suggestion.copy(lendingFeesCents = 0))),
            actions = FinanceActions({}, {}, { _, _ -> }),
        )
        scrollTo("finance_suggestion_g1")
        compose.onNodeWithTag("finance_suggestion_book_g1", useUnmergedTree = true).performClick()
        // Nothing open for lending fees: that part is not shown.
        compose.onNodeWithTag("split_lending_barkasse").assertDoesNotExist()
        compose.onNodeWithTag("split_game_barkasse").performTextReplacement("200")
        compose.onNodeWithTag("split_game_error").assertIsDisplayed()
        compose.onNodeWithTag("split_book").assertIsNotEnabled()
    }

    @Test
    fun tappingAGameDayOpensWhoPaid() {
        val opened = mutableListOf<Pair<String, String>>()
        val gameBooking = income.copy(id = "b9", gameId = "g1", categoryName = "Spielgebühr")
        show(
            bookings = data.copy(bookings = listOf(gameBooking, cancelled), suggestions = listOf(suggestion)),
            opened = opened,
        )
        scrollTo("finance_suggestion_g1")
        compose.onNodeWithTag("finance_suggestion_g1").performClick()
        scrollTo("finance_booking_b9")
        compose.onNodeWithTag("finance_booking_b9").performClick()
        assertEquals(listOf("g1" to "14.12.2026", "g1" to "05.12.2026"), opened)
    }

    @Test
    fun whoPaidListsMembersAndTotals() {
        show(
            payers =
                PayersView(
                    "g1",
                    "14.12.2026",
                    listOf(
                        GameDayPayerDto("m1", "Bert Borger", 3000, 4500),
                        GameDayPayerDto("m2", "Clara Clever", 1500, 0),
                    ),
                ),
        )
        compose.onNodeWithText("Wer hat bezahlt? · 14.12.2026").assertIsDisplayed()
        compose.onNodeWithText("Bert Borger").assertIsDisplayed()
        compose.onNodeWithText("Spiel 30,00 € · Leihe 45,00 €").assertIsDisplayed()
        compose.onNodeWithTag("payers_total").assertTextEquals("Gesamt: Spiel 45,00 € · Leihe 45,00 €")
    }

    @Test
    fun kassenwartOpensCategoriesFromTheMenu() {
        var opened = 0
        show(actions = FinanceActions({}, {}, { _, _ -> }, { opened++ }))
        compose.onNodeWithTag("finance_menu").performClick()
        compose.onNodeWithTag("finance_open_categories").performClick()
        assertEquals(1, opened)
    }
}
