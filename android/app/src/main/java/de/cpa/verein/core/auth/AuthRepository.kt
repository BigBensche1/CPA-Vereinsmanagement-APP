package de.cpa.verein.core.auth

import de.cpa.verein.core.network.ApiErrorBody
import de.cpa.verein.core.network.AuthApi
import de.cpa.verein.core.network.GuestRegisterRequest
import de.cpa.verein.core.network.LoginRequest
import de.cpa.verein.core.network.RedeemRequest
import de.cpa.verein.core.network.RefreshRequest
import de.cpa.verein.core.network.TokenResponse
import de.cpa.verein.core.network.UpdateMeRequest
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException

sealed interface AuthResult {
    data object Success : AuthResult

    /** Backend error code, e.g. INVALID_CREDENTIALS, TOO_MANY_ATTEMPTS, INVALID_CODE, VALIDATION. */
    data class Failure(
        val code: String,
    ) : AuthResult

    data object Offline : AuthResult
}

/** What the screens need from authentication; lets ViewModels be tested with a fake. */
interface AuthGateway {
    suspend fun restoreSession()

    suspend fun login(
        email: String,
        password: String,
    ): AuthResult

    suspend fun redeem(
        code: String,
        email: String,
        password: String,
    ): AuthResult

    /** New guest account from a guest code (SPEC-guest-role), logged in right away. */
    suspend fun registerGuest(
        code: String,
        name: String,
        email: String,
        password: String,
    ): AuthResult

    suspend fun logout()

    /** Reloads the profile (incl. token balance) quietly; keeps the old one when offline. */
    suspend fun refreshMe()

    suspend fun updateDisplayName(name: String): AuthResult

    suspend fun changePassword(
        current: String,
        new: String,
    ): AuthResult
}

class AuthRepository(
    private val api: AuthApi,
    private val tokenStore: TokenStore,
    private val session: SessionManager,
) : AuthGateway {
    private val json = Json { ignoreUnknownKeys = true }

    /** On app start: logged in if stored tokens still work (refreshing them if needed). */
    override suspend fun restoreSession() {
        if (tokenStore.get() == null) return session.loggedOut()
        try {
            session.loggedIn(api.me())
        } catch (e: CancellationException) {
            throw e
        } catch (_: HttpException) {
            tokenStore.clear()
            session.loggedOut()
        } catch (_: IOException) {
            // Offline at start: stay logged out of the UI until the next attempt; tokens are kept.
            session.loggedOut()
        }
    }

    override suspend fun login(
        email: String,
        password: String,
    ): AuthResult = authenticate { api.login(LoginRequest(email.trim(), password)) }

    override suspend fun redeem(
        code: String,
        email: String,
        password: String,
    ): AuthResult = authenticate { api.redeem(RedeemRequest(code.trim(), email.trim(), password)) }

    override suspend fun registerGuest(
        code: String,
        name: String,
        email: String,
        password: String,
    ): AuthResult =
        authenticate { api.guestRegister(GuestRegisterRequest(code.trim(), name.trim(), email.trim(), password)) }

    override suspend fun logout() {
        val tokens = tokenStore.get()
        if (tokens != null) runCatching { api.logout(RefreshRequest(tokens.refreshToken)) }
        tokenStore.clear()
        session.loggedOut()
    }

    override suspend fun refreshMe() {
        try {
            session.loggedIn(api.me())
        } catch (e: CancellationException) {
            throw e
        } catch (_: HttpException) {
            // An expired session is handled by the authenticator; nothing to show here.
        } catch (_: IOException) {
            // Offline: keep showing the last known balance.
        }
    }

    override suspend fun updateDisplayName(name: String): AuthResult =
        call {
            api.updateMe(UpdateMeRequest(displayName = name.trim()))
            session.loggedIn(api.me())
        }

    /** The server ends all sessions and returns a new pair for this device. */
    override suspend fun changePassword(
        current: String,
        new: String,
    ): AuthResult =
        call {
            val response = api.updateMe(UpdateMeRequest(currentPassword = current, newPassword = new))
            response.tokens?.let { tokenStore.save(Tokens(it.accessToken, it.refreshToken)) }
        }

    private suspend fun call(block: suspend () -> Unit): AuthResult =
        try {
            block()
            AuthResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            AuthResult.Failure(errorCode(e))
        } catch (_: IOException) {
            AuthResult.Offline
        }

    private suspend fun authenticate(call: suspend () -> TokenResponse): AuthResult =
        try {
            val tokens = call()
            tokenStore.save(Tokens(tokens.accessToken, tokens.refreshToken))
            session.loggedIn(api.me())
            AuthResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            AuthResult.Failure(errorCode(e))
        } catch (_: IOException) {
            AuthResult.Offline
        }

    private fun errorCode(e: HttpException): String =
        e
            .response()
            ?.errorBody()
            ?.string()
            ?.let { runCatching { json.decodeFromString<ApiErrorBody>(it).error.code }.getOrNull() }
            ?: "HTTP_${e.code()}"
}
