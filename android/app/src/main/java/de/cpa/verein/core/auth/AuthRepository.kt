package de.cpa.verein.core.auth

import de.cpa.verein.core.network.ApiErrorBody
import de.cpa.verein.core.network.AuthApi
import de.cpa.verein.core.network.LoginRequest
import de.cpa.verein.core.network.RedeemRequest
import de.cpa.verein.core.network.RefreshRequest
import de.cpa.verein.core.network.TokenResponse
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

    override suspend fun login(
        email: String,
        password: String,
    ): AuthResult

    override suspend fun redeem(
        code: String,
        email: String,
        password: String,
    ): AuthResult

    suspend fun logout()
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

    override suspend fun logout() {
        val tokens = tokenStore.get()
        if (tokens != null) runCatching { api.logout(RefreshRequest(tokens.refreshToken)) }
        tokenStore.clear()
        session.loggedOut()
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
