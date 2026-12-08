package de.cpa.verein.feature.auth

import de.cpa.verein.R
import de.cpa.verein.core.auth.AuthResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {
    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun vm(auth: FakeAuth) =
        LoginViewModel(auth).apply {
            onEmailChange("anna@cpa.example")
            onPasswordChange("geheim-geheim")
        }

    @Test
    fun `invalid email is caught before calling the server`() {
        val auth = FakeAuth()
        val vm = vm(auth).apply { onEmailChange("anna") }
        vm.submit()
        assertEquals(R.string.error_email_invalid, vm.state.value.error)
        assertTrue(auth.logins.isEmpty())
    }

    @Test
    fun `empty password is caught before calling the server`() {
        val auth = FakeAuth()
        val vm = vm(auth).apply { onPasswordChange("") }
        vm.submit()
        assertEquals(R.string.error_password_required, vm.state.value.error)
        assertTrue(auth.logins.isEmpty())
    }

    @Test
    fun `successful login calls the server once and shows no error`() {
        val auth = FakeAuth(AuthResult.Success)
        val vm = vm(auth)
        vm.submit()
        assertEquals(listOf("anna@cpa.example" to "geheim-geheim"), auth.logins)
        assertNull(vm.state.value.error)
        assertFalse(vm.state.value.submitting)
    }

    @Test
    fun `wrong password shows the message and clears the password field`() {
        val vm = vm(FakeAuth(AuthResult.Failure("INVALID_CREDENTIALS")))
        vm.submit()
        assertEquals(R.string.error_invalid_credentials, vm.state.value.error)
        assertEquals("", vm.state.value.password)
    }

    @Test
    fun `lockout and offline get their own messages`() {
        val locked = vm(FakeAuth(AuthResult.Failure("TOO_MANY_ATTEMPTS"))).apply { submit() }
        assertEquals(R.string.error_too_many_attempts, locked.state.value.error)
        val offline = vm(FakeAuth(AuthResult.Offline)).apply { submit() }
        assertEquals(R.string.error_offline, offline.state.value.error)
        val unknown = vm(FakeAuth(AuthResult.Failure("HTTP_500"))).apply { submit() }
        assertEquals(R.string.error_unexpected, unknown.state.value.error)
    }

    @Test
    fun `typing clears the error`() {
        val vm = vm(FakeAuth(AuthResult.Failure("INVALID_CREDENTIALS"))).apply { submit() }
        vm.onPasswordChange("x")
        assertNull(vm.state.value.error)
    }
}
