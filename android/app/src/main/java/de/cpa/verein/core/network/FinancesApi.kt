package de.cpa.verein.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** Finanzen (SPEC-finances): Kassenwart books, Vorstand reads. Amounts are euro cents. */
interface FinancesApi {
    @GET("finances/summary")
    suspend fun summary(
        @Query("account") account: String? = null,
        @Query("kind") kind: String? = null,
        @Query("categoryId") categoryId: String? = null,
        @Query("month") month: String? = null,
    ): FinanceSummaryDto

    @GET("finances/bookings")
    suspend fun bookings(
        @Query("account") account: String? = null,
        @Query("kind") kind: String? = null,
        @Query("categoryId") categoryId: String? = null,
        @Query("month") month: String? = null,
    ): List<FinanceBookingDto>

    @POST("finances/bookings")
    suspend fun book(
        @Body body: FinanceBookingRequest,
    ): FinanceBookingDto

    @POST("finances/bookings/{id}/cancel")
    suspend fun cancel(
        @Path("id") id: String,
    ): FinanceBookingDto

    @GET("finances/gameday-suggestions")
    suspend fun gameDaySuggestions(): List<GameDaySuggestionDto>

    /** Each part's Barkasse + Vereinskonto must equal its open amount (else SPLIT_MISMATCH). */
    @POST("finances/gameday-suggestions/{gameId}")
    suspend fun bookGameDay(
        @Path("gameId") gameId: String,
        @Body body: GameDaySplitRequest,
    )

    /** Who paid what on a game day (SPEC-gameday-split story 6). */
    @GET("finances/gameday-suggestions/{gameId}/payers")
    suspend fun gameDayPayers(
        @Path("gameId") gameId: String,
    ): List<GameDayPayerDto>

    @GET("finances/categories")
    suspend fun categories(
        @Query("all") all: Boolean? = null,
    ): List<FinanceCategoryDto>

    @POST("finances/categories")
    suspend fun createCategory(
        @Body body: FinanceCategoryRequest,
    ): FinanceCategoryDto

    @PATCH("finances/categories/{id}")
    suspend fun updateCategory(
        @Path("id") id: String,
        @Body body: CategoryPatch,
    ): FinanceCategoryDto

    /** Only unused, non-system categories (else CATEGORY_IN_USE / SYSTEM_CATEGORY). */
    @DELETE("finances/categories/{id}")
    suspend fun deleteCategory(
        @Path("id") id: String,
    )
}

@Serializable
data class FinanceBalancesDto(
    @SerialName("VEREINSKONTO") val vereinskonto: Long,
    @SerialName("BARKASSE") val barkasse: Long,
)

/** Both balances (all bookings) and the income/expense sums for the filter. */
@Serializable
data class FinanceSummaryDto(
    val balances: FinanceBalancesDto,
    val incomeCents: Long,
    val expenseCents: Long,
)

@Serializable
data class FinanceBookingDto(
    val id: String,
    /** "INCOME", "EXPENSE", "TRANSFER" or "OPENING" */
    val kind: String,
    /** "VEREINSKONTO" or "BARKASSE" */
    val account: String,
    val toAccount: String? = null,
    val amountCents: Long,
    /** "YYYY-MM-DD" */
    val bookedOn: String,
    val categoryId: String? = null,
    val categoryName: String? = null,
    val note: String? = null,
    val gameId: String? = null,
    val createdByName: String? = null,
    val cancelledAt: String? = null,
    val cancelledByName: String? = null,
)

@Serializable
data class FinanceCategoryDto(
    val id: String,
    /** "INCOME" or "EXPENSE" */
    val type: String,
    val name: String,
    val sortOrder: Int,
    val active: Boolean,
    val systemKey: String? = null,
    val inUse: Boolean = false,
)

/** Income/expense need [categoryId]; a transfer needs [toAccount]; null fields are left out. */
@Serializable
data class FinanceBookingRequest(
    val kind: String,
    val account: String,
    val toAccount: String? = null,
    val amountCents: Long,
    /** "YYYY-MM-DD" */
    val bookedOn: String,
    val categoryId: String? = null,
    val note: String? = null,
)

/** A closed game day with paid fees not fully booked yet: per part, paid minus booked. */
@Serializable
data class GameDaySuggestionDto(
    val gameId: String,
    /** ISO instant */
    val startsAt: String,
    val fieldName: String,
    val gameFeesCents: Long,
    val lendingFeesCents: Long,
)

@Serializable
data class FinanceCategoryRequest(
    /** "INCOME" or "EXPENSE" */
    val type: String,
    val name: String,
)

/** How much of one part (game fees or lending fees) goes to each account, in cents. */
@Serializable
data class PartSplitDto(
    val barkasseCents: Long,
    val vereinskontoCents: Long,
)

@Serializable
data class GameDaySplitRequest(
    val gameFees: PartSplitDto,
    val lendingFees: PartSplitDto,
)

/** One member's paid fees on a game day; the game fee includes their guests. */
@Serializable
data class GameDayPayerDto(
    val memberId: String,
    val name: String,
    val gameFeeCents: Long,
    val lendingFeeCents: Long,
)
