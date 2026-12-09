package de.cpa.verein.core.auth

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TokenStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val scopes = mutableListOf<CoroutineScope>()

    private fun newScope() = CoroutineScope(Dispatchers.IO + SupervisorJob()).also { scopes += it }

    @After
    fun tearDown() = scopes.forEach { it.cancel() }

    @Test
    fun `saved tokens survive a restart and are not stored in plain text`() =
        runBlocking {
            val dir = tmp.newFolder()
            val tokens = Tokens("access-SECRET-123", "refresh-SECRET-456")
            testTokenStore(dir, newScope()).save(tokens)

            val onDisk = File(dir, "auth.preferences_pb").readBytes().toString(Charsets.ISO_8859_1)
            assertFalse(onDisk.contains("access-SECRET-123"))
            assertFalse(onDisk.contains("refresh-SECRET-456"))

            // DataStore allows one active instance per file: wait until the first one is fully shut down.
            scopes.first().coroutineContext[Job]!!.cancelAndJoin()
            assertEquals(tokens, testTokenStore(dir, newScope()).get())
        }

    @Test
    fun `clear removes the tokens`() =
        runBlocking {
            val store = testTokenStore(tmp.newFolder(), newScope())
            store.save(Tokens("a", "r"))
            store.clear()
            assertNull(store.get())
        }
}
