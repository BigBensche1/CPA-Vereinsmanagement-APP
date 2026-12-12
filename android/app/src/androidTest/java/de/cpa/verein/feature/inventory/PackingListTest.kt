package de.cpa.verein.feature.inventory

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.core.network.GameFieldDto
import de.cpa.verein.core.network.ItemCategoryDto
import de.cpa.verein.core.network.ItemDto
import de.cpa.verein.core.network.PackingLineDto
import de.cpa.verein.core.network.PackingListDto
import de.cpa.verein.core.network.PackingMemberDto
import de.cpa.verein.core.network.QuantitiesDto
import de.cpa.verein.core.network.ReservationGameDto
import de.cpa.verein.core.network.ReservedItemDto
import de.cpa.verein.core.network.SignupDto
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PackingListTest {
    @get:Rule
    val compose = createComposeRule()

    private val field = GameFieldDto("f1", "Waldgelände", "Waldweg 1")
    private val games =
        listOf(
            GameDto("g1", "2026-12-13T09:00:00Z", field, signedUpCount = 2),
            GameDto("g2", "2026-12-20T09:00:00Z", field, signedUpCount = 0),
        )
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
    private val list =
        PackingListDto(
            ReservationGameDto("g1", "2026-12-13T09:00:00Z", "Waldgelände"),
            listOf(
                PackingLineDto(
                    ReservedItemDto("i1", "G-01", "M4 Mietwaffe", 1500),
                    total = 2,
                    members = listOf(PackingMemberDto("r1", "m1", "Anna Berger", 2)),
                ),
            ),
            lendingTotalCents = 3000,
        )

    @Test
    fun vorstandSeesPackingListAddsAndCancels() {
        var state by mutableStateOf(
            PackingListUiState(
                games = games,
                gameId = "g1",
                list = list,
                signups = listOf(SignupDto("m1", "Anna Berger", 0), SignupDto("m2", "Ben Huber", 1)),
                items = listOf(gun),
                loading = false,
            ),
        )
        val saved = mutableListOf<Triple<String, String, Int>>()
        val cancelled = mutableListOf<String>()
        val selected = mutableListOf<String>()
        compose.setContent {
            CpaVereinTheme {
                PackingListContent(
                    state = state,
                    onBack = {},
                    onRetry = {},
                    onSelectGame = { selected += it },
                    onSave = { m, i, q, onDone ->
                        saved += Triple(m, i, q)
                        onDone()
                    },
                    onCancel = { id, _ ->
                        cancelled += id
                        state = state.copy(list = list.copy(items = emptyList(), lendingTotalCents = 0))
                    },
                )
            }
        }
        compose.onNodeWithTag("packing_item_total_i1", useUnmergedTree = true).assertTextEquals("2 Stück")
        // "2 Stück" sits on the title line, not centred in the tile.
        val total = compose.onNodeWithTag("packing_item_total_i1", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val tile = compose.onNodeWithTag("packing_item_i1").getUnclippedBoundsInRoot()
        assertTrue(total.top - tile.top < 24.dp)
        compose.onNodeWithText("Anna Berger: 2").assertIsDisplayed()
        compose.onNodeWithTag("packing_game_g2").performClick()
        assertEquals(listOf("g2"), selected)

        compose.onNodeWithTag("packing_add").performClick()
        compose.onNodeWithTag("packing_member_pick").performClick()
        compose.onNodeWithTag("packing_member_pick_m2").performClick()
        compose.onNodeWithTag("packing_item_pick").performClick()
        compose.onNodeWithTag("packing_item_pick_i1").performClick()
        compose.onNodeWithTag("reserve_confirm").performClick()
        assertEquals(listOf(Triple("m2", "i1", 1)), saved)

        compose.onNodeWithTag("packing_actions_r1").performClick()
        compose.onNodeWithTag("packing_cancel_r1").performClick()
        compose.onNodeWithTag("packing_cancel_r1_confirm").performClick()
        assertEquals(listOf("r1"), cancelled)
        compose.onNodeWithText("Für dieses Spiel ist nichts reserviert.").assertIsDisplayed()
    }

    @Test
    fun vorstandSeesReservationsPerPerson() {
        val twoItems =
            list.copy(
                items =
                    list.items +
                        PackingLineDto(
                            ReservedItemDto("i3", "S-01", "Vollmaske", 0),
                            total = 3,
                            members =
                                listOf(
                                    PackingMemberDto("r2", "m2", "Ben Huber", 2),
                                    PackingMemberDto("r3", "m1", "Anna Berger", 1),
                                ),
                        ),
            )
        val edited = mutableListOf<Triple<String, String, Int>>()
        compose.setContent {
            CpaVereinTheme {
                PackingListContent(
                    state =
                        PackingListUiState(
                            games = games,
                            gameId = "g1",
                            list = twoItems,
                            items = listOf(gun),
                            loading = false,
                        ),
                    onBack = {},
                    onRetry = {},
                    onSelectGame = {},
                    onSave = { m, i, q, onDone ->
                        edited += Triple(m, i, q)
                        onDone()
                    },
                    onCancel = { _, _ -> },
                )
            }
        }
        compose.onNodeWithTag("packing_view_persons").performClick()
        compose.onNodeWithTag("packing_person_total_m1", useUnmergedTree = true).assertTextEquals("3 Stück")
        compose.onNodeWithTag("packing_person_total_m2", useUnmergedTree = true).assertTextEquals("2 Stück")
        compose
            .onNode(hasText("Leihgebühr 30 €, zahlbar am Spieltag") and hasAnyAncestor(hasTestTag("packing_person_m1")))
            .assertExists()
        compose
            .onNode(hasText("Leihgebühr: kostenlos") and hasAnyAncestor(hasTestTag("packing_person_m2")))
            .assertExists()
        compose.onNodeWithTag("packing_list").performScrollToNode(hasTestTag("packing_person_m1"))
        compose.onNodeWithTag("packing_edit_r3", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("reserve_plus").performClick()
        compose.onNodeWithTag("reserve_confirm").performClick()
        assertEquals(listOf(Triple("m1", "i3", 2)), edited)

        compose.onNodeWithTag("packing_view_items").performClick()
        compose.onNodeWithTag("packing_item_total_i3", useUnmergedTree = true).assertTextEquals("3 Stück")
    }

    @Test
    fun mitgliedSeesOnlyMeineReservierungen() {
        compose.setContent {
            CpaVereinTheme {
                StockListContent(
                    StockListUiState(items = LoadUiState(listOf(gun), loading = false)),
                    onBack = {},
                    onRetry = {},
                    onQueryChange = {},
                    onCategory = {},
                    onOpenItem = {},
                    onOpenMyReservations = {},
                )
            }
        }
        compose.onNodeWithTag("stock_my_reservations").assertIsDisplayed()
        compose.onNodeWithTag("stock_packing").assertDoesNotExist()
    }
}
