package de.cpa.verein.feature.inventory

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import de.cpa.verein.R
import de.cpa.verein.core.network.GameAvailabilityDto
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.core.network.GameFieldDto
import de.cpa.verein.core.network.MyReservationDto
import de.cpa.verein.core.network.MySignupDto
import de.cpa.verein.core.network.ReservableItemDto
import de.cpa.verein.core.network.ReservationGameDto
import de.cpa.verein.core.network.ReservationGroupDto
import de.cpa.verein.core.network.ReservationLineDto
import de.cpa.verein.core.network.ReserveGameDto
import de.cpa.verein.core.network.ReserveLineDto
import de.cpa.verein.core.network.ReservedItemDto
import de.cpa.verein.feature.calendar.GameDetailContent
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ReservationTest {
    @get:Rule
    val compose = createComposeRule()

    private fun gameOf(signedUp: Boolean = true) =
        GameDto(
            "g1",
            "2026-12-13T09:00:00Z",
            GameFieldDto("f1", "Waldgelände", "Waldweg 1"),
            signedUpCount = 3,
            mySignup = if (signedUp) MySignupDto(0) else null,
        )

    private fun gun(
        free: Int,
        mine: MyReservationDto? = null,
    ) = ReservableItemDto(
        "i1",
        "G-01",
        "M4 Mietwaffe",
        "Waffen",
        1500,
        valueCents = 25000,
        joule = 1.14,
        inStock = 3,
        free = free,
        myReservation = mine,
    )

    private fun bbs(
        free: Int,
        mine: MyReservationDto? = null,
    ) = ReservableItemDto("i3", "M-01", "BBs 0,25 g", "Munition", 500, inStock = 10, free = free, myReservation = mine)

    private fun mask() = ReservableItemDto("i2", "S-01", "Vollmaske", "Schutzausrüstung", 0, inStock = 2, free = 0)

    private fun availability(
        signedUp: Boolean,
        items: List<ReservableItemDto>,
    ) = GameAvailabilityDto(ReserveGameDto("g1", "2026-12-13T09:00:00Z", "Waldgelände", true, signedUp), items)

    @Test
    fun notSignedUpMemberIsAskedToSignUpFirst() {
        compose.setContent {
            CpaVereinTheme {
                GameDetailContent(
                    state = LoadUiState(data = gameOf(signedUp = false), loading = false),
                    onBack = {},
                    onRetry = {},
                    onSignUp = { _, _ -> },
                    reserve =
                        ReserveUi(
                            availability = LoadUiState(availability(false, listOf(gun(2))), loading = false),
                            action = ReserveActionState(),
                            onSave = { _, _ -> },
                            onCancel = { _, _ -> },
                        ),
                )
            }
        }
        compose.onNodeWithTag("game_detail").performScrollToNode(hasTestTag("reserve_section"))
        compose.onNodeWithTag("reserve_signup_first", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("reserve_open").assertDoesNotExist()
    }

    @Test
    fun reservingAsksForPaymentAndCancellationFirst() {
        compose.setContent {
            CpaVereinTheme {
                GameDetailContent(
                    state = LoadUiState(data = gameOf().copy(signupDeadline = "2026-12-11T17:00:00Z"), loading = false),
                    onBack = {},
                    onRetry = {},
                    onSignUp = { _, _ -> },
                    reserve =
                        ReserveUi(
                            availability = LoadUiState(availability(true, listOf(gun(2))), loading = false),
                            action = ReserveActionState(),
                            onSave = { _, _ -> },
                            onCancel = { _, _ -> },
                        ),
                )
            }
        }
        compose.onNodeWithTag("game_detail").performScrollToNode(hasTestTag("reserve_section"))
        compose.onNodeWithTag("reserve_open").performClick()
        compose
            .onNodeWithTag(
                "reserve_confirm_text",
            ).assertTextContains("bis FR 11.12.2026, 18:00 Uhr", substring = true)
        compose.onNodeWithTag("reserve_confirm_cancel").performClick()
        compose.onNodeWithTag("reserve_confirm_dialog").assertDoesNotExist()
        compose.onNodeWithTag("reserve_items").assertDoesNotExist()
    }

    @Test
    fun signedUpMemberReservesSeveralItemsAtOnce() {
        var data by mutableStateOf(availability(true, listOf(gun(free = 2), mask(), bbs(free = 10))))
        val calls = mutableListOf<List<ReserveLineDto>>()
        compose.setContent {
            CpaVereinTheme {
                GameDetailContent(
                    state = LoadUiState(data = gameOf(), loading = false),
                    onBack = {},
                    onRetry = {},
                    onSignUp = { _, _ -> },
                    reserve =
                        ReserveUi(
                            availability = LoadUiState(data, loading = false),
                            action = ReserveActionState(),
                            onSave = { lines, onDone ->
                                calls += lines
                                data =
                                    availability(
                                        true,
                                        listOf(
                                            gun(0, MyReservationDto("r1", 2)),
                                            mask(),
                                            bbs(9, MyReservationDto("r2", 1)),
                                        ),
                                    )
                                onDone()
                            },
                            onCancel = { _, _ -> },
                        ),
                )
            }
        }
        compose.onNodeWithTag("game_detail").performScrollToNode(hasTestTag("reserve_section"))
        compose.onNodeWithTag("reserve_open").performClick()
        // First the payment and cancellation confirmation; the picker opens only after "Bestätigen".
        compose.onNodeWithTag("reserve_confirm_text").assertTextContains("vor Spielbeginn", substring = true)
        compose.onNodeWithTag("reserve_confirm_ok").performClick()
        compose.onNodeWithTag("reserve_group_Waffen").assertIsDisplayed()
        compose.onNodeWithTag("reserve_confirm").assertIsNotEnabled()
        // Nothing free: − and + stay off for the mask.
        compose.onNodeWithTag("reserve_i2_plus").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("reserve_i2_minus").assertIsNotEnabled()
        compose.onNodeWithTag("reserve_filter_Schutzausrüstung").performClick()
        compose.onNodeWithTag("reserve_item_i1").assertDoesNotExist()
        compose.onNodeWithTag("reserve_group_Waffen").assertDoesNotExist()
        compose.onNodeWithTag("reserve_filter_all").performClick()
        compose.onNodeWithTag("reserve_i1_plus").performScrollTo().performClick()
        compose.onNodeWithTag("reserve_i1_plus").performClick()
        compose.onNodeWithTag("reserve_i1_quantity").assertTextEquals("2")
        compose.onNodeWithTag("reserve_i1_plus").assertIsNotEnabled()
        compose.onNodeWithTag("reserve_i3_plus").performScrollTo().performClick()
        compose.onNodeWithTag("reserve_picked_total").assertTextEquals("Gesamt: 3 Stück")
        compose.onNodeWithTag("reserve_fee").assertTextEquals("Leihgebühr 35 €, zahlbar am Spieltag")
        compose.onNodeWithTag("reserve_confirm").performClick()
        assertEquals(listOf(listOf(ReserveLineDto("i1", 2), ReserveLineDto("i3", 1))), calls)
        compose.onNodeWithTag("reserve_confirm").assertDoesNotExist()
        // The summary sits below the sign-up tile; scroll it into view on the small CI screen.
        compose.onNodeWithTag("game_detail").performScrollToNode(hasText("Leihgebühr 35 €, zahlbar am Spieltag"))
        compose.onNodeWithText("2× M4 Mietwaffe").assertIsDisplayed()
        compose.onNodeWithText("1× BBs 0,25 g").assertIsDisplayed()
        compose.onNodeWithText("Gesamt: 3 Stück").assertIsDisplayed()
    }

    @Test
    fun reserveDialogStartsAtMyQuantitiesAndZeroCancels() {
        val saved = mutableListOf<List<ReserveLineDto>>()
        compose.setContent {
            CpaVereinTheme {
                ReserveDialog(
                    items = listOf(gun(1, MyReservationDto("r1", 2)), bbs(10)),
                    action = ReserveActionState(),
                    onDismiss = {},
                    onSave = { saved += it },
                )
            }
        }
        compose.onNodeWithTag("reserve_i1_quantity").assertTextEquals("2")
        compose.onNodeWithTag("reserve_i3_quantity").assertTextEquals("0")
        compose.onNodeWithTag("reserve_i3_minus").assertIsNotEnabled()
        compose.onNodeWithTag("reserve_i1_minus").performClick()
        compose.onNodeWithTag("reserve_i1_minus").performClick()
        compose.onNodeWithTag("reserve_i1_quantity").assertTextEquals("0")
        compose.onNodeWithTag("reserve_fee").assertTextEquals("Leihgebühr: kostenlos")
        compose.onNodeWithTag("reserve_confirm").performClick()
        assertEquals(listOf(listOf(ReserveLineDto("i1", 0))), saved)
    }

    @Test
    fun tappingAnItemShowsItsDetails() {
        compose.setContent {
            CpaVereinTheme {
                ReserveDialog(
                    items = listOf(gun(2), bbs(10)),
                    action =
                        ReserveActionState(
                            error = R.string.reservation_error_not_enough,
                            errorItem = "M4 Mietwaffe",
                        ),
                    onDismiss = {},
                    onSave = {},
                )
            }
        }
        compose
            .onNodeWithTag("reserve_dialog_error")
            .assertTextEquals("M4 Mietwaffe: Für dieses Spiel sind nicht mehr so viele Stück frei.")
        compose.onNodeWithTag("reserve_item_i1").performClick()
        compose.onNodeWithTag("item_info_dialog").assertIsDisplayed()
        compose.onNodeWithTag("item_info_joule", useUnmergedTree = true).assertTextEquals("1,14 J")
        compose.onNodeWithTag("item_info_value", useUnmergedTree = true).assertTextEquals("250 €")
        compose.onNodeWithTag("item_info_price", useUnmergedTree = true).assertTextEquals("15 €")
        compose.onNodeWithTag("item_info_free", useUnmergedTree = true).assertTextEquals("2")
        compose.onNodeWithTag("item_info_close").performClick()
        compose.onNodeWithTag("item_info_dialog").assertDoesNotExist()
        compose.onNodeWithTag("reserve_item_i3").performClick()
        compose.onNodeWithTag("item_info_joule", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("item_info_price", useUnmergedTree = true).assertTextEquals("5 €")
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
        compose.onNodeWithTag("reservation_actions_r1").performClick()
        compose.onNodeWithTag("reservation_cancel_r1").performClick()
        compose.onNodeWithTag("reservation_cancel_r1_confirm").performClick()
        assertEquals(listOf("r1"), cancelled)
        compose.onNodeWithTag("my_reservations").assertDoesNotExist()
    }
}
