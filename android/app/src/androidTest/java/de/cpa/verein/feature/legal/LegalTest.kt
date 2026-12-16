package de.cpa.verein.feature.legal

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import de.cpa.verein.core.network.GameDto
import de.cpa.verein.core.network.GameFieldDto
import de.cpa.verein.core.network.LegalDocumentDto
import de.cpa.verein.core.network.LegalOverviewDto
import de.cpa.verein.core.network.LegalStatsDto
import de.cpa.verein.core.network.LegalVersionDto
import de.cpa.verein.feature.auth.LoginContent
import de.cpa.verein.feature.auth.LoginUiState
import de.cpa.verein.feature.calendar.GameDetailContent
import de.cpa.verein.feature.tokens.LoadUiState
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** SPEC-legal: accept pop-up before signing up, Rechtliches screen, login-screen links. */
class LegalTest {
    @get:Rule
    val compose = createComposeRule()

    private val game =
        GameDto(
            "g1",
            "2026-12-14T09:00:00.000Z",
            GameFieldDto("f1", "Waldgelände", "Achleiten 10"),
            signedUpCount = 5,
            maxPlayers = 24,
        )

    private fun version(doc: String) = LegalVersionDto("v-$doc", doc, "# $doc\n- Punkt eins", "2026-12-15T10:00:00Z")

    private fun overview(required: Boolean) =
        LegalOverviewDto(
            listOf(
                LegalDocumentDto("AGB", version("AGB")),
                LegalDocumentDto("DATENSCHUTZ", version("DATENSCHUTZ")),
                LegalDocumentDto("IMPRESSUM", null),
            ),
            acceptanceRequired = required,
        )

    private fun showGame(
        required: Boolean,
        accepted: MutableList<Unit>,
    ) = compose.setContent {
        CpaVereinTheme {
            GameDetailContent(
                LoadUiState(data = game, loading = false),
                onBack = {},
                onRetry = {},
                onSignUp = { _, done -> done() },
                terms =
                    TermsUi(overview(required), busy = false, error = null) { done ->
                        accepted += Unit
                        done()
                    },
            )
        }
    }

    @Test
    fun signUpAsksToAcceptFirstThenContinues() {
        val accepted = mutableListOf<Unit>()
        showGame(required = true, accepted)
        compose.onNodeWithTag("signup_join").performClick()
        compose.onNodeWithTag("terms_dialog").assertIsDisplayed()
        compose.onNodeWithTag("signup_confirm").assertDoesNotExist()
        compose.onNodeWithTag("terms_accept").assertIsNotEnabled()
        compose.onNodeWithTag("terms_check").performClick()
        compose.onNodeWithTag("terms_accept").assertIsEnabled().performClick()
        assertEquals(1, accepted.size)
        compose.onNodeWithTag("terms_dialog").assertDoesNotExist()
        compose.onNodeWithTag("signup_confirm").assertIsDisplayed()
    }

    @Test
    fun alreadyAcceptedGoesStraightToSignUp() {
        val accepted = mutableListOf<Unit>()
        showGame(required = false, accepted)
        compose.onNodeWithTag("signup_join").performClick()
        compose.onNodeWithTag("terms_dialog").assertDoesNotExist()
        compose.onNodeWithTag("signup_confirm").assertIsDisplayed()
    }

    @Test
    fun vorstandSeesTextsCountsAndPublishWarning() {
        val published = mutableListOf<Pair<LegalDoc, String>>()
        compose.setContent {
            CpaVereinTheme {
                LegalContent(
                    state =
                        LegalUiState(
                            overview = overview(false),
                            stats = LegalStatsDto(41, 23, emptyList()),
                            loading = false,
                        ),
                    onBack = {},
                    onPublish = { doc, text, done ->
                        published += doc to text
                        done()
                    },
                )
            }
        }
        compose.onNodeWithText("Noch nicht verfügbar").assertIsDisplayed()
        compose.onNodeWithText("23 von 41 akzeptiert").assertIsDisplayed()
        compose.onNodeWithTag("legal_tile_AGB").performClick()
        compose.onNodeWithTag("legal_doc_AGB").assertIsDisplayed()
        compose.onNodeWithText("Punkt eins", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("legal_doc_close").performClick()

        compose.onNodeWithTag("legal_menu_AGB").performClick()
        compose.onNodeWithTag("legal_edit_AGB").performClick()
        compose.onNodeWithTag("legal_text").performTextReplacement("AGB neu")
        compose.onNodeWithTag("legal_publish").performClick()
        // AGB: first tap only warns that everyone must accept again.
        compose.onNodeWithTag("legal_publish_warning").assertIsDisplayed()
        assertEquals(emptyList<Pair<LegalDoc, String>>(), published)
        compose.onNodeWithTag("legal_publish").performClick()
        assertEquals(listOf(LegalDoc.AGB to "AGB neu"), published)
        compose.onNodeWithTag("legal_edit_dialog").assertDoesNotExist()
    }

    @Test
    fun loginScreenLinksToImpressumAndDatenschutz() {
        val opened = mutableListOf<LegalDoc>()
        compose.setContent {
            CpaVereinTheme {
                LoginContent(LoginUiState(), {}, {}, {}, {}, onOpenLegal = { opened += it })
            }
        }
        compose.onNodeWithTag("login_legal_IMPRESSUM").performClick()
        compose.onNodeWithTag("login_legal_DATENSCHUTZ").performClick()
        assertEquals(listOf(LegalDoc.IMPRESSUM, LegalDoc.DATENSCHUTZ), opened)
    }
}
