package de.cpa.verein.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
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

    @GET("finances/categories")
    suspend fun categories(
        @Query("all") all: Boolean? = null,
    ): List<FinanceCategoryDto>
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
