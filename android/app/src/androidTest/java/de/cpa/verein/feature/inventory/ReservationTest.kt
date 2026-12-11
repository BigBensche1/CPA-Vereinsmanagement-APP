package de.cpa.verein.feature.inventory

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import de.cpa.verein.core.network.AvailabilityDto
import de.cpa.verein.core.network.GameAvailabilityDto
import de.cpa.verein.core.network.ItemCategoryDto
import de.cpa.verein.core.network.ItemDto
import de.cpa.verein.core.network.MyReservationDto
import de.cpa.verein.core.network.QuantitiesDto
import de.cpa.verein.core.network.ReservationGameDto
import de.cpa.verein.core.network.ReservationGroupDto
import de.cpa.verein.core.network.ReservationLineDto
import de.cpa.verein.core.network.ReservedItemDto
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ReservationTest {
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

    private fun game(
        id: String,
        free: Int,
        signedUp: Boolean = true,
        open: Boolean = true,
        mine: MyReservationDto? = null,
    ) = GameAvailabilityDto(id, "2026-12-13T09:00:00Z", "Waldgelände", open, signedUp, free, mine)

    @Test
    fun mitgliedReservesForAGameAndSignsUpInOneStep() {
        var availability by mutableStateOf(
            AvailabilityDto(
                "i1",
                3,
                listOf(game("g1", free = 2, signedUp = false), game("g2", free = 0, open = false)),
            ),
        )
        val calls = mutableListOf<Triple<String, Int, Boolean>>()
        compose.setContent {
            CpaVereinTheme {
                ItemDetailContent(
                    state = LoadUiState(data = gun, loading = false),
                    onBack = {},
                    onRetry = {},
                    reserve =
                        ReserveUi(
                            availability = LoadUiState(data = availability, loading = false),
                            action = ReserveActionState(),
                            onReserve = { gameId, quantity, signUp, onDone ->
                                calls += Triple(gameId, quantity, signUp)
                                availability =
                                    availability.copy(
                                        games =
                                            listOf(
                                                game("g1", free = 0, mine = MyReservationDto("r1", quantity)),
                                                game("g2", free = 0, open = false),
                                            ),
                                    )
                                onDone()
                            },
                            onCancel = { _, _ -> },
                        ),
                )
            }
        }
        compose.onNodeWithTag("item_detail").performScrollToNode(hasTestTag("reserve_section"))
        compose.onNodeWithTag("reserve_open").performClick()
        compose.onNodeWithTag("reserve_signup_hint").assertIsDisplayed()
        compose.onNodeWithTag("reserve_confirm").assertTextEquals("Anmelden und reservieren")
        compose.onNodeWithTag("reserve_plus").performClick()
        compose.onNodeWithTag("reserve_quantity").assertTextEquals("2")
        compose.onNodeWithTag("reserve_plus").assertIsNotEnabled()
        compose.onNodeWithTag("reserve_fee").assertTextEquals("Leihgebühr 30 €, zahlbar am Spieltag")
        compose.onNodeWithTag("reserve_confirm").performClick()
        assertEquals(listOf(Triple("g1", 2, true)), calls)
        compose.onNodeWithTag("reserve_confirm").assertDoesNotExist()
        compose.onNodeWithTag("reserve_mine_g1").assertIsDisplayed()
        compose.onNodeWithText("SO 13.12.2026: 2 Stück reserviert").assertIsDisplayed()
    }

    @Test
    fun mitgliedChangesAndCancelsUnderMeineReservierungen() {
        val line = ReservationLineDto("r1", ReservedItemDto("i1", "G-01", "M4 Mietwaffe", 1500), 2, 3000)
        var groups by mutableStateOf(
            listOf(
                ReservationGroupDto(
                    ReservationGameDto("g1", "2026-12-13T09:00:00Z", "Waldgelände"),
                    listOf(line),
                    3000,
                ),
            ),
        )
        val changes = mutableListOf<Int>()
        val cancelled = mutableListOf<String>()
        compose.setContent {
            CpaVereinTheme {
                MyReservationsContent(
                    state = LoadUiState(data = groups, loading = false),
                    action = ReserveActionState(),
                    onBack = {},
                    onRetry = {},
                    onChange = { _, _, quantity, onDone ->
                        changes += quantity
                        onDone()
                    },
                    onCancel = { id, _ ->
                        cancelled += id
                        groups = emptyList()
                    },
                )
            }
        }
        compose
            .onNodeWithTag("reservation_total_g1", useUnmergedTree = true)
            .assertTextEquals("Leihgebühr 30 €, zahlbar am Spieltag")
        compose.onNodeWithTag("reservation_edit_r1", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("reserve_minus").performClick()
        compose.onNodeWithTag("reserve_confirm").performClick()
        assertEquals(listOf(1), changes)
        compose.onNodeWithTag("reservation_cancel_r1", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("reservation_cancel_confirm").performClick()
        assertEquals(listOf("r1"), cancelled)
        compose.onNodeWithTag("my_reservations").assertDoesNotExist()
    }
}
