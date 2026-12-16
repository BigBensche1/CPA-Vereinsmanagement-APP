package de.cpa.verein.core.network

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

/** Spieltag (SPEC-game-day): day PIN, borrowers, hand-outs, returns, "bezahlt" and close. */
interface GameDayApi {
    /** Header for everyone; [GameDayDto.borrowers] only with the day PIN or as Vorstand. */
    @GET("gameday/games/{id}")
    suspend fun gameDay(
        @Path("id") gameId: String,
    ): GameDayDto

    /** Vorstand: sets or changes the day PIN (4 to 6 digits). */
    @PUT("gameday/games/{id}/pin")
    suspend fun setPin(
        @Path("id") gameId: String,
        @Body body: PinRequest,
    )

    /** Unlocks the game day for me; PIN_WRONG / PIN_LOCKED on errors. */
    @POST("gameday/games/{id}/unlock")
    suspend fun unlock(
        @Path("id") gameId: String,
        @Body body: PinRequest,
    )

    /** Vorstand: reopens a closed game day. */
    @POST("gameday/games/{id}/reopen")
    suspend fun reopen(
        @Path("id") gameId: String,
    )

    @POST("gameday/games/{id}/handouts")
    suspend fun handOut(
        @Path("id") gameId: String,
        @Body body: HandOutRequest,
    ): LendingDto

    /** Undoes a hand-out recorded by mistake (not returned yet). */
    @DELETE("gameday/lendings/{id}")
    suspend fun undoHandOut(
        @Path("id") lendingId: String,
    )

    @POST("gameday/lendings/{id}/return")
    suspend fun returnLending(
        @Path("id") lendingId: String,
        @Body body: ReturnRequest,
    )

    @PUT("gameday/games/{id}/payments/{memberId}")
    suspend fun markPaid(
        @Path("id") gameId: String,
        @Path("memberId") memberId: String,
    )

    @DELETE("gameday/games/{id}/payments/{memberId}")
    suspend fun unmarkPaid(
        @Path("id") gameId: String,
        @Path("memberId") memberId: String,
    )

    /** "bezahlt" for one item line of a borrower. */
    @PUT("gameday/games/{id}/payments/{memberId}/items/{itemId}")
    suspend fun markItemPaid(
        @Path("id") gameId: String,
        @Path("memberId") memberId: String,
        @Path("itemId") itemId: String,
    )

    /** "bezahlt" for the game fee line (price × persons). */
    @PUT("gameday/games/{id}/payments/{memberId}/game")
    suspend fun markGamePaid(
        @Path("id") gameId: String,
        @Path("memberId") memberId: String,
    )

    @DELETE("gameday/games/{id}/payments/{memberId}/game")
    suspend fun unmarkGamePaid(
        @Path("id") gameId: String,
        @Path("memberId") memberId: String,
    )

    @DELETE("gameday/games/{id}/payments/{memberId}/items/{itemId}")
    suspend fun unmarkItemPaid(
        @Path("id") gameId: String,
        @Path("memberId") memberId: String,
        @Path("itemId") itemId: String,
    )

    /** "Spieltag abschließen": HANDOUTS_OPEN while gear is still out. */
    @POST("gameday/games/{id}/close")
    suspend fun close(
        @Path("id") gameId: String,
    )
}

@Serializable
data class GameDayDto(
    val game: GameDto,
    val isGameDay: Boolean,
    val closed: Boolean,
    val closesAt: String,
    val pinSet: Boolean,
    val unlocked: Boolean,
    val pinSetBy: String? = null,
    val pinSetAt: String? = null,
    val borrowers: List<BorrowerDto>? = null,
    val signedUp: List<SignupMemberDto>? = null,
)

@Serializable
data class BorrowerDto(
    val memberId: String,
    val displayName: String,
    val items: List<BorrowerItemDto>,
    /** Game fee plus gear. */
    val feeCents: Int,
    val paid: PaidDto? = null,
    val gameFee: GameFeeDto? = null,
    /** "open", "out" or "done" (tile colour). */
    val status: String = "open",
    /** Role GAST (SPEC-guest-role): the tile says "Gast". */
    val guest: Boolean = false,
)

/** Game price × persons (member + guests), with its own "bezahlt". */
@Serializable
data class GameFeeDto(
    val persons: Int,
    val priceCents: Int,
    val feeCents: Int,
    val paid: PaidDto? = null,
)

@Serializable
data class BorrowerItemDto(
    val itemId: String,
    val itemNo: String,
    val name: String,
    val lendingPriceCents: Int,
    val reserved: Int,
    val lendings: List<BorrowerLendingDto>,
    val reservationId: String? = null,
    /** What this line costs: the reservation, or more if more was handed out. */
    val owed: Int = 0,
    val feeCents: Int = 0,
    val paid: PaidDto? = null,
)

@Serializable
data class BorrowerLendingDto(
    val id: String,
    val quantity: Int,
    val handedOutAt: String,
    val returned: ReturnedDto? = null,
)

@Serializable
data class ReturnedDto(
    val returned: Int,
    val repair: Int,
    val lost: Int,
    val at: String,
)

@Serializable
data class PaidDto(
    val amountCents: Int,
    val markedAt: String,
    val markedBy: String? = null,
)

@Serializable
data class SignupMemberDto(
    val memberId: String,
    val displayName: String,
)

@Serializable
data class PinRequest(
    val pin: String,
)

@Serializable
data class HandOutRequest(
    val memberId: String,
    val itemId: String,
    val quantity: Int,
)

@Serializable
data class ReturnRequest(
    val returned: Int,
    val repair: Int,
    val lost: Int,
)

@Serializable
data class LendingDto(
    val id: String,
    val quantity: Int,
)
