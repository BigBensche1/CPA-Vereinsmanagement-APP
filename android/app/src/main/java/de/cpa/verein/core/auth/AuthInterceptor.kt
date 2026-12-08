package de.cpa.verein.core.auth

import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

/** Adds the stored access token to every request. */
class AuthInterceptor(
    private val tokenStore: TokenStore,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val token = runBlocking { tokenStore.get()?.accessToken }
        val request =
            if (token == null) {
                chain.request()
            } else {
                chain
                    .request()
                    .newBuilder()
                    .header("Authorization", "Bearer $token")
                    .build()
            }
        return chain.proceed(request)
    }
}

/** On 401: refresh once and retry the request with the new token; otherwise give up. */
class TokenAuthenticator(
    private val refresher: TokenRefresher,
) : Authenticator {
    override fun authenticate(
        route: Route?,
        response: Response,
    ): Request? {
        if (response.priorResponse != null) return null // already retried once
        val failed = response.request.header("Authorization")?.removePrefix("Bearer ")
        val fresh = runBlocking { refresher.refresh(failed) } ?: return null
        return response.request
            .newBuilder()
            .header("Authorization", "Bearer $fresh")
            .build()
    }
}
