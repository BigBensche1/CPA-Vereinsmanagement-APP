package de.cpa.verein.core.auth

import de.cpa.verein.core.network.RefreshApi
import de.cpa.verein.core.network.RefreshRequest
import de.cpa.verein.core.network.TokenResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class TokenRefresherTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @After
    fun tearDown() = scope.cancel()

    private class FakeRefreshApi(
        val behaviour: suspend (RefreshRequest) -> TokenResponse,
    ) : RefreshApi {
        val calls = AtomicInteger()

        override suspend fun refresh(body: RefreshRequest): TokenResponse {
            calls.incrementAndGet()
            return behaviour(body)
        }
    }

    private fun http(code: Int) = HttpException(Response.error<Any>(code, "{}".toResponseBody()))

    @Test
    fun `parallel 401s trigger exactly one refresh and all get the new token`() =
        runBlocking {
            val store = testTokenStore(tmp.newFolder(), scope).apply { save(Tokens("old", "r1")) }
            val api =
                FakeRefreshApi {
                    delay(50)
                    TokenResponse("new", "r2", 900)
                }
            val refresher = TokenRefresher(store, api, SessionManager())

            val results = (1..10).map { async(Dispatchers.Default) { refresher.refresh("old") } }.awaitAll()

            assertEquals(1, api.calls.get())
            assertEquals(List(10) { "new" }, results)
            assertEquals(Tokens("new", "r2"), store.get())
        }

    @Test
    fun `a rejected refresh token logs the user out`() =
        runBlocking {
            val store = testTokenStore(tmp.newFolder(), scope).apply { save(Tokens("old", "r1")) }
            val session = SessionManager()
            val refresher = TokenRefresher(store, FakeRefreshApi { throw http(401) }, session)

            assertNull(refresher.refresh("old"))
            assertNull(store.get())
            assertEquals(SessionState.LoggedOut, session.state.value)
        }

    @Test
    fun `being offline keeps the session`() =
        runBlocking {
            val store = testTokenStore(tmp.newFolder(), scope).apply { save(Tokens("old", "r1")) }
            val session = SessionManager()
            val refresher = TokenRefresher(store, FakeRefreshApi { throw IOException("offline") }, session)

            assertNull(refresher.refresh("old"))
            assertEquals(Tokens("old", "r1"), store.get())
            assertEquals(SessionState.Unknown, session.state.value)
        }

    @Test
    fun `without stored tokens nothing is refreshed`() =
        runBlocking {
            val api = FakeRefreshApi { TokenResponse("x", "y", 900) }
            val refresher = TokenRefresher(testTokenStore(tmp.newFolder(), scope), api, SessionManager())
            assertNull(refresher.refresh("old"))
            assertEquals(0, api.calls.get())
        }
}
