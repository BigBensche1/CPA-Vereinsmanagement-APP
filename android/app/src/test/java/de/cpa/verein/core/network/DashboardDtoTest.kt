package de.cpa.verein.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardDtoTest {
    // Shape as GET /dashboard returns it (backend/src/dashboard/service.ts).
    private val json =
        """
        {"year":2026,
         "finances":{"balances":{"vereinskontoCents":1200,"barkasseCents":-200,"totalCents":1000},
           "currentMonth":{"month":"2026-12","incomeCents":500,"expenseCents":100},
           "months":[{"month":"2026-01","incomeCents":0,"expenseCents":0}],
           "topExpenses":[{"categoryId":"c","name":"Miete","cents":100}]},
         "open":{"unbookedGameDays":[{"gameId":"g","startsAt":"2026-12-14T09:00:00.000Z","fieldName":"Wald","openCents":3000}],
           "gearOut":[{"gameId":"g","startsAt":"2026-12-14T09:00:00.000Z","fieldName":"Wald","quantity":2}],
           "inRepair":{"items":0,"quantity":0},"unpaidGameDays":[]},
         "nextGame":null,
         "time":{"monthMinutes":60,"yearMinutes":120,"top":[{"memberId":"m","displayName":"Anna","minutes":120}],
           "tokens":{"earned":1,"spent":0,"balance":1}},
         "members":{"active":3,"invited":1,"deactivated":0,"guests":2,"newThisYear":1},
         "failed":[]}
        """.trimIndent()

    @Test
    fun readsEverySection() {
        val d = ApiModule.json.decodeFromString<DashboardDto>(json)
        assertEquals(-200L, d.finances!!.balances.barkasseCents)
        assertEquals(
            3000L,
            d.open!!
                .unbookedGameDays
                .single()
                .openCents,
        )
        assertEquals(
            2,
            d.open!!
                .gearOut
                .single()
                .quantity,
        )
        assertNull(d.nextGame)
        assertEquals(
            "Anna",
            d.time!!
                .top
                .single()
                .displayName,
        )
        assertEquals(2, d.members!!.guests)
        assertTrue(d.failed.isEmpty())
    }

    @Test
    fun openItemsAreEmptyOnlyWhenNothingIsOpen() {
        val none = DashboardOpenDto(emptyList(), emptyList(), DashboardRepairDto(0, 0), emptyList())
        assertTrue(none.isEmpty)
        assertEquals(false, none.copy(inRepair = DashboardRepairDto(1, 1)).isEmpty)
    }
}
