package de.cpa.verein.core.auth

import de.cpa.verein.core.network.RefreshApi
import de.cpa.verein.core.network.RefreshRequest
import de.cpa.verein.core.network.TokenResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.HttpException
import retrofit2.Response

class TokenAuthenticatorTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val server = MockWebServer()

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() {
        server.close()
        scope.cancel()
    }

    private fun client(refreshApi: RefreshApi): Pair<OkHttpClient, TokenStore> {
        val store = testTokenStore(tmp.newFolder(), scope)
        runBlocking { store.save(Tokens("old", "r1")) }
        val refresher = TokenRefresher(store, refreshApi, SessionManager())
        val client =
            OkHttpClient
                .Builder()
                .addInterceptor(AuthInterceptor(store))
                .authenticator(TokenAuthenticator(refresher))
                .build()
        return client to store
    }

    private fun get(client: OkHttpClient) =
        client.newCall(Request.Builder().url(server.url("/api/v1/me")).build()).execute()

    @Test
    fun `adds the token, refreshes on 401 and retries once with the new token`() {
        server.enqueue(MockResponse.Builder().code(401).build())
        server.enqueue(
            MockResponse
                .Builder()
                .code(200)
                .body("{}")
                .build(),
        )
        val (client, _) =
            client(
                object : RefreshApi {
                    override suspend fun refresh(body: RefreshRequest) = TokenResponse("new", "r2", 900)
                },
            )

        get(client).use { assertEquals(200, it.code) }

        assertEquals("Bearer old", server.takeRequest().headers["Authorization"])
        assertEquals("Bearer new", server.takeRequest().headers["Authorization"])
    }

    @Test
    fun `gives up with 401 when the refresh is rejected, without looping`() {
        server.enqueue(MockResponse.Builder().code(401).build())
        val (client, store) =
            client(
                object : RefreshApi {
                    override suspend fun refresh(body: RefreshRequest): TokenResponse =
                        throw HttpException(Response.error<Any>(401, "{}".toResponseBody()))
                },
            )

        get(client).use { assertEquals(401, it.code) }
        assertEquals(1, server.requestCount)
        assertEquals(null, runBlocking { store.get() })
    }

    @Test
    fun `retries at most once when the new token is refused too`() {
        repeat(3) { server.enqueue(MockResponse.Builder().code(401).build()) }
        val (client, _) =
            client(
                object : RefreshApi {
                    override suspend fun refresh(body: RefreshRequest) = TokenResponse("new", "r2", 900)
                },
            )

        get(client).use { assertEquals(401, it.code) }
        assertEquals(2, server.requestCount)
    }
}
