package de.cpa.verein.feature.dashboard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import de.cpa.verein.core.network.DashboardBalancesDto
import de.cpa.verein.core.network.DashboardCategoryDto
import de.cpa.verein.core.network.DashboardDto
import de.cpa.verein.core.network.DashboardFinancesDto
import de.cpa.verein.core.network.DashboardGameDto
import de.cpa.verein.core.network.DashboardMembersDto
import de.cpa.verein.core.network.DashboardMonthDto
import de.cpa.verein.core.network.DashboardOpenDto
import de.cpa.verein.core.network.DashboardOpenGameDto
import de.cpa.verein.core.network.DashboardRepairDto
import de.cpa.verein.core.network.DashboardTimeDto
import de.cpa.verein.core.network.DashboardTokensDto
import de.cpa.verein.core.network.DashboardTopMemberDto
import de.cpa.verein.feature.time.YearUiState
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DashboardScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val opened = mutableListOf<DashboardLink>()
    private val years = mutableListOf<Int>()

    private fun show(data: DashboardDto) =
        compose.setContent {
            var hidden by remember { mutableStateOf(emptySet<String>()) }
            CpaVereinTheme {
                DashboardContent(
                    state = YearUiState(2026, 2026, data = data, loading = false),
                    onBack = {},
                    onYear = { years += it },
                    onRetry = {},
                    onOpen = { opened += it },
                    hidden = hidden,
                    onSetHidden = { section, hide -> hidden = if (hide) hidden + section.id else hidden - section.id },
                )
            }
        }

    private fun scrollTo(tag: String) {
        compose.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag(tag))
    }

    @Test
    fun showsTheSectionsAndOpensTheirScreens() {
        show(sampleDashboard())
        compose.onNodeWithTag("dashboard_total").assertTextContains("−200,00 €")
        compose.onNodeWithTag("dashboard_finances").performClick()
        scrollTo("dashboard_open_gear_g1")
        compose.onNodeWithTag("dashboard_open_gear_g1").assertTextContains("2 Stk").performClick()
        scrollTo("dashboard_open_repair")
        compose.onNodeWithTag("dashboard_open_repair").performClick()
        scrollTo("dashboard_signups")
        compose.onNodeWithTag("dashboard_signups").assertTextContains("18 / 30")
        compose.onNodeWithTag("dashboard_nextGame").performClick()
        scrollTo("dashboard_tokens")
        compose.onNodeWithText("1. Anna").assertIsDisplayed()
        compose.onNodeWithTag("dashboard_tokens").assertTextContains("4 offen").performClick()
        scrollTo("dashboard_members_new")
        compose.onNodeWithTag("dashboard_members_new").assertTextContains("3")
        assertEquals(
            listOf(
                DashboardLink.Finances,
                DashboardLink.GameDay("g1"),
                DashboardLink.Stock,
                DashboardLink.Game("next"),
                DashboardLink.Tokens,
            ),
            opened,
        )
    }

    @Test
    fun hidesOpenItemsWhenNothingIsOpenAndShowsAFailedSectionOnItsTile() {
        show(
            sampleDashboard().copy(
                open = DashboardOpenDto(emptyList(), emptyList(), DashboardRepairDto(0, 0), emptyList()),
                time = null,
                failed = listOf("time"),
            ),
        )
        compose.onNodeWithTag("dashboard_open").assertDoesNotExist()
        scrollTo("dashboard_time_failed")
        compose.onNodeWithTag("dashboard_time_failed").assertTextContains("Konnte nicht geladen werden")
        scrollTo("dashboard_members_new")
        compose.onNodeWithTag("dashboard_members_new").assertIsDisplayed()
    }

    @Test
    fun hidesASectionAndShowsItAgainFromTheTopMenu() {
        show(sampleDashboard())
        compose.onNodeWithTag("dashboard_hidden_menu").assertDoesNotExist()
        // Below the fold on the small CI emulator, and merged into the clickable Finanzen tile.
        compose.onNodeWithTag("dashboard_chart", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("dashboard_menu_finances").performClick()
        compose.onNodeWithTag("dashboard_hide_finances").performClick()
        compose.onNodeWithTag("dashboard_finances").assertDoesNotExist()
        compose.onNodeWithTag("dashboard_hidden_menu").performClick()
        compose.onNodeWithText("Ausgeblendet").assertIsDisplayed()
        compose.onNodeWithTag("dashboard_show_finances").performClick()
        compose.onNodeWithTag("dashboard_finances").assertIsDisplayed()
        compose.onNodeWithTag("dashboard_hidden_menu").assertDoesNotExist()
    }

    @Test
    fun switchesToTheYearBefore() {
        show(sampleDashboard())
        compose.onNodeWithTag("time_prev_year").performClick()
        assertEquals(listOf(2025), years)
    }
}

/** Shared with the screenshot test. */
fun sampleDashboard() =
    DashboardDto(
        year = 2026,
        finances =
            DashboardFinancesDto(
                balances =
                    DashboardBalancesDto(
                        vereinskontoCents = 123_450,
                        barkasseCents = -143_450,
                        totalCents = -20_000,
                    ),
                currentMonth = DashboardMonthDto("2026-12", incomeCents = 45_000, expenseCents = 12_000),
                months =
                    (1..12).map {
                        DashboardMonthDto("2026-${it.toString().padStart(2, '0')}", it * 10_000L, (13 - it) * 6_000L)
                    },
                topExpenses =
                    listOf(
                        DashboardCategoryDto("c1", "Spielfeldmiete", 240_000),
                        DashboardCategoryDto("c2", "Reparatur", 31_000),
                    ),
            ),
        open =
            DashboardOpenDto(
                unbookedGameDays =
                    listOf(
                        DashboardOpenGameDto("g2", "2026-12-14T09:00:00Z", "Waldfeld", openCents = 36_000),
                    ),
                gearOut = listOf(DashboardOpenGameDto("g1", "2026-11-22T09:00:00Z", "Halle Süd", quantity = 2)),
                inRepair = DashboardRepairDto(items = 2, quantity = 3),
                unpaidGameDays = emptyList(),
            ),
        nextGame =
            DashboardGameDto(
                "next",
                "2027-01-16T08:00:00Z",
                "Waldfeld",
                maxPlayers = 30,
                persons = 18,
                reserved = 7,
            ),
        time =
            DashboardTimeDto(
                monthMinutes = 750,
                yearMinutes = 12_600,
                top =
                    listOf(
                        DashboardTopMemberDto("m1", "Anna", 3_600),
                        DashboardTopMemberDto("m2", "Ben", 2_700),
                    ),
                tokens = DashboardTokensDto(earned = 40, spent = 36, balance = 4),
            ),
        members = DashboardMembersDto(active = 24, invited = 2, deactivated = 1, guests = 5, newThisYear = 3),
    )
