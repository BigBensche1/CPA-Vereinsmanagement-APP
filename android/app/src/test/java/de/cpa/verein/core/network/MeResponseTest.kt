package de.cpa.verein.core.network

import org.junit.Assert.assertEquals
import org.junit.Test

class MeResponseTest {
    private val base = """"id":"1","email":"a@cpa.example","displayName":"A","roles":["MITGLIED"],"permissions":[]"""

    @Test
    fun readsTokenBalance() {
        val me = ApiModule.json.decodeFromString<MeResponse>("{$base,\"tokenBalance\":25}")
        assertEquals(25, me.tokenBalance)
    }

    @Test
    fun olderBackendWithoutTokenBalanceCountsAsZero() {
        val me = ApiModule.json.decodeFromString<MeResponse>("{$base}")
        assertEquals(0, me.tokenBalance)
    }
}
