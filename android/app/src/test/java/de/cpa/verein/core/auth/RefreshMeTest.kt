package de.cpa.verein.core.auth

import de.cpa.verein.core.network.AuthApi
import de.cpa.verein.core.network.GuestRegisterRequest
import de.cpa.verein.core.network.LoginRequest
import de.cpa.verein.core.network.MeResponse
import de.cpa.verein.core.network.RedeemRequest
import de.cpa.verein.core.network.RefreshRequest
import de.cpa.verein.core.network.TokenResponse
import de.cpa.verein.core.network.UpdateMeRequest
import de.cpa.verein.core.network.UpdateMeResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class RefreshMeTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @After
    fun tearDown() = scope.cancel()

    private class MeApi(
        var me: () -> MeResponse,
    ) : AuthApi {
        override suspend fun login(body: LoginRequest): TokenResponse = error("unused")

        override suspend fun redeem(body: RedeemRequest): TokenResponse = error("unused")

        override suspend fun guestRegister(body: GuestRegisterRequest): TokenResponse = error("unused")

        override suspend fun logout(body: RefreshRequest) = Unit

        override suspend fun me(): MeResponse = me.invoke()

        override suspend fun updateMe(body: UpdateMeRequest): UpdateMeResponse = error("unused")
    }

    private fun me(balance: Int) = MeResponse("1", "a@cpa.example", "Anna", listOf("MITGLIED"), emptyList(), balance)

    @Test
    fun `refreshMe updates the token balance and keeps the old one when offline`() =
        runBlocking {
            val session = SessionManager().apply { loggedIn(me(1)) }
            val api = MeApi { me(4) }
            val repo = AuthRepository(api, testTokenStore(tmp.newFolder(), scope), session)

            repo.refreshMe()
            assertEquals(4, (session.state.value as SessionState.LoggedIn).me.tokenBalance)

            api.me = { throw IOException("offline") }
            repo.refreshMe()
            assertEquals(4, (session.state.value as SessionState.LoggedIn).me.tokenBalance)
        }
}
