package de.cpa.verein.core.network

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

/** CPA Tokens (SPEC-cpa-tokens): 1 token per 3 logged hours plus bookings. */
interface TokensApi {
    @GET("tokens")
    suspend fun mine(): TokenOverviewDto

    @GET("tokens/overview")
    suspend fun overview(): TokenBalancesDto

    @GET("tokens/members/{id}")
    suspend fun member(
        @Path("id") id: String,
    ): TokenOverviewDto

    @POST("tokens/members/{id}/bookings")
    suspend fun book(
        @Path("id") memberId: String,
        @Body body: BookingRequest,
    ): IdResponse

    @POST("tokens/bookings/{id}/cancel")
    suspend fun cancel(
        @Path("id") id: String,
    )
}

/**
 * One member's tokens. Hours ([totalMinutes], [months]) are missing when the caller may not see
 * that member's hours (Kassenwart looking at someone else). [pointsToNextToken] is all members see
 * of their points (SPEC-token-points), e.g. 7.5.
 */
@Serializable
data class TokenOverviewDto(
    val earned: Int,
    val spent: Int,
    val adjustments: Int,
    val balance: Int,
    val bookings: List<BookingDto>,
    val totalMinutes: Int? = null,
    val pointsToNextToken: Double? = null,
    val months: List<MonthMinutesDto>? = null,
    val member: TokenMemberDto? = null,
)

@Serializable
data class TokenMemberDto(
    val id: String,
    val displayName: String,
    val status: String,
)

@Serializable
data class MonthMinutesDto(
    /** "YYYY-MM" */
    val month: String,
    val minutes: Int,
)

@Serializable
data class BookingDto(
    val id: String,
    /** "spend", "bonus" or "correction" */
    val kind: String,
    /** Signed: spends are negative. */
    val amount: Int,
    val reason: String,
    val createdAt: String,
    val createdByName: String? = null,
    val cancelledAt: String? = null,
    val cancelledByName: String? = null,
)

@Serializable
data class TokenBalancesDto(
    val totals: TokenTotalsDto,
    val members: List<MemberTokensDto>,
)

@Serializable
data class TokenTotalsDto(
    val earned: Int,
    val spent: Int,
    val balance: Int,
)

@Serializable
data class MemberTokensDto(
    val memberId: String,
    val displayName: String,
    val status: String,
    val earned: Int,
    val spent: Int,
    val adjustments: Int,
    val balance: Int,
)

/** [amount] is positive for spend and bonus; signed for corrections. */
@Serializable
data class BookingRequest(
    val kind: String,
    val amount: Int,
    val reason: String,
)
