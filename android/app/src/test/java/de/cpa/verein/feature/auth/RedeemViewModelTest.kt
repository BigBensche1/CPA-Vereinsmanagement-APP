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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RedeemViewModelTest {
    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun filled(auth: FakeAuth) =
        RedeemViewModel(auth).apply {
            onCodeChange("abcd2345")
            onEmailChange("neu@cpa.example")
            onPasswordChange("lang-genug-123")
            onPasswordRepeatChange("lang-genug-123")
        }

    private fun assertRejected(
        expected: Int,
        change: RedeemViewModel.() -> Unit,
    ) {
        val auth = FakeAuth()
        val vm = filled(auth).apply(change)
        vm.submit()
        assertEquals(expected, vm.state.value.error)
        assertTrue(auth.redeems.isEmpty())
    }

    @Test
    fun `validates code, email, password length and repetition before calling the server`() {
        assertRejected(R.string.error_code_required) { onCodeChange(" ") }
        assertRejected(R.string.error_email_invalid) { onEmailChange("neu") }
        assertRejected(R.string.error_password_short) {
            onPasswordChange("kurz")
            onPasswordRepeatChange("kurz")
        }
        assertRejected(R.string.error_password_mismatch) { onPasswordRepeatChange("anders-anders") }
    }

    @Test
    fun `sends the upper-cased code and shows no error on success`() {
        val auth = FakeAuth(AuthResult.Success)
        val vm = filled(auth)
        vm.submit()
        assertEquals(listOf(Triple("ABCD2345", "neu@cpa.example", "lang-genug-123")), auth.redeems)
        assertNull(vm.state.value.error)
    }

    @Test
    fun `an invalid code shows the code message`() {
        val vm = filled(FakeAuth(AuthResult.Failure("INVALID_CODE")))
        vm.submit()
        assertEquals(R.string.error_invalid_code, vm.state.value.error)
    }

    @Test
    fun `a guest code needs a name and registers a new guest instead of redeeming`() {
        val auth = FakeAuth(AuthResult.Success)
        val vm = filled(auth)
        vm.onGuestChange(true)
        vm.submit()
        assertEquals(R.string.error_name_required, vm.state.value.error)
        vm.onNameChange("Gina Gast")
        vm.submit()
        assertEquals(
            listOf(listOf("ABCD2345", "Gina Gast", "neu@cpa.example", "lang-genug-123")),
            auth.guestRegistrations,
        )
        assertEquals(emptyList<Triple<String, String, String>>(), auth.redeems)
    }

    @Test
    fun `a taken email says so`() {
        val vm = filled(FakeAuth(AuthResult.Failure("EMAIL_TAKEN")))
        vm.onGuestChange(true)
        vm.onNameChange("Gina")
        vm.submit()
        assertEquals(R.string.error_email_taken, vm.state.value.error)
    }
}
