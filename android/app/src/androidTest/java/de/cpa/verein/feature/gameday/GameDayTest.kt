package de.cpa.verein.feature.gameday

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import de.cpa.verein.R
import de.cpa.verein.core.network.GameDayClosedDto
import de.cpa.verein.core.network.GameDayDto
import de.cpa.verein.feature.calendar.GameDetailContent
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class GameDayTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(
        day: GameDayDto,
        isVorstand: Boolean = false,
        action: () -> GameDayActionState = { GameDayActionState() },
        onUnlock: (String, () -> Unit) -> Unit = { _, _ -> },
        onSetPin: (String, () -> Unit) -> Unit = { _, _ -> },
        onReopen: () -> Unit = {},
    ) {
        compose.setContent {
            CpaVereinTheme {
                GameDayContent(
                    state = LoadUiState(data = day, loading = false),
                    action = action(),
                    isVorstand = isVorstand,
                    onBack = {},
                    onRetry = {},
                    onUnlock = onUnlock,
                    onSetPin = onSetPin,
                    onReopen = onReopen,
                )
            }
        }
    }

    @Test
    fun memberWithoutPinSeesOnlyTheHeaderAndUnlocks() {
        var day by mutableStateOf(GameDaySamples.locked)
        var error by mutableStateOf<Int?>(null)
        val tried = mutableListOf<String>()
        compose.setContent {
            CpaVereinTheme {
                GameDayContent(
                    state = LoadUiState(data = day, loading = false),
                    action = GameDayActionState(error = error),
                    isVorstand = false,
                    onBack = {},
                    onRetry = {},
                    onUnlock = { pin, done ->
                        tried += pin
                        if (pin == "4711") {
                            error = null
                            done()
                        } else {
                            error = R.string.gameday_error_pin_wrong
                        }
                    },
                    onSetPin = { _, _ -> },
                    onReopen = {},
                )
            }
        }
        compose.onNodeWithTag("gameday_status").assertIsDisplayed()
        compose.onNodeWithText("Anna Berger").assertDoesNotExist()
        compose.onNodeWithTag("gameday_menu").assertDoesNotExist()

        compose.onNodeWithTag("gameday_unlock").performClick()
        compose.onNodeWithTag("pin_ok").assertIsNotEnabled()
        compose.onNodeWithTag("pin_input").performTextInput("0000")
        compose.onNodeWithTag("pin_ok").assertIsEnabled().performClick()
        compose.onNodeWithTag("pin_error").assertIsDisplayed()

        compose.onNodeWithTag("pin_cancel").performClick()
        compose.onNodeWithTag("gameday_unlock").performClick()
        compose.onNodeWithTag("pin_input").performTextInput("4711")
        compose.onNodeWithTag("pin_ok").performClick()
        compose.onNodeWithTag("pin_dialog").assertDoesNotExist()
        assertEquals(listOf("0000", "4711"), tried)

        day = GameDaySamples.unlocked
        compose.onNodeWithTag("gameday_pin_set_by").assertIsDisplayed()
        compose.onNodeWithTag("gameday").performScrollToNode(hasTestTag("borrower_m1"))
        compose.onNodeWithTag("borrower_status_m1", useUnmergedTree = true).assertTextEquals("offen")
        compose.onNodeWithTag("borrower_total_m1", useUnmergedTree = true).assertTextEquals("30 €")
        compose.onNodeWithTag("borrower_status_m2", useUnmergedTree = true).assertTextEquals("fertig")
        compose.onNodeWithTag("borrower_total_m3", useUnmergedTree = true).assertTextEquals("45 €")
        // Three tiles side by side on the ~320 dp emulator.
        val first = compose.onNodeWithTag("borrower_m1").getUnclippedBoundsInRoot()
        val third = compose.onNodeWithTag("borrower_m2").getUnclippedBoundsInRoot()
        assertEquals(first.top, third.top)
        assertTrue(third.left > first.right)
    }

    @Test
    fun explainsWhyThePinCantBeEnteredYet() {
        show(GameDaySamples.locked.copy(pinSet = false))
        compose.onNodeWithTag("gameday_hint").assertIsDisplayed()
        compose.onNodeWithTag("gameday_unlock").assertDoesNotExist()
    }

    @Test
    fun vorstandSetsThePinFromTheMenu() {
        val set = mutableListOf<String>()
        show(
            GameDaySamples.unlocked.copy(pinSet = false, pinSetBy = null, pinSetAt = null),
            isVorstand = true,
            onSetPin = { pin, done ->
                set += pin
                done()
            },
        )
        compose.onNodeWithText("Noch keine Tages-PIN festgelegt.").assertIsDisplayed()
        compose.onNodeWithTag("gameday_menu").performClick()
        compose.onNodeWithTag("gameday_set_pin").performClick()
        compose.onNodeWithTag("pin_input").performTextInput("123456")
        compose.onNodeWithTag("pin_ok").performClick()
        assertEquals(listOf("123456"), set)
        compose.onNodeWithTag("pin_dialog").assertDoesNotExist()
    }

    @Test
    fun closedGameDayCanOnlyBeReopenedByTheVorstand() {
        var reopened = 0
        show(GameDaySamples.unlocked.copy(closed = true), isVorstand = true, onReopen = { reopened++ })
        compose.onNodeWithText("Abgeschlossen").assertIsDisplayed()
        compose.onNodeWithTag("gameday_menu").performClick()
        compose.onNodeWithTag("gameday_set_pin").assertDoesNotExist()
        compose.onNodeWithTag("gameday_reopen").performClick()
        assertEquals(1, reopened)
    }

    @Test
    fun manualCloseShowsWhoClosedIt() {
        val day =
            GameDaySamples.unlocked.copy(
                closed = true,
                game = GameDaySamples.game.copy(gameDayClosed = GameDayClosedDto("2026-12-13T17:30:00.000Z", "Benji")),
            )
        show(day, isVorstand = true)
        compose.onNodeWithText("Abgeschlossen von Benji, SO 13.12.2026, 18:30 Uhr").assertIsDisplayed()
    }

    @Test
    fun gameDetailShowsTheGameDayButtonOnlyOnTheDayAndTheDayAfter() {
        var today by mutableStateOf(LocalDate.of(2026, 12, 12))
        compose.setContent {
            CpaVereinTheme {
                GameDetailContent(
                    LoadUiState(data = GameDaySamples.game, loading = false),
                    onBack = {},
                    onRetry = {},
                    onOpenGameDay = {},
                    today = today,
                )
            }
        }
        compose.onNodeWithTag("game_day_open").assertDoesNotExist()
        today = LocalDate.of(2026, 12, 13)
        compose.onNodeWithTag("game_day_open").assertIsDisplayed()
        today = LocalDate.of(2026, 12, 14)
        compose.onNodeWithTag("game_day_open").assertIsDisplayed()
        today = LocalDate.of(2026, 12, 15)
        compose.onNodeWithTag("game_day_open").assertDoesNotExist()
    }
}
