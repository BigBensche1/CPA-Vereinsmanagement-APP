package de.cpa.verein.core.network

import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Query

/** Vorstand dashboard (SPEC-vorstand-dashboard): every section in one read-only call. */
interface DashboardApi {
    @GET("dashboard")
    suspend fun dashboard(
        @Query("year") year: Int,
    ): DashboardDto
}

/**
 * A section is null when it failed on the server; its name is then in [failed]. [nextGame] is
 * also null when no game is planned, which is told apart by [failed].
 */
@Serializable
data class DashboardDto(
    val year: Int,
    val finances: DashboardFinancesDto? = null,
    val open: DashboardOpenDto? = null,
    val nextGame: DashboardGameDto? = null,
    val time: DashboardTimeDto? = null,
    val members: DashboardMembersDto? = null,
    val failed: List<String> = emptyList(),
)

@Serializable
data class DashboardFinancesDto(
    val balances: DashboardBalancesDto,
    val currentMonth: DashboardMonthDto,
    val months: List<DashboardMonthDto>,
    val topExpenses: List<DashboardCategoryDto>,
)

@Serializable
data class DashboardBalancesDto(
    val vereinskontoCents: Long,
    val barkasseCents: Long,
    val totalCents: Long,
)

/** [month] is "2026-12". */
@Serializable
data class DashboardMonthDto(
    val month: String,
    val incomeCents: Long,
    val expenseCents: Long,
)

@Serializable
data class DashboardCategoryDto(
    val categoryId: String,
    val name: String,
    val cents: Long,
)

@Serializable
data class DashboardOpenDto(
    val unbookedGameDays: List<DashboardOpenGameDto>,
    val gearOut: List<DashboardOpenGameDto>,
    val inRepair: DashboardRepairDto,
    val unpaidGameDays: List<DashboardOpenGameDto>,
) {
    val isEmpty: Boolean
        get() = unbookedGameDays.isEmpty() && gearOut.isEmpty() && inRepair.items == 0 && unpaidGameDays.isEmpty()
}

/** A game day with something open: [openCents] money, or [quantity] units still handed out. */
@Serializable
data class DashboardOpenGameDto(
    val gameId: String,
    val startsAt: String,
    val fieldName: String,
    val openCents: Long? = null,
    val quantity: Int? = null,
)

@Serializable
data class DashboardRepairDto(
    val items: Int,
    val quantity: Int,
)

@Serializable
data class DashboardGameDto(
    val id: String,
    val startsAt: String,
    val fieldName: String,
    val maxPlayers: Int? = null,
    val persons: Int,
    val reserved: Int,
)

@Serializable
data class DashboardTimeDto(
    val monthMinutes: Int,
    val yearMinutes: Int,
    val top: List<DashboardTopMemberDto>,
    val tokens: DashboardTokensDto,
)

@Serializable
data class DashboardTopMemberDto(
    val memberId: String,
    val displayName: String,
    val minutes: Int,
)

@Serializable
data class DashboardTokensDto(
    val earned: Int,
    val spent: Int,
    val balance: Int,
)

@Serializable
data class DashboardMembersDto(
    val active: Int,
    val invited: Int,
    val deactivated: Int,
    val guests: Int,
    val newThisYear: Int,
)
