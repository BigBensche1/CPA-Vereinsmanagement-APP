package de.cpa.verein.core.auth

import de.cpa.verein.core.network.RefreshApi
import de.cpa.verein.core.network.RefreshRequest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import java.io.IOException

/**
 * Refreshes the access token at most once for a burst of parallel 401s: callers pass the token that
 * failed; if another caller already replaced it, they get the new one without a second refresh.
 */
class TokenRefresher(
    private val tokenStore: TokenStore,
    private val refreshApi: RefreshApi,
    private val session: SessionManager,
) {
    private val mutex = Mutex()

    /** Returns a fresh access token, or null if the session is gone (user must log in again). */
    suspend fun refresh(failedAccessToken: String?): String? =
        mutex.withLock {
            val current = tokenStore.get() ?: return@withLock null
            if (current.accessToken != failedAccessToken) return@withLock current.accessToken

            try {
                val response = refreshApi.refresh(RefreshRequest(current.refreshToken))
                tokenStore.save(Tokens(response.accessToken, response.refreshToken))
                response.accessToken
            } catch (e: HttpException) {
                if (e.code() == 401) {
                    tokenStore.clear()
                    session.loggedOut()
                }
                null
            } catch (_: IOException) {
                // Offline: keep the session, the request just fails this time.
                null
            }
        }
}
