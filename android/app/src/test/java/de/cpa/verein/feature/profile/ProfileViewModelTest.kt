package de.cpa.verein.feature.profile

import de.cpa.verein.R
import de.cpa.verein.core.auth.AuthResult
import de.cpa.verein.feature.auth.FakeAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `starts with the current name and saves a trimmed new one`() {
        val auth = FakeAuth()
        val vm = ProfileViewModel(auth).apply { init("Anna") }
        assertEquals("Anna", vm.state.value.displayName)
        vm.onDisplayNameChange(" Anna B. ")
        vm.saveName()
        assertEquals(listOf("Anna B."), auth.nameChanges)
        assertEquals(R.string.profile_saved, vm.state.value.info)
    }

    @Test
    fun `refuses an empty name`() {
        val auth = FakeAuth()
        val vm = ProfileViewModel(auth).apply { init("Anna") }
        vm.onDisplayNameChange("  ")
        vm.saveName()
        assertEquals(R.string.error_name_required, vm.state.value.error)
        assertTrue(auth.nameChanges.isEmpty())
    }

    @Test
    fun `validates the new password before calling the server`() {
        val auth = FakeAuth()
        val vm = ProfileViewModel(auth)
        vm.changePassword()
        assertEquals(R.string.error_password_required, vm.state.value.error)
        vm.onCurrentPasswordChange("alt")
        vm.onNewPasswordChange("kurz")
        vm.onNewPasswordRepeatChange("kurz")
        vm.changePassword()
        assertEquals(R.string.error_password_short, vm.state.value.error)
        vm.onNewPasswordChange("lang-genug-1")
        vm.changePassword()
        assertEquals(R.string.error_password_mismatch, vm.state.value.error)
        assertTrue(auth.passwordChanges.isEmpty())
    }

    @Test
    fun `successful change clears the fields, a wrong current password keeps them`() {
        val auth = FakeAuth(AuthResult.Failure("WRONG_PASSWORD"))
        val vm =
            ProfileViewModel(auth).apply {
                onCurrentPasswordChange("falsch")
                onNewPasswordChange("lang-genug-1")
                onNewPasswordRepeatChange("lang-genug-1")
            }
        vm.changePassword()
        assertEquals(R.string.error_wrong_password, vm.state.value.error)
        assertEquals("falsch", vm.state.value.currentPassword)

        auth.result = AuthResult.Success
        vm.onCurrentPasswordChange("richtig")
        vm.changePassword()
        assertNull(vm.state.value.error)
        assertEquals(R.string.profile_password_changed, vm.state.value.info)
        assertEquals("", vm.state.value.currentPassword)
        assertEquals("", vm.state.value.newPassword)
        assertEquals(listOf("falsch" to "lang-genug-1", "richtig" to "lang-genug-1"), auth.passwordChanges)
    }
}
