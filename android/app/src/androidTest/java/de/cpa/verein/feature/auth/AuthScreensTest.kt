package de.cpa.verein.feature.auth

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.cpa.verein.R
import de.cpa.verein.core.network.MeResponse
import de.cpa.verein.feature.home.HomeContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AuthScreensTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun loginForm_forwardsInputAndShowsError() {
        val typed = mutableListOf<String>()
        var submitted = false
        compose.setContent {
            LoginContent(
                state = LoginUiState(error = R.string.error_invalid_credentials),
                onEmailChange = { typed += it },
                onPasswordChange = {},
                onSubmit = { submitted = true },
                onRedeemCode = {},
            )
        }
        compose.onNodeWithTag("auth_error").assertTextContains("E-Mail oder Passwort ist falsch.")
        compose.onNodeWithTag("login_email").performTextInput("anna@cpa.example")
        compose.onNodeWithTag("login_submit").performClick()
        assertEquals(listOf("anna@cpa.example"), typed)
        assertTrue(submitted)
    }

    @Test
    fun login_showsTheCpaLogo() {
        compose.setContent { LoginContent(LoginUiState(), {}, {}, {}, {}) }
        compose.onNodeWithContentDescription("CPA Covert Phantoms Airsoft Logo").assertIsDisplayed()
    }

    @Test
    fun loginForm_disablesButtonWhileSubmitting() {
        compose.setContent {
            LoginContent(LoginUiState(submitting = true), {}, {}, {}, {})
        }
        compose.onNodeWithTag("login_submit").assertIsNotEnabled()
    }

    @Test
    fun loginForm_opensRedeem() {
        var opened = false
        compose.setContent { LoginContent(LoginUiState(), {}, {}, {}, { opened = true }) }
        compose.onNodeWithTag("login_to_redeem").performClick()
        assertTrue(opened)
    }

    @Test
    fun redeemForm_showsErrorAndHint() {
        compose.setContent {
            RedeemContent(RedeemUiState(error = R.string.error_invalid_code), {}, {}, {}, {}, {}, {})
        }
        compose.onNodeWithText("Der Code ist ungültig, abgelaufen oder bereits benutzt.").assertIsDisplayed()
        compose.onNodeWithText("Den Code bekommst du vom Vorstand. Er ist 7 Tage gültig.").assertIsDisplayed()
    }

    @Test
    fun home_showsNameAndRolesAndLogsOut() {
        var loggedOut = false
        compose.setContent {
            HomeContent(
                me = MeResponse("1", "anna@cpa.example", "Anna", listOf("MITGLIED", "VORSTAND"), emptyList()),
                onLogout = { loggedOut = true },
            )
        }
        compose.onNodeWithText("Hallo, Anna").assertIsDisplayed()
        compose.onNodeWithTag("home_roles").assertTextContains("Rollen: Mitglied, Vorstand")
        compose.onNodeWithTag("home_logout").performClick()
        assertTrue(loggedOut)
    }
}
