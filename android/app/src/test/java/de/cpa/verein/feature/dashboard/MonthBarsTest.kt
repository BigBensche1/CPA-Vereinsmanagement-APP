package de.cpa.verein.feature.dashboard

import de.cpa.verein.core.network.DashboardMonthDto
import org.junit.Assert.assertEquals
import org.junit.Test

class MonthBarsTest {
    private fun month(
        income: Long,
        expense: Long,
    ) = DashboardMonthDto("2026-01", income, expense)

    @Test
    fun scalesIncomeAndExpenseToTheLargestMonth() {
        val heights = barHeights(listOf(month(5_000, 10_000), month(2_500, 0)))
        assertEquals(listOf(BarHeights(0.5f, 1f), BarHeights(0.25f, 0f)), heights)
    }

    @Test
    fun aYearWithoutBookingsHasNoBars() {
        assertEquals(List(12) { BarHeights(0f, 0f) }, barHeights(List(12) { month(0, 0) }))
    }
}
