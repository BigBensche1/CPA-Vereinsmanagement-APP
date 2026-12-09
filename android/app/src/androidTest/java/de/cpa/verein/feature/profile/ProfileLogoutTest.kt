package de.cpa.verein.feature.profile

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.cpa.verein.core.network.MeResponse
import de.cpa.verein.ui.theme.CpaVereinTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ProfileLogoutTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun logoutButtonIsInProfile() {
        var loggedOut = false
        compose.setContent {
            CpaVereinTheme {
                ProfileContent(
                    me = MeResponse("1", "anna@cpa.example", "Anna", listOf("MITGLIED"), listOf("profile.own")),
                    state = ProfileUiState(displayName = "Anna"),
                    onBack = {},
                    onDisplayNameChange = {},
                    onSaveName = {},
                    onCurrentPasswordChange = {},
                    onNewPasswordChange = {},
                    onNewPasswordRepeatChange = {},
                    onChangePassword = {},
                    onLogout = { loggedOut = true },
                )
            }
        }
        compose.onNodeWithTag("profile_logout").performScrollTo().performClick()
        assertTrue(loggedOut)
    }
}
