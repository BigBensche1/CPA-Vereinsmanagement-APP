package de.cpa.verein.feature.gameday

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import de.cpa.verein.core.network.GameDayDto
import de.cpa.verein.core.network.ItemCategoryDto
import de.cpa.verein.core.network.ItemDto
import de.cpa.verein.core.network.QuantitiesDto
import de.cpa.verein.core.network.ReturnRequest
import de.cpa.verein.core.network.ReturnedDto
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HandOutTest {
    @get:Rule
    val compose = createComposeRule()

    private val gun =
        ItemDto(
            "i1",
            "G-01",
            "M4 Mietwaffe",
            ItemCategoryDto("c1", "Waffen", true),
            QuantitiesDto(inStock = 3, total = 3),
            valueCents = 25000,
            lendingPriceCents = 1500,
        )

    private val handedOut = mutableListOf<Triple<String, String, Int>>()
    private val returned = mutableListOf<Pair<String, ReturnRequest>>()
    private val paid = mutableListOf<Triple<String, String?, Boolean>>()
    private val gamePaid = mutableListOf<Pair<String, Boolean>>()
    private var closed = 0

    private fun show(day: () -> GameDayDto) {
        compose.setContent {
            CpaVereinTheme {
                GameDayContent(
                    state = LoadUiState(data = day(), loading = false),
                    action = GameDayActionState(),
                    isVorstand = false,
                    onBack = {},
                    onRetry = {},
                    onUnlock = { _, _ -> },
                    onSetPin = { _, _ -> },
                    onReopen = {},
                    recording =
                        GameDayRecording(
                            items = listOf(gun),
                            onLoadItems = {},
                            onHandOut = { m, i, q, done ->
                                handedOut += Triple(m, i, q)
                                done()
                            },
                            onUndo = {},
                            onReturn = { id, back, done ->
                                returned += id to back
                                done()
                            },
                            onPaid = { m, i, p -> paid += Triple(m, i, p) },
                            onGamePaid = { m, p -> gamePaid += m to p },
                            onClose = { done ->
                                closed++
                                done()
                            },
                        ),
                )
            }
        }
    }

    private fun openBorrower(memberId: String) {
        compose.onNodeWithTag("gameday").performScrollToNode(hasTestTag("borrower_$memberId"))
        compose.onNodeWithTag("borrower_$memberId").performClick()
        compose.onNodeWithTag("borrower_dialog").assertIsDisplayed()
    }

    @Test
    fun handsOutTheRestOfAReservationAndTicksBezahlt() {
        show { Samples.day }
        openBorrower("m1")
        compose.onNodeWithTag("handout_m1_i3").performClick()
        compose.onNodeWithTag("handout_quantity").assertIsDisplayed()
        compose.onNodeWithTag("handout_plus").assertIsNotEnabled()
        compose.onNodeWithTag("handout_ok").performClick()
        assertEquals(listOf(Triple("m1", "i3", 1)), handedOut)

        compose.onNodeWithTag("paid_m1_i1").performClick()
        compose.onNodeWithTag("borrower_scroll").performScrollToNode(hasTestTag("paid_all_m1"))
        compose.onNodeWithTag("paid_all_m1").performClick()
        assertEquals(listOf(Triple("m1", "i1", true), Triple("m1", null, true)), paid)
    }

    @Test
    fun memberWithoutGearPaysTheGameFee() {
        show { Samples.day }
        openBorrower("m3")
        compose.onNodeWithTag("game_fee_m3").assertTextEquals("3× 15 € (1 + 2 Gäste) · 45 € · offen")
        compose.onNodeWithTag("paid_game_m3").performClick()
        assertEquals(listOf("m3" to true), gamePaid)
        compose.onNodeWithTag("borrower_extra").assertIsDisplayed()
    }

    @Test
    fun paidBorrowerShowsTheTotalAndCanUntickALine() {
        show { Samples.day }
        openBorrower("m2")
        compose.onNodeWithTag("paid_all_m2").assertDoesNotExist()
        compose.onNodeWithTag("borrower_scroll").performScrollToNode(hasTestTag("paid_all_done_m2"))
        compose.onNodeWithTag("paid_all_done_m2").assertIsDisplayed()
        compose.onNodeWithTag("borrower_scroll").performScrollToNode(hasTestTag("paid_m2_i1"))
        compose.onNodeWithTag("paid_m2_i1").performClick()
        assertEquals(listOf(Triple("m2", "i1", false)), paid)
    }

    @Test
    fun returnChecksTheSumBeforeSending() {
        show { Samples.day }
        openBorrower("m1")
        compose.onNodeWithTag("return_l1").performClick()
        compose.onNodeWithTag("return_ok").assertIsEnabled()
        compose.onNodeWithTag("return_back_minus").performClick()
        compose.onNodeWithTag("return_back_minus").performClick()
        compose.onNodeWithTag("return_sum_hint").assertIsDisplayed()
        compose.onNodeWithTag("return_ok").assertIsNotEnabled()
        compose.onNodeWithTag("return_repair_plus").performClick()
        compose.onNodeWithTag("return_lost_plus").performClick()
        compose.onNodeWithTag("return_sum_hint").assertDoesNotExist()
        compose.onNodeWithTag("return_ok").performClick()
        assertEquals(listOf("l1" to ReturnRequest(0, 1, 1)), returned)
        compose.onNodeWithTag("return_dialog").assertDoesNotExist()
    }

    @Test
    fun handsOutExtraGearToAnySignedUpMember() {
        show { Samples.day }
        compose.onNodeWithTag("gameday_handout").performClick()
        compose.onNodeWithTag("handout_ok").assertIsNotEnabled()
        compose.onNodeWithTag("handout_member_pick").performClick()
        compose.onNodeWithTag("handout_member_pick_m2").performClick()
        compose.onNodeWithTag("handout_item_pick").performClick()
        compose.onNodeWithTag("handout_item_pick_i1").performClick()
        compose.onNodeWithTag("handout_plus").performClick()
        compose.onNodeWithTag("handout_ok").performClick()
        assertEquals(listOf(Triple("m2", "i1", 2)), handedOut)
    }

    @Test
    fun closeIsBlockedWhileGearIsOut() {
        var day by mutableStateOf(Samples.day)
        show { day }
        compose.onNodeWithTag("gameday").performScrollToNode(hasTestTag("gameday_close"))
        compose.onNodeWithTag("gameday_close").assertIsNotEnabled()
        compose.onNodeWithTag("gameday_close_hint").assertIsDisplayed()

        day = Samples.allBack
        compose.onNodeWithTag("gameday").performScrollToNode(hasTestTag("gameday_close"))
        compose.onNodeWithTag("gameday_close").assertIsEnabled().performClick()
        compose.onNodeWithTag("close_ok").performClick()
        assertEquals(1, closed)
        compose.onNodeWithTag("close_dialog").assertDoesNotExist()
    }

    /** Sample game days for these tests. */
    private object Samples {
        val day = GameDaySamples.unlocked

        /** Anna's 2 guns came back. */
        val allBack: GameDayDto =
            day.copy(
                borrowers =
                    day.borrowers.orEmpty().map { b ->
                        b.copy(
                            items =
                                b.items.map { line ->
                                    line.copy(
                                        lendings =
                                            line.lendings.map {
                                                it.copy(
                                                    returned =
                                                        it.returned
                                                            ?: ReturnedDto(it.quantity, 0, 0, "2026-12-13T16:00:00Z"),
                                                )
                                            },
                                    )
                                },
                        )
                    },
            )
    }
}
